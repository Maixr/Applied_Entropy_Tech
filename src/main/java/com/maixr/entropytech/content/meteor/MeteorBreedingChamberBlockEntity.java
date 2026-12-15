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

import com.maixr.entropytech.content.recipe.BreedingRules;
import com.maixr.entropytech.content.recipe.EntropyRecipeLookup;
import com.maixr.entropytech.content.recipe.MeteorBreedingRecipe;
import com.maixr.entropytech.registry.EntropyItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 陨石繁育仓 —— 消耗陨石粉，按活性陨数量决定概率与并行，产出新的活性陨。
 *
 * <h2>槽位布局（0.18.0 统一约定：输入固定在前 N 格，输出固定在后 M 格，升级槽独立）</h2>
 * <table border="1">
 *   <tr><th>槽</th><th>用途</th><th>管道 / SFM 可插入</th><th>可抽取</th></tr>
 *   <tr><td>0 / 1</td><td>活性陨（永不消耗，只按数量参与概率/并行计算）</td>
 *       <td>✅ 只收配方声明的 {@code catalyst}（默认活性陨）</td><td>❌</td></tr>
 *   <tr><td>2</td><td>陨石粉（每次反应消耗 1 个）</td>
 *       <td>✅ 只收存在配方的原料（默认 {@code ae2:sky_dust}）</td><td>❌</td></tr>
 *   <tr><td>3</td><td>产物（活性陨）</td><td>❌</td><td>✅ 仅「输出方向」里打开的面</td></tr>
 *   <tr><td>独立</td><td>{@code upgrades}（4 槽）</td><td>❌ 不在对外 handler 里</td><td>❌</td></tr>
 * </table>
 *
 * <h2>规则</h2>
 * <ul>
 *   <li>概率：total &lt; 10 → 25%；10 ≤ total ≤ 64 → 25% + (total-10)/54 × 75%；total &gt; 64 → 100%</li>
 *   <li>并行：total ≤ 64 → 1；total &gt; 64 → 2^((total-64)/64)</li>
 *   <li>能量：缓存 4000 AE，每次反应 100 AE，20 tick；加速卡减半耗时并翻倍耗电；能源卡翻倍缓存并减半耗电</li>
 * </ul>
 */
public class MeteorBreedingChamberBlockEntity extends AENetworkedPoweredBlockEntity
        implements IGridTickable, IUpgradeableObject,
        net.pedroksl.ae2addonlib.api.IDirectionalOutputHost,
        appeng.api.storage.IStorageProvider {

    /** 允许输出到的相对面（默认全部）。 */
    private java.util.EnumSet<appeng.api.orientation.RelativeSide> allowedOutputs =
            java.util.EnumSet.allOf(appeng.api.orientation.RelativeSide.class);

    @Override
    public net.minecraft.core.BlockPos getBlockPos() {
        return worldPosition;
    }

    @Override
    public void returnToMainMenu(net.minecraft.world.entity.player.Player player,
            appeng.menu.ISubMenu subMenu) {
        appeng.menu.MenuOpener.returnTo(MeteorBreedingChamberMenu.TYPE, player,
                appeng.menu.locator.MenuLocators.forBlockEntity(this));
    }

    @Override
    public net.minecraft.world.item.ItemStack getMainMenuIcon() {
        return new net.minecraft.world.item.ItemStack(
                com.maixr.entropytech.registry.EntropyBlocks.METEOR_BREEDING_CHAMBER.asItem());
    }

    @Override
    public java.util.EnumSet<appeng.api.orientation.RelativeSide> getAllowedOutputs() {
        return allowedOutputs;
    }

    @Override
    public void updateOutputSides(java.util.EnumSet<appeng.api.orientation.RelativeSide> sides) {
        this.allowedOutputs = sides == null || sides.isEmpty()
                ? java.util.EnumSet.allOf(appeng.api.orientation.RelativeSide.class)
                : sides;
        saveChanges();
    }

    public static final long BASE_BUFFER = 4000L;
    public static final long ENERGY_PER_OPERATION = 100L;
    public static final int BASE_TICKS = 100;
    /** 并行上限（防止 512+ 时爆炸）。 */
    public static final int MAX_PARALLEL = 64;

    private static final String TAG_PROGRESS = "progress";

    /** 输入槽数量：0/1 = 活性陨（催化物），2 = 陨石粉（被消耗的原料）。 */
    public static final int INPUT_SLOT_COUNT = 3;
    public static final int CATALYST_SLOT_LAST = 1;
    public static final int DUST_SLOT = 2;
    /** 输出槽起点 = 输入槽数量。 */
    public static final int OUTPUT_FIRST = INPUT_SLOT_COUNT;
    public static final int OUTPUT_SLOT_COUNT = 1;
    public static final int SLOTS = OUTPUT_FIRST + OUTPUT_SLOT_COUNT;

    private final AppEngInternalInventory inv = new AppEngInternalInventory(this, SLOTS, 64);
    private final IUpgradeInventory upgrades = UpgradeInventories.forMachine(
            com.maixr.entropytech.registry.EntropyBlocks.METEOR_BREEDING_CHAMBER, 4, this::saveChanges);

    private int progress;

    public MeteorBreedingChamberBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.getMainNode()
                .setFlags(GridFlags.REQUIRE_CHANNEL)
                .addService(IGridTickable.class, this)
                .addService(appeng.api.storage.IStorageProvider.class, this);
        this.setInternalMaxPower(BASE_BUFFER);
        // 照抄逆熵装配反应室：允许 FE 从任意面注入
        // 内部缓冲公开给电网，否则网络看不到、也不会供电
        this.setInternalPublicPowerStorage(true);
    }

    /** FE → AE：把外部电量灌进内部缓存（网络供电走 setInternalPublicPowerStorage）。 */
    private final net.neoforged.neoforge.energy.IEnergyStorage feHandler =
            new net.neoforged.neoforge.energy.IEnergyStorage() {
                @Override
                public int receiveEnergy(int maxReceive, boolean simulate) {
                    if (maxReceive <= 0) {
                        return 0;
                    }
                    // 直接写内部缓存，避免 AE2 注入链上的任何策略干扰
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

    /**
     * 对外物品能力：输入 0..2 只进不出、输出 3 只出不进（按面判定）。
     *
     * <p>两处历史缺陷一起修掉：
     * <ol>
     *   <li>0.15.1 之前输入段是 {@code canExtract=true} → ME 接口/管道把反应物当产物抽走；</li>
     *   <li>0.15.1~0.17.x 只暴露了输入段 0..2 → 管道 / SFM <b>看不到槽 3 产物</b>，
     *       表现是「抽不出东西」。现在照 AdvancedAE 反应仓的做法把输出段也拼进来，
     *       权限交给 {@link MeteorMachineExposure}。</li>
     * </ol>
     */
    private final MeteorMachineExposure exposure = new MeteorMachineExposure(
            inv, OUTPUT_FIRST, OUTPUT_SLOT_COUNT,
            (localSlot, stack) -> localSlot == DUST_SLOT
                    ? MeteorRecipeFilter.acceptsBreedingInput(level, stack)
                    : MeteorRecipeFilter.acceptsBreedingCatalyst(level, stack),
            this::isOutputSide);

    @Override
    public net.neoforged.neoforge.items.IItemHandler getExposedItemHandler(
            net.minecraft.core.Direction side) {
        try {
            var view = exposure.forSide(side);
            return view.size() == 0 ? null : view.toItemHandler();
        } catch (RuntimeException e) {
            com.maixr.entropytech.EntropyTech.LOGGER.warn("繁育仓物品能力查询失败（返回空）", e);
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
            com.maixr.entropytech.EntropyTech.LOGGER.warn("繁育仓输出面判定失败（按不开放处理）", e);
            return false;
        }
    }

    /** 反应物槽对网络同样只进不出（否则终端也能把活性陨/陨石粉当产物抽走）。 */
    private final MachineItemStorage networkStorage = new MachineItemStorage(inv, 0, INPUT_SLOT_COUNT,
            net.minecraft.network.chat.Component.translatable("block.entropy_tech.meteor_breeding_chamber"),
            true, false);

    @Override
    public void mountInventories(appeng.api.storage.IStorageMounts mounts) {
        mounts.mount(networkStorage, 0);
        mounts.mount(new MachineItemStorage(inv, OUTPUT_FIRST, OUTPUT_SLOT_COUNT,
                networkStorage.getDescription(), false, true), 0);
    }

    @Override
    public appeng.api.inventories.InternalInventory getInternalInventory() {
        return inv;
    }

    @Override
    public void saveChangedInventory(appeng.util.inv.AppEngInternalInventory inv) {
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

    public int getProgress() {
        return progress;
    }

    public int getMaxProgress() {
        return ticksPerOperation();
    }

    public int getLivingCount() {
        int n = 0;
        for (int i = 0; i <= CATALYST_SLOT_LAST; i++) {
            ItemStack s = inv.getStackInSlot(i);
            if (isLiving(s)) {
                n += s.getCount();
            }
        }
        return n;
    }

    private static net.minecraft.world.item.Item livingItem() {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM
                .get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("entropy_tech", "living_yunkuang"));
    }

    private static boolean isLiving(ItemStack s) {
        return !s.isEmpty() && s.is(livingItem());
    }

    // ---------------------------------------------------------------- 0.17.0 数据驱动配方
    //
    // 原料 / 产物 / 概率公式参数 / 并行参数 / 能耗 / 基础 tick 都来自
    // data/entropy_tech/recipe/meteor_breeding_chamber_*.json；
    // 没有匹配到 JSON 配方时回退 0.16.9 的硬编码公式（BreedingRules.DEFAULT）。

    /** 当前原料匹配到的 JSON 配方；没有就是 empty（回退旧公式）。 */
    public java.util.Optional<RecipeHolder<MeteorBreedingRecipe>> matchingRecipe() {
        if (level == null) {
            return java.util.Optional.empty();
        }
        return EntropyRecipeLookup.breedingFor(level, inv.getStackInSlot(DUST_SLOT));
    }

    private BreedingRules rules() {
        return matchingRecipe().map(holder -> holder.value().rules()).orElse(BreedingRules.DEFAULT);
    }

    /** 当前产出概率（0..1）：配方 {@code rules}，缺省就是 0.16.9 的公式参数。 */
    public double chance() {
        int total = getLivingCount();
        if (total <= 0) {
            return 0.0;   // 没有活性陨 → 完全不工作
        }
        return rules().chanceAt(total);
    }

    /**
     * 每次反应的并行数（立方曲线，与「64→1、128→8、192→27」一致）。
     *
     * <p>公式：{@code parallel = (total / 64)^3}，上限 {@link #MAX_PARALLEL}；参数来自配方 {@code rules}。
     */
    public int parallel() {
        int total = getLivingCount();
        if (total <= 0) {
            return 0;
        }
        return rules().parallelAt(total);
    }

    public int speedCards() {
        return upgrades.getInstalledUpgrades(AEItems.SPEED_CARD);
    }

    public int energyCards() {
        return upgrades.getInstalledUpgrades(AEItems.ENERGY_CARD);
    }

    /** 缓存随能源卡翻倍。 */
    private void refreshPowerCapacity() {
        long cap = BASE_BUFFER;
        for (int i = 0; i < energyCards(); i++) {
            cap *= 2;
        }
        this.setInternalMaxPower(cap);
    }

    /** 基础 tick：配方 {@code time}（缺省 100），加速卡对半。 */
    public int ticksPerOperation() {
        int t = matchingRecipe().map(holder -> holder.value().time()).orElse(BASE_TICKS);
        for (int i = 0; i < speedCards(); i++) {
            t = Math.max(1, t / 2);
        }
        return t;
    }

    /** 每次反应的 AE 能耗：配方 {@code energy}（缺省 100），加速卡翻倍、能源卡减半。 */
    public long energyPerOperation() {
        long e = matchingRecipe().map(holder -> holder.value().energy()).orElse(ENERGY_PER_OPERATION);
        for (int i = 0; i < speedCards(); i++) {
            e *= 2;
        }
        for (int i = 0; i < energyCards(); i++) {
            e = Math.max(1, e / 2);
        }
        return e;
    }

    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        // 0.16.9：升级卡（加速/容量/能量）必须持久化，否则重进存档会掉
        upgrades.writeToNBT(tag, "upgrades", registries);
        tag.putInt(TAG_PROGRESS, progress);
        com.maixr.entropytech.content.OutputSides.save(tag, allowedOutputs);
    }

    @Override
    public void loadTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadTag(tag, registries);
        // 0.16.9：与 saveAdditional 里的 writeToNBT 配对
        upgrades.readFromNBT(tag, "upgrades", registries);
        progress = tag.getInt(TAG_PROGRESS);
        allowedOutputs = com.maixr.entropytech.content.OutputSides.load(tag,
                java.util.EnumSet.allOf(appeng.api.orientation.RelativeSide.class));
    }

    private java.util.List<net.minecraft.core.Direction> outputDirections() {
        var list = new java.util.ArrayList<net.minecraft.core.Direction>();
        var orientation = getOrientation();
        for (var side : allowedOutputs) {
            list.add(orientation.getSide(side));
        }
        return list;
    }

    public boolean isPoweredNow() {
        // 只要缓存电量 > 1 就视为带电
        return getAECurrentPower() > 1;
    }

    /** 通电状态收敛：以方块状态为准（缓存初值 true 会导致初次通电永不刷新，见催化室同名方法）。 */
    protected void updatePoweredState() {
        if (level == null || level.isClientSide) {
            return;
        }
        var state = getBlockState();
        if (!state.hasProperty(MeteorBreedingChamberBlock.POWERED)) {
            return;
        }
        boolean powered = isPoweredNow();
        if (state.getValue(MeteorBreedingChamberBlock.POWERED) == powered) {
            return;
        }
        level.setBlock(worldPosition, state.setValue(MeteorBreedingChamberBlock.POWERED, powered), 3);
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
        updatePoweredState();



        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            OutputPusher.push(serverLevel, worldPosition, inv, 3, 1, outputDirections());
        }
        refreshPowerCapacity();

        // 没有活性陨：不消耗、不推进
        if (getLivingCount() <= 0) {
            progress = 0;
            return TickRateModulation.SLOWER;
        }

        ItemStack dust = inv.getStackInSlot(DUST_SLOT);
        if (dust.isEmpty()) {
            progress = 0;
            return TickRateModulation.SLOWER;
        }
        // 0.17.0：JSON 配方按自己的 input 匹配；没有配方时沿用 0.16.9 的「必须是陨石粉」
        java.util.Optional<RecipeHolder<MeteorBreedingRecipe>> matched = matchingRecipe();
        if (matched.isEmpty() && !isDust(dust)) {
            progress = 0;
            return TickRateModulation.SLOWER;
        }
        int outputs = rollOutputs();
        if (outputs > 0 && !canOutput(outputs)) {
            return TickRateModulation.SLOWER;  // 停机等待
        }
        // 抽电：每次操作摊到每个 tick（与逆熵装配反应室完全一致）
        long cost = energyPerOperation();
        int ticksNeeded = ticksPerOperation();
        double perTick = (double) cost / ticksNeeded;
        // 0.18.0：getGrid() 在节点未就绪 / 已销毁时返回 null。
        // 0.17.x 直接 .getEnergyService() —— 节点一闪就 NPE，AE2 的 TickHandler 会把它
        // 包成 ReportedException 崩服（这是「偶发崩溃」的一类候选）。
        var grid = getMainNode().getGrid();
        if (grid == null) {
            return TickRateModulation.SLOWER;
        }
        var energy = grid.getEnergyService();
        if (energy == null) {
            return TickRateModulation.SLOWER;
        }
        double extracted = energy.extractAEPower(perTick, Actionable.MODULATE, PowerMultiplier.CONFIG);
        if (extracted + 1.0E-4 < perTick) {
            return TickRateModulation.SLOWER;
        }
        progress = Math.min(ticksPerOperation(), progress + dt);
        if (progress < ticksPerOperation()) {
            saveChanges();
            return TickRateModulation.URGENT;
        }
        progress = 0;
        dust.shrink(1);
        inv.setItemDirect(DUST_SLOT, dust.isEmpty() ? ItemStack.EMPTY : dust);
        if (outputs > 0) {
            ItemStack proto = outputPrototype();
            ItemStack add = proto.copy();
            add.setCount(outputs * Math.max(1, proto.getCount()));
            ItemStack out = inv.getStackInSlot(OUTPUT_FIRST);
            if (out.isEmpty()) {
                inv.setItemDirect(OUTPUT_FIRST, add);
            } else {
                out.grow(add.getCount());
                inv.setItemDirect(OUTPUT_FIRST, out);
            }
        }
        saveChanges();
        return TickRateModulation.URGENT;
    }

    private static boolean isDust(ItemStack s) {
        return s.is(appeng.core.definitions.AEItems.SKY_DUST.get());
    }

    private int rollOutputs() {
        RandomSource rnd = level.random;
        int p = parallel();
        double c = chance();
        int n = 0;
        for (int i = 0; i < p; i++) {
            if (rnd.nextDouble() < c) {
                n++;
            }
        }
        return n;
    }

    /** 产物原型：配方 {@code output}，没有配方时是活性陨（0.16.9 的写死产物）。 */
    private ItemStack outputPrototype() {
        java.util.Optional<RecipeHolder<MeteorBreedingRecipe>> matched = matchingRecipe();
        return matched.isPresent() ? matched.get().value().output().copy() : new ItemStack(livingItem());
    }

    private boolean canOutput(int count) {
        ItemStack out = inv.getStackInSlot(OUTPUT_FIRST);
        if (out.isEmpty()) {
            return true;
        }
        ItemStack proto = outputPrototype();
        if (!ItemStack.isSameItemSameComponents(out, proto)) {
            return false;
        }
        return out.getCount() + count * Math.max(1, proto.getCount()) <= out.getMaxStackSize();
    }
}
