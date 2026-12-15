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

import com.maixr.entropytech.content.recipe.CentrifugalChances;
import com.maixr.entropytech.content.recipe.CentrifugalDegradationRecipe;
import com.maixr.entropytech.content.recipe.EntropyRecipeLookup;
import com.maixr.entropytech.registry.EntropyBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * 离心降解室：把陨孕矿（{@code entropy_tech:meteor_<key>}）离心成对应的粗矿。
 *
 * <h2>槽位布局（0.18.0 统一约定：输入固定在前 N 格，输出固定在后 M 格，升级槽独立）</h2>
 * <table border="1">
 *   <tr><th>槽</th><th>用途</th><th>管道 / SFM 可插入</th><th>可抽取</th></tr>
 *   <tr><td>0</td><td>输入（陨孕矿）</td><td>✅ 只收存在离心配方的物品</td><td>❌</td></tr>
 *   <tr><td>1..14</td><td>14 个环形输出槽（坐标逐像素量自 GUI 图）</td><td>❌</td><td>✅ 仅「输出方向」里打开的面</td></tr>
 *   <tr><td>独立</td><td>{@code upgrades}（5 槽：加速 / 能源 / 红石）</td><td>❌ 不在对外 handler 里</td><td>❌</td></tr>
 * </table>
 *
 * <h2>数值（用户 2026-11 定）</h2>
 * <ul>
 *   <li>每次消耗 1000 FE（= 500 AE，本机按原版 1 AE = 2 FE 换算）</li>
 *   <li>基础 100 tick（PH=7 时）；PH 每偏离 1 档，时间 ×1.5（金属更快、非金属更慢）</li>
 *   <li>主产物 3 个；50% +3、25% +3、10% +5；30% 额外 3 个同色系、15% 再 +3；12.5% +1 陨石粉</li>
 *   <li>PH：{@code ph = 7 + lg(k)}，k 初值 1、夹在 [1e-7, 1e7]；金属 k/=10，非金属 k*=10</li>
 * </ul>
 *
 * <p><b>反应物保护</b>：输入槽只进不出（容量 64），输出槽只出不进；侧边自动弹出只推输出槽。
 */
public class CentrifugalDegradationRoomBlockEntity extends AENetworkedPoweredBlockEntity
        implements IGridTickable, IUpgradeableObject,
        net.pedroksl.ae2addonlib.api.IDirectionalOutputHost,
        appeng.api.storage.IStorageProvider {

    public static final int INPUT_SLOT = 0;
    public static final int OUTPUT_FIRST = 1;
    public static final int OUTPUT_COUNT = 14;
    public static final int SLOTS = OUTPUT_FIRST + OUTPUT_COUNT;
    public static final int INPUT_LIMIT = 64;
    public static final int UPGRADE_SLOTS = 5;

    /** 每次操作 1000 FE；原版 1 AE = 2 FE。 */
    public static final long FE_PER_OPERATION = 1000L;
    public static final long AE_PER_OPERATION = FE_PER_OPERATION / 2L;
    /** 机器内部缓存：200,000 FE = 100,000 AE。 */
    public static final long FE_BUFFER = 200_000L;
    public static final long AE_BUFFER = FE_BUFFER / 2L;

    public static final int BASE_TICKS = 100;
    public static final int MIN_TICKS = 1;
    public static final int MAX_TICKS = 1200;

    public static final double PH_BASE = 7.0;
    public static final double PH_MIN = 0.0;
    public static final double PH_MAX = 14.0;
    /** PH 计数 n 的上下限（防止 long 溢出；对应 ph≈±7）。 */
    public static final long PH_COUNT_LIMIT = 9_999_999L;
    /** PH 每偏离 1 档的速度差。 */
    public static final double PH_SPEED_STEP = 1.5;

    public static final int BASE_OUTPUT = 3;
    public static final double CHANCE_EXTRA_1 = 0.50;
    public static final double CHANCE_EXTRA_2 = 0.25;
    public static final double CHANCE_EXTRA_3 = 0.10;
    public static final double CHANCE_FAMILY_1 = 0.30;
    public static final double CHANCE_FAMILY_2 = 0.15;
    public static final double CHANCE_DUST = 0.125;

    private static final String TAG_PH_COUNT = "phN";
    /** 旧版本（0.15.1/0.15.2）存的是 phK 倍率，读档时迁移一次。 */
    private static final String TAG_LEGACY_K = "phK";
    private static final String TAG_PROGRESS = "progress";

    private final AppEngInternalInventory inv = new AppEngInternalInventory(this, SLOTS, INPUT_LIMIT);
    private final IUpgradeInventory upgrades;

    /**
     * PH 计数：n = 非金属加工数 − 金属加工数。
     *
     * <p>PH 采用<b>对数</b>增长（用户 2026-11 更正）：{@code n≥0: ph = 7 + lg(1+n)}，
     * {@code n<0: ph = 7 - lg(1-n)}。所以越到后面每次加工推动的 PH 越小，且上下对称。
     */
    private long phCount;
    private int progress;

    public CentrifugalDegradationRoomBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.upgrades = UpgradeInventories.forMachine(EntropyBlocks.CENTRIFUGAL_DEGRADATION_ROOM,
                UPGRADE_SLOTS, this::saveChanges);
        this.getMainNode()
                .setFlags(GridFlags.REQUIRE_CHANNEL)
                .addService(IGridTickable.class, this)
                .addService(appeng.api.storage.IStorageProvider.class, this);
        this.setInternalMaxPower(AE_BUFFER);
    }

    // ---------------------------------------------------------------- 物品面

    public AppEngInternalInventory getInventory() {
        return inv;
    }

    /**
     * 对外物品能力：输入槽 0 只进不出、输出槽 1..14 只出不进（按面判定）。
     *
     * <p>0.17.x 这里只包了输入槽 → 管道 / SFM 看不到 14 个输出槽，
     * 用户报的「无法被管道抽入抽出」正中这一条。现在照 AdvancedAE 反应仓的做法
     * 把输入段与输出段一起拼成对外库存（{@link MeteorMachineExposure}），
     * 并且输入段按配方驱动过滤（{@link MeteorRecipeFilter#acceptsCentrifugalInput}）。
     */
    private final MeteorMachineExposure exposure = new MeteorMachineExposure(
            inv, OUTPUT_FIRST, OUTPUT_COUNT,
            (localSlot, stack) -> MeteorRecipeFilter.acceptsCentrifugalInput(level, stack),
            this::isOutputSide);

    @Override
    public net.neoforged.neoforge.items.IItemHandler getExposedItemHandler(
            net.minecraft.core.Direction side) {
        try {
            var view = exposure.forSide(side);
            return view.size() == 0 ? null : view.toItemHandler();
        } catch (RuntimeException e) {
            com.maixr.entropytech.EntropyTech.LOGGER.warn("离心室物品能力查询失败（返回空）", e);
            return null;
        }
    }

    /** 这个面是否被玩家列进「输出方向」。 */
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
            com.maixr.entropytech.EntropyTech.LOGGER.warn("离心室输出面判定失败（按不开放处理）", e);
            return false;
        }
    }

    private MachineItemStorage inputStorage;
    private MachineItemStorage outputStorage;

    private MachineItemStorage inputStorage() {
        if (inputStorage == null) {
            inputStorage = new MachineItemStorage(inv, INPUT_SLOT, 1, description(), true, false);
        }
        return inputStorage;
    }

    private MachineItemStorage outputStorage() {
        if (outputStorage == null) {
            outputStorage = new MachineItemStorage(inv, OUTPUT_FIRST, OUTPUT_COUNT, description(), false, true);
        }
        return outputStorage;
    }

    private net.minecraft.network.chat.Component description() {
        return net.minecraft.network.chat.Component.translatable("block.entropy_tech.centrifugal_degradation_room");
    }

    @Override
    public void mountInventories(appeng.api.storage.IStorageMounts mounts) {
        mounts.mount(inputStorage(), 0);
        mounts.mount(outputStorage(), 0);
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

    @Override
    public IUpgradeInventory getUpgrades() {
        return upgrades;
    }

    // ---------------------------------------------------------------- 供电（FE → AE，1:2）

    private final net.neoforged.neoforge.energy.IEnergyStorage feHandler =
            new net.neoforged.neoforge.energy.IEnergyStorage() {
                @Override
                public int receiveEnergy(int maxReceive, boolean simulate) {
                    if (maxReceive <= 0) {
                        return 0;
                    }
                    double spaceAe = getAEMaxPower() - getAECurrentPower();
                    int acceptedFe = (int) Math.min(maxReceive, Math.max(0, spaceAe * 2.0));
                    if (acceptedFe > 0 && !simulate) {
                        setInternalCurrentPower(getAECurrentPower() + acceptedFe / 2.0);
                        setChanged();
                    }
                    return acceptedFe;
                }

                @Override
                public int extractEnergy(int maxExtract, boolean simulate) {
                    return 0;
                }

                @Override
                public int getEnergyStored() {
                    return (int) Math.round(getAECurrentPower() * 2.0);
                }

                @Override
                public int getMaxEnergyStored() {
                    return (int) Math.round(getAEMaxPower() * 2.0);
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

    /**
     * 把网络里的 AE 灌进内部缓存。
     *
     * <p>没有这一步时：AE 网络供电的机器内部缓存恒为 0 → {@code isPoweredNow()} 永远 false →
     * 贴图不变、界面看着"在线但没电"。催化室/繁育仓也有同一段逻辑。
     */
    private void fillInternalFromGrid() {
        var grid = getMainNode().getGrid();
        if (grid == null) {
            return;
        }
        double space = getAEMaxPower() - getAECurrentPower();
        if (space <= 1) {
            return;
        }
        double got = grid.getEnergyService().extractAEPower(space, Actionable.MODULATE,
                appeng.api.config.PowerMultiplier.ONE);
        if (got > 0) {
            setInternalCurrentPower(getAECurrentPower() + got);
        }
    }

    public boolean isPoweredNow() {
        return getAECurrentPower() > 1;
    }

    protected void updatePoweredState() {
        if (level == null || level.isClientSide) {
            return;
        }
        var state = getBlockState();
        if (!state.hasProperty(CentrifugalDegradationRoomBlock.POWERED)) {
            return;
        }
        boolean powered = isPoweredNow();
        if (state.getValue(CentrifugalDegradationRoomBlock.POWERED) == powered) {
            return;
        }
        level.setBlock(worldPosition, state.setValue(CentrifugalDegradationRoomBlock.POWERED, powered), 3);
        markForUpdate();
    }

    @Override
    public void onReady() {
        super.onReady();
        markForUpdate();
    }

    // ---------------------------------------------------------------- 输出方向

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

    private List<net.minecraft.core.Direction> outputDirections() {
        List<net.minecraft.core.Direction> list = new ArrayList<>();
        var orientation = getOrientation();
        for (var side : allowedOutputs) {
            list.add(orientation.getSide(side));
        }
        return list;
    }

    // ---------------------------------------------------------------- PH

    public double getPhExact() {
        double raw = phCount >= 0
                ? PH_BASE + Math.log10(1.0 + phCount)
                : PH_BASE - Math.log10(1.0 - phCount);
        return Math.max(PH_MIN, Math.min(PH_MAX, raw));
    }

    /** 金属处理倍率（>1 = 更快）。 */
    public double metalSpeedMultiplier() {
        return Math.pow(PH_SPEED_STEP, getPhExact() - PH_BASE);
    }

    /**
     * 副产物概率倍率：1 + |ph − 7| / 7，范围 1..2。
     *
     * <p>用户 2026-11：金属让 PH 变酸、非金属让它变碱，<b>两个方向</b>都提高副产物概率。
     */
    public double bonusMultiplier() {
        return 1.0 + Math.abs(getPhExact() - PH_BASE) / 7.0;
    }

    /** 非金属处理倍率（>1 = 更快）。 */
    public double nonMetalSpeedMultiplier() {
        return Math.pow(PH_SPEED_STEP, PH_BASE - getPhExact());
    }

    /** 当前 PH 计数（非金属为正、金属为负）。 */
    public long getPhCount() {
        return phCount;
    }

    // ---------------------------------------------------------------- 0.17.0 数据驱动配方
    //
    // 转化关系（含特殊组合 / 材质族）与每次的能耗、基础 tick 都来自
    // data/entropy_tech/recipe/centrifugal_degradation_meteor_*.json；
    // 输入没有对应 JSON 配方时回退 0.16.9 的 CentrifugalOreData。

    /** 当前输入匹配到的 JSON 配方；没有就是 empty（调用方回退 {@link CentrifugalOreData}）。 */
    public java.util.Optional<RecipeHolder<CentrifugalDegradationRecipe>> matchingRecipe() {
        if (level == null) {
            return java.util.Optional.empty();
        }
        return EntropyRecipeLookup.centrifugalFor(level, inv.getStackInSlot(INPUT_SLOT));
    }

    /** 本周期的基础 tick（配方 {@code time}；没有配方时用 0.16.9 的 {@link #BASE_TICKS}）。 */
    private int baseTime() {
        return matchingRecipe().map(holder -> holder.value().time()).orElse(BASE_TICKS);
    }

    /** 每次操作所需 tick（按输入的种类是金属/非金属）。 */
    public int ticksFor(boolean metal) {
        return ticksFor(baseTime(), metal);
    }

    private int ticksFor(int base, boolean metal) {
        double speed = metal ? metalSpeedMultiplier() : nonMetalSpeedMultiplier();
        int ticks = (int) Math.round(base / speed);
        return Math.max(MIN_TICKS, Math.min(MAX_TICKS, ticks));
    }

    private void advancePh(boolean metal) {
        phCount += metal ? -1 : 1;
        phCount = Math.max(-PH_COUNT_LIMIT, Math.min(PH_COUNT_LIMIT, phCount));
    }

    // ---------------------------------------------------------------- 进度/产出

    public int getProgress() {
        return progress;
    }

    /**
     * 当前这次操作的实际耗时（含加速卡）。
     *
     * <p>历史缺陷：这里只算了 PH 的 ticks，没算加速卡，于是插卡后"速度变快但进度条与悬浮 tick 不变"。
     */
    public int getMaxProgress() {
        String key = CentrifugalOreData.keyOf(inv.getStackInSlot(INPUT_SLOT));
        int t = ticksFor(CentrifugalOreData.isMetal(key));
        for (int i = 0; i < speedCards(); i++) {
            t = Math.max(1, t / 2);
        }
        return Math.max(1, t);
    }

    public String inputKey() {
        return CentrifugalOreData.keyOf(inv.getStackInSlot(INPUT_SLOT));
    }

    /** 有匹配的 JSON 配方，或旧表里能转化 —— 两者之一成立机器才会动。 */
    public boolean hasValidInput() {
        return matchingRecipe().isPresent() || CentrifugalOreData.isConvertible(inputKey());
    }

    public int speedCards() {
        return upgrades.getInstalledUpgrades(AEItems.SPEED_CARD);
    }

    public int energyCards() {
        return upgrades.getInstalledUpgrades(AEItems.ENERGY_CARD);
    }

    /** 一次操作实际扣的 AE：配方 {@code energy}（缺省 500），能源卡减半、加速卡翻倍。 */
    public long energyPerOperation() {
        long e = matchingRecipe().map(holder -> holder.value().energy()).orElse(AE_PER_OPERATION);
        for (int i = 0; i < speedCards(); i++) {
            e *= 2;
        }
        for (int i = 0; i < energyCards(); i++) {
            e = Math.max(1, e / 2);
        }
        return e;
    }

    private int ticksPerOperation() {
        int t = ticksFor(baseTime(), CentrifugalOreData.isMetal(inputKey()));
        for (int i = 0; i < speedCards(); i++) {
            t = Math.max(1, t / 2);
        }
        return Math.max(1, t);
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

        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            OutputPusher.push(serverLevel, worldPosition, inv, OUTPUT_FIRST, OUTPUT_COUNT, outputDirections());
        }

        String key = inputKey();
        if (!hasValidInput()) {
            progress = 0;
            return TickRateModulation.SLOWER;
        }

        boolean metal = CentrifugalOreData.isMetal(key);
        int ticksNeeded = ticksPerOperation();
        long cost = energyPerOperation();
        double perTick = (double) cost / ticksNeeded;

        double fromInternal = this.extractAEPower(perTick, Actionable.SIMULATE, PowerMultiplier.CONFIG);
        double needFromGrid = perTick - fromInternal;
        var gridEnergy = needFromGrid > 0 && getMainNode().getGrid() != null
                ? getMainNode().getGrid().getEnergyService()
                : null;
        if (fromInternal + 1.0E-4 < perTick) {
            if (gridEnergy == null || gridEnergy.extractAEPower(needFromGrid, Actionable.SIMULATE,
                    PowerMultiplier.CONFIG) + 1.0E-4 < needFromGrid) {
                return TickRateModulation.SLOWER;
            }
        }
        if (fromInternal > 0) {
            this.extractAEPower(fromInternal, Actionable.MODULATE, PowerMultiplier.CONFIG);
        }
        if (needFromGrid > 0 && gridEnergy != null) {
            gridEnergy.extractAEPower(needFromGrid, Actionable.MODULATE, PowerMultiplier.CONFIG);
        }

        progress = Math.min(ticksNeeded, progress + dt);
        if (progress < ticksNeeded) {
            saveChanges();
            return TickRateModulation.URGENT;
        }

        List<ItemStack> produced = rollOutputs(key, metal);
        if (!canAccept(produced)) {
            return TickRateModulation.SLOWER;
        }
        progress = 0;
        ItemStack input = inv.getStackInSlot(INPUT_SLOT);
        input.shrink(1);
        inv.setItemDirect(INPUT_SLOT, input.isEmpty() ? ItemStack.EMPTY : input);
        for (ItemStack stack : produced) {
            insertIntoOutputs(stack);
        }
        advancePh(metal);
        saveChanges();
        return TickRateModulation.URGENT;
    }

    /** 一次性算出本次产物（主产物 + 同色系奖励 + 陨石粉）：JSON 配方优先，没有则回退旧表。 */
    List<ItemStack> rollOutputs(String key, boolean metal) {
        java.util.Optional<RecipeHolder<CentrifugalDegradationRecipe>> matched = matchingRecipe();
        if (matched.isPresent()) {
            return rollOutputsFromRecipe(matched.get().value());
        }
        return rollOutputsLegacy(key, metal);
    }

    /** 数据驱动路径：按配方的 {@code outputs} / {@code chances} / 材质族算产物。 */
    private List<ItemStack> rollOutputsFromRecipe(CentrifugalDegradationRecipe recipe) {
        List<ItemStack> out = new ArrayList<>();
        List<ItemStack> base = recipe.resolveOutputs();
        if (base.isEmpty()) {
            // 候选一个都解析不出来（整合包里缺这些粗矿）：机器待机、不消耗 —— 与旧 resolve()==null 一致
            return out;
        }
        out.addAll(base);
        ItemStack main = base.get(0).copy();
        int amount = main.getCount();
        net.minecraft.util.RandomSource random = level.random;
        CentrifugalChances chances = recipe.chances();
        if (random.nextDouble() < chances.extraChance1()) {
            amount += chances.extraAmount1();
        }
        if (random.nextDouble() < chances.extraChance2()) {
            amount += chances.extraAmount2();
        }
        if (random.nextDouble() < chances.extraChance3()) {
            amount += chances.extraAmount3();
        }
        out.set(0, copyWithCount(main, amount));

        // PH 越偏离 7（无论酸/碱），副产物越容易出：倍率 1 → 2（|ph-7|/7）。
        double bonus = bonusMultiplier();
        if (random.nextDouble() < Math.min(1.0, chances.familyChance1() * bonus)) {
            addFamilyBonusFromRecipe(recipe, out, random, chances.familyAmount());
        }
        if (random.nextDouble() < Math.min(1.0, chances.familyChance2() * bonus)) {
            addFamilyBonusFromRecipe(recipe, out, random, chances.familyAmount());
        }
        if (random.nextDouble() < Math.min(1.0, chances.dustChance() * bonus)) {
            out.add(new ItemStack(AEItems.SKY_DUST.get()));
        }
        return out;
    }

    /** 数据驱动路径的同色系奖励：从同族其它配方里随机取一条的主产物。 */
    private void addFamilyBonusFromRecipe(CentrifugalDegradationRecipe recipe, List<ItemStack> out,
            net.minecraft.util.RandomSource random, int amount) {
        ItemStack proto = EntropyRecipeLookup.randomFamilyPrototype(level, recipe, random);
        if (!proto.isEmpty()) {
            out.add(copyWithCount(proto, amount));
        }
    }

    /** 0.16.9 的产出计算（回退路径，逐字保留，数值零变化）。 */
    private List<ItemStack> rollOutputsLegacy(String key, boolean metal) {
        List<ItemStack> out = new ArrayList<>();
        net.minecraft.util.RandomSource random = level.random;

        // 特殊组合（荧石/染梦/红宝石/风行者）：固定组合作为主产物基线，
        // 概率加成仍然生效，并加在第一条上（用户 2026-11 指定）。
        List<ItemStack> special = CentrifugalOreData.specialOutputs(key);
        ItemStack main;
        int amount;
        if (!special.isEmpty()) {
            out.addAll(special);
            main = special.get(0).copy();
            main.setCount(1);
            amount = special.get(0).getCount();
        } else {
            main = CentrifugalOreData.resolve(key);
            if (main == null) {
                return out;
            }
            amount = BASE_OUTPUT;
        }
        if (random.nextDouble() < CHANCE_EXTRA_1) {
            amount += 3;
        }
        if (random.nextDouble() < CHANCE_EXTRA_2) {
            amount += 3;
        }
        if (random.nextDouble() < CHANCE_EXTRA_3) {
            amount += 5;
        }
        if (out.isEmpty()) {
            out.add(copyWithCount(main, amount));
        } else {
            out.set(0, copyWithCount(main, amount));
        }

        // PH 越偏离 7（无论酸/碱），副产物越容易出：倍率 1 → 2（|ph-7|/7）。
        double bonus = bonusMultiplier();
        if (random.nextDouble() < Math.min(1.0, CHANCE_FAMILY_1 * bonus)) {
            addFamilyBonus(out, key, random);
        }
        if (random.nextDouble() < Math.min(1.0, CHANCE_FAMILY_2 * bonus)) {
            addFamilyBonus(out, key, random);
        }
        if (random.nextDouble() < Math.min(1.0, CHANCE_DUST * bonus)) {
            out.add(new ItemStack(AEItems.SKY_DUST.get()));
        }
        return out;
    }

    private void addFamilyBonus(List<ItemStack> out, String key, net.minecraft.util.RandomSource random) {
        String target = CentrifugalOreData.randomFamilyTarget(key, random);
        if (target == null) {
            return;
        }
        ItemStack proto = CentrifugalOreData.resolve(target);
        if (proto != null) {
            out.add(copyWithCount(proto, 3));
        }
    }

    private static ItemStack copyWithCount(ItemStack proto, int count) {
        ItemStack stack = proto.copy();
        stack.setCount(count);
        return stack;
    }

    /** 输出槽剩余容量是否装得下这批产物。 */
    boolean canAccept(List<ItemStack> produced) {
        for (ItemStack stack : produced) {
            if (freeSpaceFor(stack) < stack.getCount()) {
                return false;
            }
        }
        return true;
    }

    private int freeSpaceFor(ItemStack proto) {
        int free = 0;
        for (int i = 0; i < OUTPUT_COUNT; i++) {
            ItemStack slot = inv.getStackInSlot(OUTPUT_FIRST + i);
            int limit = Math.min(INPUT_LIMIT, proto.getMaxStackSize());
            if (slot.isEmpty()) {
                free += limit;
            } else if (ItemStack.isSameItemSameComponents(slot, proto)) {
                free += Math.max(0, limit - slot.getCount());
            }
        }
        return free;
    }

    private void insertIntoOutputs(ItemStack stack) {
        int remaining = stack.getCount();
        for (int i = 0; i < OUTPUT_COUNT && remaining > 0; i++) {
            int slot = OUTPUT_FIRST + i;
            ItemStack current = inv.getStackInSlot(slot);
            int limit = Math.min(INPUT_LIMIT, stack.getMaxStackSize());
            if (current.isEmpty()) {
                int moved = Math.min(remaining, limit);
                ItemStack placed = stack.copy();
                placed.setCount(moved);
                inv.setItemDirect(slot, placed);
                remaining -= moved;
            } else if (ItemStack.isSameItemSameComponents(current, stack)) {
                int space = limit - current.getCount();
                if (space <= 0) {
                    continue;
                }
                int moved = Math.min(space, remaining);
                ItemStack grown = current.copy();
                grown.grow(moved);
                inv.setItemDirect(slot, grown);
                remaining -= moved;
            }
        }
    }

    // ---------------------------------------------------------------- 存档

    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        // 0.16.9：升级卡（加速/容量/能量）必须持久化，否则重进存档会掉
        upgrades.writeToNBT(tag, "upgrades", registries);
        tag.putLong(TAG_PH_COUNT, phCount);
        tag.putInt(TAG_PROGRESS, progress);
        com.maixr.entropytech.content.OutputSides.save(tag, allowedOutputs);
    }

    @Override
    public void loadTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadTag(tag, registries);
        // 0.16.9：与 saveAdditional 里的 writeToNBT 配对
        upgrades.readFromNBT(tag, "upgrades", registries);
        if (tag.contains(TAG_PH_COUNT)) {
            phCount = Math.max(-PH_COUNT_LIMIT, Math.min(PH_COUNT_LIMIT, tag.getLong(TAG_PH_COUNT)));
        } else if (tag.contains(TAG_LEGACY_K)) {
            // 0.15.1/0.15.2 的存档：旧公式 ph = 7 + lg(k)，换算成次数 n = 10^(ph-7) - 1
            double legacyPh = PH_BASE + Math.log10(Math.max(1.0E-7, Math.min(1.0E7, tag.getDouble(TAG_LEGACY_K))));
            phCount = Math.max(-PH_COUNT_LIMIT, Math.min(PH_COUNT_LIMIT,
                    Math.round(Math.pow(10.0, legacyPh - PH_BASE)) - 1));
        } else {
            phCount = 0;
        }
        progress = tag.getInt(TAG_PROGRESS);
        allowedOutputs = com.maixr.entropytech.content.OutputSides.load(tag,
                java.util.EnumSet.allOf(appeng.api.orientation.RelativeSide.class));
    }

    @Override
    public net.minecraft.world.item.ItemStack getMainMenuIcon() {
        return new net.minecraft.world.item.ItemStack(EntropyBlocks.CENTRIFUGAL_DEGRADATION_ROOM.asItem());
    }

    @Override
    public net.minecraft.core.BlockPos getBlockPos() {
        return worldPosition;
    }

    @Override
    public void returnToMainMenu(net.minecraft.world.entity.player.Player player,
            appeng.menu.ISubMenu subMenu) {
        appeng.menu.MenuOpener.returnTo(CentrifugalDegradationRoomMenu.TYPE, player,
                appeng.menu.locator.MenuLocators.forBlockEntity(this));
    }
}