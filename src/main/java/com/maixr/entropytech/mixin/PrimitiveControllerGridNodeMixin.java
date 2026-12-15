package com.maixr.entropytech.mixin;

import com.maixr.entropytech.content.controller.ControllerTier;
import com.maixr.entropytech.content.controller.PrimitiveControllerChannelSupport;

import appeng.me.GridNode;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 把「每面 N 频道」织入 AE2 原生寻路的瓶颈计算处 —— {@code GridNode#getMaxChannels()}。
 *
 * <p><b>为什么是这个方法（而不是 thunderbolt 的 ConnectionChannelCapacityProvider）</b>：
 * thunderbolt 的 {@code BorrowedCapacityCalculator.getConnectionCap} 首行是
 * {@code if (gc.getDirection(a) != null) return 1073741823;}，而 AE2 的
 * {@code InWorldGridNode.findInWorldConnections} 创建相邻连接时<b>总是</b>传 direction，
 * 于是相邻方块之间的连接恒走第一分支返回「无限」，provider 根本不会被调用 ——
 * 用它做频道上限会<b>静默失效</b>。
 *
 * <p><b>为什么 getMaxChannels 才真正生效</b>：{@code PathingCalculation.tryUseChannel} 沿
 * {@code getHighestSimilarAncestor()} 链做 bottleneck 检查
 * （{@code if (channelBottlenecks.getOrDefault(pi,0) >= pi.getMaxChannels()) return false;}）。
 * 而 {@code GridNode.setControllerRoute} 中，当父节点的 owner 是控制器时
 * {@code highestSimilarAncestor = null} —— 也就是说<b>直接相邻于控制器的节点</b>正是这条祖先链的根。
 * 把它的 {@code getMaxChannels()} 压到该控制器的档位值，
 * 所有必须经过该连接的频道请求都会被瓶颈住。
 *
 * <p><b>多档支持</b>：数值不再写死为 2，而是向
 * {@link PrimitiveControllerChannelSupport#adjacentTier(GridNode)} 查询
 * 「相邻的是哪个档次的控制器」，取其 {@link ControllerTier#channelsPerFace()}。
 *
 * <p><b>与 thunderbolt 的 {@code GridNodeMaxChannelsMixin} 共存</b>：它也注入同一方法的 HEAD
 * 且 cancellable，但方法体首行是
 * {@code if (HighCapacityChannelSupport.is128ChannelOwner(owner)) {...} else return;}，
 * 而 {@code is128ChannelOwner} 就是 {@code owner instanceof HighCapacityChannelOwner} ——
 * 一个空标记接口，本模组<b>刻意不实现</b>它。因此 thunderbolt 的注入会直接 return、
 * 既不 setReturnValue 也不 cancel，不会覆盖我们的结果。
 *
 * <p><b>不碰控制器自身节点</b>：控制器节点带 {@code CANNOT_CARRY} 标志，其
 * {@code getMaxChannels()} 必须保持 0（AE2 原逻辑第一分支）。本 mixin 额外排除该标志。
 */
@Mixin(GridNode.class)
public abstract class PrimitiveControllerGridNodeMixin {

    @Inject(method = "getMaxChannels", at = @At("HEAD"), cancellable = true)
    private void entropytech$limitConnectionChannels(CallbackInfoReturnable<Integer> cir) {
        GridNode self = (GridNode) (Object) this;

        // 控制器自身（CANNOT_CARRY）必须保持 0，不能因为「相邻」而被放宽。
        if (self.hasFlag(appeng.api.networking.GridFlags.CANNOT_CARRY)) {
            return;
        }
        ControllerTier tier = PrimitiveControllerChannelSupport.adjacentTier(self);
        if (tier == null) {
            return;
        }
        // 必须同时 setReturnValue 与 cancel，只 setReturnValue 不生效。
        cir.setReturnValue(tier.channelsPerFace());
        cir.cancel();
    }
}
