package com.maixr.entropytech.content.machine;

import java.util.Arrays;

import org.jetbrains.annotations.Nullable;

import appeng.api.config.Settings;
import appeng.api.config.SortDir;
import appeng.api.config.SortOrder;
import appeng.api.config.ViewItems;
import appeng.api.implementations.blockentities.IChestOrDrive;
import appeng.api.inventories.InternalInventory;
import appeng.api.networking.GridFlags;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.security.IActionSource;
import appeng.api.storage.IStorageMounts;
import appeng.api.storage.IStorageProvider;
import appeng.api.storage.MEStorage;
import appeng.api.storage.StorageCells;
import appeng.api.storage.cells.CellState;
import appeng.api.storage.cells.StorageCell;
import appeng.api.util.AECableType;
import appeng.api.util.IConfigManager;
import appeng.api.util.IConfigurableObject;
import appeng.api.util.KeyTypeSelection;
import appeng.api.util.KeyTypeSelectionHost;
import appeng.blockentity.grid.AENetworkedInvBlockEntity;
import appeng.blockentity.inventory.AppEngCellInventory;
import appeng.helpers.IPriorityHost;
import appeng.me.storage.DriveWatcher;
import appeng.menu.ISubMenu;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;
import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.filter.IAEItemFilter;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 原始磁盘驱动器 —— 削弱版 ME 磁盘驱动器。
 *
 * <p>与原版 DriveBlockEntity 的差别（全部是本任务的设计要求）：
 * <ul>
 *   <li><b>槽位数按档次</b>：2 / 4 / 6 / 8（见 {@link DriveTier}），原版是 10；</li>
 *   <li><b>个位数闲置耗电</b>：idle power 恒为 {@link #IDLE_POWER_USAGE}（1 AE/tick），
 *       连元件自身的 idle drain 也不计 —— 原始人没有电表，耗电必须可预期；</li>
 *   <li>其余行为与原版一致：参与 ME 网络的存储挂载（IStorageProvider）、
 *       优先级（IPriorityHost）、元件状态（IChestOrDrive）。</li>
 * </ul>
 *
 * <p><b>可接入原始控制器建立的网络</b>：主节点只声明 REQUIRE_CHANNEL，没有其他限制，
 * 六个面都可连接，因此紧贴控制器 / 线缆 / 其它机器放置即可加入对应网络。
 */
public class PrimitiveDriveBlockEntity extends AENetworkedInvBlockEntity
        implements IChestOrDrive, IPriorityHost, IStorageProvider, IConfigurableObject, KeyTypeSelectionHost {

    /**
     * 实例的档次（槽位数 / 贴图目录）。
     *
     * <p>四个驱动器共用<b>同一个方块实体类型</b>（{@code BlockEntityType.Builder.of(supplier, blocks...)}
     * 允许一个类型绑定多方块），因此槽位数不能是编译期常量，
     * 必须在构造时从<b>方块本身</b>推导 —— {@link DriveTier#byId(String)}。
     *
     * <p>这样做的收益：槽位逻辑（挂载、状态、序列化）只写一份，
     * 四个档次只是 {@code tier.slots()} 不同；也避免了四个近乎相同的 BlockEntity 类。
     */
    private final DriveTier tier;

    /** 本实例的元件槽位数（= {@code tier.slots()}）。 */
    private final int cellCount;

    private final AppEngCellInventory cellInventory;
    private final DriveWatcher[] invBySlot;

    /**
     * 闲置耗电：{@value} AE/tick。
     *
     * <p><b>为什么不再是 0</b>：AE2 的 {@code GridNode.isOnline()} =
     * {@code isPowered() && meetsChannelRequirements()}，而 {@code isPowered()} 要求整个网络有电。
     * 全部设备都 0 耗电时网络 {@code drainPerTick == 0}，AE2 只做 {@code extractAEPower(0.1, SIMULATE)}
     * 探测，没有电源仍然判为未供能 → 驱动器不挂载元件、终端报「设备供能不足」。
     * 改成个位数耗电后，由 {@code entropy_tech:primitive_generator}（5 AE/tick）供电即可在线。
     *
     * <p><b>刻意不叠加元件自身的 idle drain</b>（AE2 原版驱动器是
     * {@code 2.0 + Σ cell.getIdleDrain()}）：叠加会让网络耗电随玩家插了什么元件而变，
     * 可能悄悄超过发电机的 5 AE/tick 而导致「用一会儿又断电」。固定值可预期，
     * 这也符合「原始人没有电表」的设定。因此 {@link #updateState()} 每次都把该值写回常量。
     */
    public static final double IDLE_POWER_USAGE = 1.0D;

    private final IActionSource actionSource = IActionSource.ofMachine(this);
    private final IConfigManager config = IConfigManager.builder(this::saveChanges)
            .registerSetting(Settings.SORT_BY, SortOrder.NAME)
            .registerSetting(Settings.VIEW_MODE, ViewItems.ALL)
            .registerSetting(Settings.SORT_DIRECTION, SortDir.ASCENDING)
            .build();
    private final KeyTypeSelection keyTypeSelection = new KeyTypeSelection(this::saveChanges, keyType -> true);
    private boolean isCached = false;
    private int priority = 0;
    private boolean wasOnline = false;

    /**
     * 客户端侧的槽位物品缓存 —— <b>渲染器画元件时读的就是它</b>。
     *
     * <p>服务端世界里 {@link #getCellItem(int)} 直接读库存；客户端拿不到库存内容
     * （{@code AppEngCellInventory} 不随区块同步），必须由
     * {@link #writeToStream} / {@link #readFromStream} 单独送过来。
     * 这是 AE2 原版 {@code DriveBlockEntity.clientSideCellItems} 的同一套做法。
     *
     * <p><b>曾经的缺陷</b>：一开始完全没实现这对方法，客户端 {@code getCellItem()} 恒为 null，
     * 渲染器因此一个元件都不画 —— 表现为「插入磁盘后外观毫无变化」，
     * 而服务端逻辑（存储挂载、界面槽位）全都正常，所以极难从日志发现。
     */
    private final Item[] clientSideCellItems;

    /** 客户端侧的格子状态（服务端计算后同步过来）。 */
    private final CellState[] clientSideCellState;

    public PrimitiveDriveBlockEntity(BlockEntityType<?> blockEntityType, BlockPos pos, BlockState blockState) {
        super(blockEntityType, pos, blockState);
        this.tier = resolveTier(blockState);
        this.cellCount = this.tier.slots();
        this.cellInventory = new AppEngCellInventory(this, this.cellCount);
        this.invBySlot = new DriveWatcher[this.cellCount];
        this.clientSideCellItems = new Item[this.cellCount];
        this.clientSideCellState = new CellState[this.cellCount];
        java.util.Arrays.fill(this.clientSideCellState, CellState.ABSENT);
        this.getMainNode().addService(IStorageProvider.class, this).setFlags(GridFlags.REQUIRE_CHANNEL);
        this.getMainNode().setIdlePowerUsage(IDLE_POWER_USAGE);
        this.cellInventory.setFilter(new CellValidInventoryFilter());
        Arrays.fill(this.invBySlot, null);
    }

    /**
     * 从方块状态推导档次。
     *
     * <p>方块注册时 id 与 {@link DriveTier#id()} 一一对应；方块的 registry name 由
     * {@code BuiltInRegistries.BLOCK.getKey(...)} 取得。取不到时退回 {@link DriveTier#PRIMITIVE}
     * 而不是抛异常 —— 方块实体在区块加载早期也可能被构造，抛异常会让区块直接加载失败。
     */
    private static DriveTier resolveTier(BlockState state) {
        net.minecraft.resources.ResourceLocation key =
                net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
        DriveTier resolved = key == null ? null : DriveTier.byId(key.getPath());
        return resolved != null ? resolved : DriveTier.PRIMITIVE;
    }

    /** 本实例的档次（决定槽位数与贴图目录）。 */
    public DriveTier getTier() {
        return this.tier;
    }

    // ------------------------------------------------------------------ 元件槽

    @Override
    public int getCellCount() {
        return this.cellCount;
    }

    @Override
    public InternalInventory getInternalInventory() {
        return this.cellInventory;
    }

    /**
     * 取某槽位的元件物品 —— <b>服务端读库存，客户端读同步缓存</b>。
     *
     * <p>这个分流是必须的：渲染器（{@code DriveSlotsRenderer}）在客户端跑，
     * 而客户端没有库存内容。若两边都读库存，客户端永远是 null，插入元件后外观不变。
     * AE2 原版的 {@code DriveBlockEntity.getCellItem} 也是同样的 if。
     */
    @Nullable
    @Override
    public Item getCellItem(int slot) {
        if (slot < 0 || slot >= this.cellCount) {
            return null;
        }
        if (this.level != null && !this.level.isClientSide) {
            ItemStack stack = this.getCellStack(slot);
            return stack.isEmpty() ? null : stack.getItem();
        }
        return this.clientSideCellItems[slot];
    }

    /**
     * 取某个槽里的原始物品栈（供方块状态推导「该格是否已插入元件」用）。
     *
     * <p>与 {@link #getCellItem(int)} 的区别：后者返回 {@code Item} 且空格给 {@code null}，
     * 这里直接给出 {@link ItemStack}（空格是 {@link ItemStack#EMPTY}），
     * 让 {@code updateBlockStateFromBlockEntity} 的判空更直接。
     *
     * @param slot 槽位下标，越界时返回 {@link ItemStack#EMPTY}
     */
    public ItemStack getCellStack(int slot) {
        if (slot < 0 || slot >= this.cellCount) {
            return ItemStack.EMPTY;
        }
        return this.cellInventory.getStackInSlot(slot);
    }

    /**
     * 取某槽位的元件状态 —— 服务端算，客户端读同步缓存。
     *
     * <p>{@code DriveWatcher} 只存在于服务端（它持有真实的 {@code StorageCell}），
     * 客户端必须靠 {@link #readFromStream} 送过来的值。
     */
    @Override
    public CellState getCellStatus(int slot) {
        if (slot < 0 || slot >= this.cellCount) {
            return CellState.ABSENT;
        }
        if (this.isClientSide()) {
            return this.clientSideCellState[slot];
        }
        DriveWatcher watcher = this.invBySlot[slot];
        return watcher == null ? CellState.ABSENT : watcher.getStatus();
    }

    // ------------------------------------------------------------------ 客户端同步
    //
    // ★ 这一对方法是「插入元件后外观变化」的<b>唯一</b>通路。
    //   客户端没有库存内容，渲染器要画的元件物品必须显式送过去。
    //   AE2 的 AEBaseBlockEntity 已经把这条链路接好了：
    //     getUpdateTag(registries) → writeToStream(buf) → 随区块/方块更新发往客户端
    //     loadAdditional(tag)      → readFromStream(buf)
    //   所以这里只要实现下面两个方法即可，不需要自己发包。
    //
    //   注意：AE2 在这对方法里把 10 个格子的状态按 3 bit/格 打包成一个 int
    //   （packedState |= state.ordinal() << i*3，最高位表示在线）。
    //   本模组槽位数是运行时决定的（2~8），10 格以内同样装得下，沿用同一套打包。

    /**
     * 可见性从 {@code protected} 放宽为 {@code public}：GameTest 在另一个包，
     * 需要直接驱动这条同步链路来验证「插入元件 → 客户端可见」。
     * 放宽只增不减可见性，不影响任何覆盖契约。
     */
    @Override
    public void writeToStream(net.minecraft.network.RegistryFriendlyByteBuf data) {
        super.writeToStream(data);

        int packedState = 0;
        for (int i = 0; i < this.cellCount; i++) {
            packedState |= this.getCellStatus(i).ordinal() << i * 3;
        }
        data.writeInt(packedState);

        for (int i = 0; i < this.cellCount; i++) {
            Item item = this.getCellItem(i);
            data.writeVarInt(item == null
                    ? net.minecraft.core.registries.BuiltInRegistries.ITEM.getId(net.minecraft.world.item.Items.AIR)
                    : net.minecraft.core.registries.BuiltInRegistries.ITEM.getId(item));
        }
    }

    @Override
    public boolean readFromStream(net.minecraft.network.RegistryFriendlyByteBuf data) {
        boolean changed = super.readFromStream(data);

        int packedState = data.readInt();
        for (int i = 0; i < this.cellCount; i++) {
            CellState state = CellState.values()[packedState >> i * 3 & 7];
            if (this.clientSideCellState[i] != state) {
                this.clientSideCellState[i] = state;
                changed = true;
            }
        }

        for (int i = 0; i < this.cellCount; i++) {
            int itemId = data.readVarInt();
            Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.byId(itemId);
            if (item == net.minecraft.world.item.Items.AIR) {
                item = null;
            }
            if (this.clientSideCellItems[i] != item) {
                this.clientSideCellItems[i] = item;
                changed = true;
            }
        }

        return changed;
    }

    /**
     * 把可见状态存进 NBT —— 用于「区块重载后客户端立即显示正确外观」。
     *
     * <p>不实现的话，重新进入存档时元件外观要等下一次方块更新才出现（一瞬间的空槽）。
     */
    @Override
    public void saveVisualState(CompoundTag data) {
        super.saveVisualState(data);
        for (int i = 0; i < this.cellCount; i++) {
            Item item = this.getCellItem(i);
            if (item != null) {
                CompoundTag cellData = new CompoundTag();
                cellData.putString("id", String.valueOf(
                        net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item)));
                cellData.putString("state", this.getCellStatus(i).name().toLowerCase(java.util.Locale.ROOT));
                data.put("cell" + i, cellData);
            }
        }
    }

    @Override
    public void loadVisualState(CompoundTag data) {
        super.loadVisualState(data);
        for (int i = 0; i < this.cellCount; i++) {
            this.clientSideCellItems[i] = null;
            this.clientSideCellState[i] = CellState.ABSENT;
            String key = "cell" + i;
            if (data.contains(key, 10)) {
                CompoundTag cellData = data.getCompound(key);
                net.minecraft.resources.ResourceLocation id =
                        net.minecraft.resources.ResourceLocation.tryParse(cellData.getString("id"));
                this.clientSideCellItems[i] = id == null ? null
                        : net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id);
                if (this.clientSideCellItems[i] == net.minecraft.world.item.Items.AIR) {
                    this.clientSideCellItems[i] = null;
                }
                try {
                    this.clientSideCellState[i] =
                            CellState.valueOf(cellData.getString("state").toUpperCase(java.util.Locale.ROOT));
                } catch (IllegalArgumentException ignored) {
                    // 状态名不认就保持 ABSENT
                }
            }
        }
    }

    @Nullable
    @Override
    public MEStorage getCellInventory(int slot) {
        return slot >= 0 && slot < this.cellCount ? this.invBySlot[slot] : null;
    }

    @Nullable
    @Override
    public StorageCell getOriginalCellInventory(int slot) {
        DriveWatcher watcher = slot >= 0 && slot < this.cellCount ? this.invBySlot[slot] : null;
        return watcher != null ? watcher.getCell() : null;
    }

    @Override
    public boolean isCellBlinking(int slot) {
        return false;
    }

    @Override
    public boolean isPowered() {
        return this.getMainNode().isOnline();
    }

    // ------------------------------------------------------------------ 存储挂载

    /**
     * 重建每个槽位的 DriveWatcher。
     *
     * <p><b>闲置耗电恒为常量</b>：不累加元件自身的 idle drain（见 {@link #IDLE_POWER_USAGE}），
     * 每次重建后都把主节点写回固定值 —— 若玩家拔出元件后功耗跟着变，网络就可能忽而超预算。
     */
    private void updateState() {
        if (this.isCached) {
            return;
        }
        for (int slot = 0; slot < this.cellCount; slot++) {
            this.updateStateForSlot(slot);
        }
        this.getMainNode().setIdlePowerUsage(IDLE_POWER_USAGE);
        this.isCached = true;
    }

    private void updateStateForSlot(int slot) {
        this.invBySlot[slot] = null;
        this.cellInventory.setHandler(slot, null);
        ItemStack stack = this.cellInventory.getStackInSlot(slot);
        if (stack.isEmpty()) {
            return;
        }
        StorageCell cell = StorageCells.getCellInventory(stack, this::onCellContentChanged);
        if (cell == null) {
            return;
        }
        this.cellInventory.setHandler(slot, cell);
        this.invBySlot[slot] = new DriveWatcher(cell, () -> this.markForUpdate());
    }

    @Override
    public void mountInventories(IStorageMounts storageMounts) {
        if (this.getMainNode().isOnline()) {
            this.updateState();
            for (DriveWatcher watcher : this.invBySlot) {
                if (watcher != null) {
                    storageMounts.mount(watcher, this.priority);
                }
            }
        }
    }

    @Override
    public void onChangeInventory(AppEngInternalInventory inv, int slot) {
        this.isCached = false;
        this.updateState();
        IStorageProvider.requestUpdate(this.getMainNode());
        this.markForUpdate();
    }

    @Override
    public void onReady() {
        super.onReady();
        this.updateState();
    }

    @Override
    public void onMainNodeStateChanged(IGridNodeListener.State reason) {
        boolean online = this.getMainNode().isOnline();
        if (this.wasOnline != online) {
            this.wasOnline = online;
            this.isCached = false;
            IStorageProvider.requestUpdate(this.getMainNode());
            this.markForUpdate();
        }
    }

    private void onCellContentChanged() {
        if (this.level != null) {
            this.level.blockEntityChanged(this.worldPosition);
        }
    }

    // ------------------------------------------------------------------ 优先级 / 设置

    @Override
    public int getPriority() {
        return this.priority;
    }

    @Override
    public void setPriority(int newValue) {
        this.priority = newValue;
        this.saveChanges();
        this.isCached = false;
        this.updateState();
        IStorageProvider.requestUpdate(this.getMainNode());
    }

    @Override
    public IConfigManager getConfigManager() {
        return this.config;
    }

    @Override
    public KeyTypeSelection getKeyTypeSelection() {
        return this.keyTypeSelection;
    }

    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return AECableType.SMART;
    }

    // ------------------------------------------------------------------ 持久化

    @Override
    public void loadTag(CompoundTag data, Provider registries) {
        super.loadTag(data, registries);
        this.config.readFromNBT(data, registries);
        this.keyTypeSelection.readFromNBT(data, registries);
        this.priority = data.getInt("priority");
        this.isCached = false;
    }

    @Override
    public void saveAdditional(CompoundTag data, Provider registries) {
        super.saveAdditional(data, registries);
        this.config.writeToNBT(data, registries);
        this.keyTypeSelection.writeToNBT(data);
        data.putInt("priority", this.priority);
    }

    // ------------------------------------------------------------------ 界面

    public void openMenu(Player player) {
        MenuOpener.open(PrimitiveDriveMenu.typeFor(getCellCount()), player, MenuLocators.forBlockEntity(this));
    }

    @Override
    public void returnToMainMenu(Player player, ISubMenu subMenu) {
        MenuOpener.returnTo(PrimitiveDriveMenu.typeFor(getCellCount()), player, MenuLocators.forBlockEntity(this));
    }

    @Override
    public ItemStack getMainMenuIcon() {
        return new ItemStack(this.getBlockState().getBlock());
    }

    /** 只允许放 AE2 认得出来的存储元件（与原版驱动器同一套过滤器语义）。 */
    private static class CellValidInventoryFilter implements IAEItemFilter {
        @Override
        public boolean allowExtract(InternalInventory inv, int slot, int amount) {
            return true;
        }

        @Override
        public boolean allowInsert(InternalInventory inv, int slot, ItemStack stack) {
            return !stack.isEmpty() && StorageCells.isCellHandled(stack);
        }
    }
}