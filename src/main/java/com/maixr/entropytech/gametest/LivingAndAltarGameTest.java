package com.maixr.entropytech.gametest;

import java.util.ArrayList;
import java.util.List;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.AltarCrafting;
import com.maixr.entropytech.content.LivingQuotes;
import com.maixr.entropytech.content.items.LivingYunkuangItem;
import com.maixr.entropytech.registry.EntropyItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 活性陨（被动说话 + 配方）与两个祭坛配方（末地传送门 / 染梦裂隙）的回归测试。
 *
 * <p>这几处的失败模式都是静默的：
 * <ul>
 *   <li>语库文件读坏了 → 玩家永远收不到话（没有报错，只是不响）；</li>
 *   <li>渐变拼错 → 颜色对了但字少了/多了，肉眼看半天；</li>
 *   <li>配对判定写反 → 半套材料凭空消失，配方永远合不出来；</li>
 *   <li>祭坛方块 id 打错 → 丢进去石沉大海。</li>
 * </ul>
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LivingAndAltarGameTest {

    private LivingAndAltarGameTest() {
    }

    /** 活性陨必须是 LivingYunkuangItem（右键/背包逻辑才挂得上），且语库非空。 */
    @GameTest(template = "empty")
    public static void livingItemAndQuotes(GameTestHelper helper) {
        var def = EntropyItems.meteor("living_yunkuang");
        if (def == null) {
            helper.fail("active_yunkuang 没注册");
            return;
        }
        if (!(def.get() instanceof LivingYunkuangItem)) {
            helper.fail("活性陨不是 LivingYunkuangItem，物品栏里永远不会说话");
            return;
        }
        LivingQuotes.load();
        if (LivingQuotes.quotes().isEmpty()) {
            helper.fail("语库是空的");
            return;
        }
        if (LivingQuotes.intervalSeconds() < 5) {
            helper.fail("间隔被兜底成 " + LivingQuotes.intervalSeconds() + " 秒，太短");
            return;
        }
        helper.succeed();
    }

    /** 渐变：字符数必须和原文一致（颜色按位置插值，首尾颜色要落在端点上）。 */
    @GameTest(template = "empty")
    public static void gradientKeepsText(GameTestHelper helper) {
        String text = "千载独步，惟公一人";
        var component = LivingQuotes.gradient(text, 0xE6D5FF, 0x8B5CF6);
        String plain = component.getString();
        if (!text.equals(plain)) {
            helper.fail("渐变后文本变了：" + plain + " 应为 " + text);
            return;
        }
        List<net.minecraft.network.chat.Component> siblings = component.getSiblings();
        if (siblings.size() != text.length()) {
            helper.fail("渐变子组件数 " + siblings.size() + " 与字数 " + text.length() + " 不一致");
            return;
        }
        int first = siblings.get(0).getStyle().getColor().getValue();
        int last = siblings.get(siblings.size() - 1).getStyle().getColor().getValue();
        if (first == last) {
            helper.fail("首尾颜色相同（" + Integer.toHexString(first) + "），根本没有渐变");
            return;
        }
        // 反例：空串不能抛异常
        if (!LivingQuotes.gradient("", 0, 0xFFFFFF).getString().isEmpty()) {
            helper.fail("空串渐变应返回空文本");
            return;
        }
        helper.succeed();
    }

    /**
     * 开场白时序：拿到手 10 秒后先说固定那一句，之后才走 60 秒循环。
     * 这种时序在游戏里只能靠盯着看两分钟，所以把状态机抽成纯函数在这里测。
     */
    @GameTest(template = "empty")
    public static void greetingTiming(GameTestHelper helper) {
        long now = 10_000L;
        // 0 = 什么都不做，1 = 开场白，2 = 语库
        if (LivingQuotes.decide(now, null, false, null, 10, 60) != 0) {
            helper.fail("第一次见到不该说话（只记时）");
            return;
        }
        // 差 1 tick 到 10 秒：还不能说
        if (LivingQuotes.decide(now, now - 199, false, null, 10, 60) != 0) {
            helper.fail("不到 10 秒就开口了");
            return;
        }
        // 正好 200 tick = 10 秒：说开场白
        if (LivingQuotes.decide(now, now - 200, false, null, 10, 60) != 1) {
            helper.fail("满 10 秒应该弹开场白");
            return;
        }
        // 说过之后：60 秒 = 1200 tick，差 1 tick 不说
        if (LivingQuotes.decide(now, now - 5000, true, now - 1199, 10, 60) != 0) {
            helper.fail("不到 60 秒就说了第二句");
            return;
        }
        if (LivingQuotes.decide(now, now - 5000, true, now - 1200, 10, 60) != 2) {
            helper.fail("满 60 秒应该说一句");
            return;
        }
        // 默认语库第一句就是那句开场白（否则开场白会和它连着出现两次）
        if (!LivingQuotes.quotes().get(0).equals("千载独步，惟公一人")) {
            helper.fail("语库第一条不是开场白，开场白之后可能重复：" + LivingQuotes.quotes().get(0));
            return;
        }
        helper.succeed();
    }

    /**
     * 祭坛产物必须是**物品**注册表里的东西。
     *
     * <p>这条是专门为一次真实 bug 写的：产物生成曾经写成查询 {@code BuiltInRegistries.BLOCK}，
     * 而终焉陨/染梦陨是物品不是方块 → 查到 AIR → 生成空 ItemStack（实体立刻被清掉），
     * 玩家看到的是「有音效、没产物」。这种错编译期完全看不出来，只能靠断言注册表。
     */
    @GameTest(template = "empty")
    public static void altarResultsAreItems(GameTestHelper helper) {
        StringBuilder bad = new StringBuilder();
        for (String id : AltarCrafting.ritualResultIds()) {
            var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
            if (item == net.minecraft.world.item.Items.AIR) {
                bad.append("\n  - ").append(id).append("：物品注册表里没有（会生成空产物）");
            }
            // 反例校验：它不应该同时是个方块（说明 id 混用了方块命名空间）
            if (BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id))
                    != net.minecraft.world.level.block.Blocks.AIR) {
                bad.append("\n  - ").append(id).append("：竟然还是个方块，id 可能混了");
            }
        }
        // 祭坛方块本身：原版的必须存在；模组方块不存在时（没装那个模组）跳过
        for (String id : AltarCrafting.ritualBlockIds()) {
            if (BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id))
                    == net.minecraft.world.level.block.Blocks.AIR) {
                String ns = ResourceLocation.parse(id).getNamespace();
                if ("minecraft".equals(ns)) {
                    bad.append("\n  - ").append(id).append("：原版方块都找不到，id 写错了");
                } else if (!net.neoforged.fml.ModList.get().isLoaded(ns)) {
                    // 没装这个模组：正常，跳过
                } else {
                    bad.append("\n  - ").append(id).append("：模组已装但方块不存在，id 写错了");
                }
            }
        }
        if (bad.length() > 0) {
            helper.fail("祭坛配置有问题：" + bad);
            return;
        }
        helper.succeed();
    }

    /** 配对判定：同维度、范围内、未超时、另一种材料 —— 四条都得到位。 */
    @GameTest(template = "empty")
    public static void altarPairing(GameTestHelper helper) {
        AltarCrafting.resetForTest();
        BlockPos center = new BlockPos(0, 64, 0);
        long now = 1000L;
        List<AltarCrafting.Offering> pending = new ArrayList<>();
        // pending 里放的是「已经被吞掉的那一半」（kind = 0 杂质），
        // 所以新丢进去的是 kind = 1 纯质，它要找的伙伴种类是 0。
        pending.add(new AltarCrafting.Offering(Level.OVERWORLD, center, 0, now));

        if (AltarCrafting.findPartner(pending, Level.OVERWORLD, center, 0, now) != 0) {
            helper.fail("同维度同位置应该配对成功");
            return;
        }
        // 反例 1：要找的种类和表里那半不一样（纯质去找纯质）→ 不能配
        if (AltarCrafting.findPartner(pending, Level.OVERWORLD, center, 1, now) != -1) {
            helper.fail("同种材料竟然配对了");
            return;
        }
        // 反例 2：维度不同
        if (AltarCrafting.findPartner(pending, Level.END, center, 0, now) != -1) {
            helper.fail("跨维度竟然配对了");
            return;
        }
        // 反例 3：太远
        if (AltarCrafting.findPartner(pending, Level.OVERWORLD, center.offset(10, 0, 0), 0, now) != -1) {
            helper.fail("距离 10 格竟然配对了（应限制 4 格）");
            return;
        }
        // 反例 4：超时（30 秒 = 600 刻）
        if (AltarCrafting.findPartner(pending, Level.OVERWORLD, center, 0, now + 601) != -1) {
            helper.fail("超时的半套材料竟然还能配对");
            return;
        }
        helper.succeed();
    }

    /** 三种特殊陨必须带 tooltip 小文案；旧的活性陨配方必须已删除。 */
    @GameTest(template = "empty")
    public static void loreAndLivingRecipe(GameTestHelper helper) {
        StringBuilder bad = new StringBuilder();
        for (String id : new String[] { "finale_yunkuang", "dyedream_yunkuang", "living_yunkuang" }) {
            var def = EntropyItems.meteor(id);
            if (def == null) {
                bad.append("\n  - ").append(id).append(" 没注册");
                continue;
            }
            var lore = def.get().getDefaultInstance().get(DataComponents.LORE);
            if (lore == null || lore.lines().isEmpty()) {
                bad.append("\n  - ").append(id).append(" 没有介绍文本");
            }
        }
        // 活性陨配方由用户自己定，这里只要求「注册了就不该再有旧配方」——有的话说明没清干净
        if (helper.getLevel().getServer().getRecipeManager()
                .byKey(EntropyTech.id("living_yunkuang_from_mixing")).isPresent()) {
            bad.append("\n  - 旧的 living_yunkuang_from_mixing 配方还在（应已删除）");
        }
        if (bad.length() > 0) {
            helper.fail("活性陨/终焉陨相关：" + bad);
            return;
        }
        helper.succeed();
    }
}