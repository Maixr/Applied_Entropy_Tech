package com.maixr.entropytech.registry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import com.maixr.entropytech.EntropyTech;

import appeng.block.AEBaseEntityBlock;
import appeng.blockentity.AEBaseBlockEntity;
import appeng.blockentity.networking.ControllerBlockEntity;
import appeng.core.definitions.BlockDefinition;
import appeng.core.definitions.DeferredBlockEntityType;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 方块实体注册骨架 —— <b>controller-dev 与 machines-dev 共用这个文件</b>。
 *
 * <h2>⚠ 为什么不直接用 AE2AddonLib 的 {@code BlockEntityRegistry.create(...)}</h2>
 *
 * <p>AE2AddonLib 1.0.3 的 {@code BlockEntityRegistry.create(...)} 把下面这一步写在
 * <b>方块实体类型的注册 lambda 里</b>（已用 {@code javap -p -c} 逐条确认，
 * {@code BlockEntityRegistry.lambda$create$2} 的第 149 行附近）：
 *
 * <pre>
 *   BlockEntityType&lt;T&gt; type = Builder.of(supplier, blocks).build(null);
 *   AEBaseBlockEntity.registerBlockEntityItem(type, blocks[0].asItem());   // ← 元凶
 * </pre>
 *
 * <p>而 {@code BlockDefinition.asItem()} 会一路走到
 * {@code ItemDefinition.asItem()} → {@code DeferredHolder.get()}。
 * 那个 lambda 是在 <b>{@code RegisterEvent}（{@code minecraft:block_entity_type}）</b>
 * 里执行的 —— 只要此刻 {@code minecraft:item} 那次 {@code RegisterEvent} 还没轮到这个
 * 模组的 {@code DeferredRegister}，{@code DeferredItem} 就是<b>未绑定</b>的，于是：
 *
 * <pre>
 *   java.lang.NullPointerException: Trying to access unbound value:
 *       ResourceKey[minecraft:item / entropy_tech:primitive_controller]
 *     at DeferredHolder.value / get
 *     at ItemDefinition.asItem
 *     at BlockDefinition.asItem
 *     at BlockEntityRegistry.lambda$create$2
 * </pre>
 *
 * <p>整条链上<b>没有一处</b>真的需要「注册期」就知道代表物品 ——
 * AE2 自己也只是把物品塞进 {@code AEBaseBlockEntity.REPRESENTATIVE_ITEMS} 这张表，
 * 供运行期的 {@code getItemFromBlockEntity()}（网络工具的可视化、tooltip、导出设置）使用。
 * 所以正确做法是：<b>注册期只建类型、绑方块，代表物品推迟到
 * {@link FMLCommonSetupEvent}（此时所有注册表都已绑定完毕）再补登记。</b>
 *
 * <p>这样 register 阶段不再触碰任何 {@code DeferredItem}/{@code DeferredBlock} 的
 * 绑定状态，与「ITEM 与 BLOCK_ENTITY_TYPE 谁先 fire」彻底解耦
 * （也不依赖 AE2AddonLib 的内部实现，公共库一个字都没改）。
 *
 * <h2>注册期保留的三件原有职责</h2>
 * <ol>
 *   <li>把实体类型绑定到给定方块（{@code AEBaseEntityBlock#setBlockEntity}）；</li>
 *   <li>方块实体类型本身进 {@code minecraft:block_entity_type} 注册表；</li>
 *   <li>登记进本类的 {@code getSubclassesOf(...)} / {@code getImplementorsOf(...)} 索引
 *       （与 AE2 的 {@code AEBlockEntities} 同名同义，供能力/GUI 查询）。</li>
 * </ol>
 *
 * <p><b>注意</b>：实体类必须是 {@link AEBaseBlockEntity} 的子类，方块必须由
 * {@link EntropyBlocks#aeBlock} 注册（即 {@link AEBaseEntityBlock} 子类）。
 */
public final class EntropyBlockEntities {

    /** 本模组的方块实体类型 {@code DeferredRegister}。 */
    private static final DeferredRegister<BlockEntityType<?>> DR =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, EntropyTech.MOD_ID);

    /** 已注册的实体类型（保留实体类，供 {@link #getSubclassesOf}/{@link #getImplementorsOf} 使用）。 */
    private static final List<DeferredBlockEntityType<?>> TYPES = new ArrayList<>();

    /**
     * 待补登记「代表物品」的 (实体类型, 方块定义) 对。
     *
     * <p>注册期只记录、不解析 —— 解析放到 {@link FMLCommonSetupEvent}，
     * 那时 {@code minecraft:item} 的 {@code RegisterEvent} 必然已经结束。
     */
    private static final List<PendingItemLink> PENDING_ITEM_LINKS = new ArrayList<>();

    public static final EntropyBlockEntities INSTANCE = new EntropyBlockEntities();

    private EntropyBlockEntities() {
    }

    // ==================================================================
    // ==== CONTROLLER (controller-dev) ====
    //   原始控制器 —— 【刻意复用 appeng.blockentity.networking.ControllerBlockEntity 本身】。
    //   不能换成子类：AE2 的 Grid 以 gridNode.getOwner().getClass() 作 multimap key 做精确类名
    //   查找（appeng/me/Grid.java 第 100/135 行），且 PathingService / PathingCalculation /
    //   ControllerValidator / GridNode 四处都是 instanceof ControllerBlockEntity。
    //   子类的 owner.getClass() != ControllerBlockEntity.class → getMachineNodes 查不到
    //   → 0 频道、网络瘫痪。复用同一个类则精确类名一致，全套控制器逻辑原样通过。
    //
    //   「每面频道数」「可存电量」的差异不在实体类里，而由
    //   content/controller 下的两个 mixin 按方块归属在运行期织入。
    // ==================================================================

    /**
     * 控制器的方块实体 —— <b>四个档次共用 {@code ControllerBlockEntity} 本身</b>。
     *
     * <p><b>必须复用 AE2 的类，不能建子类</b>：{@code Grid} 以
     * {@code getOwner().getClass()} 作 multimap key 做精确类名查找
     * （{@code appeng/me/Grid.java:100/135}），且 {@code PathingService} /
     * {@code PathingCalculation} / {@code ControllerValidator} / {@code GridNode}
     * 四处都是 {@code instanceof ControllerBlockEntity}。
     * 子类的 {@code owner.getClass()} 不等于 {@code ControllerBlockEntity.class}
     * → {@code getMachineNodes} 查不到 → <b>0 频道、网络瘫痪</b>。
     *
     * <p>各档次的差异（每面频道数、可存电量）不在实体类里，而由
     * {@code PrimitiveControllerGridNodeMixin} / {@code PrimitiveControllerPowerMixin}
     * 按<b>方块身份</b>在构造期与寻路期织入。
     */
    public static final Supplier<BlockEntityType<ControllerBlockEntity>> PRIMITIVE_CONTROLLER =
            machine("primitive_controller", ControllerBlockEntity.class,
                    ControllerBlockEntity::new,
                    EntropyBlocks.PRIMITIVE_CONTROLLER,
                    EntropyBlocks.ROUGH_CONTROLLER,
                    EntropyBlocks.FLAWED_CONTROLLER,
                    EntropyBlocks.SIMPLE_CONTROLLER);



    // ==================================================================
    // ==== MACHINES (machines-dev) ====
    //   原始磁盘驱动器 / 原始人调试终端，各一个方块实体类型。
    // ==================================================================

    /**
     * 磁盘驱动器的方块实体 —— <b>四个档次共用一个类型</b>（2 / 4 / 6 / 8 格）。
     *
     * <p>{@code BlockEntityType.Builder.of(supplier, blocks...)} 允许一个实体类型绑定多个方块。
     * 槽位数不是编译期常量，而是构造时从<b>方块</b>推导
     * （见 {@code PrimitiveDriveBlockEntity.resolveTier}），所以一个类型就够。
     *
     * <p>注册 id 仍是 {@code primitive_drive} —— 方块实体类型的 id 与它绑定的方块名<b>不必</b>同名，
     * 改名会让已放置的旧驱动器读不到实体（存档兼容），因此保持原 id。
     */
    public static final Supplier<BlockEntityType<com.maixr.entropytech.content.machine.PrimitiveDriveBlockEntity>>
            PRIMITIVE_DRIVE =
            machine("primitive_drive",
                    com.maixr.entropytech.content.machine.PrimitiveDriveBlockEntity.class,
                    com.maixr.entropytech.content.machine.PrimitiveDriveBlockEntity::new,
                    EntropyBlocks.PRIMITIVE_DRIVE,
                    EntropyBlocks.ROUGH_DRIVE,
                    EntropyBlocks.FLAWED_DRIVE,
                    EntropyBlocks.SIMPLE_DRIVE);

    /**
     * 终端的方块实体 —— <b>三种终端共用一个类型</b>。
     *
     * <p>三种终端（调试 / 样板尝试 / 合成模拟）只在「开哪个界面」上不同，
     * 方块实体行为完全一致（都是 ME 终端宿主 + 关闭时 10% 概率爆炸）。
     * 种类由方块推导（{@code PrimitiveTerminalBlockEntity.resolveKind}），
     * 因此一个类型足够 —— 与 {@link #PRIMITIVE_DRIVE} 同一套做法。
     *
     * <p>注册 id 保持 {@code primitive_terminal}：改名会让已放置的旧终端读不到实体。
     */
    public static final Supplier<BlockEntityType<com.maixr.entropytech.content.machine.PrimitiveTerminalBlockEntity>>
            PRIMITIVE_TERMINAL =
            machine("primitive_terminal",
                    com.maixr.entropytech.content.machine.PrimitiveTerminalBlockEntity.class,
                    com.maixr.entropytech.content.machine.PrimitiveTerminalBlockEntity::new,
                    EntropyBlocks.PRIMITIVE_TERMINAL,
                    EntropyBlocks.FLAWED_PATTERN_TERMINAL,
                    EntropyBlocks.ROUGH_CRAFTING_TERMINAL);

    /**
     * 俺寻思能发电机的方块实体（generator-dev，t13）。
     * 把 {@code IPassiveEnergyGenerator} 挂到主节点上，AE2 的 EnergyService 会自动收走并按 tick 注入 5 AE。
     */
    public static final Supplier<BlockEntityType<com.maixr.entropytech.content.generator.PrimitiveGeneratorBlockEntity>>
            PRIMITIVE_GENERATOR =
            machine("primitive_generator",
                    com.maixr.entropytech.content.generator.PrimitiveGeneratorBlockEntity.class,
                    com.maixr.entropytech.content.generator.PrimitiveGeneratorBlockEntity::new,
                    EntropyBlocks.PRIMITIVE_GENERATOR);



    // ==================================================================
    // ==== 注册入口 ====
    // ==================================================================

    /**
     * 注册方块实体类型，并挂上「延迟补登记代表物品」的 {@link FMLCommonSetupEvent} 监听。
     *
     * <p>由 {@link EntropyTech} 的主构造调用（在 {@code EntropyItems} / {@code EntropyBlocks} 之后）。
     */
    public void register(IEventBus modEventBus) {
        DR.register(modEventBus);
        modEventBus.addListener(this::commonSetup);
    }

    /**
     * 所有注册表都已绑定完毕 —— 现在 {@code BlockDefinition.asItem()} 才是安全的。
     *
     * <p>{@code FMLCommonSetupEvent} 的回调跑在并行加载线程上，往
     * {@code AEBaseBlockEntity.REPRESENTATIVE_ITEMS}（普通 {@code HashMap}）里塞东西
     * 必须 {@code enqueueWork} 到主线程。
     */
    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(EntropyBlockEntities::bindRepresentativeItems);
    }

    /**
     * 补登记代表物品：{@code AEBaseBlockEntity.registerBlockEntityItem(type, item)}。
     *
     * <p>AE2 用这张表实现 {@code getItemFromBlockEntity()}（网络工具可视化、
     * tooltip、导出设置名称）；漏登记只会退化成 {@code minecraft:air}，
     * <b>不会</b>影响网络/频道/能力/方块实体本身的任何功能。
     * 因此这里即使解析失败也只记日志、不抛异常 —— 注册期早于物品绑定
     * 导致整台服务端加载失败，才是真正不能接受的。
     */
    private static void bindRepresentativeItems() {
        if (PENDING_ITEM_LINKS.isEmpty()) {
            return;
        }
        int bound = 0;
        for (PendingItemLink link : PENDING_ITEM_LINKS) {
            Item item;
            try {
                item = link.definition().asItem();
            } catch (RuntimeException | LinkageError e) {
                EntropyTech.LOGGER.error(
                        "[entropy_tech] 无法为方块实体类型 {} 补登记代表物品（方块 {}）——"
                                + "getItemFromBlockEntity() 将退化为空气，其余功能不受影响。",
                        link.type(), link.definition().id(), e);
                continue;
            }
            AEBaseBlockEntity.registerBlockEntityItem(link.type(), item);
            bound++;
        }
        EntropyTech.LOGGER.info(
                "[entropy_tech] 方块实体注册完成：{} 个类型，代表物品补登记 {} 个（FMLCommonSetup 之后）。",
                PENDING_ITEM_LINKS.size(), bound);
        PENDING_ITEM_LINKS.clear();
    }

    // ==================================================================
    // ==== 查询（与 AE2 的 AEBlockEntities 同名同义）====
    // ==================================================================

    /** 所有实体类是 {@code baseClass} 子类的方块实体类型。<b>只能在注册完成后调用。</b> */
    public static <T extends BlockEntity> List<BlockEntityType<? extends T>> getSubclassesOf(Class<T> baseClass) {
        List<BlockEntityType<? extends T>> result = new ArrayList<>();
        for (DeferredBlockEntityType<?> type : TYPES) {
            if (baseClass.isAssignableFrom(type.getBlockEntityClass())) {
                result.add((BlockEntityType<? extends T>) type.get());
            }
        }
        return result;
    }

    /** 所有实体类实现（或继承）了 {@code iface} 的方块实体类型。<b>只能在注册完成后调用。</b> */
    public static List<BlockEntityType<?>> getImplementorsOf(Class<?> iface) {
        List<BlockEntityType<?>> result = new ArrayList<>();
        for (DeferredBlockEntityType<?> type : TYPES) {
            if (iface.isAssignableFrom(type.getBlockEntityClass())) {
                result.add(type.get());
            }
        }
        return result;
    }

    // ==================================================================
    // ==== 工具 ====
    // ==================================================================

    /**
     * 注册一个机器方块实体类型。
     *
     * <p>与 AE2 的 {@code AEBlockEntities.create(...)} 等价，唯一区别是
     * <b>不在注册 lambda 里调用 {@code BlockDefinition.asItem()}</b> —— 见类注释。
     *
     * @param id          注册名（应与方块 id 一致，例如 {@code primitive_controller}）
     * @param entityClass 实体类（必须是 {@link AEBaseBlockEntity} 子类）
     * @param factory     实体工厂，通常是 {@code MyBlockEntity::new}
     * @param blocks      该实体占用的方块（至少一个；第一个会登记为代表物品）
     */
    @SafeVarargs
    protected static <T extends AEBaseBlockEntity> Supplier<BlockEntityType<T>> machine(
            String id,
            Class<T> entityClass,
            BlockEntityFactory<T> factory,
            BlockDefinition<? extends AEBaseEntityBlock<?>>... blocks) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(entityClass, "entityClass");
        Objects.requireNonNull(factory, "factory");
        if (blocks == null || blocks.length == 0) {
            throw new IllegalArgumentException("machine(\"" + id + "\"): 至少要传一个方块");
        }

        DeferredHolder<BlockEntityType<?>, BlockEntityType<T>> deferred = DR.register(id, () -> {
            AtomicReference<BlockEntityType<T>> typeHolder = new AtomicReference<>();
            BlockEntityType.BlockEntitySupplier<T> supplier =
                    (pos, state) -> factory.create(typeHolder.get(), pos, state);

            // 方块本身早在 minecraft:block 那次 RegisterEvent 里就绑定好了
            // （AE2 自己的 AEBlockEntities 也是这么做的），这里取 Block 是安全的。
            AEBaseEntityBlock[] blockArray = Arrays.stream(blocks)
                    .map(BlockDefinition::block)
                    .toArray(AEBaseEntityBlock[]::new);

            BlockEntityType<T> type = BlockEntityType.Builder.of(supplier, blockArray).build(null);
            typeHolder.setPlain(type);

            // ★ 关键改动：代表物品不在注册期解析，推迟到 FMLCommonSetupEvent。
            PENDING_ITEM_LINKS.add(new PendingItemLink(type, blocks[0]));

            for (AEBaseEntityBlock block : blockArray) {
                block.setBlockEntity(entityClass, type, null, null);
            }
            return type;
        });

        DeferredBlockEntityType<T> definition = new DeferredBlockEntityType<>(entityClass, deferred);
        TYPES.add(definition);
        return definition;
    }

    /** 实体工厂：把 {@code BlockEntityType} 一起交给构造器（AE2 的方块实体构造器都吃这个签名）。 */
    @FunctionalInterface
    protected interface BlockEntityFactory<T extends AEBaseBlockEntity> {
        T create(BlockEntityType<T> type, BlockPos pos, BlockState state);
    }

    /** 待补登记的「实体类型 ← 代表物品取自哪个方块」。 */
    private record PendingItemLink(BlockEntityType<?> type, BlockDefinition<?> definition) {
    }
    // ==================================================================
    // ==== 熵：逆熵装配反应室 ====
    // ==================================================================

    /** 逆熵装配反应室的方块实体。 */
    public static final Supplier<BlockEntityType<com.maixr.entropytech.content.entropy.EntropyAssemblerBlockEntity>>
            ENTROPY_ASSEMBLER =
            machine("entropy_assembler",
                    com.maixr.entropytech.content.entropy.EntropyAssemblerBlockEntity.class,
                    com.maixr.entropytech.content.entropy.EntropyAssemblerBlockEntity::new,
                    EntropyBlocks.ENTROPY_ASSEMBLER);

    /** 陨石繁育仓的方块实体。 */
    public static final Supplier<BlockEntityType<com.maixr.entropytech.content.meteor.MeteorBreedingChamberBlockEntity>>
            METEOR_BREEDING_CHAMBER =
            machine("meteor_breeding_chamber",
                    com.maixr.entropytech.content.meteor.MeteorBreedingChamberBlockEntity.class,
                    com.maixr.entropytech.content.meteor.MeteorBreedingChamberBlockEntity::new,
                    EntropyBlocks.METEOR_BREEDING_CHAMBER);

    /** 贫陨催化室。 */
    public static final Supplier<BlockEntityType<com.maixr.entropytech.content.meteor.CatalystRoomBlockEntity>>
            POOR_METEOR_CATALYST_ROOM =
            machine("poor_meteor_catalyst_room",
                    com.maixr.entropytech.content.meteor.CatalystRoomBlockEntity.class,
                    com.maixr.entropytech.content.meteor.CatalystRoomBlockEntity::new,
                    EntropyBlocks.POOR_METEOR_CATALYST_ROOM);

    /** 富陨催化室。 */
    public static final Supplier<BlockEntityType<com.maixr.entropytech.content.meteor.CatalystRoomBlockEntity>>
            RICH_METEOR_CATALYST_ROOM =
            machine("rich_meteor_catalyst_room",
                    com.maixr.entropytech.content.meteor.CatalystRoomBlockEntity.class,
                    com.maixr.entropytech.content.meteor.CatalystRoomBlockEntity::new,
                    EntropyBlocks.RICH_METEOR_CATALYST_ROOM);

    /** 熵能催化室：1,000,000 FE 缓存。 */
    public static final Supplier<BlockEntityType<com.maixr.entropytech.content.meteor.SimplePoweredMachineBlockEntity>>
            ENTROPY_CATALYST_ROOM =
            machine("entropy_catalyst_room",
                    com.maixr.entropytech.content.meteor.SimplePoweredMachineBlockEntity.class,
                    com.maixr.entropytech.content.meteor.SimplePoweredMachineBlockEntity::new,
                    EntropyBlocks.ENTROPY_CATALYST_ROOM);

    /** 烈焰人自习室（Create 的燃烧室实体派生，非 AE 方块实体）。 */
    public static final Supplier<BlockEntityType<com.maixr.entropytech.content.crafting.BlazeStudyRoomBlockEntity>>
            BLAZE_STUDY_ROOM =
            DR.register("blaze_study_room", () -> {
                java.util.concurrent.atomic.AtomicReference<BlockEntityType<com.maixr.entropytech.content.crafting.BlazeStudyRoomBlockEntity>> ref =
                        new java.util.concurrent.atomic.AtomicReference<>();
                BlockEntityType<com.maixr.entropytech.content.crafting.BlazeStudyRoomBlockEntity> type =
                        BlockEntityType.Builder.of((pos, state) ->
                                new com.maixr.entropytech.content.crafting.BlazeStudyRoomBlockEntity(ref.get(), pos, state),
                                EntropyBlocks.BLAZE_STUDY_ROOM.block()).build(null);
                ref.set(type);
                return type;
            });

    /** 离心降解室：200,000 FE 缓存。 */
    public static final Supplier<BlockEntityType<com.maixr.entropytech.content.meteor.CentrifugalDegradationRoomBlockEntity>>
            CENTRIFUGAL_DEGRADATION_ROOM =
            machine("centrifugal_degradation_room",
                    com.maixr.entropytech.content.meteor.CentrifugalDegradationRoomBlockEntity.class,
                    com.maixr.entropytech.content.meteor.CentrifugalDegradationRoomBlockEntity::new,
                    EntropyBlocks.CENTRIFUGAL_DEGRADATION_ROOM);

}
