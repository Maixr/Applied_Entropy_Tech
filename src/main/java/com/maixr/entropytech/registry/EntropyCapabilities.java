package com.maixr.entropytech.registry;

import appeng.api.AECapabilities;
import appeng.api.networking.IInWorldGridNodeHost;

import com.maixr.entropytech.EntropyTech;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/**
 * 把本模组的 AE 方块实体登记为 <b>AE2 网格节点宿主</b>
 * （{@code appeng.api.AECapabilities.IN_WORLD_GRID_NODE_HOST}）。
 *
 * <h2>为什么必须显式登记（本模组曾经最严重的缺陷）</h2>
 * AE2 建立任意一条相邻连接的<b>唯一</b>途径是
 * {@code appeng.me.InWorldGridNode#findInWorldConnections()}：
 * <pre>
 *   GridNode adjacentNode = (GridNode) GridHelper.getExposedNode(level, pos, dir);
 *   //   └─ 内部：level.getCapability(AECapabilities.IN_WORLD_GRID_NODE_HOST, pos, null)
 * </pre>
 * 也就是说：<b>方块实体没有这个能力 → 相邻方块之间永远建立不了连接</b> →
 * 每个方块各自成为孤立的「1 节点网络」，于是：
 * <ul>
 *   <li>发电机把电发进自己的孤立网络，<b>传不出去</b>；</li>
 *   <li>驱动器/终端收不到电，且彼此不在同一网络 → <b>驱动器不挂载元件、终端读不到物品</b>；</li>
 *   <li>控制器连不上邻居 → <b>不向外延生频道</b>；</li>
 *   <li>{@code isOnline()} 恒为 false → 机器全都表现为「未供能」。</li>
 * </ul>
 *
 * <h2>为什么不能指望 AE2 或 AE2AddonLib 自动挂上</h2>
 * AE2 本体只在 {@code appeng/init/InitCapabilityProviders} 里遍历<b>它自己的</b>注册表：
 * <pre>
 *   for (BlockEntityType&lt;?&gt; type : AEBlockEntities.getImplementorsOf(IInWorldGridNodeHost.class)) {
 *       event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, type, ...);
 *   }
 * </pre>
 * 而 {@code AEBlockEntities.getImplementorsOf} 只遍历它自己的静态列表
 * {@code BLOCK_ENTITY_TYPES}（只在 AE2 自己的 {@code create(...)} 里 add）。
 * 本模组的方块实体经 {@code net.pedroksl.ae2addonlib.registry.BlockEntityRegistry} 注册，
 * <b>不在</b>那张表里；AE2AddonLib 1.0.3 自身对 {@code IN_WORLD_GRID_NODE_HOST}
 * 的引用计数为 <b>0</b>（已逐类扫描该 jar 确认）。
 * 所以补这一步是本模组的责任 —— ExtendedAE / MEGA Cells 等能正常联网的 AE2 附属，
 * 都是各自在自己的 mod 里注册该能力。
 *
 * <h2>能力语义</h2>
 * {@code IN_WORLD_GRID_NODE_HOST} 是 {@code BlockCapability.createVoid(...)}，
 * 其 {@code context} 是 {@code Void}（不是 {@code Direction}），
 * provider 只需交出宿主对象本身；具体某个面能不能连由 AE2 自己调用
 * {@link IInWorldGridNodeHost#getGridNode(net.minecraft.core.Direction)} 判定
 * （它内部会校验 {@code InWorldGridNode#isExposedOnSide(dir)}）。
 */
@EventBusSubscriber(modid = EntropyTech.MOD_ID)
public final class EntropyCapabilities {

    private EntropyCapabilities() {
    }

    @SubscribeEvent
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        // 四个 AE 方块实体都必须登记：缺一个，那个设备就永远连不上网络。
        registerNodeHost(event, EntropyBlockEntities.PRIMITIVE_CONTROLLER.get());
        registerNodeHost(event, EntropyBlockEntities.PRIMITIVE_DRIVE.get());
        registerNodeHost(event, EntropyBlockEntities.PRIMITIVE_TERMINAL.get());
        registerNodeHost(event, EntropyBlockEntities.PRIMITIVE_GENERATOR.get());
        // 逆熵装配反应室：漏登记 → 与创造能量立方不在一张网 → 永远「没电」
        registerNodeHost(event, EntropyBlockEntities.ENTROPY_ASSEMBLER.get());

        // 逆熵装配反应室还接受 FE（Mekanism / 龙研等创造能量方块直连即可）：
        // AE2 只为它自己的 IExternalPowerSink 注册 FE 能力，我们的实体类型必须自己登记。
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,
                EntropyBlockEntities.ENTROPY_ASSEMBLER.get(),
                (be, side) -> be.getEnergyStorage(side));

        // 物品能力：样板供应器 / 漏斗 / 管道通过它把物品推进输入槽。
        // 不注册的话，外部设备看不到任何槽位（表现为「样板供应器不往里送东西」）。
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                EntropyBlockEntities.ENTROPY_ASSEMBLER.get(),
                (be, side) -> new CombinedItemHandler(
                        be.getInput().toItemHandler(),
                        be.getOutput().toItemHandler()));
    }

    /**
     * 把一个方块实体类型登记为「可被相邻方块找到的网格节点宿主」。
     *
     * <p>{@code context} 是 {@code Void}，所以直接把宿主本身返回即可；
     * 不在这里判断朝向 —— AE2 查到宿主后会用具体方向调用
     * {@code getGridNode(dir)}，由实体自己按 {@code isExposedOnSide} 决定是否暴露，
     * 语义与 AE2 本体注册时的写法一致。
     *
     * @param type 方块实体类型，可以安全地 {@code cast} 到 {@link IInWorldGridNodeHost}
     *             —— 传入的四个实体都继承自 {@code AENetworkedBlockEntity} /
     *             {@code AENetworkedPoweredBlockEntity}，本就实现了该接口
     */
    private static <BE extends BlockEntity & IInWorldGridNodeHost> void registerNodeHost(
            RegisterCapabilitiesEvent event, BlockEntityType<BE> type) {
        // 泛型形参 BE 必须显式命名：若写成 BlockEntityType<?>，BE 会退化成捕获变量，
        // provider 的目标类型变成带通配符的函数式接口（? super CAP），lambda 无法编译。
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, type, (BE host, Void context) -> host);
    }
}