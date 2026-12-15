package com.maixr.entropytech.content.machine;

import org.jetbrains.annotations.Nullable;

import appeng.api.config.Settings;
import appeng.api.config.SortDir;
import appeng.api.config.SortOrder;
import appeng.api.config.ViewItems;
import appeng.api.networking.GridFlags;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.storage.ILinkStatus;
import appeng.api.storage.ITerminalHost;
import appeng.api.storage.MEStorage;
import appeng.api.storage.SupplierStorage;
import appeng.api.util.AECableType;
import appeng.api.util.IConfigManager;
import appeng.api.util.IConfigurableObject;
import appeng.api.util.KeyTypeSelection;
import appeng.api.util.KeyTypeSelectionHost;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import appeng.menu.ISubMenu;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 原始人调试终端方块实体 —— 一个挂在网络上的 ME 终端宿主。
 *
 * <p><b>宿主范式</b>（与 AE2 的 MEChestBlockEntity / AbstractTerminalPart 一致）：
 * <ul>
 *   <li>{@link ITerminalHost}：给 MEStorageMenu 提供库存 + 链接状态；
 *       {@link #getInventory()} 用 {@link SupplierStorage} <b>每次重新取</b> grid 的库存，
 *       绝不缓存 MEStorage（缓存会在网络重建后指向旧库存）；</li>
 *   <li>{@link KeyTypeSelectionHost} + {@link IConfigManager}：终端排序 / 显示设置；</li>
 *   <li>IActionHost：由 IGridConnectedBlockEntity 的默认实现提供。CraftingTermMenu 一族
 *       菜单构造时会把宿主强转成 ISegmentedInventory —— 那是 AEBaseBlockEntity 已经实现的
 *       接口，所以宿主接口齐备，不会 ClassCastException。</li>
 * </ul>
 *
 * <p><b>关闭时 10% 概率爆炸</b>（平均每 10 次开关炸一次）：判定入口写在
 * {@link PrimitiveTerminalMenu#removed(Player)}，
 * 由 {@link #onMenuClosed(Player)} 做「只有玩家主动关闭才算」的过滤，
 * 实际效果（纯特效 + 击退，无真 Explosion）见 {@link PrimitiveTerminalUnstable}。
 */
public class PrimitiveTerminalBlockEntity extends AENetworkedBlockEntity
        implements ITerminalHost, IConfigurableObject, KeyTypeSelectionHost,
        appeng.helpers.IPatternTerminalMenuHost, appeng.helpers.IPatternTerminalLogicHost {

    /**
     * 主动关闭时的不稳定概率（<b>10%</b>，即平均每开关 10 次炸一次）。
     *
     * <p>初版定的 20%（约 5 次一次）实测过于频繁，调到 10%。
     * 改动此值必须同步 {@code TerminalExplosionGameTest} 里的断言区间，否则测试会变红。
     */
    public static final double UNSTABLE_CHANCE = 0.1D;

    /**
     * 闲置耗电：{@value} AE/tick。
     *
     * <p>与驱动器同理，不能是 0：全 0 耗电的网络在 AE2 眼里「无法确认有电」
     * （{@code EnergyService.onServerEndTick} 只在 {@code drainPerTick > 1e-4} 时按实际需求判电，
     * 否则只做 {@code extractAEPower(0.1, SIMULATE)} 探测），没有电源就判为未供能 ——
     * 终端会显示「设备供能不足」。由 {@code entropy_tech:primitive_generator}（5 AE/tick）供电。
     */
    public static final double IDLE_POWER_USAGE = 1.0D;

    private final IConfigManager config = IConfigManager.builder(this::saveChanges)
            .registerSetting(Settings.SORT_BY, SortOrder.NAME)
            .registerSetting(Settings.VIEW_MODE, ViewItems.ALL)
            .registerSetting(Settings.SORT_DIRECTION, SortDir.ASCENDING)
            .build();
    private final KeyTypeSelection keyTypeSelection = new KeyTypeSelection(this::saveChanges, keyType -> true);
    private boolean wasOnline = false;

    /**
     * 本终端的种类（由<b>方块</b>推导，见 {@link #resolveKind}）。
     *
     * <p>三种终端共用这一个方块实体类，差异只有「开哪个界面」。
     */
    private TerminalKind kind = TerminalKind.DEBUG;

    /**
     * 样板编码逻辑 —— 只有样板终端会用到。
     *
     * <p>AE2 的 {@code PatternEncodingTermMenu} 构造时会调 {@code host.getLogic()}，
     * 所以非样板终端也必须能返回一个（返回 {@code null} 会让菜单构造 NPE）。
     * 这里对三种终端都创建，代价只是几个空库存；换来的是「不必按种类分别建类」。
     */
    private final appeng.parts.encoding.PatternEncodingLogic encodingLogic =
            new appeng.parts.encoding.PatternEncodingLogic(this);

    /**
     * 合成网格（9 格）—— 只有「合成模拟终端」会用到。
     *
     * <p>AE2 的 {@code CraftingTermMenu} 构造时会做
     * {@code (ISegmentedInventory) host} 然后取 {@code INV_CRAFTING} 子库存；
     * {@code AEBaseBlockEntity.getSubInventory} 默认返回 null，菜单会立刻 NPE。
     * 因此这里必须自己提供这 9 格 —— 做法与 AE2 的 {@code CraftingTerminalPart}
     * 完全一致（一个 {@code AppEngInternalInventory(this, 9)}）。
     */
    // 用 AppEngInternalInventory(int size) 这个不带 host 的构造器：
    // 带 host 的版本要求 host 实现 InternalInventoryHost，而 AEBaseBlockEntity 并不实现它。
    // 不带 host 只是少了「变更时自动标记保存」的便利，我们在 saveAdditional 里手动落盘即可。
    private final appeng.util.inv.AppEngInternalInventory craftingGrid =
            new appeng.util.inv.AppEngInternalInventory(9);

    public PrimitiveTerminalBlockEntity(BlockEntityType<?> blockEntityType, BlockPos pos, BlockState blockState) {
        super(blockEntityType, pos, blockState);
        // 终端要占 1 个频道：网络必须真的把它接上，才谈得上「所在网络」。
        // 它不提供任何存储，所以不注册 IStorageProvider —— 纯粹从网格读库存。
        this.getMainNode().setFlags(GridFlags.REQUIRE_CHANNEL).setIdlePowerUsage(IDLE_POWER_USAGE);
        this.kind = resolveKind(blockState);
    }

    /**
     * 从方块推导终端种类。
     *
     * <p>用注册名反查（与 {@code PrimitiveDriveBlockEntity.resolveTier} 同一套做法）：
     * 方块实例在构造期可能还没完成注册绑定，读注册名最稳。
     */
    private static TerminalKind resolveKind(BlockState state) {
        var key = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
        TerminalKind k = TerminalKind.byId(key.getPath());
        return k != null ? k : TerminalKind.DEBUG;
    }

    /** 本终端的种类。 */
    public TerminalKind getKind() {
        return this.kind;
    }

    /**
     * 提供子库存：合成网格。
     *
     * <p>id 与 AE2 的 {@code CraftingTerminalPart.INV_CRAFTING} 一致；
     * 其余 id 交回父类（返回 null），这样不会意外暴露别的库存。
     */
    @Override
    public appeng.api.inventories.InternalInventory getSubInventory(net.minecraft.resources.ResourceLocation id) {
        if (id.equals(appeng.parts.reporting.CraftingTerminalPart.INV_CRAFTING)) {
            return this.craftingGrid;
        }
        return super.getSubInventory(id);
    }

    // ------------------------------------------------------------------ 样板编码宿主

    /**
     * {@link appeng.helpers.IPatternTerminalLogicHost} / {@code IPatternTerminalMenuHost}：
     * 给 AE2 的样板编码菜单提供逻辑对象。
     */
    @Override
    public appeng.parts.encoding.PatternEncodingLogic getLogic() {
        return this.encodingLogic;
    }

    /** {@link appeng.helpers.IPatternTerminalLogicHost}：逻辑变更后需要落盘。 */
    @Override
    public void markForSave() {
        this.saveChanges();
    }

    // ------------------------------------------------------------------ ITerminalHost

    @Override
    public MEStorage getInventory() {
        // 绝不可缓存：网格重建 / 机器进出网络后 MEStorage 会变。
        return new SupplierStorage(() -> {
            IGrid grid = this.getMainNode().getGrid();
            return grid != null ? grid.getStorageService().getInventory() : null;
        });
    }

    @Override
    public ILinkStatus getLinkStatus() {
        return ILinkStatus.ofManagedNode(this.getMainNode());
    }

    @Override
    public IConfigManager getConfigManager() {
        return this.config;
    }

    @Override
    public KeyTypeSelection getKeyTypeSelection() {
        return this.keyTypeSelection;
    }

    // ------------------------------------------------------------------ 现场诊断

    /**
     * 终端拒绝打开时，把该网络的真实数值写进日志。
     *
     * <p><b>为什么要有它</b>：玩家看到的是「缺少频道」四个字，但背后的可能原因有多个
     * （网络没电 / 设备超了频道名额 / 根本没连上 / 控制器未识别），从界面无法区分。
     * 把数值落到 {@code logs/latest.log} 后，一次复现就能定位，不必反复猜。
     *
     * <p>只在失败路径上调用，不影响正常游玩；每个玩家每次右键最多一条日志。
     */
    public void logOfflineDiagnostics(net.minecraft.world.entity.player.Player player) {
        IGrid grid = this.getMainNode().getGrid();
        StringBuilder sb = new StringBuilder("[entropy_tech] 终端无法打开 —— 现场诊断: ");
        sb.append("pos=").append(this.worldPosition).append(' ');
        sb.append("nodeCreated=").append(this.getMainNode().getNode() != null).append(' ');
        sb.append("node=").append(this.getMainNode().getNode()).append(' ');
        if (grid == null) {
            sb.append("grid=NULL（节点未入网：检查是否紧贴线缆/机器/控制器）");
        } else {
            int nodes = 0;
            for (IGridNode ignored : grid.getNodes()) {
                nodes++;
            }
            IGridNode node = this.getMainNode().getNode();
            sb.append("gridNodes=").append(nodes).append(' ');
            sb.append("controllerState=").append(grid.getPathingService().getControllerState()).append(' ');
            sb.append("channelMode=").append(grid.getPathingService().getChannelMode()).append(' ');
            sb.append("svcUsedChannels=").append(grid.getPathingService().getUsedChannels()).append(' ');
            sb.append("isNetworkPowered=").append(grid.getEnergyService().isNetworkPowered()).append(' ');
            sb.append("avgInjection=").append(grid.getEnergyService().getAvgPowerInjection()).append(' ');
            sb.append("avgUsage=").append(grid.getEnergyService().getAvgPowerUsage()).append(' ');
            if (node != null) {
                sb.append("thisUsed=").append(node.getUsedChannels()).append(' ');
                sb.append("thisMax=").append(node.getMaxChannels()).append(' ');
                sb.append("requireChannel=").append(node.hasFlag(GridFlags.REQUIRE_CHANNEL)).append(' ');
                sb.append("meetsChannel=").append(node.meetsChannelRequirements()).append(' ');
            }
            // 电力侧：这张网上到底有几台发电机、是否被压制（排查"没电"最直接的一步）。
            sb.append("storedPower=").append(grid.getEnergyService().getStoredPower()).append(' ');
            sb.append("maxStored=").append(grid.getEnergyService().getMaxStoredPower()).append(' ');
            int gens = 0;
            StringBuilder genDetail = new StringBuilder();
            for (Class<?> machineClass : grid.getMachineClasses()) {
                for (IGridNode gridNode : grid.getMachineNodes(machineClass)) {
                    var generator = gridNode.getService(appeng.api.networking.energy.IPassiveEnergyGenerator.class);
                    if (generator != null) {
                        gens++;
                        genDetail.append("[gen").append(gens)
                                 .append(" rate=").append(generator.getRate())
                                 .append(" suppressed=").append(generator.isSuppressed())
                                 .append(" owner=").append(gridNode.getOwner().getClass().getSimpleName())
                                 .append(']');
                    }
                }
            }
            sb.append("passiveGenerators=").append(gens).append(genDetail);
        }
        sb.append(" player=").append(player.getGameProfile().getName());
        com.maixr.entropytech.EntropyTech.LOGGER.warn(sb.toString());
    }

    // ------------------------------------------------------------------ 生命周期

    @Override
    public void onMainNodeStateChanged(IGridNodeListener.State reason) {
        boolean online = this.getMainNode().isOnline();
        if (this.wasOnline != online) {
            this.wasOnline = online;
            this.markForUpdate();
        }
    }

    @Override
    public void loadTag(CompoundTag data, Provider registries) {
        super.loadTag(data, registries);
        this.config.readFromNBT(data, registries);
        this.keyTypeSelection.readFromNBT(data, registries);
        // 方块状态在加载完成后才可靠，这里重算一次种类（读存档的实体可能来自旧版本）。
        this.kind = resolveKind(this.getBlockState());
        this.encodingLogic.readFromNBT(data, registries);
        this.craftingGrid.readFromNBT(data, "craftingGrid", registries);
    }

    @Override
    public void saveAdditional(CompoundTag data, Provider registries) {
        super.saveAdditional(data, registries);
        this.config.writeToNBT(data, registries);
        this.keyTypeSelection.writeToNBT(data);
        this.encodingLogic.writeToNBT(data, registries);
        this.craftingGrid.writeToNBT(data, "craftingGrid", registries);
    }

    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return AECableType.SMART;
    }

    // ------------------------------------------------------------------ 界面

    public void openMenu(Player player) {
        // 按种类打开对应界面：调试=纯存储，样板=AE2 样板编码终端，合成=AE2 合成终端。
        MenuOpener.open(menuType(), player, MenuLocators.forBlockEntity(this));
    }

    /**
     * 本终端种类对应的菜单类型。
     *
     * <h2>🔴 为什么样板/合成终端<b>直接用 AE2 自己的 MenuType</b>（而不是自建）</h2>
     * 这修的是用户实测的「终端界面里不能用 JEI 转移物品 / 编写样板」。
     *
     * <p>JEI 的配方转移处理器是按 <b>MenuType 常量</b>注册的。
     * 本整合包里的 {@code ae2jeiintegration} 就是这么做的：
     * <pre>
     *   // EncodePatternTransferHandler extends AbstractTransferHandler
     *   registry.addRecipeTransferHandler(
     *       new EncodePatternTransferHandler&lt;&gt;(PatternEncodingTermMenu.TYPE, ...));
     *   registry.addRecipeTransferHandler(
     *       new UseCraftingRecipeTransfer&lt;&gt;(CraftingTermMenu.TYPE, ...));
     * </pre>
     * 它注册的是 AE2 自己的 {@code TYPE}。我们自建 MenuType 后，
     * JEI 在转移时按类型查不到处理器 → <b>界面能开、功能正常，但无法从 JEI 拖入配方</b>，
     * 且没有任何报错。唯一可靠的做法就是<b>复用 AE2 的 MenuType</b>。
     *
     * <p><b>爆炸判定怎么挂</b>：不再靠自建菜单覆写 {@code removed()}，
     * 改由 {@code TerminalMenuCloseMixin} 织入 AE2 菜单的 {@code removed()}，
     * 判断宿主是不是本模组终端 —— 这样既保住了 JEI，也保住了 10% 爆炸。
     *
     * <p>调试终端（DEBUG）本就无 JEI 转移需求，且是我们自己的 MEStorageMenu，
     * 继续用自建类型即可。
     */
    public net.minecraft.world.inventory.MenuType<?> menuType() {
        return switch (this.kind) {
            case PATTERN -> appeng.menu.me.items.PatternEncodingTermMenu.TYPE;
            case CRAFTING -> appeng.menu.me.items.CraftingTermMenu.TYPE;
            case DEBUG -> PrimitiveTerminalMenu.TYPE;
        };
    }

    @Override
    public void returnToMainMenu(Player player, ISubMenu subMenu) {
        MenuOpener.returnTo(menuType(), player, MenuLocators.forBlockEntity(this));
    }

    @Override
    public ItemStack getMainMenuIcon() {
        return new ItemStack(this.getBlockState().getBlock());
    }

    /**
     * 玩家<b>主动关闭</b>界面时调用。
     *
     * <p><b>调用时机</b>：不再由 {@code removed(Player)} 直接调用 —— 那里只负责把判定
     * 排到下一 tick（见 {@link PrimitiveTerminalMenu#removed(Player)}）。
     * 走到这里时已经确认「关掉之后玩家手上没有别的容器」且「关闭前仍在有效范围内」，
     * 也就是真正的主动关闭。
     *
     * <p>下面再逐条排除掉「不算主动关闭」的情形；全部通过后按
     * {@link #UNSTABLE_CHANCE} 的概率触发无害特效爆炸（{@link PrimitiveTerminalUnstable}）：
     * <ul>
     *   <li>玩家已掉线（hasDisconnected）→ 不算；</li>
     *   <li>服务器正在关停 / 已停止 → 不算；</li>
     *   <li>玩家已死亡或实体已移除 → 不算；</li>
     *   <li>玩家已不在当前维度（切维度）→ 不算；</li>
     *   <li>方块本身已经不存在 → 不算。</li>
     * </ul>
     */
    void onMenuClosed(Player player) {
        if (this.level == null || this.level.isClientSide()) {
            return;
        }
        if (!(this.level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        // —— 以下逐条排除，保证只有「玩家主动关闭」才算 ——
        // 掉线：PlayerList.remove → Player.remove → doCloseContainer 也会走到 removed()，
        // 但那是断线，不是玩家主动关界面。
        if (serverPlayer.hasDisconnected()) {
            return;
        }
        // 关服：stopServer → playerList.removeAll → connection.disconnect → 同一路径。
        MinecraftServer server = serverPlayer.getServer();
        if (server == null || server.isShutdown() || !server.isRunning()) {
            return;
        }
        // 死亡：客户端弹死亡界面时会把容器一并关掉，ServerPlayer 此时已经死了。
        if (!serverPlayer.isAlive() || serverPlayer.isRemoved()) {
            return;
        }
        // 切维度：changeDimension 里 isChangingDimension 先置 true，
        // 随后 removePlayerImmediately → Player.remove → doCloseContainer 触发 removed()。
        if (serverPlayer.isChangingDimension()) {
            return;
        }
        // 最后再核对一次：方块必须还在玩家当前所在维度、且玩家仍在有效范围内。
        if (serverPlayer.serverLevel() != serverLevel) {
            return;
        }
        if (this.isRemoved()) {
            return;
        }
        if (!(serverLevel.getBlockState(this.worldPosition).getBlock() instanceof PrimitiveTerminalBlock)) {
            return;
        }
        // 三种终端共用同一个方块类，所以上面这条已经覆盖全部；保留以便将来拆分时兜底。
        if (serverLevel.getRandom().nextDouble() >= UNSTABLE_CHANCE) {
            return;
        }
        PrimitiveTerminalUnstable.detonate(serverLevel, this.worldPosition, serverPlayer);
    }

    /**
     * 原始人调试终端在关闭时「不稳定」的观测点，供调试 / 测试读取。
     *
     * @return 终端当前所在位置；方块实体已经脱离世界时为 null。
     */
    @Nullable
    static PrimitiveTerminalBlockEntity at(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof PrimitiveTerminalBlockEntity terminal ? terminal : null;
    }
}
