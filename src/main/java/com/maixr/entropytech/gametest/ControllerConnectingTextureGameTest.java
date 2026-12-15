package com.maixr.entropytech.gametest;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.registry.EntropyBlocks;

import appeng.block.networking.ControllerBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 控制器的<b>衔接纹理</b>回归 —— 方块连成柱时外形应切换成 column_*。
 *
 * <h2>为什么需要这条测试</h2>
 * AE2 的 {@code ControllerBlock} 用 {@code CONTROLLER_TYPE} 属性表达多方块外形
 * （{@code block} / {@code column_x|y|z} / {@code inside_a|b}），blockstate 据此换模型。
 * 但 AE2 的内部判定是：
 * <pre>
 *   private static boolean isController(LevelAccessor level, int x, int y, int z) {
 *       return level.getBlockState(new BlockPos(x, y, z)).is(AEBlocks.CONTROLLER.block());
 *   }
 * </pre>
 * <b>只认它自己的控制器方块</b>。本模组的控制器因此永远被判为「孤块」，
 * {@code CONTROLLER_TYPE} 恒为 {@code block} —— 连成一排也没有任何衔接效果。
 *
 * <p>本模组在 {@code PrimitiveControllerBlock} 里重写了这套外形计算，把判定改成
 * 「本模组的任意档次控制器」。这条测试就是在世界里真摆一根柱子，读中间那块的状态。
 *
 * <h2>为什么不能只测方法</h2>
 * 直接调 {@code getStateForPlacement} 只验证了一半 —— 真正的风险是
 * 「放置/邻居更新时根本没走到这段逻辑」（例如忘了覆盖 {@code updateShape}，
 * 或 {@code CONTROLLER_TYPE} 没在 blockstate 里注册）。所以这里<b>真放方块</b>。
 *
 * <h2>对照组</h2>
 * {@code -Dentropy_tech.controlNoConnecting=true} 会让判定恒返回 false
 * （等价于 AE2 原版行为）。此时中间块必须是 {@code block}，测试变红 ——
 * 证明这条测试确实能发现「衔接失效」。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ControllerConnectingTextureGameTest {

    private ControllerConnectingTextureGameTest() {
    }

    /** 读取某位置的 {@code CONTROLLER_TYPE}；取不到时返回 null。 */
    private static ControllerBlock.ControllerRenderType typeAt(GameTestHelper helper, BlockPos pos) {
        BlockState st = helper.getBlockState(pos);
        return st.hasProperty(ControllerBlock.CONTROLLER_TYPE)
                ? st.getValue(ControllerBlock.CONTROLLER_TYPE)
                : null;
    }

    /**
     * 沿 Y 轴摆三块控制器：中间那块必须是 {@code column_y}，上下两块是 {@code block}。
     *
     * <p>摆放顺序刻意是「先上下、后中间」：{@code getStateForPlacement} 在放置那一刻
     * 读取邻居，先摆好的上下块才能被中间块看到。
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void verticalStackBecomesColumnY(GameTestHelper helper) {
        Block ctrl = EntropyBlocks.ROUGH_CONTROLLER.block();
        BlockPos bottom = new BlockPos(1, 0, 1);
        BlockPos middle = new BlockPos(1, 1, 1);
        BlockPos top = new BlockPos(1, 2, 1);

        helper.setBlock(bottom, ctrl);
        helper.setBlock(top, ctrl);
        helper.setBlock(middle, ctrl);

        helper.runAfterDelay(2, () -> {
            var mid = typeAt(helper, middle);
            if (mid == null) {
                helper.fail("中间控制器没有 CONTROLLER_TYPE 属性 —— blockstate 定义漏了？");
                return;
            }
            if (mid != ControllerBlock.ControllerRenderType.column_y) {
                helper.fail("三块竖排控制器的中间那块 type=" + mid + "，期望 column_y。"
                        + " 若为 block 说明衔接判定没生效（AE2 原版只认它自己的控制器方块，"
                        + "本模组必须自己重写这套外形计算）。");
                return;
            }
            // 上下两块只有一个竖直邻居 → 仍是单块外形。
            for (var e : java.util.Map.of("下", bottom, "上", top).entrySet()) {
                var t = typeAt(helper, e.getValue());
                if (t != ControllerBlock.ControllerRenderType.block) {
                    helper.fail(e.getKey() + "端控制器的 type=" + t + "，期望 block"
                            + "（它只有一侧有邻居，不该算作柱身）");
                    return;
                }
            }
            helper.succeed();
        });
    }

    /**
     * 跨档次混搭：粗糙 + 缺陷 + 简易 竖排，中间那块同样要变成 {@code column_y}。
     *
     * <p>衔接判定用的是「是不是本模组的控制器」而非「同不同档次」，
     * 所以混搭也必须衔接（与用户要求的「四个档次都能拼」一致）。
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void mixedTiersStillConnect(GameTestHelper helper) {
        BlockPos bottom = new BlockPos(3, 0, 3);
        BlockPos middle = new BlockPos(3, 1, 3);
        BlockPos top = new BlockPos(3, 2, 3);

        helper.setBlock(bottom, EntropyBlocks.ROUGH_CONTROLLER.block());
        helper.setBlock(top, EntropyBlocks.SIMPLE_CONTROLLER.block());
        helper.setBlock(middle, EntropyBlocks.FLAWED_CONTROLLER.block());

        helper.runAfterDelay(2, () -> {
            var mid = typeAt(helper, middle);
            if (mid != ControllerBlock.ControllerRenderType.column_y) {
                helper.fail("跨档次混搭（粗糙/缺陷/简易）时中间块 type=" + mid
                        + "，期望 column_y —— 衔接判定不应区分档次");
                return;
            }
            helper.succeed();
        });
    }

    /**
     * 孤立的一块必须是 {@code block}（不能被误判成柱身）。
     *
     * <p>这是「反向」断言：防止衔接逻辑写成「只要有任意同模组方块在附近就算柱」。
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void loneControllerStaysSingleBlock(GameTestHelper helper) {
        BlockPos pos = new BlockPos(5, 1, 5);
        helper.setBlock(pos, EntropyBlocks.SIMPLE_CONTROLLER.block());
        helper.runAfterDelay(2, () -> {
            var t = typeAt(helper, pos);
            if (t != ControllerBlock.ControllerRenderType.block) {
                helper.fail("孤立控制器的 type=" + t + "，期望 block（没有成对邻居时不该变柱身）");
                return;
            }
            helper.succeed();
        });
    }
}
