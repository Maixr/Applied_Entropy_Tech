package com.maixr.entropytech.content.controller;

import java.util.IdentityHashMap;
import java.util.Map;

import com.maixr.entropytech.registry.EntropyBlocks;

import appeng.api.networking.IGridConnection;
import appeng.api.networking.IGridNode;
import appeng.blockentity.AEBaseBlockEntity;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 控制器的数值与运行期判定 —— 供两个 mixin 与内容接线点共用。
 *
 * <h2>为什么需要运行期判定</h2>
 * 所有控制器都必须复用 AE2 的 {@code appeng.blockentity.networking.ControllerBlockEntity}
 * <b>这个类本身</b>（不是子类）：{@code Grid} 以 {@code getOwner().getClass()} 作 multimap key
 * 做精确类名查找（{@code appeng/me/Grid.java:100/135}），换子类会导致查不到节点 →
 * 0 频道、网络瘫痪。类不归本模组所有，所以「每面 N 频道」「可存 X 电量」这些差异
 * 只能在运行时按<b>方块身份</b>判定，再由
 * {@code PrimitiveControllerGridNodeMixin} / {@code PrimitiveControllerPowerMixin} 织入。
 *
 * <h2>为什么必须按方块实例身份（而不是命名空间）</h2>
 * 本模组注册了很多 {@code entropy_tech} 方块，其中驱动/终端同样继承 {@link AEBaseBlockEntity}。
 * 若按命名空间判定，「贴着驱动器的那段线缆」也会被压到控制器的频道上限。
 * 而驱动器/终端串在线缆中段是常见摆法，那样会让该段后续设备集体饿死。
 * 因此一律用 {@link BlockState#is(Block)} 做方块实例比对。
 */
public final class PrimitiveControllerChannelSupport {

    /**
     * 方块 → 档次的索引。
     *
     * <p>用 {@link IdentityHashMap}（方块是单例，身份比较既快又不会踩 equals 语义）
     * 一次性建好，避免每次寻路都遍历枚举做 {@code state.is(...)} 比较 ——
     * {@code getMaxChannels()} 会被寻路算法高频调用。
     */
    private static final Map<Block, ControllerTier> BY_BLOCK = new IdentityHashMap<>();

    private PrimitiveControllerChannelSupport() {
    }

    /**
     * 惰性建索引。
     *
     * <p><b>不能写在 static 初始化块里</b>：那几个 {@code EntropyBlocks} 字段是延迟注册的
     * {@code DeferredHolder}，静态初始化顺序不可控；而 {@code getMaxChannels()} 可能在
     * 注册完成前就被调用。用「首次访问时构建」+ 空判断最稳。
     */
    private static Map<Block, ControllerTier> index() {
        if (BY_BLOCK.isEmpty()) {
            register(ControllerTier.PRIMITIVE, EntropyBlocks.PRIMITIVE_CONTROLLER);
            register(ControllerTier.ROUGH, EntropyBlocks.ROUGH_CONTROLLER);
            register(ControllerTier.FLAWED, EntropyBlocks.FLAWED_CONTROLLER);
            register(ControllerTier.SIMPLE, EntropyBlocks.SIMPLE_CONTROLLER);
        }
        return BY_BLOCK;
    }

    private static void register(ControllerTier tier, appeng.core.definitions.BlockDefinition<?> def) {
        if (def != null) {
            BY_BLOCK.put(def.block(), tier);
        }
    }

    /** 该方块是不是本模组的某个控制器。 */
    public static boolean isController(BlockState state) {
        return state != null && index().containsKey(state.getBlock());
    }

    /** 该方块属于哪个档次；不是控制器时返回 {@code null}。 */
    public static ControllerTier tierOf(BlockState state) {
        return state == null ? null : index().get(state.getBlock());
    }

    /**
     * {@code IGridNode#getOwner()} 是否属于本模组的控制器。
     *
     * <p>寻路阶段方块实体已完全构造，读 {@code getBlockState()} 是安全的。
     */
    public static boolean isController(Object owner) {
        return owner instanceof AEBaseBlockEntity be && isController(be.getBlockState());
    }

    /** 该 owner 的档次；不是控制器时返回 {@code null}。 */
    public static ControllerTier tierOf(Object owner) {
        return owner instanceof AEBaseBlockEntity be ? tierOf(be.getBlockState()) : null;
    }

    /**
     * 节点 {@code node} 是否<b>直接相邻</b>于任意一个本模组控制器；是则返回其档次。
     *
     * <p>这正是 AE2 原生寻路里「连接瓶颈」链的根：{@code GridNode.setControllerRoute} 中，
     * 当父节点的 owner 是控制器时 {@code highestSimilarAncestor = null}，
     * 于是 {@code PathingCalculation.tryUseChannel} 沿祖先链做 bottleneck 检查时，
     * 直接相邻节点自身的 {@code getMaxChannels()} 就是整条子树的上限。
     *
     * <p>若同时贴着两个不同档次的控制器，取<b>较大</b>的那个 ——
     * 玩家把高档控制器挨着低档放时，不应该被低档拖慢。
     */
    public static ControllerTier adjacentTier(IGridNode node) {
        ControllerTier best = null;
        for (IGridConnection connection : node.getConnections()) {
            ControllerTier t = tierOf(connection.getOtherSide(node).getOwner());
            if (t != null && (best == null || t.channelsPerFace() > best.channelsPerFace())) {
                best = t;
            }
        }
        return best;
    }

    /**
     * 该节点是否直接相邻于某个本模组控制器。
     */
    public static boolean isAdjacentToController(IGridNode node) {
        return adjacentTier(node) != null;
    }
}
