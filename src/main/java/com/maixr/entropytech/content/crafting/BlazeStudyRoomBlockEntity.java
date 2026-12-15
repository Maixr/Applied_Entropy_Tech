package com.maixr.entropytech.content.crafting;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;

import appeng.api.config.Actionable;
import appeng.api.config.CpuSelectionMode;
import appeng.api.networking.GridFlags;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.IManagedGridNode;
import appeng.api.networking.IInWorldGridNodeHost;
import appeng.api.networking.crafting.CraftingJobStatus;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.crafting.ICraftingService;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.me.helpers.MachineSource;
import appeng.menu.me.crafting.CraftingStatus;

import com.moakiee.thunderbolt.api.crafting.cpu.ExtendedCraftingCpuCluster;
import com.moakiee.thunderbolt.api.crafting.cpu.ExtendedCraftingCpuClusterProvider;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 烈焰人自习室方块实体：<b>既是 Create 的烈焰人燃烧室，也是一台真正的 AE2 合成 CPU</b>。
 *
 * <h2>它为什么长这样</h2>
 * <ul>
 *   <li>继承 {@link BlazeBurnerBlockEntity} —— 加热档位、燃料、小火人渲染、{@code HEAT_LEVEL}
 *       方块状态全部沿用 Create，一个字都不重写。</li>
 *   <li>因此它<b>不能</b>继承 AE2 的 {@code AEBaseBlockEntity}，网格节点必须自己建：
 *       实现 {@link IInWorldGridNodeHost}（世界内节点）+ {@link IActionHost}（机器动作源），
 *       节点用 {@link GridHelper#createManagedNode} 手工管理。</li>
 *   <li><b>不参与多方块、不继承 {@code CraftingBlockEntity}</b>：它自己就是一台 CPU。
 *       挂上 thunderbolt 的 {@link ExtendedCraftingCpuClusterProvider} 扩展点后，
 *       thunderbolt 的 {@code CraftingService} mixin 会把它纳入
 *       {@code ICraftingService.getCpus()} 并把 {@code submitJob} 路由过来。</li>
 * </ul>
 *
 * <h2>节点生命周期（本类最容易出错的地方）</h2>
 * <pre>
 *   构造：createManagedNode + setInWorldNode + REQUIRE_CHANNEL（占 1 频道）
 *   首 tick（服务端）：mainNode.create(level, pos) —— ManagedGridNode.create 只能调一次
 *   区块卸载：invalidate() → mainNode.destroy()
 *   方块被拆：remove() → 取消任务并把残余退回网络（网络没了才掉物品实体）
 *   存档：write(..., clientPacket=false) 里 saveToNBT + 任务 NBT
 * </pre>
 *
 * <p><b>为什么不实现 {@code IGridConnectedBlockEntity}</b>：那个接口要求
 * {@code getMainNode()} 有一堆 AE 方块实体专用约定（onReady / scheduleInit 等），
 * 我们是 Create 的 SmartBlockEntity，生命周期完全不同；只实现
 * {@link IInWorldGridNodeHost} + {@link IActionHost} 已经足够让 AE2 的寻路/存储/合成看到它
 * （能力 {@code AECapabilities.IN_WORLD_GRID_NODE_HOST} 在 {@code EntropyTech#registerCapabilities} 里登记）。
 */
public class BlazeStudyRoomBlockEntity extends BlazeBurnerBlockEntity
        implements IInWorldGridNodeHost, IActionHost,
        ExtendedCraftingCpuCluster, ExtendedCraftingCpuClusterProvider {

    /** 「已完成」提示在 Jade 上保留多久（tick）。 */
    public static final int FINISHED_HINT_TICKS = 100;

    private static final IGridNodeListener<BlazeStudyRoomBlockEntity> NODE_LISTENER =
            new IGridNodeListener<>() {
                @Override
                public void onSaveChanges(BlazeStudyRoomBlockEntity owner, IGridNode node) {
                    owner.setChanged();
                }

                @Override
                public void onStateChanged(BlazeStudyRoomBlockEntity owner, IGridNode node, IGridNodeListener.State state) {
                    owner.setChanged();
                }
            };

    /**
     * 主节点。{@code setInWorldNode(true)} 让它出现在世界内（相邻方块 / 线缆能连上），
     * {@code REQUIRE_CHANNEL} 让它占用 1 个频道（没有频道就不上线，符合「设备」语义）。
     *
     * <p><b>刻意做成可重建的</b>：{@code ManagedGridNode.create()} 把内部的 initData 置空，
     * 对同一个实例<b>第二次调用会抛 IllegalStateException</b>。而区块卸载会 destroy 节点，
     * 若这里用 final 字段，节点就永远建不回来了。所以先置 null，需要时用
     * {@link #nodeObject()} 重建一个新实例。
     */
    @Nullable
    private IManagedGridNode mainNode;
    /** 当前 {@link #mainNode} 是否已经 create 过。 */
    private boolean nodeCreated;

    private final StudyRoomCraftingLogic logic = new StudyRoomCraftingLogic(this);
    private final IActionSource actionSource = new MachineSource(this);

    private long finishedAtTick = Long.MIN_VALUE;

    /** 客户端同步间隔（tick）：1 秒一次，够 Jade 显示「变化」，又不至于刷包。 */
    public static final int CLIENT_SYNC_INTERVAL = 20;
    /** 客户端同步用的 NBT 键（{@code clientPacket=true} 那一份）。 */
    public static final String NBT_CLIENT_STATE = "ClientState";
    public static final String NBT_CLIENT_REMAINING = "ClientRemaining";

    /**
     * 客户端上的两个显示字段：服务端每秒（{@link #CLIENT_SYNC_INTERVAL}）比对「状态 + 剩余时间」，
     * 变了就 {@code sendData()} 推一份小 NBT 给追踪该方块的玩家。
     *
     * <p><b>为什么要自己同步一份</b>：Jade 的两行本来是走它自己的 server data 通道
     * （客户端请求 → 服务端 {@code appendServerData} → 回包）。那条通道一旦没数据，
     * 客户端就只能整块不显示，而且玩家看不出原因。自己同步一份之后，Jade 的客户端那一半
     * 可以退回到读方块实体，显示与「会不会变」都不再依赖 Jade 的传输层。
     */
    private BlazeStudyRoomBlockEntity.CpuState clientState = BlazeStudyRoomBlockEntity.CpuState.IDLE;
    private long clientRemainingSeconds = -1L;
    /** 上次推给客户端的签名（状态|剩余秒），用来把重复的包掐掉。 */
    private String lastSyncedSignature = "";

    public BlazeStudyRoomBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    // ==================================================================
    // ==== 加热档位 → 存储 / 并行（实时从方块状态读，不做缓存）====
    // ==================================================================

    /** 当前加热档位对应的合成存储（普通 256B / 加热 1024B / 超级 4096B）。 */
    public long storageBytes() {
        BlazeBurnerBlock.HeatLevel heat = getHeatLevelFromBlock();
        if (heat == BlazeBurnerBlock.HeatLevel.KINDLED) {
            return 1024L;
        }
        if (heat == BlazeBurnerBlock.HeatLevel.SEETHING) {
            return 4096L;
        }
        return 256L;
    }

    /** 当前加热档位对应的并行数（普通 0 / 加热 2 / 超级 4）。 */
    public int parallel() {
        BlazeBurnerBlock.HeatLevel heat = getHeatLevelFromBlock();
        if (heat == BlazeBurnerBlock.HeatLevel.KINDLED) {
            return 2;
        }
        if (heat == BlazeBurnerBlock.HeatLevel.SEETHING) {
            return 4;
        }
        return 0;
    }

    // ==================================================================
    // ==== 节点 / 动作源 ====
    // ==================================================================

    @Nullable
    @Override
    public IGridNode getGridNode(Direction dir) {
        return this.mainNode == null ? null : this.mainNode.getNode();
    }

    @Nullable
    @Override
    public IGridNode getActionableNode() {
        return this.mainNode == null ? null : this.mainNode.getNode();
    }

    /** 建/取节点管理器实例（不一定已经 create 进网络）。 */
    private IManagedGridNode nodeObject() {
        if (this.mainNode == null) {
            this.mainNode = GridHelper.<BlazeStudyRoomBlockEntity>createManagedNode(this, NODE_LISTENER)
                    .setInWorldNode(true)
                    .setFlags(GridFlags.REQUIRE_CHANNEL)
                    .setTagName("studyroom")
                    .setExposedOnSides(EnumSet.allOf(Direction.class));
            this.nodeCreated = false;
        }
        return this.mainNode;
    }

    /** 仅供测试/调试查询；正常路径不要用它建节点。 */
    public IManagedGridNode getMainNode() {
        return nodeObject();
    }

    @Nullable
    public IGrid getGrid() {
        IGridNode node = getGridNode(null);
        return node == null ? null : node.getGrid();
    }

    public IActionSource actionSource() {
        return this.actionSource;
    }

    /**
     * 建节点。<b>只建一次</b>：{@code ManagedGridNode.create} 会把 initData 置空，
     * 第二次调用会抛 IllegalStateException；客户端不建（AE2 的 Grid 只在服务端存在）。
     */
    private void ensureGridNode() {
        if (this.nodeCreated) {
            return;
        }
        Level level = this.getLevel();
        if (level == null || level.isClientSide()) {
            return;
        }
        IManagedGridNode node = nodeObject();
        this.nodeCreated = true;
        node.create(level, this.getBlockPos());
    }

    /**
     * 0.16.4：燃烧时（heat != NONE）把 Create 燃烧室的黑烟换成音符粒子，未点燃时保持原样。
     *
     * <p>{@code spawnParticles} 是 Create 里唯一产生黑烟的地方（LARGE_SMOKE），在它上面做分支
     * 比事后去筛粒子稳：不调用 super 就等于这一 tick 不冒烟。
     */
    /** 客户端音符粒子：每颗的消失时刻（game time），用来卡「同时最多 6 颗」。 */
    private final java.util.ArrayList<Long> noteParticleExpiry = new java.util.ArrayList<>();

    /** 音符粒子存活估计（tick）。Jade/渲染都不读它，纯客户端观感参数。 */
    private static final int NOTE_LIFETIME_TICKS = 30;

    /** 同时存在的音符上限（用户 2026-11-16：随档位变多，但最多 6 个）。 */
    private static final int NOTE_MAX = 6;

    /**
     * 0.16.5：燃烧时把黑烟换成音符，<b>同时存在的音符最多 6 颗</b>，并按档位分级：
     * 余烬 1 / 熄灭中 2 / 加热 4 / 超级加热 6。
     *
     * <p>为什么要自己记账：{@code addParticle} 只是往客户端粒子表里塞，塞多了就会糊成一团。
     * 这里用「消失时刻」估算在册数量，到上限就先不生成；未点燃时仍然完全交给父类（原版黑烟）。
     */
    @Override
    protected void spawnParticles(com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel heat, double offset) {
        Level level = getLevel();
        if (level == null || !level.isClientSide()) {
            super.spawnParticles(heat, offset);
            return;
        }

        long now = level.getGameTime();
        this.noteParticleExpiry.removeIf(expiry -> expiry <= now);

        int wanted = switch (heat) {
            case NONE -> -1;
            case SMOULDERING -> 1;
            case FADING -> 2;
            case KINDLED -> 4;
            case SEETHING -> NOTE_MAX;
        };
        if (wanted < 0) {
            super.spawnParticles(heat, offset);
            return;
        }
        if (this.noteParticleExpiry.size() >= Math.min(wanted, NOTE_MAX)) {
            return;
        }

        var random = level.getRandom();
        level.addParticle(net.minecraft.core.particles.ParticleTypes.NOTE,
                worldPosition.getX() + 0.5 + random.nextGaussian() * 0.18,
                worldPosition.getY() + 1.1 + random.nextDouble() * 0.15,
                worldPosition.getZ() + 0.5 + random.nextGaussian() * 0.18,
                random.nextDouble() * 2.0, 0.0, 0.0);
        this.noteParticleExpiry.add(now + NOTE_LIFETIME_TICKS);
    }
    @Override
    public void tick() {
        super.tick();
        ensureGridNode();
        syncClientState();
    }

    /**
     * 服务端每秒检查一次：状态 / 剩余时间有变化就 {@code sendData()}。
     *
     * <p>{@code sendData()} 内部是 {@code ServerLevel.getChunkSource().blockChanged(pos)}，
     * 由区块自己发给追踪这个位置的所有玩家（没人看时不发），所以按秒调用代价可接受。
     */
    private void syncClientState() {
        Level level = this.getLevel();
        if (level == null || level.isClientSide()) {
            return;
        }
        if (level.getGameTime() % CLIENT_SYNC_INTERVAL != 0L) {
            return;
        }
        String signature = cpuState().id() + '|' + estimatedRemainingSeconds();
        if (signature.equals(this.lastSyncedSignature)) {
            return;
        }
        this.lastSyncedSignature = signature;
        // 0.16.3：用 sendBlockUpdated（会带方块实体 update tag）而不是 blockChanged ——
        // 后者只通知方块状态变化，方块实体里的 ClientState/ClientRemaining 到不了客户端。
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            serverLevel.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(),
                    net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public void invalidate() {
        if (this.mainNode != null) {
            this.mainNode.destroy();
            this.mainNode = null;
        }
        this.nodeCreated = false;
        super.invalidate();
    }

    @Override
    public void remove() {
        Level level = this.getLevel();
        this.logic.onHostRemoved(level, true);
        super.remove();
    }

    // ==================================================================
    // ==== 持久化 ====
    // ==================================================================

    @Override
    public void write(CompoundTag tag, Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (clientPacket) {
            // 客户端那一份只带 Jade 要显示的两个数（方块实体自己持有，不依赖 Jade 的 server data）
            tag.putString(NBT_CLIENT_STATE, cpuState().id());
            tag.putLong(NBT_CLIENT_REMAINING, estimatedRemainingSeconds());
            return;
        }
        nodeObject().saveToNBT(tag);
        this.logic.writeToNBT(tag, registries);
    }

    @Override
    protected void read(CompoundTag tag, Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        if (clientPacket) {
            // 客户端只读自己那份显示字段；合成引擎的状态全在服务端，客户端不碰
            this.clientState = CpuState.byId(tag.getString(NBT_CLIENT_STATE));
            this.clientRemainingSeconds = tag.contains(NBT_CLIENT_REMAINING) ? tag.getLong(NBT_CLIENT_REMAINING) : -1L;
            return;
        }
        nodeObject().loadFromNBT(tag);
        this.logic.readFromNBT(tag, registries);
    }

    // ==================================================================
    // ==== ExtendedCraftingCpuClusterProvider ====
    // ==================================================================

    @Override
    public ExtendedCraftingCpuCluster getExtendedCraftingCpuCluster() {
        return this;
    }

    // ==================================================================
    // ==== ExtendedCraftingCpuCluster / ICraftingCPU ====
    // ==================================================================

    @Override
    public boolean isActive() {
        return this.mainNode != null && this.mainNode.isActive();
    }

    @Override
    public boolean isBusy() {
        return this.logic.hasJob();
    }

    @Nullable
    @Override
    public CraftingJobStatus getJobStatus() {
        return this.logic.getJobStatus();
    }

    /**
     * 合成状态界面（AE2 的 {@code CraftingStatusScreen}）要的逐物品明细。
     *
     * <p>给 {@code CraftingCPUMenuStudyRoomMixin} 用：那一边在 {@code CraftingCPUMenu.setCPU}
     * 认出「这台 CPU 是我们」之后，把本方法的结果打成 {@code CraftingStatusPacket} 推给客户端。
     * 放在方块实体上而不是直接写进 mixin，是为了让 GameTest 能直接断言明细内容
     * （界面本身没法在专用服务端上自动化验证）。
     */
    public CraftingStatus buildCraftingStatus() {
        return this.logic.buildStatus();
    }

    /**
     * 空闲时内部还压着料（网络存不下）—— 对应 AE2 {@code CraftingCpuLogic#isCantStoreItems()}。
     * 界面上它是标题后面那行红字「无法存储物品」。
     */
    public boolean isCantStoreItems() {
        return this.logic.isCantStoreItems();
    }

    /** 任务是否被「挂起」（界面上的暂停/继续按钮）。 */
    public boolean isJobSuspended() {
        return this.logic.isJobSuspended();
    }

    /** 暂停/继续本任务（界面按钮走这里；与 AE2 的 {@code toggleScheduling} 同义）。 */
    public void setJobSuspended(boolean suspended) {
        this.logic.setJobSuspended(suspended);
    }

    @Override
    public void cancelJob() {
        this.logic.cancel();
    }

    @Override
    public long getAvailableStorage() {
        return Math.max(0L, storageBytes() - this.logic.getReservedBytes());
    }

    @Override
    public int getCoProcessors() {
        return parallel();
    }

    @Override
    public Component getName() {
        return this.getBlockState().getBlock().getName();
    }

    @Override
    public CpuSelectionMode getSelectionMode() {
        return CpuSelectionMode.ANY;
    }

    @Override
    public Collection<? extends ICraftingCPU> getActiveCpus() {
        return this.logic.hasJob() ? List.of(this) : List.of();
    }

    @Override
    public long tickCraftingLogic(IEnergyService energyService, ICraftingService craftingService) {
        return this.logic.tick(energyService, craftingService);
    }

    @Override
    public void addWaitingKeys(Set<AEKey> waitingKeys) {
        this.logic.addWaitingKeys(waitingKeys);
    }

    @Override
    public long insert(AEKey what, long amount, Actionable mode) {
        return this.logic.insert(what, amount, mode);
    }

    @Override
    public long getRequestedAmount(AEKey what) {
        return this.logic.getWaitingFor(what);
    }

    @Override
    public ICraftingSubmitResult submitJob(IGrid grid, ICraftingPlan plan, IActionSource src,
            @Nullable ICraftingRequester requester) {
        return this.logic.trySubmitJob(grid, plan, src, requester);
    }

    @Override
    public void prepareForCraftingService() {
        this.logic.prepareForCraftingService();
    }

    @Override
    public void restoreCraftingLinks(java.util.function.Consumer<ICraftingLink> consumer) {
        ICraftingLink link = this.logic.getLink();
        if (link != null) {
            consumer.accept(link);
        }
    }

    // ==================================================================
    // ==== 给 Jade / 外部查询用 ====
    // ==================================================================

    /** 任务刚刚完成 —— Jade 上显示「已完成」{@link #FINISHED_HINT_TICKS} tick。 */
    public void onJobFinished() {
        Level level = this.getLevel();
        this.finishedAtTick = level == null ? Long.MIN_VALUE : level.getGameTime();
    }

    public boolean isJobFinishedRecently() {
        Level level = this.getLevel();
        if (level == null || this.finishedAtTick == Long.MIN_VALUE) {
            return false;
        }
        long since = level.getGameTime() - this.finishedAtTick;
        return since >= 0L && since < FINISHED_HINT_TICKS;
    }

    /** 剩余时间估算（秒）；没有任务时返回 -1（Jade 显示 {@code --}）。 */
    public long estimatedRemainingSeconds() {
        return this.logic.estimatedRemainingSeconds();
    }

    /**
     * 秒 → {@code mm:ss}（Jade 第二行；超过 99 分钟按 99:59 封顶，避免把提示框拉宽）。
     *
     * <p>放在方块实体里而不是 Jade 插件里：一是客户端提示与调试/测试共用同一份格式化，
     * 二是 GameTest（服务端）可以断言它，不必让测试类去链接 Jade 的 API 类。
     */
    public static String formatMmSs(long seconds) {
        long clamped = Math.max(0L, Math.min(seconds, 99L * 60L + 59L));
        return String.format(java.util.Locale.ROOT, "%02d:%02d", clamped / 60L, clamped % 60L);
    }

    /** 「计算状态」的枚举式取值，Jade 与调试都用这一个方法，避免两处口径不一致。 */
    public CpuState cpuState() {
        if (this.logic.hasJob()) {
            return CpuState.RUNNING;
        }
        return isJobFinishedRecently() ? CpuState.FINISHED : CpuState.IDLE;
    }

    /**
     * 「显示用」的计算状态：服务端直接算，客户端读自己同步下来的那份。
     *
     * <p>给 Jade 的客户端组件用 —— 它在客户端执行，拿不到 {@code logic}（合成引擎只在服务端跑）。
     */
    public CpuState displayCpuState() {
        Level level = this.getLevel();
        if (level != null && level.isClientSide()) {
            return this.clientState;
        }
        return cpuState();
    }

    /** 「显示用」的剩余时间（秒），-1 = 没有任务。客户端读同步值。 */
    public long displayRemainingSeconds() {
        Level level = this.getLevel();
        if (level != null && level.isClientSide()) {
            return this.clientRemainingSeconds;
        }
        return estimatedRemainingSeconds();
    }

    /** 计算状态（Jade 第一行的取值来源）。 */
    public enum CpuState {
        IDLE("idle"),
        RUNNING("running"),
        FINISHED("finished");

        private final String id;

        CpuState(String id) {
            this.id = id;
        }

        public String id() {
            return this.id;
        }

        public static CpuState byId(String id) {
            for (CpuState state : values()) {
                if (state.id.equals(id)) {
                    return state;
                }
            }
            return IDLE;
        }
    }
}
