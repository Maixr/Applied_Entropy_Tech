package com.maixr.entropytech.content.entropy;

import java.util.List;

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
import appeng.core.definitions.AEItems;
import net.minecraft.world.entity.player.Player;
import appeng.api.storage.StorageHelper;
import appeng.api.util.AECableType;
import appeng.blockentity.grid.AENetworkedPoweredBlockEntity;
import appeng.core.settings.TickRates;
import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.filter.IAEItemFilter;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 逆熵装配反应室 —— 把成品拆回原料，并把「熵」泵进 ME 网络。
 *
 * <h2>规格（已锁定）</h2>
 * <ul>
 *   <li>占 1 个频道（先这样，4 频道是后续平衡项）</li>
 *   <li>每次操作固定消耗 {@link #ENERGY_PER_OPERATION} AE，耗时 {@link #BASE_TICKS} tick</li>
 *   <li>每次操作产出 {@link #ENTROPY_PER_OPERATION} 熵（默认「熵」变体）</li>
 *   <li>机器内部熵缓存 {@link #ENTROPY_BUFFER_MAX}；<b>溢出后 {@link #OVERFLOW_FUSE_TICKS} tick 自爆</b>
 *       （威力 {@link #EXPLOSION_POWER}，炸毁自身并引一道雷）</li>
 *   <li>输入 1 格 / 输出 9 格（只读，玩家只能取不能放）</li>
 * </ul>
 *
 * <p>拆解映射见 {@link EntropyUncrafting}，规则与暮色森林拆解台一致（无视 NBT）。
 */
public class EntropyAssemblerBlockEntity extends AENetworkedPoweredBlockEntity
        implements IGridTickable, IUpgradeableObject,
        appeng.api.storage.IStorageProvider,
        net.pedroksl.ae2addonlib.api.IDirectionalOutputHost {

    /** 每次操作的 AE 消耗。 */
    public static final long ENERGY_PER_OPERATION = 500_000L;
    /** 每次操作的基础耗时（tick）。 */
    public static final int BASE_TICKS = 80;
    /** 每次操作产出的熵数量。 */
    public static final int ENTROPY_PER_OPERATION = 200;
    /** 机器内部熵缓存上限。 */
    public static final long ENTROPY_BUFFER_MAX = 3600L;
    /** 缓存溢出后的引信（tick）= 8 秒。 */
    public static final int OVERFLOW_FUSE_TICKS = 160;
    /** 自爆威力。 */
    public static final float EXPLOSION_POWER = 5.0F;
    /** 闲置耗电（AE/tick）。 */
    public static final double IDLE_POWER_USAGE = 1.0D;

    private static final String TAG_ENTROPY = "entropy";
    private static final String TAG_PROGRESS = "progress";
    private static final String TAG_FUSE = "fuse";

    private final AppEngInternalInventory input = new AppEngInternalInventory(this, 1, 64);

    /** 9 格输出：只能取，不能放（{@link IAEItemFilter#allowInsert} 恒 false）。 */
    private final AppEngInternalInventory output = new AppEngInternalInventory(this, 9, 64, new IAEItemFilter() {
        @Override
        public boolean allowInsert(appeng.api.inventories.InternalInventory inv, int slot, ItemStack stack) {
            return false;
        }
    });

    /** 内部熵缓存（还没泵进网络的部分）。 */
    private long entropy;
    /** 当前操作进度（tick）。 */
    private int progress;
    /** 溢出引信；> 0 表示正在倒计时。 */
    private int fuse;

    /** 当前输入物品可拆的配方缓存（输入变化时重算）。 */
    private List<Recipe<?>> cachedRecipes = List.of();
    private ItemStack cachedInput = ItemStack.EMPTY;
    private int recipeIndex;
    private final EntropyStorage entropyStorage = new EntropyStorage(this);

    public void setEntropyBuffer(long value) {
        entropy = Math.max(0, Math.min(getCapacityLimit(), value));
        saveChanges();
        getMainNode().ifPresent((grid, node) -> appeng.api.storage.IStorageProvider.requestUpdate(getMainNode()));
    }

    /** 把熵缓存挂进网格存储（终端因此能看到/抽取熵）。 */
    @Override
    public void mountInventories(appeng.api.storage.IStorageMounts mounts) {
        mounts.mount(entropyStorage, 0);
    }

    /** 只打一次「未在线」诊断，避免刷屏。 */
    private boolean diagnosedOffline;

    public EntropyAssemblerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        // 先只占 1 个频道（AE2 原生：REQUIRE_CHANNEL）
        this.getMainNode()
                .setFlags(GridFlags.REQUIRE_CHANNEL)
                .setIdlePowerUsage(IDLE_POWER_USAGE)
                .addService(IGridTickable.class, this)
                .addService(appeng.api.storage.IStorageProvider.class, this);
        this.setInternalMaxPower(ENERGY_PER_OPERATION);
        // 允许相邻方块（Mekanism/龙研的创造能量方块等）直接把 FE 灌进来：
        // AE2 的 AEBasePoweredBlockEntity 自带 FE 适配器，但默认没有「可输入面」，
        // 不调 setPowerSides 的话 FE 一个字节都进不来。
        this.setPowerSides(java.util.EnumSet.allOf(Direction.class));
        // 内部缓冲公开给电网：否则 FE 存进来了，网络的 isNetworkPowered() 仍是 false，
        // 机器照样判「没电」。
        this.setInternalPublicPowerStorage(true);
    }

    // ------------------------------------------------------------------
    //  库存
    // ------------------------------------------------------------------

    /** 允许自动弹出产物的面（空集 = 只进输出槽）。 */
    private java.util.EnumSet<appeng.api.orientation.RelativeSide> allowedOutputs =
            java.util.EnumSet.noneOf(appeng.api.orientation.RelativeSide.class);

    /** 子菜单返回主界面时显示的图标。 */
    @Override
    public ItemStack getMainMenuIcon() {
        return new ItemStack(com.maixr.entropytech.registry.EntropyBlocks.ENTROPY_ASSEMBLER.block());
    }

    @Override
    public BlockPos getBlockPos() {
        return worldPosition;
    }

    @Override
    public java.util.EnumSet<appeng.api.orientation.RelativeSide> getAllowedOutputs() {
        return allowedOutputs;
    }

    @Override
    public void updateOutputSides(java.util.EnumSet<appeng.api.orientation.RelativeSide> sides) {
        this.allowedOutputs = sides == null
                ? java.util.EnumSet.noneOf(appeng.api.orientation.RelativeSide.class)
                : sides;
        saveChanges();
    }

    @Override
    public void returnToMainMenu(Player player, appeng.menu.ISubMenu subMenu) {
        appeng.menu.MenuOpener.returnTo(EntropyAssemblerMenu.TYPE, player,
                appeng.menu.locator.MenuLocators.forBlockEntity(this));
    }

    /** 3 格升级卡：加速 / 容量 / 红石。 */
    private final IUpgradeInventory upgrades = UpgradeInventories.forMachine(
            com.maixr.entropytech.registry.EntropyBlocks.ENTROPY_ASSEMBLER, 5, this::onUpgradesChanged);

    @Override
    public IUpgradeInventory getUpgrades() {
        return upgrades;
    }

    private void onUpgradesChanged() {
        saveChanges();
    }

    /** 每次操作需要的 tick 数（加速卡每张减半，最多 4 张）。 */
    public int ticksPerOperation() {
        int speedCards = Math.min(4, getInstalledUpgrades(AEItems.SPEED_CARD));
        return Math.max(5, BASE_TICKS >> speedCards);
    }

    /** 打开界面（方块右键调用）。 */
    public void openMenu(Player player) {
        boolean client = level != null && level.isClientSide;
        com.maixr.entropytech.EntropyTech.LOGGER.info(
                "[entropy-assembler] openMenu pos={} client={} menuType={}",
                getBlockPos(), client, EntropyAssemblerMenu.TYPE);
        if (client) {
            return;
        }
        try {
            appeng.menu.MenuOpener.open(EntropyAssemblerMenu.TYPE, player,
                    appeng.menu.locator.MenuLocators.forBlockEntity(this));
        } catch (Throwable t) {
            com.maixr.entropytech.EntropyTech.LOGGER.error("[entropy-assembler] openMenu 失败", t);
        }
    }

    public AppEngInternalInventory getInput() {
        return input;
    }

    public AppEngInternalInventory getOutput() {
        return output;
    }

    /** 对外暴露的库存：输入 1 格（样板供应器/漏斗从这里推进来）。输出由界面管理。 */
    @Override
    public appeng.api.inventories.InternalInventory getInternalInventory() {
        return input;
    }

    // ------------------------------------------------------------------
    //  Tick
    // ------------------------------------------------------------------

    @Override
    public TickingRequest getTickingRequest(IGridNode node) {
        return new TickingRequest(TickRates.Inscriber, false);
    }

    @Override
    public TickRateModulation tickingRequest(IGridNode node, int ticks) {
        // ticks = 距上次调用的 tick 数。休眠很久后会被一次给到很大（如 1200），
        // 直接累加会导致"放入物品瞬间完成"。按单 tick 上限截断。
        int dt = Math.min(ticks, 20);

        if (level == null || level.isClientSide) {
            return TickRateModulation.SLEEP;
        }
        flushOutputs();
        if (fuse > 0) {
            // 引信按「经过的 tick」递减（不是按调用次数），并且期间保持 URGENT，
            // 否则 tick 管理器会把它降速到 120 tick/次，8 秒引信会变成几分钟。
            fuse -= Math.max(1, ticks);
            if (fuse <= 0) {
                explode();
            }
            return TickRateModulation.URGENT;
        }
        if (!getMainNode().isActive()) {
            if (!diagnosedOffline) {
                diagnosedOffline = true;
                var gnode = getGridNode();
                int nodes = -1;
                String grid = "null";
                if (gnode != null && gnode.getGrid() != null) {
                    nodes = 0;
                    for (var ignored : gnode.getGrid().getNodes()) {
                        nodes++;
                    }
                    grid = String.valueOf(gnode.getGrid());
                }
                String powered = "?";
                String stored = "?";
                String booting = "?";
                try {
                    powered = String.valueOf(getMainNode().isPowered());
                    if (gnode != null && gnode.getGrid() != null) {
                        stored = String.valueOf(gnode.getGrid().getEnergyService().getStoredPower());
                        booting = String.valueOf(gnode.getGrid().getPathingService().isNetworkBooting());
                    }
                } catch (Throwable ignored) {
                }
                com.maixr.entropytech.EntropyTech.LOGGER.warn(
                        "[entropy-assembler] 未在线 pos={} gridNodes={} powered={} storedAE={} booting={}",
                        getBlockPos(), nodes, powered, stored, booting);
            }
            return TickRateModulation.SLOWER;
        }
        // 红石卡：装上之后必须收到红石信号才工作（AE2 的红石卡语义）
        if (getInstalledUpgrades(AEItems.REDSTONE_CARD) > 0 && !level.hasNeighborSignal(worldPosition)) {
            return TickRateModulation.IDLE;
        }

        // 缓存重算：只有输入物品变了才重新全表扫
        ItemStack current = input.getStackInSlot(0);
        if (!ItemStack.isSameItemSameComponents(current, cachedInput)) {
            cachedInput = current.copy();
            cachedRecipes = EntropyUncrafting.findRecipes(level, current);
            recipeIndex = 0;
            progress = 0;
        }
        if (cachedRecipes.isEmpty()) {
            return TickRateModulation.SLEEP;
        }

        Recipe<?> recipe = cachedRecipes.get(Math.floorMod(recipeIndex, cachedRecipes.size()));

        // 抽电：每次操作摊到每个 tick
        var energy = getMainNode().getGrid().getEnergyService();
        int ticksNeeded = ticksPerOperation();
        double perTick = (double) ENERGY_PER_OPERATION / ticksNeeded;
        double extracted = energy.extractAEPower(perTick, Actionable.MODULATE, PowerMultiplier.CONFIG);
        if (extracted + 1.0E-4 < perTick) {
            return TickRateModulation.IDLE;
        }

        // 关键：tickingRequest 的第二个参数是「距上次调用经过的 tick 数」，
        // 不是固定 1。按次数累加会让加速卡/低 tick 速率下的表现完全失真。
        progress += dt;
        if (progress < ticksNeeded) {
            return TickRateModulation.FASTER;
        }

        // 完成一次：扣输入、填输出、产熵
        progress = 0;
        if (!completeOnce(recipe)) {
            return TickRateModulation.IDLE;
        }
        return TickRateModulation.FASTER;
    }

    /** 执行一次拆解。返回 false 表示输出满了或输入不够。 */
    private boolean completeOnce(Recipe<?> recipe) {
        int cost = EntropyUncrafting.inputCost(recipe, level);
        ItemStack inputStack = input.getStackInSlot(0);
        if (inputStack.getCount() < cost) {
            return false;
        }
        ItemStack[] grid = EntropyUncrafting.mapToGrid(recipe, 0);
        if (com.maixr.entropytech.EntropyTech.LOGGER.isDebugEnabled()) {
            StringBuilder sb = new StringBuilder();
            for (int gi = 0; gi < grid.length; gi++) {
                sb.append(gi).append(':').append(grid[gi].isEmpty() ? "-" : grid[gi].getHoverName().getString()).append(' ');
            }
            com.maixr.entropytech.EntropyTech.LOGGER.info(
                    "[entropy-uncraft] recipe={} grid={}", recipe.getClass().getSimpleName(), sb);
        }
        // 先尝试把产物推到「输出方向」里勾选的面；推不掉的才进输出格
        ItemStack[] leftover = new ItemStack[grid.length];
        for (int i = 0; i < grid.length; i++) {
            leftover[i] = grid[i].isEmpty() ? ItemStack.EMPTY : pushToAllowedSides(grid[i]);
        }
        // 输出格必须放得下剩余部分
        if (!canOutputAccept(leftover)) {
            return false;
        }
        inputStack.shrink(cost);
        if (inputStack.isEmpty()) {
            input.setItemDirect(0, ItemStack.EMPTY);
        } else {
            input.setItemDirect(0, inputStack);
        }
        insertIntoOutput(leftover);
        // 熵：先泵进网络，剩下的进缓存
        addEntropy();
        return true;
    }

    /**
     * 把一份产物推到「输出方向」配置里勾选的相邻容器。
     *
     * <p>用 NeoForge 的 {@code Capabilities.ItemHandler.BLOCK} 探测目标方块，
     * 所以箱子、漏斗、其它模组的管道都认。推不掉的部分原样返回。
     */
    /**
     * 把「输出槽里已经存在」的产物推到相邻容器（ME 接口/漏斗/管道）。
     *
     * <p>之前只在产出瞬间推一次，导致：
     * <ul>
     *   <li>已经躺在输出槽里的旧物品永远不会被弹出；</li>
     *   <li>输出槽被塞满后 {@code canOutputAccept} 恒为 false，进度条照走但永远不出货。</li>
     * </ul>
     */
    private void flushOutputs() {
        if (allowedOutputs.isEmpty() || level == null) {
            return;
        }
        for (int i = 0; i < output.size(); i++) {
            ItemStack stack = output.getStackInSlot(i);
            if (stack.isEmpty()) {
                continue;
            }
            ItemStack remaining = pushToAllowedSides(stack);
            if (remaining.getCount() != stack.getCount()) {
                output.setItemDirect(i, remaining.isEmpty() ? ItemStack.EMPTY : remaining);
                saveChanges();
            }
        }
    }

    /** 奇点块在熵减模式下转化为逆奇点（消耗熵）。 */
    private boolean trySpecialUncraft(ItemStack in) {
        if (in.isEmpty() || level == null) {
            return false;
        }
        var key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(in.getItem());
        if (!"ae2omnicells:singularity_block".equals(key.toString())) {
            return false;
        }
        ItemStack outStack = new ItemStack(com.maixr.entropytech.registry.EntropyItems.NEGI_SINGULARITY.get());
        final long cost = 200L;
        if (entropy < cost) {
            return false;
        }
        // 输出槽/相邻容器要放得下
        ItemStack leftover = pushToAllowedSides(outStack);
        if (!canOutputAccept(new ItemStack[] { leftover })) {
            return false;
        }
        input.setItemDirect(0, in.copyWithCount(in.getCount() - 1));
        insertIntoOutput(new ItemStack[] { leftover });
        entropy -= cost;
        saveChanges();
        return true;
    }

    private ItemStack pushToAllowedSides(ItemStack stack) {
        if (allowedOutputs.isEmpty() || level == null) {
            return stack;
        }
        ItemStack remaining = stack.copy();
        for (appeng.api.orientation.RelativeSide side : allowedOutputs) {
            if (remaining.isEmpty()) {
                break;
            }
            Direction dir = getOrientation().getSide(side);
            BlockPos target = getBlockPos().relative(dir);
            var handler = level.getCapability(
                    net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                    target, dir.getOpposite());
            if (handler == null) {
                continue;
            }
            for (int slot = 0; slot < handler.getSlots() && !remaining.isEmpty(); slot++) {
                remaining = handler.insertItem(slot, remaining, false);
            }
        }
        return remaining;
    }

    private boolean canOutputAccept(ItemStack[] grid) {
        for (ItemStack stack : grid) {
            if (stack.isEmpty()) {
                continue;
            }
            boolean placed = false;
            for (int i = 0; i < output.size(); i++) {
                ItemStack slot = output.getStackInSlot(i);
                if (slot.isEmpty()) {
                    placed = true;
                    break;
                }
                if (ItemStack.isSameItemSameComponents(slot, stack)
                        && slot.getCount() + stack.getCount() <= slot.getMaxStackSize()) {
                    placed = true;
                    break;
                }
            }
            if (!placed) {
                return false;
            }
        }
        return true;
    }

    /**
     * 把产物按「格子位置」写入输出槽：grid[i] 就放进第 i 个输出格。
     *
     * <p>之前是"找第一个能放的槽"，同种物品会被合并成一堆 —— 于是拆解箱子时
     * 8 块木板全堆在第 1 格，而不是围成一圈。改成严格按位置落格即可保留布局。
     */
    private void insertIntoOutput(ItemStack[] grid) {
        for (int i = 0; i < grid.length && i < output.size(); i++) {
            ItemStack stack = grid[i];
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            ItemStack slot = output.getStackInSlot(i);
            if (slot.isEmpty()) {
                output.setItemDirect(i, stack);
                continue;
            }
            if (ItemStack.isSameItemSameComponents(slot, stack)) {
                int space = slot.getMaxStackSize() - slot.getCount();
                int moved = Math.min(space, stack.getCount());
                if (moved > 0) {
                    slot.grow(moved);
                    output.setItemDirect(i, slot);
                    ItemStack rest = stack.copyWithCount(stack.getCount() - moved);
                    if (!rest.isEmpty()) {
                        putAnywhere(rest);
                    }
                } else {
                    putAnywhere(stack);
                }
            } else {
                putAnywhere(stack);
            }
        }
    }

    /** 位置被占时的兜底：塞进任意空槽/可堆叠槽。 */
    private void putAnywhere(ItemStack stack) {
        ItemStack remaining = stack;
        for (int i = 0; i < output.size() && !remaining.isEmpty(); i++) {
            ItemStack slot = output.getStackInSlot(i);
            if (slot.isEmpty()) {
                output.setItemDirect(i, remaining);
                remaining = ItemStack.EMPTY;
            } else if (ItemStack.isSameItemSameComponents(slot, remaining)) {
                int space = slot.getMaxStackSize() - slot.getCount();
                int moved = Math.min(space, remaining.getCount());
                if (moved > 0) {
                    slot.grow(moved);
                    remaining.shrink(moved);
                    output.setItemDirect(i, slot);
                }
            }
        }
    }

    /** 产熵：先泵进 ME 网络，插不进去的进缓存；缓存溢出则点燃引信。 */
    private void addEntropy() {
        long amount = ENTROPY_PER_OPERATION;
        long accepted = 0;
        var grid = getMainNode().getGrid();
        var key = EntropyKeys.of(EntropyVariant.ENTROPY);
        if (grid != null) {
            var storage = grid.getStorageService().getInventory();
            long before = storage.getAvailableStacks().get(key);
            StorageHelper.poweredInsert(
                    grid.getEnergyService(),
                    storage,
                    key,
                    amount,
                    appeng.api.networking.security.IActionSource.ofMachine(this),
                    Actionable.MODULATE);
            // 不依赖返回值语义：直接用「插入前后网络里实际多了多少」来判定
            long after = storage.getAvailableStacks().get(key);
            accepted = Math.max(0, after - before);
        }
        long leftover = amount - accepted;
        if (accepted == 0) {
            com.maixr.entropytech.EntropyTech.LOGGER.warn(
                    "[entropy-assembler] 熵没进网络 pos={} grid={} 网络里现有熵={}",
                    getBlockPos(), grid != null, grid == null ? -1
                            : grid.getStorageService().getInventory().getAvailableStacks().get(key));
        }
        if (leftover > 0) {
            entropy += leftover;
        }
        long limit = getCapacityLimit();
        if (entropy > limit) {
            entropy = limit;
            if (fuse <= 0) {
                fuse = OVERFLOW_FUSE_TICKS;
            }
        }
        saveChanges();
    }

    /**
     * 任何库存/状态变化都唤醒 tick 管理器。
     *
     * <p>{@code tickingRequest} 在没有输入时会返回 SLEEP 让机器休眠，
     * 但玩家/漏斗塞东西进来是「外部事件」—— 不主动 alert 的话没人叫醒它，
     * 表现为「放了东西机器不动」。
     */
    @Override
    public void saveChanges() {
        super.saveChanges();
        getMainNode().ifPresent((grid, node) -> grid.getTickManager().alertDevice(node));
    }

    /** 自爆：炸毁自身并引一道雷。 */
    private void explode() {
        Level lvl = level;
        BlockPos pos = getBlockPos();
        if (lvl == null || lvl.isClientSide) {
            return;
        }
        lvl.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                EXPLOSION_POWER, Level.ExplosionInteraction.BLOCK);
        var bolt = EntityType.LIGHTNING_BOLT.create(lvl);
        if (bolt != null) {
            bolt.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            lvl.addFreshEntity(bolt);
        }
        lvl.removeBlock(pos, false);
    }

    // ------------------------------------------------------------------
    //  状态读写（测试要用）
    // ------------------------------------------------------------------

    /** 容量卡：每张让内部熵缓存与输出容量翻倍。 */
    public long getCapacityLimit() {
        int cards = Math.min(2, getInstalledUpgrades(AEItems.CAPACITY_CARD));
        return ENTROPY_BUFFER_MAX << cards;
    }

    public long getEntropyBuffer() {
        return entropy;
    }

    public int getFuse() {
        return fuse;
    }

    public int getProgress() {
        return progress;
    }

    public void setEntropyBufferForTest(long value) {
        this.entropy = value;
    }

    /** 测试用：直接进入「缓存溢出」状态并点燃引信（会唤醒 tick 管理器）。 */
    public void forceOverflowFuseForTest() {
        this.entropy = ENTROPY_BUFFER_MAX + ENTROPY_PER_OPERATION;
        this.fuse = OVERFLOW_FUSE_TICKS;
        saveChanges();
    }

    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        // 0.16.9：升级卡（加速/容量/能量）必须持久化，否则重进存档会掉
        upgrades.writeToNBT(tag, "upgrades", registries);
        tag.putLong(TAG_ENTROPY, entropy);
        tag.putInt(TAG_PROGRESS, progress);
        tag.putInt(TAG_FUSE, fuse);
        input.writeToNBT(tag, "input", registries);
        output.writeToNBT(tag, "output", registries);
        com.maixr.entropytech.content.OutputSides.save(tag, allowedOutputs);
    }

    @Override
    public void loadTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadTag(tag, registries);
        // 0.16.9：与 saveAdditional 里的 writeToNBT 配对
        upgrades.readFromNBT(tag, "upgrades", registries);
        entropy = tag.getLong(TAG_ENTROPY);
        progress = tag.getInt(TAG_PROGRESS);
        fuse = tag.getInt(TAG_FUSE);
        input.readFromNBT(tag, "input", registries);
        output.readFromNBT(tag, "output", registries);
        allowedOutputs = com.maixr.entropytech.content.OutputSides.load(tag,
                java.util.EnumSet.noneOf(appeng.api.orientation.RelativeSide.class));
    }

    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return AECableType.SMART;
    }
}