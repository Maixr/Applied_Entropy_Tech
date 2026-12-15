package com.maixr.entropytech.gametest;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.advancement.EntropyAdvancements;
import com.maixr.entropytech.registry.EntropyBlocks;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 成就回归。
 *
 * <h2>两个成就用的是<b>两种不同</b>的触发方式（别搞混）</h2>
 * <ul>
 *   <li>{@code primitive_controller}「原始人，启动！」→ 触发器
 *       {@code minecraft:recipe_crafted}，<b>原版自动发放</b>（合成出控制器时）；</li>
 *   <li>{@code terminal_explosion}「原始人也能轻而易举」→ 触发器
 *       {@code minecraft:impossible}，由本模组代码发放。</li>
 * </ul>
 * 「被自己的终端炸到」没有对应的原版触发器，只能用 {@code impossible} + 代码；
 * 「合成出控制器」有现成的 {@code recipe_crafted}，用原版触发器更可靠
 * （不必传第二个参数，也就不会踩下面那个坑）。
 *
 * <h2>🔴 为什么必须「真调用再回读」</h2>
 * 最初的测试只断言 {@code ServerAdvancementManager.get(id) != null}（JSON 加载成功），
 * 结果<b>完全没发现</b>一个致命 bug：{@code award(holder, name)} 的第二个参数是
 * <b>criteria 名</b>而非「原因」，传错时原版<b>静默返回 false</b>，成就永远发不出去。
 * 现在改成真调 award 再回读 {@code isDone()}，一跑就红。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AdvancementGameTest {

    private AdvancementGameTest() {
    }

    /** 两个成就的 JSON 都必须能被解析，且 criteria 结构符合各自的触发方式。 */
    @GameTest(template = "empty")
    public static void bothAdvancementsAreLoaded(GameTestHelper helper) {
        var manager = helper.getLevel().getServer().getAdvancements();

        AdvancementHolder ctrl = manager.get(EntropyAdvancements.PRIMITIVE_CONTROLLER);
        if (ctrl == null) {
            helper.fail("成就 primitive_controller 未加载 —— "
                    + "data/entropy_tech/advancement/primitive_controller.json 缺失或解析失败");
            return;
        }
        boolean hasRecipeTrigger = ctrl.value().criteria().values().stream()
                .anyMatch(c -> c.trigger() == net.minecraft.advancements.CriteriaTriggers.RECIPE_CRAFTED);
        if (!hasRecipeTrigger) {
            helper.fail("成就 primitive_controller 用的不是 recipe_crafted 触发器 —— "
                    + "它应当由原版在合成控制器时自动发放");
            return;
        }

        AdvancementHolder explosion = manager.get(EntropyAdvancements.TERMINAL_EXPLOSION);
        if (explosion == null) {
            helper.fail("成就 terminal_explosion 未加载");
            return;
        }
        if (!explosion.value().criteria().containsKey(EntropyAdvancements.CRITERION_NAME)) {
            helper.fail("成就 terminal_explosion 的 criteria 里没有 '"
                    + EntropyAdvancements.CRITERION_NAME + "'，award() 将无法授予");
            return;
        }
        helper.succeed();
    }

    /**
     * <b>核心</b>：调用 {@link EntropyAdvancements#awardTerminalExplosion} 后
     * 玩家进度必须真的完成。
     *
     * <p>只查 JSON 存在是不够的 —— 那不能排除 award 路径本身失效
     * （例如第二个参数传错，原版静默返回 false）。
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void awardActuallyGrantsProgress(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = new ServerPlayer(level.getServer(), level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "adv-award-test"),
                net.minecraft.server.level.ClientInformation.createDefault());

        AdvancementHolder holder = level.getServer().getAdvancements()
                .get(EntropyAdvancements.TERMINAL_EXPLOSION);
        if (holder == null) {
            helper.fail("成就 terminal_explosion 未加载");
            return;
        }
        if (player.getAdvancements().getOrStartProgress(holder).isDone()) {
            helper.fail("测试前提错误：授予前就已经完成了");
            return;
        }

        EntropyAdvancements.awardTerminalExplosion(player);

        if (!player.getAdvancements().getOrStartProgress(holder).isDone()) {
            helper.fail("调用 award 后成就仍未完成 —— 玩家达成时不会弹吐司。"
                    + "最常见原因：award() 的第二个参数必须是 criteria 名（"
                    + EntropyAdvancements.CRITERION_NAME + "），传成原因字符串会被静默忽略。");
            return;
        }
        helper.succeed();
    }

    /** 控制器方块物品必须存在（成就图标引用它）。 */
    @GameTest(template = "empty")
    public static void controllerItemMatchesAdvancementIcon(GameTestHelper helper) {
        var stack = EntropyBlocks.PRIMITIVE_CONTROLLER.stack();
        if (stack.isEmpty()) {
            helper.fail("原始人控制器的方块物品为空，成就图标会失效");
            return;
        }
        helper.succeed();
    }
}
