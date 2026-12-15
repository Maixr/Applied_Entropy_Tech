package com.maixr.entropytech.mixin;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.channel.EntropyTags;

import appeng.api.networking.IGridNode;
import appeng.api.parts.IPart;
import appeng.api.parts.IPartItem;
import appeng.me.Grid;
import appeng.me.service.PathingService;
import appeng.parts.networking.CablePart;
import appeng.parts.networking.QuartzFiberPart;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 「纯原始人网络」频道不耗电。
 *
 * <h2>注入点</h2>
 * AE2 的频道耗电只有一个出口：{@code appeng.me.service.PathingService#setChannelPowerUsage(double)}。
 * {@code onServerEndTick()} 里有两处调用它（源码 78 / 93 行），参数都是
 * {@code channelsByBlocks / 128.0}；这个值经 {@code EnergyService.getIdlePowerUsage()}
 * （= {@code drainPerTick + pathingService.getChannelPowerUsage()}）计入整个网络的待机耗电。
 *
 * <p>这里在 setter 的 HEAD 处注入，命中「纯原始人网络」判定时把值直接写成 0 并取消原调用，
 * 两处调用点一次覆盖 —— 比分别去改 {@code onServerEndTick} 的两个表达式更不容易漏。
 *
 * <h2>与 thunderbolt 的关系</h2>
 * thunderbolt 2.0.0 的 {@code thunderbolt.mixins.json} 里只 mixin 了
 * {@code Grid.getMachineNodes} / {@code GridNode.getMaxChannels} /
 * {@code GridConnection.getMaxChannels} / {@code PathingCalculation}，
 * <b>没有</b> PathingService，所以本 mixin 与它不冲突（不同类、不同方法、不同注入点）。
 *
 * <h2>判定规则（用户确认的粒度）</h2>
 * 一个 ME 网络只有当它的<b>每一个节点</b>都满足下面任意一条时，频道耗电才是 0：
 * <ul>
 *   <li>节点 owner 是方块实体，且该方块命中 {@code entropy_tech:primitive_devices} 标签
 *       （见 {@link EntropyTags#PRIMITIVE_DEVICES}）；</li>
 *   <li>节点 owner 是线缆部件（{@link CablePart}，含玻璃/智能/致密/带覆盖层全部子类）
 *       或石英纤维（{@link QuartzFiberPart}）—— 它们是<b>传输介质</b>不是「设备」，
 *       所以纯原始人网络可以照常用 AE2 线缆连接；</li>
 *   <li>节点 owner 是本模组自己注册的部件（part item 命名空间为 {@code entropy_tech}），
 *       为将来「原始人系列部件」留的扩展位。</li>
 * </ul>
 * 只要出现任意一个<b>非原始人系列的 AE2 设备</b>（驱动/接口/能源元件/分子装配室/P2P 隧道…），
 * 判定立刻失败，保持 AE2 (以及 thunderbolt) 原本的频道耗电行为，不做任何改动。
 *
 * <p>只有在原值 {@code > 0} 时才会做判定，所以不会给「本来就不耗电」的网络添任何开销；
 * 判定只在网络重启（boot）时随 setter 发生，不在每 tick 的热路径上。
 */
@Mixin(PathingService.class)
public abstract class PathingServiceMixin {

    /** 目标类里的 {@code private final Grid grid;} —— 判定要遍历这个网格的节点。 */
    @Shadow
    @Final
    private Grid grid;

    /** 目标类里的 {@code private double channelPowerUsage;} —— 取消原调用后直接写 0。 */
    @Shadow
    private double channelPowerUsage;

    /**
     * 频道耗电的唯一写入口。纯原始人网络直接归零。
     *
     * @param value 原逻辑要写入的频道耗电（{@code channelsByBlocks / 128.0}）
     */
    @Inject(method = "setChannelPowerUsage(D)V", at = @At("HEAD"), cancellable = true)
    private void entropytech$zeroChannelPowerForPrimitiveNetworks(double value, CallbackInfo ci) {
        // 本来就是 0（没有耗频道的设备 / 无控制器冲突）——不用判定，保持 AE2 原行为。
        if (value <= 0.0) {
            return;
        }
        if (this.entropytech$isPrimitiveOnlyNetwork()) {
            this.channelPowerUsage = 0.0;
            ci.cancel();
        }
    }

    /** 网络内是否「只有原始人系列设备」（空网络视为是；调用方已保证 value > 0）。 */
    private boolean entropytech$isPrimitiveOnlyNetwork() {
        for (IGridNode node : this.grid.getNodes()) {
            if (!entropytech$isPrimitiveNode(node)) {
                return false;
            }
        }
        return true;
    }

    /** 单个节点是否算「原始人系列（或纯传输介质）」。 */
    private static boolean entropytech$isPrimitiveNode(IGridNode node) {
        Object owner = node.getOwner();

        if (owner instanceof BlockEntity blockEntity) {
            return entropytech$isPrimitiveBlock(blockEntity);
        }

        if (owner instanceof IPart part) {
            // 线缆 / 石英纤维：AE2 的「电线」，不是设备。用类型判断而不是 id 白名单，
            // 这样其它模组继承 CablePart 的线缆也一并算作传输介质。
            if (part instanceof CablePart || part instanceof QuartzFiberPart) {
                return true;
            }
            // 将来本模组自己的原始人部件：part item 的命名空间是 entropy_tech。
            IPartItem<?> partItem = part.getPartItem();
            if (partItem != null) {
                ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(partItem.asItem());
                if (entropytech$isOwnNamespace(itemId)) {
                    return true;
                }
            }
            return false;
        }

        // 未知 owner（别的模组自定义 host）：按「非原始人」处理，保持 AE2 原行为。
        return false;
    }

    /** 方块实体对应的方块是否属于原始人系列。 */
    private static boolean entropytech$isPrimitiveBlock(BlockEntity blockEntity) {
        Level level = blockEntity.getLevel();
        if (level != null) {
            BlockState state = level.getBlockState(blockEntity.getBlockPos());
            // 主判据：方块标签（数据包/其它模块都能往里加）。
            if (state.is(EntropyTags.PRIMITIVE_DEVICES)) {
                return true;
            }
            // 兜底：本模组命名空间下的方块一律视为原始人系列，防止其它模块改 id
            // 导致标签漏项、功能静默失效。
            return entropytech$isOwnNamespace(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
        }
        // 世界还没挂上（理论上不会发生）：退回方块实体类型判断。
        return entropytech$isOwnNamespace(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(blockEntity.getType()));
    }

    private static boolean entropytech$isOwnNamespace(ResourceLocation id) {
        return id != null && EntropyTech.MOD_ID.equals(id.getNamespace());
    }
}
