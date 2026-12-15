package com.maixr.entropytech.registry;

import com.maixr.entropytech.EntropyTech;

import appeng.me.helpers.IGridConnectedBlockEntity;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/**
 * 让本模组的机器接受 <b>Forge Energy（FE）</b> —— 即 Mekanism 等模组输出的通用电能。
 *
 * <h2>问题：为什么 MEK 的电送不进来</h2>
 * AE2 把 FE→AE 的桥接能力注册在 {@code appeng/init/InitCapabilityProviders}：
 * <pre>
 *   for (BlockEntityType&lt;? extends AEBasePoweredBlockEntity&gt; type
 *           : AEBlockEntities.getSubclassesOf(AEBasePoweredBlockEntity.class)) {
 *       event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, type,
 *               AEBasePoweredBlockEntity::getEnergyStorage);
 *   }
 * </pre>
 * 而 {@code getSubclassesOf} <b>只遍历 AE2 自己的静态列表</b>
 * {@code AEBlockEntities.BLOCK_ENTITY_TYPES}（该列表只在 AE2 自己的 {@code create(...)} 里 add，
 * 见 {@code AEBlockEntities.java:59 / 180-190}）。
 * 本模组的方块实体经 AE2AddonLib 注册，<b>不在那张表里</b>
 * → AE2 不会给我们注册 FE 能力
 * → Mekanism 调 {@code level.getCapability(EnergyStorage.BLOCK, pos, side)} 拿到 {@code null}
 * → 「机器不接受 mek 的电」。
 *
 * <p>这与早前「没登记 {@code IN_WORLD_GRID_NODE_HOST} 就永远连不上网络」
 * （见 {@link EntropyCapabilities}）是<b>同一类缺陷</b>：
 * AE2 的自动注册只覆盖它自己的注册表，附属模组必须自己补。
 * ExtendedAE / MEGA Cells 等能接 FE 的 AE2 附属也都是自己注册的。
 *
 * <h2>修法</h2>
 * 自己登记 {@code Capabilities.EnergyStorage.BLOCK}，provider 返回
 * {@link FEEnergySink} —— 它把 FE 直接注入机器所在网络的 {@code EnergyService}，
 * 语义与 AE2 原版 {@code EnergyAcceptorBlockEntity} 一致。
 *
 * <p><b>泛型上界为什么用 {@code IGridConnectedBlockEntity}</b>：本模组的机器分属两条继承链
 * （{@code AENetworkedBlockEntity} 与 {@code AENetworkedInvBlockEntity}），
 * 它们没有共同的 AE2 基类，只共同实现 {@code IGridConnectedBlockEntity}
 * —— 用它作上界才能同时覆盖两者。
 *
 * <p><b>为什么用「有主节点」而不是「继承 AEBasePoweredBlockEntity」作判据</b>：
 * 本模组要的是<b>透传</b>（FE 直接进网络）而不是先存进方块自己的缓冲 ——
 * 那点缓冲（控制器最大也只有 150~4000 AE）远不如整个网络的能源池有意义。
 * 只要一个方块实体有 ME 网络（{@link AENetworkedBlockEntity}），
 * 把它当作网络入口就是有意义的。
 */
@EventBusSubscriber(modid = EntropyTech.MOD_ID)
public final class EntropyEnergyCapabilities {

    private EntropyEnergyCapabilities() {
    }

    @SubscribeEvent
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        // 四台机器都登记：任意一台贴上 MEK 的能量输出都能给整个网络供电。
        registerFePassThrough(event, EntropyBlockEntities.PRIMITIVE_CONTROLLER.get());
        registerFePassThrough(event, EntropyBlockEntities.PRIMITIVE_DRIVE.get());
        registerFePassThrough(event, EntropyBlockEntities.PRIMITIVE_TERMINAL.get());
        registerFePassThrough(event, EntropyBlockEntities.PRIMITIVE_GENERATOR.get());
    }

    /**
     * 把一个方块实体类型登记为「FE 接收端」。
     *
     * <p>泛型形参 {@code BE} 必须显式命名：写成 {@code BlockEntityType<?>} 会让
     * provider 的目标类型退化成带通配符的函数式接口，lambda 无法编译
     * （与 {@link EntropyCapabilities#registerNodeHost} 里同一个坑）。
     *
     * <p>{@code context} 是 {@code Direction}（与 Void 为中心的
     * {@code IN_WORLD_GRID_NODE_HOST} 不同），这里刻意<b>不</b>按面过滤：
     * 任何一面接上能量线缆都应可用，与 AE2 能量接受器的默认行为一致。
     */
    private static <BE extends BlockEntity & IGridConnectedBlockEntity> void registerFePassThrough(
            RegisterCapabilitiesEvent event, BlockEntityType<BE> type) {
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, type,
                (BE host, net.minecraft.core.Direction side) -> new FEEnergySink(host).asEnergyStorage());
    }
}
