package com.maixr.entropytech.registry;

import java.util.function.Supplier;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.controller.PrimitiveControllerBlock;

import appeng.block.AEBaseEntityBlock;
import appeng.core.definitions.BlockDefinition;

import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.IEventBus;
import net.pedroksl.ae2addonlib.registry.BlockRegistry;

/**
 * 方块注册骨架 —— <b>controller-dev 与 machines-dev 共用这个文件</b>。
 *
 * <p>继承 AE2AddonLib 的 {@link BlockRegistry}。为避免两个模块同时改同一个类造成冲突，
 * 这里只放两条互相独立的“插入区”：
 * <ul>
 *   <li>{@code ==== CONTROLLER (controller-dev) ====} 区域归 controller-dev；</li>
 *   <li>{@code ==== MACHINES (machines-dev) ====} 区域归 machines-dev。</li>
 * </ul>
 * <b>各自只在自己的区域里加 {@code public static final BlockDefinition<...>} 字段，
 * 不要动对方的行。</b>方块物品由 AE2AddonLib 自动注册（AE2 方块会拿到 {@code AEBaseBlockItem}），
 * 并自动进入本模组标签页。
 *
 * <p>方块实体类型写进 {@link EntropyBlockEntities}（同样分区域）。
 */
public final class EntropyBlocks extends BlockRegistry {

    public static final EntropyBlocks INSTANCE = new EntropyBlocks();

    private EntropyBlocks() {
        super(EntropyTech.MOD_ID);
        // 方块物品要登记到 ItemRegistry 的 DeferredRegister 上，先确保它已初始化。
        java.util.Objects.requireNonNull(EntropyItems.INSTANCE, "EntropyItems must initialize first");
    }

    // ==================================================================
    // ==== CONTROLLER (controller-dev) ====
    //   原始控制器 / primitive_controller —— 每面 2 频道、可存 150 AE。
    //   方块类型继承 AE2 的 ControllerBlock（复用其两个状态属性与掉落物 NBT 行为）；
    //   方块实体类型直接绑定 ControllerBlockEntity 本身（见 EntropyBlockEntities）。
    // ==================================================================

    public static final BlockDefinition<PrimitiveControllerBlock> PRIMITIVE_CONTROLLER =
            controller("Primitive Controller", com.maixr.entropytech.content.controller.ControllerTier.PRIMITIVE);

    /** 粗糙控制器 —— 4 频道/面、可存 500 AE。 */
    public static final BlockDefinition<PrimitiveControllerBlock> ROUGH_CONTROLLER =
            controller("Rough Controller", com.maixr.entropytech.content.controller.ControllerTier.ROUGH);

    /** 缺陷控制器 —— 8 频道/面、可存 2000 AE。 */
    public static final BlockDefinition<PrimitiveControllerBlock> FLAWED_CONTROLLER =
            controller("Flawed Controller", com.maixr.entropytech.content.controller.ControllerTier.FLAWED);

    /** 简易控制器 —— 16 频道/面、可存 4000 AE。 */
    public static final BlockDefinition<PrimitiveControllerBlock> SIMPLE_CONTROLLER =
            controller("Simple Controller", com.maixr.entropytech.content.controller.ControllerTier.SIMPLE);



    // ==================================================================
    // ==== MACHINES (machines-dev) ====
    //   原始磁盘驱动器 primitive_drive（2 格）/ 原始人调试终端 primitive_terminal（关闭时 10% 爆炸）
    //   例：
    // ==================================================================

    /** 原始磁盘驱动器 —— 2 个元件槽。 */
    public static final BlockDefinition<com.maixr.entropytech.content.machine.DriveBlock> PRIMITIVE_DRIVE =
            drive("Primitive Disk Drive", com.maixr.entropytech.content.machine.DriveTier.PRIMITIVE);

    /** 粗糙磁盘驱动器 —— 4 个元件槽。 */
    public static final BlockDefinition<com.maixr.entropytech.content.machine.DriveBlock> ROUGH_DRIVE =
            drive("Rough Disk Drive", com.maixr.entropytech.content.machine.DriveTier.ROUGH);

    /** 缺陷磁盘驱动器 —— 6 个元件槽。 */
    public static final BlockDefinition<com.maixr.entropytech.content.machine.DriveBlock> FLAWED_DRIVE =
            drive("Flawed Disk Drive", com.maixr.entropytech.content.machine.DriveTier.FLAWED);

    /** 简易磁盘驱动器 —— 8 个元件槽。 */
    public static final BlockDefinition<com.maixr.entropytech.content.machine.DriveBlock> SIMPLE_DRIVE =
            drive("Simple Disk Drive", com.maixr.entropytech.content.machine.DriveTier.SIMPLE);

    /** 原始人调试终端 —— 右键开所在网络的 ME 终端，主动关闭时 10% 概率无害爆炸。 */
    public static final BlockDefinition<com.maixr.entropytech.content.machine.PrimitiveTerminalBlock> PRIMITIVE_TERMINAL =
            aeBlock("Primitive Debug Terminal", "primitive_terminal",
                    () -> new com.maixr.entropytech.content.machine.PrimitiveTerminalBlock(props()));

    /** 缺陷·样板尝试终端 —— 等同 AE2 的 ME 样板编码终端，关闭时 10% 概率爆炸。 */
    public static final BlockDefinition<com.maixr.entropytech.content.machine.PrimitiveTerminalBlock> FLAWED_PATTERN_TERMINAL =
            aeBlock("Flawed Pattern Attempt Terminal", "flawed_pattern_terminal",
                    () -> new com.maixr.entropytech.content.machine.PrimitiveTerminalBlock(props()));

    /** 粗糙·合成模拟终端 —— 等同 AE2 的 ME 合成终端，关闭时 10% 概率爆炸。 */
    public static final BlockDefinition<com.maixr.entropytech.content.machine.PrimitiveTerminalBlock> ROUGH_CRAFTING_TERMINAL =
            aeBlock("Rough Crafting Simulation Terminal", "rough_crafting_terminal",
                    () -> new com.maixr.entropytech.content.machine.PrimitiveTerminalBlock(props()));

    /**
     * 俺寻思能发电机 —— 被动发电 5 AE/tick（generator-dev，t13）。
     *
     * <p>造型照抄 AE2 晶体谐振发生器：非满方块（底座+立柱+四边菱形柱），所以属性必须是
     * {@code noOcclusion()}，否则背面会被邻居 cull 掉。自身闲置耗电 0，是纯电源。
     */
    public static final BlockDefinition<com.maixr.entropytech.content.generator.PrimitiveGeneratorBlock> PRIMITIVE_GENERATOR =
            aeBlock("Primitive Generator Whimsy", "primitive_generator",
                    () -> new com.maixr.entropytech.content.generator.PrimitiveGeneratorBlock(
                            props().noOcclusion().forceSolidOn()));



    /**
     * 压缩陨矿纯质 ×6 的「方块形态」—— 十字交叉模型，纯粹为了喂给熵变反应仓。
     *
     * <p>为什么要做成方块：AE2 的 {@code ae2:entropy} 配方输入只能是方块或流体，
     * 而 ae2cs 的熵变反应仓是从输入的 {@code BlockItem} 反推方块状态的。
     * 所以这件物品必须是 BlockItem，注册 id 与原来的物品完全一致，
     * 所有引用 {@code entropy_tech:pure_yunkuang_6x} 的旧配方都不用改。
     *
     * <p>无碰撞、空手即破、随便贴哪都行 —— 正常玩法不会去摆它。
     */
    public static final BlockDefinition<com.maixr.entropytech.content.block.YunkuangClusterBlock> PURE_YUNKUANG_6X =
            block("Compressed Pure Meteorite ×6", "pure_yunkuang_6x",
                    () -> new com.maixr.entropytech.content.block.YunkuangClusterBlock(
                            net.minecraft.world.level.block.state.BlockBehaviour.Properties.of()
                                    .noCollission()
                                    .instabreak()
                                    .sound(net.minecraft.world.level.block.SoundType.GRASS)
                                    .noOcclusion()));

    /**
     * 残陨矿（石头 / 深板岩两种）。
     *
     * <p>掉落逻辑写在 {@link com.maixr.entropytech.content.block.CanyunOreBlock}：
     * 3~12 个陨石粉，1% 概率额外掉活性陨（挖到时先炸一下），两者都吃时运。
     *
     * <p>世界生成在 data/entropy_tech/worldgen/ 与 neoforge/biome_modifier/，
     * 频率对齐青金石/红石那种量级（每区块 4 簇、每簇 8 格、-64~64 梯形分布）。
     */
    public static final BlockDefinition<com.maixr.entropytech.content.block.CanyunOreBlock> CANYUN_ORE =
            block("Canyun Ore", "canyun_ore",
                    () -> new com.maixr.entropytech.content.block.CanyunOreBlock(
                            net.minecraft.world.level.block.state.BlockBehaviour.Properties.of()
                                    .mapColor(net.minecraft.world.level.material.MapColor.STONE)
                                    .strength(3.0F, 3.0F)
                                    .requiresCorrectToolForDrops()
                                    .sound(net.minecraft.world.level.block.SoundType.STONE)));

    public static final BlockDefinition<com.maixr.entropytech.content.block.CanyunOreBlock> DEEPSLATE_CANYUN_ORE =
            block("Deepslate Canyun Ore", "deepslate_canyun_ore",
                    () -> new com.maixr.entropytech.content.block.CanyunOreBlock(
                            net.minecraft.world.level.block.state.BlockBehaviour.Properties.of()
                                    .mapColor(net.minecraft.world.level.material.MapColor.DEEPSLATE)
                                    .strength(4.5F, 3.0F)
                                    .requiresCorrectToolForDrops()
                                    .sound(net.minecraft.world.level.block.SoundType.DEEPSLATE)));

    // ==================================================================
    // ==== 熵：逆熵装配反应室 ====
    // ==================================================================

    /** 逆熵装配反应室：成品进 → 原料出，并把熵泵进 ME 网络。 */
    public static final BlockDefinition<com.maixr.entropytech.content.entropy.EntropyAssemblerBlock> ENTROPY_ASSEMBLER =
            aeBlock("Negentropy Assembly Chamber", "entropy_assembler",
                    () -> new com.maixr.entropytech.content.entropy.EntropyAssemblerBlock(props()));

    // ==================================================================
    // ==== 陨石 / 熵能 五台新机器 ====
    // ==================================================================

    /** 陨石繁育仓。 */
    public static final BlockDefinition<com.maixr.entropytech.content.meteor.MeteorBreedingChamberBlock> METEOR_BREEDING_CHAMBER =
            aeBlock("Meteor Breeding Chamber", "meteor_breeding_chamber",
                    () -> new com.maixr.entropytech.content.meteor.MeteorBreedingChamberBlock(props()));

    /** 贫陨催化室。 */
    public static final BlockDefinition<com.maixr.entropytech.content.meteor.CatalystRoomBlock> POOR_METEOR_CATALYST_ROOM =
            aeBlock("Poor Meteor Catalyst Room", "poor_meteor_catalyst_room",
                    () -> new com.maixr.entropytech.content.meteor.CatalystRoomBlock(props(),
                            com.maixr.entropytech.content.meteor.CatalystTier.POOR));

    /** 富陨催化室。 */
    public static final BlockDefinition<com.maixr.entropytech.content.meteor.CatalystRoomBlock> RICH_METEOR_CATALYST_ROOM =
            aeBlock("Rich Meteor Catalyst Room", "rich_meteor_catalyst_room",
                    () -> new com.maixr.entropytech.content.meteor.CatalystRoomBlock(props(),
                            com.maixr.entropytech.content.meteor.CatalystTier.RICH));

    /** 熵能催化室（电能缓存 1,000,000 FE）。 */
    public static final BlockDefinition<com.maixr.entropytech.content.meteor.SimplePoweredMachineBlock> ENTROPY_CATALYST_ROOM =
            aeBlock("Entropy Catalyst Room", "entropy_catalyst_room",
                    () -> new com.maixr.entropytech.content.meteor.SimplePoweredMachineBlock(props()));

    /** 离心降解室（200,000 FE 缓存；把陨孕矿离心成对应粗矿）。 */
    public static final BlockDefinition<com.maixr.entropytech.content.meteor.CentrifugalDegradationRoomBlock> CENTRIFUGAL_DEGRADATION_ROOM =
            aeBlock("Centrifugal Degradation Room", "centrifugal_degradation_room",
                    () -> new com.maixr.entropytech.content.meteor.CentrifugalDegradationRoomBlock(props()));

    /** 烈焰人自习室：外观/加热沿用烈焰人燃烧室，由陨算盘右键转化而来。 */
    public static final BlockDefinition<com.maixr.entropytech.content.crafting.BlazeStudyRoomBlock> BLAZE_STUDY_ROOM =
            block("Blaze Study Room", "blaze_study_room",
                    () -> new com.maixr.entropytech.content.crafting.BlazeStudyRoomBlock(props()));
    // ==================================================================
    // ==== 工具 ====
    // ==================================================================

    /** 注册一个普通方块（自动带 BlockItem）。 */
    protected static <T extends Block> BlockDefinition<T> block(String englishName, String id,
            Supplier<T> blockSupplier) {
        return BlockRegistry.block(EntropyTech.MOD_ID, englishName, id, blockSupplier);
    }

    /**
     * 注册一个 AE2 机器方块：必须是 {@link AEBaseEntityBlock} 子类，
     * 这样才能用 {@code setBlockEntity(...)} 绑定 {@link EntropyBlockEntities} 里的实体类型。
     */
    protected static <T extends AEBaseEntityBlock<?>> BlockDefinition<T> aeBlock(String englishName, String id,
            Supplier<T> blockSupplier) {
        return BlockRegistry.block(EntropyTech.MOD_ID, englishName, id, blockSupplier);
    }

    /**
     * 注册一个控制器方块。
     *
     * <p>四个档次共用 {@link com.maixr.entropytech.content.controller.PrimitiveControllerBlock}，
     * 差异（每面频道 / 可存电量）由 mixin 在运行期按方块身份织入。
     * 注册 id 取 {@code tier.id()}，与 mixin 反查档次用的 registry path 一致。
     */
    protected static BlockDefinition<com.maixr.entropytech.content.controller.PrimitiveControllerBlock> controller(
            String englishName, com.maixr.entropytech.content.controller.ControllerTier tier) {
        return aeBlock(englishName, tier.id(),
                () -> new com.maixr.entropytech.content.controller.PrimitiveControllerBlock());
    }

    /**
     * 注册一个磁盘驱动器方块。
     *
     * <p>四个档次共用 {@link com.maixr.entropytech.content.machine.DriveBlock} 类，
     * 只差一个 {@link com.maixr.entropytech.content.machine.DriveTier}；
     * 注册 id 直接取 {@code tier.id()}，与方块实体推导档次时用的 registry path 保持一致
     * （见 {@code PrimitiveDriveBlockEntity.resolveTier}）。
     */
    protected static BlockDefinition<com.maixr.entropytech.content.machine.DriveBlock> drive(
            String englishName, com.maixr.entropytech.content.machine.DriveTier tier) {
        return aeBlock(englishName, tier.id(),
                () -> new com.maixr.entropytech.content.machine.DriveBlock(props(), tier));
    }

    /** 原始人方块统一用这个属性模板（需要时覆盖）。 */
    protected static net.minecraft.world.level.block.state.BlockBehaviour.Properties props() {
        return net.minecraft.world.level.block.state.BlockBehaviour.Properties.of()
                .strength(2.0F, 6.0F)
                .sound(net.minecraft.world.level.block.SoundType.STONE);
    }

    @Override
    public void register(IEventBus modEventBus) {
        super.register(modEventBus);
    }
}