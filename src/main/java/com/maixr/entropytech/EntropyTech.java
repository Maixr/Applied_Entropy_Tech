package com.maixr.entropytech;

import com.maixr.entropytech.registry.EntropyBlockEntities;
import com.maixr.entropytech.registry.EntropyBlocks;
import com.maixr.entropytech.registry.EntropyCreativeTab;
import com.maixr.entropytech.registry.EntropyItems;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

/**
 * AE2 熵变科技 / AE2 Entropy Tech —— 主入口。
 *
 * <p>Applied Energistics 2 的附属模组：NeoForge 1.21.1 + AE2 19.2.18，
 * 依赖 AE2AddonLib（注册基础设施）、thunderbolt（频道系统扩展）、Create。
 *
 * <p><b>职责边界（四个内容模块并行开发互不冲突）：</b>
 * <ul>
 *   <li>{@code content/items}（items-dev）—— 物品：原始人列计算版、原始人列处理器。
 *       注册走 {@link EntropyItems}（extends AE2AddonLib 的 ItemRegistry）。</li>
 *   <li>{@code content/controller}（controller-dev）—— 原始控制器。
 *       方块走 {@link EntropyBlocks} 的 CONTROLLER 区，方块实体走
 *       {@link EntropyBlockEntities} 的 CONTROLLER 区。</li>
 *   <li>{@code content/machine}（machines-dev）—— 原始磁盘驱动器、原始人调试终端。
 *       方块走 {@link EntropyBlocks} 的 MACHINES 区，方块实体走
 *       {@link EntropyBlockEntities} 的 MACHINES 区。</li>
 *   <li>{@code mixin} + {@code content/channel}（channelpower-dev）—— 纯原始人网络频道不耗电。
 *       只改 {@code entropy_tech.mixins.json} 与自己的 content 包。</li>
 * </ul>
 *
 * <p><b>各内容模块的接入点就在下面两个方法里</b>（{@link #registerContents} /
 * {@link #commonSetup}），每个模块只加自己那一行，不会碰到别人的文件。
 */
@Mod(EntropyTech.MOD_ID)
public final class EntropyTech {

    /** FE 输入：AE2 的电力基类对子类不自动暴露能力，必须自己注册。 */
    public static void registerCapabilities(
            net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) {
        // AE2 的自动能力注册只遍历它自己的 BLOCK_ENTITY_TYPES 静态表；
        // 经 AE2AddonLib 注册的实体不在表里 → 必须自己登记 IN_WORLD_GRID_NODE_HOST，
        // 否则每个方块各自成为 1 节点孤立网络（表现为"脱网"、收不到电、贴图不变）。
        registerNodeHost(event, com.maixr.entropytech.registry.EntropyBlockEntities.METEOR_BREEDING_CHAMBER.get());
        registerNodeHost(event, com.maixr.entropytech.registry.EntropyBlockEntities.POOR_METEOR_CATALYST_ROOM.get());
        registerNodeHost(event, com.maixr.entropytech.registry.EntropyBlockEntities.RICH_METEOR_CATALYST_ROOM.get());
        registerNodeHost(event, com.maixr.entropytech.registry.EntropyBlockEntities.ENTROPY_CATALYST_ROOM.get());
        registerNodeHost(event, com.maixr.entropytech.registry.EntropyBlockEntities.CENTRIFUGAL_DEGRADATION_ROOM.get());
        // 烈焰人自习室：它自己就是一台 AE2 合成 CPU（实现 IInWorldGridNodeHost + IActionHost），
        // 但这个方块实体继承的是 Create 的 BlazeBurnerBlockEntity，不在 AE2 的自动能力注册表里
        // —— 不登记这一行，它永远不会连进 ME 网络（也不会出现在终端 CPU 列表里）。
        registerNodeHost(event, com.maixr.entropytech.registry.EntropyBlockEntities.BLAZE_STUDY_ROOM.get());

        // 物品能力：ME 接口 / 样板供应器 / 物流管道 / SFM 靠它识别、推入、抽出。
        //
        // 0.18.0 起 provider 传的是【面】（可能是 null，表示不带方向的查询），
        // 由方块实体自己按面返回「输入 + 输出」的组合视图 —— 照 AdvancedAE 反应仓
        // （AdvancedAE#initCapabilities 里 AEBaseInvBlockEntity::getExposedItemHandler）的做法。
        // 0.17.x 传的是无参 getExposedItemHandler()，只包住输入槽 → 管道抽不到产物。
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                com.maixr.entropytech.registry.EntropyBlockEntities.POOR_METEOR_CATALYST_ROOM.get(),
                (be, side) -> be.getExposedItemHandler(side));
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                com.maixr.entropytech.registry.EntropyBlockEntities.RICH_METEOR_CATALYST_ROOM.get(),
                (be, side) -> be.getExposedItemHandler(side));
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                com.maixr.entropytech.registry.EntropyBlockEntities.METEOR_BREEDING_CHAMBER.get(),
                (be, side) -> be.getExposedItemHandler(side));
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                com.maixr.entropytech.registry.EntropyBlockEntities.CENTRIFUGAL_DEGRADATION_ROOM.get(),
                (be, side) -> be.getExposedItemHandler(side));

        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,
                com.maixr.entropytech.registry.EntropyBlockEntities.METEOR_BREEDING_CHAMBER.get(),
                (be, side) -> be.getFeHandler());
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,
                com.maixr.entropytech.registry.EntropyBlockEntities.POOR_METEOR_CATALYST_ROOM.get(),
                (be, side) -> be.getFeHandler());
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,
                com.maixr.entropytech.registry.EntropyBlockEntities.RICH_METEOR_CATALYST_ROOM.get(),
                (be, side) -> be.getFeHandler());
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,
                com.maixr.entropytech.registry.EntropyBlockEntities.ENTROPY_CATALYST_ROOM.get(),
                (be, side) -> be.getFeHandler());
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,
                com.maixr.entropytech.registry.EntropyBlockEntities.CENTRIFUGAL_DEGRADATION_ROOM.get(),
                (be, side) -> be.getFeHandler());
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK,
                com.maixr.entropytech.registry.EntropyBlockEntities.POOR_METEOR_CATALYST_ROOM.get(),
                (be, side) -> be.getFluidHandler());
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK,
                com.maixr.entropytech.registry.EntropyBlockEntities.RICH_METEOR_CATALYST_ROOM.get(),
                (be, side) -> be.getFluidHandler());
    }


    public static final String MOD_ID = "entropy_tech";

    /** 模组日志器：诊断信息写进 logs/latest.log，便于现场定位。 */
    public static final org.slf4j.Logger LOGGER =
            org.slf4j.LoggerFactory.getLogger("entropy_tech");

    public EntropyTech(IEventBus modEventBus, ModContainer modContainer) {
        // --- 骨架注册表（地基，内容模块共用）---------------------------------
        // 顺序有意义：方块物品登记在 ItemRegistry 的 DeferredRegister 上，
        // 所以 EntropyItems 必须先于 EntropyBlocks 初始化。不要调换顺序。
        EntropyItems.INSTANCE.register(modEventBus);
        EntropyBlocks.INSTANCE.register(modEventBus);
        EntropyBlockEntities.INSTANCE.register(modEventBus);
        EntropyCreativeTab.INSTANCE.register(modEventBus);
        // 0.17.0：三台机器的「加工配方」配方类型 / 序列化器
        // （entropy_tech:catalyst_room / :centrifugal_degradation / :meteor_breeding_chamber）
        com.maixr.entropytech.registry.EntropyRecipes.register(modEventBus);

        // --- 内容模块注册 ----------------------------------------------------
        registerContents(modEventBus);

        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(EntropyTech::registerCapabilities);

        // 熵存储类型：必须在 NeoForge 的 RegisterEvent 阶段写进 AE2 的
        // Registry<AEKeyType>（AE2 自己注册 items/fluids 类型也是这个阶段）。
        // 在 mod 构造期调会 "AE2 isn't initialized yet."，
        // 在 FMLCommonSetupEvent 调会 "Registry is already frozen"。
        modEventBus.addListener((net.neoforged.neoforge.registries.RegisterEvent event) -> {
            if (event.getRegistryKey().equals(appeng.api.stacks.AEKeyType.REGISTRY_KEY)) {
                event.register(appeng.api.stacks.AEKeyType.REGISTRY_KEY,
                        com.maixr.entropytech.content.entropy.EntropyKeyType.ID,
                        () -> com.maixr.entropytech.content.entropy.EntropyKeyType.INSTANCE);
            }
        });

    }

    /**
     * 内容模块统一接线点。
     *
     * <p>每个内容模块在自己的包里提供一个 <b>静态</b> {@code register(IEventBus)}，
     * 内容就位后把对应的一行取消注释 / 补上即可：
     * <pre>
     *   content/items      items-dev        —— EntropyItemsContent.register(modEventBus);
     *   content/controller controller-dev   —— PrimitiveControllerContent.register(modEventBus);
     *   content/machine    machines-dev     —— EntropyMachinesContent.register(modEventBus);
     *   content/channel    channelpower-dev —— EntropyChannelContent.register(modEventBus);
     * </pre>
     */
    /** 泛型形参必须显式命名，否则 lambda 无法编译。 */
    private static <BE extends net.minecraft.world.level.block.entity.BlockEntity
            & appeng.api.networking.IInWorldGridNodeHost> void registerNodeHost(
            net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event,
            net.minecraft.world.level.block.entity.BlockEntityType<BE> type) {
        event.registerBlockEntity(appeng.api.AECapabilities.IN_WORLD_GRID_NODE_HOST, type,
                (BE host, Void ctx) -> host);
    }

    private static void registerContents(IEventBus modEventBus) {
        // --- 内容模块注册（请只在自己的那一行上工作）---
        com.maixr.entropytech.content.controller.PrimitiveControllerContent.register(modEventBus);
    }

    /**
     * 通用初始化：AE2 / thunderbolt 扩展点注册（例如
     * {@code com.moakiee.thunderbolt.api.channel.ChannelSourceRegistry}）在这里做。
     *
     * <p><b>线程提醒</b>：FMLCommonSetupEvent 的回调跑在并行加载线程上，
     * 任何“往某个静态注册表里塞东西”的调用都必须放进 {@code event.enqueueWork(...)}，
     * 否则会出现并发修改或注册顺序不确定的问题。
     */
    private void commonSetup(FMLCommonSetupEvent event) {
        // 升级卡关联：必须等物品注册完成（ItemLike 已绑定）才能调，
        // 构造期调会抛 "Trying to access unbound value ... entropy_assembler"。
        event.enqueueWork(() -> {
            appeng.api.upgrades.Upgrades.add(appeng.core.definitions.AEItems.SPEED_CARD,
                    EntropyBlocks.ENTROPY_ASSEMBLER, 4);
            appeng.api.upgrades.Upgrades.add(appeng.core.definitions.AEItems.CAPACITY_CARD,
                    EntropyBlocks.ENTROPY_ASSEMBLER, 2);
            appeng.api.upgrades.Upgrades.add(appeng.core.definitions.AEItems.REDSTONE_CARD,
                    EntropyBlocks.ENTROPY_ASSEMBLER, 1);

            // 陨石繁育仓 / 贫陨催化室 / 富陨催化室
            registerMachineUpgrades(EntropyBlocks.METEOR_BREEDING_CHAMBER.asItem(), 4, 4);
            registerMachineUpgrades(EntropyBlocks.POOR_METEOR_CATALYST_ROOM.asItem(), 4, 4);
            registerMachineUpgrades(EntropyBlocks.RICH_METEOR_CATALYST_ROOM.asItem(), 6, 6);
            // 离心降解室：5 个卡槽（加速/能源各 5，红石 1）
            registerMachineUpgrades(EntropyBlocks.CENTRIFUGAL_DEGRADATION_ROOM.asItem(), 5, 5);
        });
    }

    /** 给一台机器注册三类卡（加速 / 能源 / 红石）。 */
    private static void registerMachineUpgrades(net.minecraft.world.item.Item machine, int speedMax, int energyMax) {
        appeng.api.upgrades.Upgrades.add(appeng.core.definitions.AEItems.SPEED_CARD.asItem(), machine, speedMax);
        appeng.api.upgrades.Upgrades.add(appeng.core.definitions.AEItems.ENERGY_CARD.asItem(), machine, energyMax);
        appeng.api.upgrades.Upgrades.add(appeng.core.definitions.AEItems.REDSTONE_CARD.asItem(), machine, 1);
    }

    /** 构造本模组的 {@link ResourceLocation}。所有内容模块统一用它拼 id。 */
    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    /** 语言键工具：{@code entropy_tech.<type>.<path>}。 */
    public static String langKey(String type, String path) {
        return type + "." + MOD_ID + "." + path;
    }
}