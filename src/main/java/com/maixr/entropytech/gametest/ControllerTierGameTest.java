package com.maixr.entropytech.gametest;

import java.util.List;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.controller.ControllerTier;
import com.maixr.entropytech.content.controller.PrimitiveControllerChannelSupport;
import com.maixr.entropytech.registry.EntropyBlocks;

import appeng.api.networking.GridFlags;
import appeng.api.networking.IGridNode;
import appeng.blockentity.networking.ControllerBlockEntity;
import appeng.core.definitions.BlockDefinition;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 四个控制器的档次参数回归。
 *
 * <h2>为什么必须「真放方块再读方块实体」</h2>
 * 每面频道数与可存电量<b>不是</b>方块或实体类里的常量 —— 它们是构造期由
 * {@code PrimitiveControllerPowerMixin} 按<b>方块身份</b>织入
 * {@code ControllerBlockEntity} 实例的（{@code setInternalMaxPower} 等）。
 * 也就是说：
 * <ul>
 *   <li>只断言 {@code ControllerTier.ROUGH.internalMaxPower() == 500} 是<b>假测试</b>
 *       —— 那只验证枚举，完全绕过了 mixin 是否真的按方块生效；</li>
 *   <li>真正的风险是「方块 id ↔ 档次」对不上（mixin 反查不到 → 沿用 AE2 的 8000 AE）、
 *       或 mixin 注入点失效（构造末尾没跑）。</li>
 * </ul>
 * 因此这里在世界里放下方块，再读方块实体实例的
 * {@code getInternalMaxPower()} / {@code isAEPublicPowerStorage()}。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ControllerTierGameTest {

    private ControllerTierGameTest() {
    }

    /** 四个档次：方块 id、方块定义、期望频道数、期望可存电量。 */
    private record Case(String id, BlockDefinition<?> def, int channels, double power) {
    }

    /**
     * 期望值用<b>字面量</b>写死，而不是取自 {@code ControllerTier} 本身。
     *
     * <p><b>为什么不能用枚举做期望值</b>：那样 assert 就变成
     * 「枚举 == 枚举」—— 一旦有人把 150 改成 9999，测试会<b>跟着一起改</b>、
     * 依然全绿。这些数字是<b>需求契约</b>（用户指定），必须独立写在这里，
     * 改数值就得同步改测试，改的人无法蒙混过关。
     */
    private static List<Case> cases() {
        return List.of(
                new Case("primitive_controller", EntropyBlocks.PRIMITIVE_CONTROLLER, 2, 150.0D),
                new Case("rough_controller", EntropyBlocks.ROUGH_CONTROLLER, 4, 500.0D),
                new Case("flawed_controller", EntropyBlocks.FLAWED_CONTROLLER, 8, 2000.0D),
                new Case("simple_controller", EntropyBlocks.SIMPLE_CONTROLLER, 16, 4000.0D));
    }

    /**
     * <b>核心</b>：四个控制器放下后，其方块实体的<b>实际</b>储电量必须等于档次设定，
     * 且混入的 {@code 8000}（AE2 硬编码默认值）必须一个都不剩。
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void controllersGetTheirTierPower(GameTestHelper helper) {
        List<Case> cs = cases();
        // 分散摆放，避免互相构成多方块
        for (int i = 0; i < cs.size(); i++) {
            helper.setBlock(new BlockPos(1 + i * 2, 1, 1), cs.get(i).def().block());
        }

        helper.runAfterDelay(5, () -> {
            for (int i = 0; i < cs.size(); i++) {
                Case c = cs.get(i);
                BlockPos pos = new BlockPos(1 + i * 2, 1, 1);

                if (!(helper.getBlockEntity(pos) instanceof ControllerBlockEntity be)) {
                    helper.fail(c.id() + " 没有 ControllerBlockEntity");
                    return;
                }
                double actual = be.getInternalMaxPower();
                if (Math.abs(actual - c.power()) > 1.0E-6D) {
                    helper.fail(c.id() + " 实际可存电量 = " + actual + "，期望 " + c.power()
                            + "。若为 8000.0 则说明 PrimitiveControllerPowerMixin"
                            + " 没按方块身份生效（退回 AE2 硬编码默认值）");
                    return;
                }
                // 能存电就该对外表现为公共电力缓存（四档现在都为 true）。
                boolean expectPublic = c.power() > 0.0D;
                if (be.isAEPublicPowerStorage() != expectPublic) {
                    helper.fail(c.id() + " 的 isAEPublicPowerStorage()=" + be.isAEPublicPowerStorage()
                            + "，期望 " + expectPublic);
                    return;
                }
            }
            helper.succeed();
        });
    }

    /**
     * 每个方块必须能被 {@code PrimitiveControllerChannelSupport} 反查到正确档次。
     *
     * <p>这是频道上限生效的<b>前提</b>：mixin 就是靠这个查询决定放行几个频道。
     * 一旦方块 id 与 {@code ControllerTier.id()} 对不上，就会退化成「不是控制器」→
     * 该控制器的连接不被限制（但也不会报错），或者干脆不被识别。
     */
    @GameTest(template = "empty")
    public static void blockIdentityMapsToTier(GameTestHelper helper) {
        for (Case c : cases()) {
            var state = c.def().block().defaultBlockState();
            if (!PrimitiveControllerChannelSupport.isController(state)) {
                helper.fail(c.id() + " 未被识别为控制器 —— 频道上限不会生效");
                return;
            }
            ControllerTier t = PrimitiveControllerChannelSupport.tierOf(state);
            if (t == null) {
                helper.fail(c.id() + " 查不到档次");
                return;
            }
            if (t.channelsPerFace() != c.channels()) {
                helper.fail(c.id() + " 查到的档次 " + t + " 每面频道=" + t.channelsPerFace()
                        + "，期望 " + c.channels());
                return;
            }
        }
        helper.succeed();
    }

    /**
     * <b>行为</b>：原始控制器的 150 AE 必须真的进入<b>网络能源池</b>，
     * 而不只是方块实体的一个字段。
     *
     * <h2>为什么「字段值对」还不够</h2>
     * {@code controllersGetTheirTierPower} 读的是 {@code be.getInternalMaxPower()} ——
     * 那只能证明 mixin 把数字写进去了。真正决定游戏行为的是网络侧的
     * {@code IEnergyService.getMaxStoredPower()}：只有它变大，
     * 玩家才能「拿这 150 AE 去缓冲发电波动」。
     *
     * <p>这两者可能脱节：{@code isAEPublicPowerStorage()} 若为 false，
     * AE2 就不会把控制器计入网络的公共电池，容量写了也白写。
     * 而本模组这条恰好是<b>由数值推导</b>的（{@code internalMaxPower > 0}）——
     * 原始档从 0 改成 150 时它会自动翻转，正需要一条测试把它钉住。
     */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void primitiveControllerPowerReachesTheGrid(GameTestHelper helper) {
        // 发电机供电 + 原始控制器提供容量，二者相邻成一张网。
        BlockPos genPos = new BlockPos(1, 1, 1);
        BlockPos ctrlPos = new BlockPos(2, 1, 1);
        helper.setBlock(genPos, EntropyBlocks.PRIMITIVE_GENERATOR.block());
        helper.setBlock(ctrlPos, EntropyBlocks.PRIMITIVE_CONTROLLER.block());

        helper.runAfterDelay(120, () -> {
            // 必须显式声明类型：helper.getBlockEntity 的返回类型是 BlockEntity，
            // 用 var 推断后就拿不到 getGridNode()。
            com.maixr.entropytech.content.generator.PrimitiveGeneratorBlockEntity gen =
                    helper.getBlockEntity(genPos);
            if (gen == null || gen.getGridNode() == null || gen.getGridNode().getGrid() == null) {
                helper.fail("发电机没有网络");
                return;
            }
            var es = gen.getGridNode().getGrid().getEnergyService();
            double max = es.getMaxStoredPower();
            if (max < 150.0D - 1.0E-6D) {
                helper.fail("网络最大储电 = " + max + "，低于原始控制器的 150 AE —— "
                        + "说明它的 150 AE 没有进入网络能源池（isAEPublicPowerStorage 没翻转？）");
                return;
            }
            // 且必须真的是「150 这个量级」，不能是 AE2 默认的 8000 蒙混过关。
            if (max > 1000.0D) {
                helper.fail("网络最大储电 = " + max + "，远超原始控制器应有的 150 AE"
                        + "（像是退回 AE2 默认的 8000，或把别的容量算漏了）");
                return;
            }
            helper.succeed();
        });
    }

    /**
     * 控制器节点必须带 {@code CANNOT_CARRY} —— 这是「控制器自身不传输频道、
     * 只作为频道源」的前提，也是频道 mixin 排除自身节点的依据。
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void controllerNodeFlagsAreIntact(GameTestHelper helper) {
        helper.setBlock(new BlockPos(1, 1, 1), EntropyBlocks.ROUGH_CONTROLLER.block());
        helper.runAfterDelay(5, () -> {
            IGridNode node = ((ControllerBlockEntity) helper.getBlockEntity(new BlockPos(1, 1, 1))).getGridNode();
            if (node == null) {
                helper.fail("控制器没有网格节点");
                return;
            }
            if (!node.hasFlag(GridFlags.CANNOT_CARRY)) {
                helper.fail("控制器节点缺少 CANNOT_CARRY —— 它会开始传输频道，破坏控制器语义");
                return;
            }
            helper.succeed();
        });
    }
}
