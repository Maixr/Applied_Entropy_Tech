package com.maixr.entropytech.gametest;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.block.CanyunOreBlock;
import com.maixr.entropytech.registry.EntropyBlocks;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 残陨矿（两种）的回归测试：注册、掉落数值、世界生成 JSON。
 *
 * <p>采矿掉落这类东西最容易「静默不对」——掉 0 个、时运无效、1% 写成 0.01 变成 1% 的 1%
 * 都不会报错，只会让玩家觉得「这矿挖了个寂寞」。所以数值全部用种子伪随机跑统计断言。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CanyunOreGameTest {

    private CanyunOreGameTest() {
    }

    private static JsonObject readJson(String path) throws Exception {
        InputStream in = CanyunOreGameTest.class.getClassLoader().getResourceAsStream(path);
        if (in == null) {
            throw new IllegalStateException("classpath 上找不到 " + path);
        }
        try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    /** 两种方块都注册了，且都是方块物品、都挂着自己的掉落逻辑。 */
    @GameTest(template = "empty")
    public static void oreBlocksRegistered(GameTestHelper helper) {
        StringBuilder bad = new StringBuilder();
        for (String id : new String[] { "canyun_ore", "deepslate_canyun_ore" }) {
            ResourceLocation rl = EntropyTech.id(id);
            var block = BuiltInRegistries.BLOCK.get(rl);
            if (block == Blocks.AIR) {
                bad.append("\n  - ").append(id).append("：方块没注册");
                continue;
            }
            if (!(block instanceof CanyunOreBlock)) {
                bad.append("\n  - ").append(id).append("：不是 CanyunOreBlock（自定掉落不会生效）");
            }
            if (!(BuiltInRegistries.ITEM.get(rl) instanceof BlockItem)) {
                bad.append("\n  - ").append(id).append("：物品不是 BlockItem");
            }
        }
        // 反例：编造的 id 必须查不到，证明上面的查询真的在查注册表
        if (BuiltInRegistries.BLOCK.get(EntropyTech.id("no_such_ore")) != Blocks.AIR) {
            bad.append("\n  - 反例失败：编造的 id 也查到了方块");
        }
        if (bad.length() > 0) {
            helper.fail("残陨矿注册有问题：" + bad);
            return;
        }
        helper.succeed();
    }

    /** 陨石粉 3~12 个；时运每级再加 0~level 个。 */
    @GameTest(template = "empty")
    public static void dustCountRange(GameTestHelper helper) {
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (int seed = 0; seed < 5000; seed++) {
            int n = CanyunOreBlock.dustCount(RandomSource.create(seed), 0);
            min = Math.min(min, n);
            max = Math.max(max, n);
        }
        if (min < CanyunOreBlock.MIN_DUST || max > CanyunOreBlock.MAX_DUST) {
            helper.fail("无时运时数量越界：" + min + "~" + max + "，应在 3~12");
            return;
        }
        if (min != CanyunOreBlock.MIN_DUST || max != CanyunOreBlock.MAX_DUST) {
            helper.fail("无时运时区间没跑满：" + min + "~" + max + "（应能取到 3 和 12）");
            return;
        }
        // 时运 3：上限必须超过 12，否则说明时运没生效
        int maxFortune = Integer.MIN_VALUE;
        for (int seed = 0; seed < 5000; seed++) {
            maxFortune = Math.max(maxFortune, CanyunOreBlock.dustCount(RandomSource.create(seed), 3));
        }
        if (maxFortune <= CanyunOreBlock.MAX_DUST) {
            helper.fail("时运 3 时最多只有 " + maxFortune + " 个，时运没起作用");
            return;
        }
        helper.succeed();
    }

    /** 活性陨概率：1% 基础，时运 3 约 4%。用大量种子跑比例。 */
    @GameTest(template = "empty")
    public static void livingChanceScales(GameTestHelper helper) {
        int trials = 40000;
        int base = 0;
        int fort = 0;
        for (int seed = 0; seed < trials; seed++) {
            if (CanyunOreBlock.rollLiving(RandomSource.create(seed), 0)) {
                base++;
            }
            if (CanyunOreBlock.rollLiving(RandomSource.create(seed + 1_000_000), 3)) {
                fort++;
            }
        }
        double baseRate = base / (double) trials;
        double fortRate = fort / (double) trials;
        if (baseRate < 0.007 || baseRate > 0.013) {
            helper.fail("基础概率偏离 1% 太多：" + String.format("%.3f", baseRate));
            return;
        }
        if (fortRate < 0.03 || fortRate > 0.05) {
            helper.fail("时运 3 的概率应约 4%，实际 " + String.format("%.3f", fortRate));
            return;
        }
        // 反例：时运 0 必须明显低于时运 3，否则「时运影响概率」是假的
        if (fortRate <= baseRate) {
            helper.fail("时运没有提高概率");
            return;
        }
        helper.succeed();
    }

    /** 世界生成的两个 JSON 结构正确（写错不会崩，只是矿不生成）。 */
    @GameTest(template = "empty")
    public static void worldgenJson(GameTestHelper helper) {
        JsonObject configured;
        JsonObject placed;
        JsonObject modifier;
        try {
            configured = readJson("data/entropy_tech/worldgen/configured_feature/canyun_ore.json");
            placed = readJson("data/entropy_tech/worldgen/placed_feature/canyun_ore_placed.json");
            modifier = readJson("data/entropy_tech/neoforge/biome_modifier/add_canyun_ore.json");
        } catch (Throwable t) {
            helper.fail("读不到世界生成 JSON：" + t);
            return;
        }
        if (!"minecraft:ore".equals(configured.get("type").getAsString())) {
            helper.fail("configured_feature 类型不是 minecraft:ore");
            return;
        }
        var targets = configured.getAsJsonObject("config").getAsJsonArray("targets");
        if (targets.size() != 2) {
            helper.fail("targets 应有 2 项（石头 / 深板岩），实际 " + targets.size());
            return;
        }
        String s0 = targets.get(0).getAsJsonObject().getAsJsonObject("state").get("Name").getAsString();
        String s1 = targets.get(1).getAsJsonObject().getAsJsonObject("state").get("Name").getAsString();
        if (!"entropy_tech:canyun_ore".equals(s0) || !"entropy_tech:deepslate_canyun_ore".equals(s1)) {
            helper.fail("targets 指向的方块不对：" + s0 + " / " + s1);
            return;
        }
        if (!"entropy_tech:canyun_ore".equals(placed.get("feature").getAsString())) {
            helper.fail("placed_feature 引用的不是 entropy_tech:canyun_ore");
            return;
        }
        var placement = placed.getAsJsonArray("placement");
        int count = -1;
        for (var e : placement) {
            var o = e.getAsJsonObject();
            if ("minecraft:count".equals(o.get("type").getAsString())) {
                count = o.get("count").getAsInt();
            }
        }
        if (count != 4) {
            helper.fail("每区块簇数是 " + count + "，应为 4（青金石 2、红石 8 之间）");
            return;
        }
        // features 必须是**数组**：NeoForge 的 add_features 收的是列表，
        // 写成单个字符串不会报错、但矿也不会生成（对照整合包里其它模组的写法确认过）。
        var features = modifier.getAsJsonArray("features");
        if (features == null || features.size() != 1
                || !"entropy_tech:canyun_ore_placed".equals(features.get(0).getAsString())) {
            helper.fail("biome_modifier 的 features 不是 ['entropy_tech:canyun_ore_placed']");
            return;
        }
        if (!"underground_ores".equals(modifier.get("step").getAsString())) {
            helper.fail("biome_modifier 的 step 应为 underground_ores");
            return;
        }
        helper.succeed();
    }
}