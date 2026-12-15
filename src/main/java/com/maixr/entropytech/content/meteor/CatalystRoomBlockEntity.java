package com.maixr.entropytech.content.meteor;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.networking.GridFlags;
import appeng.api.networking.IGridNode;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.api.upgrades.IUpgradeableObject;
import appeng.api.upgrades.UpgradeInventories;
import appeng.blockentity.grid.AENetworkedPoweredBlockEntity;
import appeng.core.definitions.AEItems;
import appeng.util.inv.AppEngInternalInventory;

import com.maixr.entropytech.content.recipe.CatalystRoomRecipe;
import com.maixr.entropytech.content.recipe.EntropyRecipeLookup;
import com.maixr.entropytech.registry.EntropyBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import java.util.List;

/**
 * 贫陨 / 富陨催化室：消耗水 / 岩浆 + 活性陨，随机产出对应挖掘等级的陨孕矿。
 *
 * <h2>槽位布局（0.18.0 统一约定：输入固定在前 N 格，输出固定在后 M 格，升级槽独立）</h2>
 * <table border="1">
 *   <tr><th>槽</th><th>用途</th><th>能否被管道 / SFM 插入</th><th>能否被抽取</th></tr>
 *   <tr><td>0</td><td>活性陨（每次操作消耗 1 个）</td><td>✅ 只收 {@code entropy_tech:living_yunkuang}</td><td>❌</td></tr>
 *   <tr><td>1</td><td>期望槽（放某陨孕矿，每格 +2% 该矿概率，不被消耗）</td><td>✅ 只收本档位配方能产出的陨孕矿</td><td>❌</td></tr>
 *   <tr><td>2..17</td><td>16 格输出</td><td>❌</td><td>✅ 仅「输出方向」里打开的面</td></tr>
 *   <tr><td>独立</td><td>{@code upgrades}（贫陨 4 槽 / 富陨 6 槽）</td><td>❌ 不在对外 handler 里</td><td>❌</td></tr>
 * </table>
 *
 * <p>液体槽：贫陨 10 B / 富陨 50 B，每次操作消耗 1000 mB，<b>只接受水与岩浆</b>
 * （见 {@link MeteorRecipeFilter#acceptsCatalystFluid}）。基础概率：每种矿 15%。
 *
 * <h2>能力暴露（照 AdvancedAE 反应仓的做法）</h2>
 * <ul>
 *   <li>{@code Capabilities.ItemHandler.BLOCK} → {@link #getExposedItemHandler(net.minecraft.core.Direction)}：
 *       由 {@link MeteorMachineExposure} 用 AE2 的
 *       {@code CombinedInternalInventory + FilteredInternalInventory} 拼装，按面判定输出槽能否抽取。</li>
 *   <li>{@code Capabilities.FluidHandler.BLOCK} → {@link #getFluidHandler()}：AE2 的
 *       {@code GenericStackFluidStorage} 包 {@code GenericStackInv}（桶 / 流体管道 / ME 流体接口都走它）。</li>
 *   <li>{@code Capabilities.EnergyStorage.BLOCK} → {@link #getFeHandler()}。</li>
 *   <li>AE 网络内部路径（{@code IStorageProvider} / {@code mountInventories}）<b>保持 0.17.x 不变</b>。</li>
 * </ul>
 */
public class CatalystRoomBlockEntity extends AENetworkedPoweredBlockEntity
        implements IGridTickable, IUpgradeableObject,
        net.pedroksl.ae2addonlib.api.IDirectionalOutputHost,
        appeng.api.storage.IStorageProvider {

    /** 输入槽数量：0 = 活性陨，1 = 期望槽。 */
    public static final int INPUT_SLOT_COUNT = 2;
    public static final int ACTIVE_SLOT = 0;
    public static final int EXPECTED_SLOT = 1;
    /** 输出槽起点 = 输入槽数量；0.18.0 之前这两段是裸着算 2..17 的。 */
    public static final int OUTPUT_FIRST = INPUT_SLOT_COUNT;
    public static final int OUTPUT_SLOT_COUNT = 16;
    /** 机器内部槽位总数（输入 + 输出；升级槽在独立库存里）。 */
    public static final int SLOTS = OUTPUT_FIRST + OUTPUT_SLOT_COUNT;

    public static final int FLUID_PER_OPERATION = 1000;
    /** 基础 tick；0.17.0 起与配方里的 {@code time} 默认值共用同一常量（数值仍是 100）。 */
    public static final int BASE_TICKS = CatalystRoomRecipe.DEFAULT_TIME;
    /** 单次进度至少这么多 tick；更快的部分转成「并行」（用户 2026-11-25 要求）。 */
    public static final int MIN_TICKS = 5;
    public static final double BASE_CHANCE = 0.15;
    public static final double BONUS_PER_ITEM = 0.02;

    private final CatalystTier tier;
    private final AppEngInternalInventory inv = new AppEngInternalInventory(this, SLOTS, 1024);
    private final IUpgradeInventory upgrades;
    /** 流体槽：容量按档位，<b>只收水 / 岩浆</b>（白名单见 {@link CatalystTank}）。 */
    private final CatalystTank tank = new CatalystTank(this::onTankChanged);

    private final net.neoforged.neoforge.fluids.capability.IFluidHandler fluidHandler =
            new appeng.helpers.externalstorage.GenericStackFluidStorage(tank);

    /**
     * 只认水 / 岩浆的流体槽。
     *
     * <p>AE2 的 {@code GenericStackInv.insert} 第一件事就是 {@code isAllowedIn(slot, what)}，
     * 所以覆写它就等于给桶、流体管道、ME 流体接口同时装了同一道闸门
     * （与 AdvancedAE 反应仓的 {@code CustomGenericInv.isAllowedIn} 同一手法）。
     */
    private static final class CatalystTank
            extends appeng.helpers.externalstorage.GenericStackInv {

        CatalystTank(Runnable listener) {
            super(java.util.Set.of(appeng.api.stacks.AEKeyType.fluids()), listener,
                    appeng.helpers.externalstorage.GenericStackInv.Mode.STORAGE, 1);
        }

        @Override
        public boolean isAllowedIn(int slot, appeng.api.stacks.AEKey what) {
            return MeteorRecipeFilter.acceptsCatalystFluid(what) && super.isAllowedIn(slot, what);
        }
    }

    /** 防御：新插入绝不允许超过容量（旧存档已有超量数据按 Q4=C 不处理）。 */
    private void clampTankToCapacity() {
        if (tank.getAmount(0) > tier.fluidCapacity) {
            var stack = tank.getStack(0);
            if (stack != null) {
                tank.extract(0, stack.what(), tank.getAmount(0) - tier.fluidCapacity,
                        appeng.api.config.Actionable.MODULATE);
            }
        }
    }

    private void onTankChanged() {
        saveChanges();
        getMainNode().ifPresent((grid, node) -> grid.getTickManager().wakeDevice(node));
    }

    /**
     * 流体能力（桶 / 流体管道 / ME 流体接口都走这里）。
     *
     * <p>0.18.0：整体包一层防御 —— 能力查询会被<b>任何</b>第三方模组在任意线程/任意时机调用，
     * 一次 {@code IndexOutOfBounds} 就够让服务端把玩家踢掉。异常一律吞掉 + 记日志，
     * 返回一个「什么都不接受」的空 handler 也不会让机器坏掉（下一 tick 还能用）。
     */
    public net.neoforged.neoforge.fluids.capability.IFluidHandler getFluidHandler() {
        try {
            clampTankToCapacity();
        } catch (RuntimeException e) {
            com.maixr.entropytech.EntropyTech.LOGGER.warn("催化室流体槽 clamp 失败（已忽略）", e);
        }
        return fluidHandler;
    }

    public int getFluidCapacity() {
        return tier == null ? 0 : tier.fluidCapacity;
    }

    public long getFluidAmount() {
        try {
            return tank.getAmount(0);
        } catch (RuntimeException e) {
            return 0L;
        }
    }

    private int progress;

    public CatalystRoomBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.tier = state.getBlock() instanceof CatalystRoomBlock room
                ? room.getTier()
                : CatalystTier.POOR;
        var def = tier == CatalystTier.POOR
                ? EntropyBlocks.POOR_METEOR_CATALYST_ROOM
                : EntropyBlocks.RICH_METEOR_CATALYST_ROOM;
        this.upgrades = UpgradeInventories.forMachine(def, tier.upgradeSlots, this::saveChanges);
        this.getMainNode()
                .setFlags(GridFlags.REQUIRE_CHANNEL)
                .addService(IGridTickable.class, this)
                .addService(appeng.api.storage.IStorageProvider.class, this);
        this.setInternalMaxPower(tier.powerBuffer);
        // 通用流体槽容量按档位：贫陨 10 B / 富陨 50 B
        this.tank.setCapacity(appeng.api.stacks.AEKeyType.fluids(), tier.fluidCapacity);
        // 对外物品能力（输入 0..1 / 输出 2..17）。放在构造器里而不是字段初始化器：
        // 字段初始化器里引用 final 字段 tier 会触发 javac 的「可能尚未初始化」。
        this.exposure = new MeteorMachineExposure(
                inv, OUTPUT_FIRST, OUTPUT_SLOT_COUNT,
                (localSlot, stack) -> localSlot == EXPECTED_SLOT
                        ? MeteorRecipeFilter.acceptsExpectedOre(level, this.tier, stack)
                        : MeteorRecipeFilter.acceptsCatalystInput(level, this.tier, stack),
                this::isOutputSide);
    }

    public CatalystTier getTier() {
        return tier;
    }

    /** FE → 内部 AE 缓存（AE2 的电网不公开本机缓存，FE 只供本机使用）。 */
    private final net.neoforged.neoforge.energy.IEnergyStorage feHandler =
            new net.neoforged.neoforge.energy.IEnergyStorage() {
                @Override
                public int receiveEnergy(int maxReceive, boolean simulate) {
                    if (maxReceive <= 0) {
                        return 0;
                    }
                    double space = getAEMaxPower() - getAECurrentPower();
                    int accepted = (int) Math.min(maxReceive, Math.max(0, space));
                    if (accepted > 0 && !simulate) {
                        setInternalCurrentPower(getAECurrentPower() + accepted);
                        setChanged();
                    }
                    return accepted;
                }

                @Override
                public int extractEnergy(int maxExtract, boolean simulate) {
                    return 0;
                }

                @Override
                public int getEnergyStored() {
                    return (int) Math.round(getAECurrentPower());
                }

                @Override
                public int getMaxEnergyStored() {
                    return (int) Math.round(getAEMaxPower());
                }

                @Override
                public boolean canExtract() {
                    return false;
                }

                @Override
                public boolean canReceive() {
                    return true;
                }
            };

    public net.neoforged.neoforge.energy.IEnergyStorage getFeHandler() {
        return feHandler;
    }

    public AppEngInternalInventory getInventory() {
        return inv;
    }

    // ---- 输出方向（自动弹出）----
    private java.util.EnumSet<appeng.api.orientation.RelativeSide> allowedOutputs =
            java.util.EnumSet.allOf(appeng.api.orientation.RelativeSide.class);

    @Override
    public java.util.EnumSet<appeng.api.orientation.RelativeSide> getAllowedOutputs() {
        return allowedOutputs;
    }

    @Override
    public void updateOutputSides(java.util.EnumSet<appeng.api.orientation.RelativeSide> sides) {
        this.allowedOutputs = (sides == null || sides.isEmpty())
                ? java.util.EnumSet.allOf(appeng.api.orientation.RelativeSide.class)
                : sides;
        saveChanges();
    }

    private java.util.List<net.minecraft.core.Direction> outputDirections() {
        var list = new java.util.ArrayList<net.minecraft.core.Direction>();
        var orientation = getOrientation();
        for (var side : allowedOutputs) {
            list.add(orientation.getSide(side));
        }
        return list;
    }

    @Override
    public net.minecraft.world.item.ItemStack getMainMenuIcon() {
        return new net.minecraft.world.item.ItemStack(tier == CatalystTier.POOR
                ? EntropyBlocks.POOR_METEOR_CATALYST_ROOM.asItem()
                : EntropyBlocks.RICH_METEOR_CATALYST_ROOM.asItem());
    }

    @Override
    public net.minecraft.core.BlockPos getBlockPos() {
        return worldPosition;
    }

    @Override
    public void returnToMainMenu(net.minecraft.world.entity.player.Player player,
            appeng.menu.ISubMenu subMenu) {
        appeng.menu.MenuOpener.returnTo(
                tier == CatalystTier.POOR ? CatalystRoomMenu.TYPE_POOR : CatalystRoomMenu.TYPE_RICH,
                player, appeng.menu.locator.MenuLocators.forBlockEntity(this));
    }

    /**
     * 对外物品能力：输入 0..1 只进不出、输出 2..17 只出不进，且只有「输出方向」里打开的面能抽。
     *
     * <p>0.17.x 这里只暴露了槽 0 一个输入格 —— 管道 / SFM 因此<b>看不到任何输出槽</b>，
     * 表现就是「抽不出东西」。现在按 AdvancedAE 反应仓的做法暴露整条槽位（输入 + 输出），
     * 权限交给 {@link MeteorMachineExposure} 里的两个 {@code IAEItemFilter}。
     */
    private final MeteorMachineExposure exposure;

    @Override
    public net.neoforged.neoforge.items.IItemHandler getExposedItemHandler(
            net.minecraft.core.Direction side) {
        try {
            var view = exposure.forSide(side);
            return view.size() == 0 ? null : view.toItemHandler();
        } catch (RuntimeException e) {
            com.maixr.entropytech.EntropyTech.LOGGER.warn("催化室物品能力查询失败（返回空）", e);
            return null;
        }
    }

    /** 这个面是否被玩家列进「输出方向」（输出槽只有这些面能被抽）。 */
    private boolean isOutputSide(net.minecraft.core.Direction side) {
        if (side == null) {
            return true;
        }
        try {
            var orientation = getOrientation();
            for (var relative : allowedOutputs) {
                if (orientation.getSide(relative) == side) {
                    return true;
                }
            }
            return false;
        } catch (RuntimeException e) {
            // 朝向读不出来时按「不开放」处理：宁可少抽，也不要因为猜错面而把产物塞错地方
            com.maixr.entropytech.EntropyTech.LOGGER.warn("催化室输出面判定失败（按不开放处理）", e);
            return false;
        }
    }

    private MachineItemStorage networkStorage;

    private MachineItemStorage networkStorage() {
        if (networkStorage == null) {
            networkStorage = new MachineItemStorage(inv, 0, 1,
                    net.minecraft.network.chat.Component.translatable(tier == CatalystTier.POOR
                            ? "block.entropy_tech.poor_meteor_catalyst_room"
                            : "block.entropy_tech.rich_meteor_catalyst_room"),
                    true, false);
        }
        return networkStorage;
    }

    @Override
    public void mountInventories(appeng.api.storage.IStorageMounts mounts) {
        mounts.mount(networkStorage(), 0);
        // 输出槽：允许网络抽取（D：产物也能被 ME 取走）
        mounts.mount(new MachineItemStorage(inv, OUTPUT_FIRST, OUTPUT_SLOT_COUNT,
                networkStorage().getDescription(), false, true), 0);
    }

    @Override
    public appeng.api.inventories.InternalInventory getInternalInventory() {
        return inv;
    }

    @Override
    public void saveChangedInventory(AppEngInternalInventory inv) {
        saveChanges();
    }

    @Override
    public boolean isClientSide() {
        return level != null && level.isClientSide();
    }

    public appeng.helpers.externalstorage.GenericStackInv getTank() {
        return tank;
    }

    @Override
    public IUpgradeInventory getUpgrades() {
        return upgrades;
    }

    public int getProgress() {
        return progress;
    }

    public int getMaxProgress() {
        return ticksPerOperation();
    }

    public int speedCards() {
        return upgrades.getInstalledUpgrades(AEItems.SPEED_CARD);
    }

    public int energyCards() {
        return upgrades.getInstalledUpgrades(AEItems.ENERGY_CARD);
    }

    /** 加速卡的等效倍率 2^n（n 为加速卡数量）。 */
    public int speedMultiplier() {
        return 1 << Math.min(30, speedCards());
    }

    // ---------------------------------------------------------------- 0.17.0 数据驱动配方
    //
    // 产出 / 概率 / 能耗 / 时间 都来自 data/entropy_tech/recipe/catalyst_room_*.json。
    // 只有在「一条 JSON 配方都没有」时才回退 0.16.9 的硬编码矿池（{@link CatalystOrePool}）——
    // 这样删了数据包、或数据包只改了一部分配方，存档里的机器也不会突然停产。

    /** 本周期抽中的配方参数；{@code null} = 还没抽（回退路径也会折算成同样的结构）。 */
    private record Cycle(ItemStack output, long energy, int time) {
    }

    private Cycle cycle;

    /** 本 tick 可用的 JSON 配方（按 order → id 升序；抽取顺序就是它，列表本身每 tick 缓存）。 */
    public List<RecipeHolder<CatalystRoomRecipe>> activeRecipes() {
        if (level == null) {
            return List.of();
        }
        return EntropyRecipeLookup.catalystForTier(level, tier.rich);
    }

    /** 数据驱动是否生效：有 JSON 配方就走 JSON，没有才回退旧表。 */
    public boolean usesJsonRecipes() {
        return !activeRecipes().isEmpty();
    }

    /** 本周期的基础 tick（配方 time；没有配方时用 0.16.9 的 {@link #BASE_TICKS}）。 */
    private int baseTime() {
        Cycle current = cycle;
        return current != null && current.time() > 0 ? current.time() : BASE_TICKS;
    }

    /**
     * 一次「进度条走完」需要多少 tick。
     *
     * <p>0.16.9：下限 {@link #MIN_TICKS}。以前加速卡多时会被压到 1 tick，
     * 配合 URGENT 调度会让能量需求变成「每次操作的全部能耗 / 1 tick」，
     * 网络一旦供不上就一直 SLOWER —— 表现就是加满加速卡反而卡住。
     */
    public int ticksPerOperation() {
        return Math.max(MIN_TICKS, baseTime() / speedMultiplier());
    }

    /**
     * 一次完成时并行做几次操作。
     *
     * <p>超出 {@link #MIN_TICKS} 下限的那部分速度转成并行，保证总吞吐仍等于
     * {@code 1 / (基础 tick / 2^n)}，但不会把单 tick 的能量/流体需求推到不可满足。
     */
    public int parallelPerCycle() {
        int chunks = Math.max(1, baseTime() / MIN_TICKS);
        int mult = speedMultiplier();
        return Math.max(1, (mult + chunks - 1) / chunks);
    }

    /** 每次操作的 AE 能耗：配方 {@code energy}（缺省 = 档位值），再按加速/能源卡换算。 */
    public long energyPerOperation() {
        Cycle current = cycle;
        long e = current != null && current.energy() > 0 ? current.energy() : tier.energyPerOperation;
        for (int i = 0; i < speedCards(); i++) {
            e *= 2;
        }
        for (int i = 0; i < energyCards(); i++) {
            e = Math.max(1, e / 2);
        }
        return e;
    }

    /** 某矿的产出概率：配方 {@code chance}（缺省 15%）+ 期望槽里该矿数量 × 2%，上限 100%。 */
    public double chanceFor(String oreKey) {
        int expected = expectedCountFor(oreKey);
        CatalystRoomRecipe recipe = recipeFor(oreKey);
        if (recipe != null) {
            // 0.17.1：加成与上限来自配方字段（expected_bonus / max_chance）
            return recipe.chanceWith(expected);
        }
        return Math.min(1.0, BASE_CHANCE + expected * BONUS_PER_ITEM);
    }

    /** 单条配方自己的概率（含期望槽加成）。 */
    private double chanceOf(CatalystRoomRecipe recipe) {
        return recipe.chanceWith(expectedCountFor(recipe.oreKey()));
    }

    /** 该矿对应的 JSON 配方；没有（回退路径）返回 null。 */
    private CatalystRoomRecipe recipeFor(String oreKey) {
        for (RecipeHolder<CatalystRoomRecipe> holder : activeRecipes()) {
            if (oreKey.equals(holder.value().oreKey())) {
                return holder.value();
            }
        }
        return null;
    }

    /** 配方里该矿的基础概率；没有 JSON 配方时用 0.16.9 的 {@link #BASE_CHANCE}。 */
    private double baseChanceFor(String oreKey) {
        for (RecipeHolder<CatalystRoomRecipe> holder : activeRecipes()) {
            if (oreKey.equals(holder.value().oreKey())) {
                return holder.value().chance();
            }
        }
        return BASE_CHANCE;
    }

    /** 期望槽里放的是该矿时返回它的数量，否则 0。 */
    private int expectedCountFor(String oreKey) {
        ItemStack expected = inv.getStackInSlot(1);
        if (expected.isEmpty() || !oreKey.equals(keyOf(wantedItem(expected)))) {
            return 0;
        }
        return expected.getCount();
    }

    /** 期望槽里是否需要该矿（用于 UI 显示）。 */
    public boolean isExpected(String oreKey) {
        return chanceFor(oreKey) > BASE_CHANCE;
    }

    private static Item wantedItem(ItemStack stack) {
        return stack.getItem();
    }

    private static String keyOf(Item it) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(it);
        if (!"entropy_tech".equals(id.getNamespace())) {
            return "";
        }
        String path = id.getPath();
        return path.startsWith("meteor_") ? path.substring("meteor_".length()) : "";
    }

    private static ItemStack meteorOre(String key) {
        Item it = BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath("entropy_tech", "meteor_" + key));
        return it == null ? ItemStack.EMPTY : new ItemStack(it);
    }

    private static boolean isLiving(ItemStack s) {
        return !s.isEmpty() && s.is(BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath("entropy_tech", "living_yunkuang")));
    }

    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        // 0.16.9：升级卡（加速/容量/能量）必须持久化，否则重进存档会掉
        upgrades.writeToNBT(tag, "upgrades", registries);
        tag.putInt("progress", progress);
        tank.writeToChildTag(tag, "tank", registries);
        com.maixr.entropytech.content.OutputSides.save(tag, allowedOutputs);
    }

    @Override
    public void loadTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadTag(tag, registries);
        // 0.16.9：与 saveAdditional 里的 writeToNBT 配对
        upgrades.readFromNBT(tag, "upgrades", registries);
        progress = tag.getInt("progress");
        if (tag.contains("tank")) {
            tank.readFromChildTag(tag, "tank", registries);
        }
        allowedOutputs = com.maixr.entropytech.content.OutputSides.load(tag,
                java.util.EnumSet.allOf(appeng.api.orientation.RelativeSide.class));
    }


    /** 有电量（内部缓存或网络）→ on 模型。 */
    /** 把网络里的能量灌进内部缓存（这样"缓存 > 1"在有电网络里必然成立）。 */
    private void fillInternalFromGrid() {
        var grid = getMainNode().getGrid();
        if (grid == null) {
            return;
        }
        double space = getAEMaxPower() - getAECurrentPower();
        if (space <= 1) {
            return;
        }
        // AE2 的 extractAEPower(double, Actionable, PowerMultiplier)
        double got = grid.getEnergyService().extractAEPower(space, appeng.api.config.Actionable.MODULATE,
                appeng.api.config.PowerMultiplier.ONE);
        if (got > 0) {
            setInternalCurrentPower(getAECurrentPower() + got);
        }
    }

    public boolean isPoweredNow() {
        // 只要缓存电量 > 1 就视为带电
        return getAECurrentPower() > 1;
    }

    /**
     * 通电状态收敛：以<b>方块状态</b>为准，而不是拿字段缓存做比较。
     *
     * <p>历史缺陷：缓存 {@code lastPowered} 初值是 {@code true}，机器一放下来就通电时
     * {@code powered == lastPowered} 恒成立 → 永远不写状态 → 贴图永远停在 off。
     * 现在改成"当前状态与目标状态不一致才写"，既修掉初次通电，也仍然避免每 tick 写世界。
     */
    protected void updatePoweredState() {
        if (level == null || level.isClientSide) {
            return;
        }
        var state = getBlockState();
        if (!state.hasProperty(CatalystRoomBlock.POWERED)) {
            return;
        }
        boolean powered = isPoweredNow();
        if (state.getValue(CatalystRoomBlock.POWERED) == powered) {
            return;
        }
        level.setBlock(worldPosition, state.setValue(CatalystRoomBlock.POWERED, powered), 3);
        markForUpdate();
    }

    @Override
    public void onReady() {
        super.onReady();
        markForUpdate();   // 让 on/off 模型在节点就绪时立刻生效
    }

    @Override
    public TickingRequest getTickingRequest(IGridNode node) {
        return new TickingRequest(1, 40, false);
    }

    @Override
    public TickRateModulation tickingRequest(IGridNode node, int ticks) {
        if (level == null || level.isClientSide()) {
            return TickRateModulation.IDLE;
        }
        int dt = Math.min(ticks, 20);
        fillInternalFromGrid();
        updatePoweredState();



        // 自动弹出：把 16 格输出尽量推进配置方向上的容器
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            OutputPusher.push(serverLevel, worldPosition, inv, 2, 16, outputDirections());
        }

        ItemStack living = inv.getStackInSlot(0);
        if (!isLiving(living)) {
            progress = 0;
            cycle = null;
            return TickRateModulation.SLOWER;
        }
        if (getFluidAmount() < FLUID_PER_OPERATION) {
            progress = 0;
            cycle = null;
            return TickRateModulation.SLOWER;
        }
        // 0.17.0：一个周期只抽一次（数据驱动），抽不到 / 装不下就在下一 tick 重抽
        if (cycle == null) {
            cycle = rollCycle();
        }
        if (cycle == null || !canOutput(cycle.output())) {
            cycle = null;
            return TickRateModulation.SLOWER;
        }
        ItemStack produced = cycle.output();

        long cost = energyPerOperation();
        int ticksNeeded = ticksPerOperation();
        int parallel = parallelPerCycle();
        double perTick = (double) cost * parallel / ticksNeeded;
        // 先扣内部缓存（FE 灌进来的），不够再从 ME 网络直抽
        double fromInternal = this.extractAEPower(perTick, Actionable.SIMULATE, PowerMultiplier.CONFIG);
        double needFromGrid = perTick - fromInternal;
        // 0.18.0：getGrid() 在节点还没就绪 / 已销毁时会返回 null。
        // 0.17.x 这里是 getMainNode().getGrid().getEnergyService()，节点一闪就 NPE ——
        // AE2 的 TickHandler 会把 tickingRequest 的异常包成 ReportedException 直接崩服。
        appeng.api.networking.energy.IEnergyService gridEnergy = null;
        if (needFromGrid > 0) {
            var grid = getMainNode().getGrid();
            gridEnergy = grid == null ? null : grid.getEnergyService();
            if (gridEnergy == null) {
                return TickRateModulation.SLOWER;
            }
            if (gridEnergy.extractAEPower(needFromGrid, Actionable.SIMULATE,
                    PowerMultiplier.CONFIG) + 1.0E-4 < needFromGrid) {
                return TickRateModulation.SLOWER;
            }
        }
        if (fromInternal > 0) {
            this.extractAEPower(fromInternal, Actionable.MODULATE, PowerMultiplier.CONFIG);
        }
        if (needFromGrid > 0) {
            gridEnergy.extractAEPower(needFromGrid, Actionable.MODULATE, PowerMultiplier.CONFIG);
        }

        progress = Math.min(ticksNeeded, progress + dt);
        if (progress < ticksNeeded) {
            saveChanges();
            return TickRateModulation.URGENT;
        }
        progress = 0;
        // 0.16.9：一次完成最多执行 parallel 次，受输入/流体/输出空间限制
        for (int i = 0; i < parallel; i++) {
            ItemStack input = inv.getStackInSlot(0);
            if (!isLiving(input) || getFluidAmount() < FLUID_PER_OPERATION) {
                break;
            }
            ItemStack one = (i == 0) ? produced : rollOutputFrom(activeRecipes());
            if (one.isEmpty() || !canOutput(one)) {
                break;
            }
            input.shrink(1);
            inv.setItemDirect(0, input.isEmpty() ? ItemStack.EMPTY : input);
            var key = tank.getStack(0) == null ? null : tank.getStack(0).what();
            if (key != null) {
                tank.extract(0, key, FLUID_PER_OPERATION, appeng.api.config.Actionable.MODULATE);
            }
            insertOutput(one);
        }
        cycle = null;
        saveChanges();
        return TickRateModulation.URGENT;
    }

    // ---------------------------------------------------------------- 抽取

    /**
     * 抽取一次产物：给了配方列表就按 JSON 抽，列表为空则回退 0.16.9 的硬编码矿池。
     *
     * <p>公开给 GameTest 直接验证「机器确实按 JSON 配方产出」与「没有配方时回退不崩」。
     */
    public ItemStack rollOutputFrom(List<RecipeHolder<CatalystRoomRecipe>> recipes) {
        if (recipes == null || recipes.isEmpty()) {
            return rollLegacy();
        }
        RecipeHolder<CatalystRoomRecipe> picked = pickFrom(recipes);
        return picked == null ? ItemStack.EMPTY : picked.value().output().copy();
    }

    /** 本周期要执行的一条配方产出（含能耗 / 基础 tick）；抽不到返回 {@code null}。 */
    private Cycle rollCycle() {
        List<RecipeHolder<CatalystRoomRecipe>> recipes = activeRecipes();
        if (!recipes.isEmpty()) {
            RecipeHolder<CatalystRoomRecipe> picked = pickFrom(recipes);
            if (picked == null) {
                return null;
            }
            CatalystRoomRecipe recipe = picked.value();
            return new Cycle(recipe.output().copy(), recipe.energy(), recipe.time());
        }
        ItemStack legacy = rollLegacy();
        return legacy.isEmpty() ? null : new Cycle(legacy, tier.energyPerOperation, BASE_TICKS);
    }

    /**
     * 按配方顺序逐条掷骰：期望槽里的矿先用它自己的概率判定一次，
     * 然后从头按 {@code order} 顺序再走一遍 —— 与 0.16.9 {@code rollOutput()} 同序、同概率。
     */
    private RecipeHolder<CatalystRoomRecipe> pickFrom(List<RecipeHolder<CatalystRoomRecipe>> recipes) {
        String expectedKey = keyOf(inv.getStackInSlot(1).getItem());
        if (!expectedKey.isEmpty()) {
            for (RecipeHolder<CatalystRoomRecipe> holder : recipes) {
                CatalystRoomRecipe recipe = holder.value();
                if (expectedKey.equals(recipe.oreKey()) && level.random.nextDouble() < chanceOf(recipe)) {
                    return holder;
                }
            }
        }
        for (RecipeHolder<CatalystRoomRecipe> holder : recipes) {
            CatalystRoomRecipe recipe = holder.value();
            if (level.random.nextDouble() < chanceOf(recipe)) {
                return holder;
            }
        }
        return null;
    }

    /** 0.16.9 的抽取逻辑（回退路径，逐字保留）。 */
    private ItemStack rollLegacy() {
        List<String> pool = CatalystOrePool.forTier(tier.rich);
        // 期望槽优先：先按该矿的概率判定
        String expectedKey = keyOf(inv.getStackInSlot(1).getItem());
        if (!expectedKey.isEmpty() && pool.contains(expectedKey)
                && level.random.nextDouble() < chanceFor(expectedKey)) {
            return meteorOre(expectedKey);
        }
        for (String key : pool) {
            if (level.random.nextDouble() < chanceFor(key)) {
                return meteorOre(key);
            }
        }
        return ItemStack.EMPTY;
    }

    private boolean canOutput(ItemStack stack) {
        for (int i = OUTPUT_FIRST; i < OUTPUT_FIRST + OUTPUT_SLOT_COUNT; i++) {
            ItemStack s = inv.getStackInSlot(i);
            if (s.isEmpty()) {
                return true;
            }
            if (ItemStack.isSameItemSameComponents(s, stack) && s.getCount() < s.getMaxStackSize()) {
                return true;
            }
        }
        return false;
    }

    private void insertOutput(ItemStack stack) {
        for (int i = OUTPUT_FIRST; i < OUTPUT_FIRST + OUTPUT_SLOT_COUNT; i++) {
            ItemStack s = inv.getStackInSlot(i);
            if (s.isEmpty()) {
                inv.setItemDirect(i, stack);
                return;
            }
            if (ItemStack.isSameItemSameComponents(s, stack) && s.getCount() < s.getMaxStackSize()) {
                // 配方 output 的 count 可能是 1 以上（默认就是 1，与 0.16.9 相同）
                s.grow(stack.getCount());
                inv.setItemDirect(i, s);
                return;
            }
        }
    }
}
