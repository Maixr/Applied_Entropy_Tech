package com.maixr.entropytech.content.controller;

import com.maixr.entropytech.registry.EntropyBlockEntities;
import com.maixr.entropytech.registry.EntropyBlocks;

import net.neoforged.bus.api.IEventBus;

/**
 * 原始控制器的接线点 —— 对应 {@code EntropyTech#registerContents} 里 controller-dev 的那一行。
 *
 * <p>方块与方块实体在 {@link EntropyBlocks} / {@link EntropyBlockEntities} 的 CONTROLLER 区
 * 静态注册（AE2AddonLib 的注册表按 modId 唯一，不能再建第二个实例），
 * 这里只触碰静态字段确保登记完成。
 *
 * <h2>⚠️ 这里<b>刻意不</b>调用 {@code ChannelSourceRegistry.registerController(...)}</h2>
 *
 * <p><b>曾经的错误（导致「控制器在线、有电、却 0 频道」）</b>：本模组一度执行
 * <pre>ChannelSourceRegistry.registerController(ControllerBlockEntity.class);</pre>
 * 意图是「声明我也是频道源」。但这条调用有两个致命后果：
 * <ol>
 *   <li><b>污染父类</b>：{@code isChannelSource()} 的判定是
 *       {@code SOURCES.values().stream().anyMatch(type -> type.isInstance(owner))} ——
 *       注册 {@code ControllerBlockEntity.class} 等于把<b>所有</b>控制器（含 AE2 原版）都标成频道源；</li>
 *   <li><b>让控制器拿不到容量</b>：thunderbolt 的 max-flow（{@code BorrowedCapacityCalculator}）里，
 *       控制器的供电路径有两条，而两条都需要「不是频道源」：
 *       <ul>
 *         <li>节点自身分裂边 {@code nodeCap()}：控制器带 {@code CANNOT_CARRY}，
 *             返回 {@code hasFlag(REQUIRE_CHANNEL) ? 1 : 0} —— 控制器没有 REQUIRE_CHANNEL，所以是 <b>0</b>；</li>
 *         <li>面旁路（face edge）：{@code if (!isChannelSource(node.getOwner()))} 才补一条
 *             {@code S -> 邻居} 的供给边 —— 被我们注册成 source 后<b>整段被跳过</b>。</li>
 *       </ul>
 *       两条都断 → Dinic 最大流恒为 <b>0</b> → 全网 {@code svcUsedChannels=0} →
 *       所有设备 {@code meetsChannelRequirements()=false}，表现为「设备未供能」/「缺少频道」。</li>
 * </ol>
 *
 * <p><b>为什么「不注册」才是对的</b>：AE2 原版控制器同样带 {@code CANNOT_CARRY}、
 * 同样不是频道源，它在 max-flow 下正是靠上面那条<b>面旁路</b>供电的。
 * 我们的控制器复用同一个方块实体类，因此保持「非频道源」即可完整继承这套行为。
 *
 * <p><b>「每个面 2 频道」从哪来</b>：不来自这里，而来自
 * {@code com.maixr.entropytech.mixin.PrimitiveControllerGridNodeMixin} ——
 * 它把<b>直接相邻于原始控制器的那个节点</b>的 {@code getMaxChannels()} 压到 2。
 * max-flow 计算邻居容量时读的正是 {@code gn.getMaxChannels()}（见
 * {@code BorrowedCapacityCalculator.nodeCap}），所以 2 频道在 max-flow 路径下同样生效。
 *
 * <p><b>实测结论</b>：开启 thunderbolt max-flow（{@code mode="ON"}，等价于 ae2lt 调用
 * {@code CoreConfig.requireChannelMaxFlow()}）时，注册版本会 100% 复现 0 频道；
 * 移除注册后频道恢复正常。GameTest 已把这条固化为回归断言。
 */
public final class PrimitiveControllerContent {

    private PrimitiveControllerContent() {
    }

    /** 触发本模块的注册（仅触碰静态字段，确保方块与方块实体类型已完成登记）。 */
    public static void register(IEventBus modEventBus) {
        // 四个档次共用同一个方块实体类型，任一为 null 都说明注册链断了。
        if (EntropyBlocks.PRIMITIVE_CONTROLLER == null
                || EntropyBlocks.ROUGH_CONTROLLER == null
                || EntropyBlocks.FLAWED_CONTROLLER == null
                || EntropyBlocks.SIMPLE_CONTROLLER == null
                || EntropyBlockEntities.PRIMITIVE_CONTROLLER == null) {
            throw new IllegalStateException("controller registration failed");
        }
    }
}
