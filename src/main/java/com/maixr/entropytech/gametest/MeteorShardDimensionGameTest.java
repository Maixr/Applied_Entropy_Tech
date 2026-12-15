package com.maixr.entropytech.gametest;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.items.MeteorShardItem;
import com.maixr.entropytech.registry.EntropyItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 维度钥匙（{@link MeteorShardItem}）的回归测试。
 *
 * <h2>这台测试服务器有一个硬限制，必须先说清楚</h2>
 * GameTest 服务器**完全不创建数据包维度**。实测 {@code server.getAllLevels()} 只有
 * {@code minecraft:overworld / the_nether / the_end / ae2:spatial_storage}，
 * 而 {@code LevelStem} 注册表里连 {@code pasterdream:dyedream_world}、
 * {@code data_energistics:meteorite_cluster} 都没有 —— 这些模组自己的维度在这台服务器上同样不加载。
 * 所以「维度能不能真的进去」**无法在这里验证**，只能在真实整合包里验。
 *
 * <p>能在这里验证、而且真正容易写错的部分是：
 * <ul>
 *   <li>那 5 件物品是不是 {@link MeteorShardItem}、目的地对不对；</li>
 *   <li>坍缩维度的两个 JSON 内容对不对（类型 id、平坦生成器、3 层陨石、永昼 fixed_time、biome 存在）。</li>
 * </ul>
 * 这些全部是**静默失败**：JSON 少一个字段 → 维度不加载；方块 id 写错 → 玩家出生在虚空里。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MeteorShardDimensionGameTest {

    private MeteorShardDimensionGameTest() {
    }

    /** 从 classpath 读本模组自己的资源（dev/测试环境里模组资源在 classpath 上）。 */
    private static JsonObject readJson(String path) throws Exception {
        InputStream in = MeteorShardDimensionGameTest.class.getClassLoader().getResourceAsStream(path);
        if (in == null) {
            throw new IllegalStateException("classpath 上找不到 " + path);
        }
        try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    /** 五个目的地物品必须是钥匙且目的地正确；普通陨矿不能是钥匙。 */
    @GameTest(template = "empty")
    public static void shardItemsRegistered(GameTestHelper helper) {
        StringBuilder bad = new StringBuilder();
        var expected = java.util.Map.of(
                "dyedream_yunkuang", MeteorShardItem.Destination.DYEDREAM,
                "primordial_yunkuang", MeteorShardItem.Destination.METEORITE_CLUSTER,
                "finale_yunkuang", MeteorShardItem.Destination.END,
                "collapse_yunkuang", MeteorShardItem.Destination.COLLAPSE_FLAT,
                "chrono_yunkuang", MeteorShardItem.Destination.HOME);
        for (var e : expected.entrySet()) {
            var def = EntropyItems.meteor(e.getKey());
            if (def == null) {
                bad.append("\n  - ").append(e.getKey()).append("：没注册");
                continue;
            }
            if (!(def.get() instanceof MeteorShardItem shard)) {
                bad.append("\n  - ").append(e.getKey()).append("：不是 MeteorShardItem（右键不会有反应）");
                continue;
            }
            if (shard.destination() != e.getValue()) {
                bad.append("\n  - ").append(e.getKey()).append("：目的地是 ").append(shard.destination())
                        .append("，应为 ").append(e.getValue());
            }
        }
        // 反例：普通陨矿不能带钥匙行为
        var plain = EntropyItems.meteor("yunkuang_zazhi");
        if (plain != null && plain.get() instanceof MeteorShardItem) {
            bad.append("\n  - yunkuang_zazhi 不该是维度钥匙");
        }
        if (bad.length() > 0) {
            helper.fail("维度钥匙物品有问题：" + bad);
            return;
        }
        helper.succeed();
    }

    /** 目的地对应的维度 id 必须是我们以为的那几个（写成常量，避免改代码时静默漂移）。 */
    @GameTest(template = "empty")
    public static void destinationIdsAreCorrect(GameTestHelper helper) {
        var expect = java.util.Map.of(
                MeteorShardItem.Destination.DYEDREAM, "pasterdream:dyedream_world",
                MeteorShardItem.Destination.METEORITE_CLUSTER, "data_energistics:meteorite_cluster",
                MeteorShardItem.Destination.END, "minecraft:the_end",
                MeteorShardItem.Destination.COLLAPSE_FLAT, "entropy_tech:collapse_flat",
                MeteorShardItem.Destination.HOME, "minecraft:overworld");
        StringBuilder bad = new StringBuilder();
        for (var e : expect.entrySet()) {
            String actual = e.getKey().key().location().toString();
            if (!e.getValue().equals(actual)) {
                bad.append("\n  - ").append(e.getKey()).append("：指向 ").append(actual)
                        .append("，应为 ").append(e.getValue());
            }
        }
        // 原版那两个维度在这台服务器里一定存在，顺手确认「查维度的路径」不是恒真
        var server = helper.getLevel().getServer();
        if (server.getLevel(Level.END) == null) {
            bad.append("\n  - 反例失败：minecraft:the_end 都取不到，说明查维度的方式本身有问题");
        }
        if (bad.length() > 0) {
            helper.fail("维度钥匙的目标 id 有问题：" + bad);
            return;
        }
        helper.succeed();
    }

    /** 坍缩维度的两个 JSON：3 层陨石 + 永昼 + biome 合法。 */
    @GameTest(template = "empty")
    public static void collapseDimensionDefinition(GameTestHelper helper) {
        JsonObject dim;
        JsonObject type;
        try {
            dim = readJson("data/entropy_tech/dimension/collapse_flat.json");
            type = readJson("data/entropy_tech/dimension_type/collapse_flat.json");
        } catch (Throwable t) {
            helper.fail("读不到坍缩维度的 JSON：" + t);
            return;
        }

        // ---- 维度本体 ----
        String dimType = dim.get("type").getAsString();
        if (!"entropy_tech:collapse_flat".equals(dimType)) {
            helper.fail("dimension 的 type 是 " + dimType + "，应为 entropy_tech:collapse_flat");
            return;
        }
        var generator = dim.getAsJsonObject("generator");
        String genType = generator.get("type").getAsString();
        if (!"minecraft:flat".equals(genType)) {
            helper.fail("generator.type 是 " + genType + "，应为 minecraft:flat");
            return;
        }
        var settings = generator.getAsJsonObject("settings");
        var layers = settings.getAsJsonArray("layers");
        // 四段：air 15（y=-16..-2）→ 基岩 1（y=-1）→ air 1（y=0）→ 陨石 3（y=1..3）
        if (layers.size() != 4) {
            helper.fail("平坦生成器有 " + layers.size() + " 段层配置，应为 4 段（空气15/基岩1/空气1/陨石3）");
            return;
        }
        String[][] expect = {
                { "minecraft:air", "15" },
                { "minecraft:bedrock", "1" },
                { "minecraft:air", "1" },
                { "ae2:sky_stone_block", "3" },
        };
        for (int i = 0; i < expect.length; i++) {
            var layer = layers.get(i).getAsJsonObject();
            String block = layer.get("block").getAsString();
            int h = layer.get("height").getAsInt();
            if (!expect[i][0].equals(block)) {
                helper.fail("第 " + (i + 1) + " 段方块是 " + block + "，应为 " + expect[i][0]);
                return;
            }
            if (h != Integer.parseInt(expect[i][1])) {
                helper.fail("第 " + (i + 1) + " 段厚度是 " + h + "，应为 " + expect[i][1]);
                return;
            }
        }
        // 方块必须真实存在（写错会静默变成空气层）
        for (String id : new String[] { "ae2:sky_stone_block", "minecraft:bedrock" }) {
            if (BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id))
                    == net.minecraft.world.level.block.Blocks.AIR) {
                helper.fail("注册表里没有 " + id);
                return;
            }
        }
        // 层起点必须真的落在要求的 Y 上：min_y + 前面各段厚度
        int layoutMinY = type.get("min_y").getAsInt();
        int bedrockY = layoutMinY + 15;
        int skyStoneY = layoutMinY + 15 + 1 + 1;
        if (bedrockY != -1) {
            helper.fail("min_y=" + layoutMinY + " 时基岩落在 y=" + bedrockY + "，要求 y=-1");
            return;
        }
        if (skyStoneY != 1) {
            helper.fail("陨石层从 y=" + skyStoneY + " 开始，要求 y=1");
            return;
        }
        String biomeId = settings.get("biome").getAsString();
        if (ResourceLocation.parse(biomeId) == null) {
            helper.fail("biome 写成了非法 id：" + biomeId);
            return;
        }

        // ---- 维度类型：永昼 ----
        if (!type.has("fixed_time")) {
            helper.fail("dimension_type 没有 fixed_time，不是永昼");
            return;
        }
        long fixedTime = type.get("fixed_time").getAsLong();
        if (fixedTime != 6000L) {
            helper.fail("fixed_time 是 " + fixedTime + "，应为 6000（正午）");
            return;
        }
        if (!type.has("min_y") || !type.has("height") || !type.has("logical_height")) {
            helper.fail("dimension_type 缺少 min_y / height / logical_height");
            return;
        }
        int minY = type.get("min_y").getAsInt();
        int h = type.get("height").getAsInt();
        int logical = type.get("logical_height").getAsInt();
        if (minY % 16 != 0 || h % 16 != 0) {
            helper.fail("min_y(" + minY + ") 与 height(" + h + ") 必须是 16 的倍数");
            return;
        }
        if (logical > h) {
            helper.fail("logical_height(" + logical + ") 不能大于 height(" + h + ")");
            return;
        }
        if (!type.get("has_skylight").getAsBoolean()) {
            helper.fail("has_skylight 为 false，永昼会变成黑暗");
            return;
        }
        helper.succeed();
    }

    /**
     * 坍缩维度的地面文字必须是**陨石块拼出来的立体字**。
     *
     * <p>这里直接调 placeWord 在一片清空的地面上写一个 H，然后逐像素核对：
     * H 的第 0 行是 "10001"，所以左上角应该是陨石、它右边一格应该是空气。
     * 这类「点阵对齐/镜像/偏移」的错编译完全看不出来，只能靠坐标断言。
     */
    @GameTest(template = "empty")
    public static void collapseWordBlocks(GameTestHelper helper) {
        var level = (net.minecraft.server.level.ServerLevel) helper.getLevel();
        var base = helper.absolutePos(new net.minecraft.core.BlockPos(1, 2, 1));
        // 先清出一块空地，免得原有方块让 placeWord 跳过、把计数弄乱
        for (int dx = 0; dx < 12; dx++) {
            for (int dy = 0; dy < 9; dy++) {
                for (int dz = 0; dz < 4; dz++) {
                    level.setBlockAndUpdate(base.offset(dx, dy, dz),
                            net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                }
            }
        }
        int placed = com.maixr.entropytech.content.CollapseVoices.placeWord(
                level, base.getX(), base.getY(), base.getZ(), "H", true);
        var skyStone = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                .get(ResourceLocation.parse("ae2:sky_stone_block"));
        if (skyStone == net.minecraft.world.level.block.Blocks.AIR) {
            helper.fail("环境里没有 ae2:sky_stone_block");
            return;
        }
        if (placed != 17) {
            helper.fail("H 应该铺出 17 块陨石，实际 " + placed);
            return;
        }
        // H 顶行 = "10001"：第 0 列有块、第 1 列空
        if (!level.getBlockState(base.offset(0, 6, 0)).is(skyStone)) {
            helper.fail("H 左上角没铺到陨石");
            return;
        }
        if (!level.getBlockState(base.offset(1, 6, 0)).isAir()) {
            helper.fail("H 顶行中间不该有方块（点阵写反了？）");
            return;
        }
        // 空格不产生方块
        if (com.maixr.entropytech.content.CollapseVoices.placeWord(
                level, base.getX(), base.getY(), base.getZ() + 3, " ", true) != 0) {
            helper.fail("空格不该铺出任何方块");
            return;
        }
        helper.succeed();
    }

    /** 地面文字的语料不能是空表、也不能重复。 */
    @GameTest(template = "empty")
    public static void collapseWordPhrases(GameTestHelper helper) {
        var phrases = com.maixr.entropytech.content.CollapseVoices.phrases();
        if (phrases.size() < 6) {
            helper.fail("语料只有 " + phrases.size() + " 条，太少");
            return;
        }
        if (new java.util.HashSet<>(phrases).size() != phrases.size()) {
            helper.fail("语料里有重复句子");
            return;
        }
        for (String p : phrases) {
            if (p.isBlank()) {
                helper.fail("语料里有空串");
                return;
            }
        }
        helper.succeed();
    }

}