package com.maixr.entropytech.content.crafting;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.maixr.entropytech.EntropyTech;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.CraftingJobStatus;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.crafting.ICraftingService;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;

import appeng.crafting.CraftingLink;
import appeng.crafting.execution.CraftingCpuHelper;
import appeng.crafting.execution.CraftingSubmitResult;
import appeng.crafting.inv.ListCraftingInventory;
import appeng.hooks.ticking.TickHandler;
import appeng.me.service.CraftingService;
import appeng.menu.me.crafting.CraftingStatus;
import appeng.menu.me.crafting.CraftingStatusEntry;

import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 烈焰人自习室的合成执行引擎 —— <b>一份不依赖 {@code CraftingCPUCluster} 的 CraftingCpuLogic</b>。
 *
 * <h2>为什么必须自己写（不是「想自己写」）</h2>
 * AE2 的 {@code appeng.crafting.execution.CraftingCpuLogic} 构造器签名是
 * {@code CraftingCpuLogic(CraftingCPUCluster cluster)}（已用反编译源码确认），
 * 而 {@code CraftingCPUCluster} 只能由 {@code appeng.blockentity.crafting.CraftingBlockEntity}
 * 这一类方块成簇产生；我们的方块实体必须继承 Create 的 {@code BlazeBurnerBlockEntity}
 * （加热档位 / 燃料 / 小火人渲染全来自它），不可能同时是 {@code CraftingBlockEntity}。
 *
 * <p>因此这里把 {@code CraftingCpuLogic} 的<b>执行流程</b>照抄一遍，只把
 * 「簇」这个宿主换成 {@link BlazeStudyRoomBlockEntity}。
 * 所有重活仍然复用 AE2 的公开工具：
 * <ul>
 *   <li>{@link CraftingCpuHelper#tryExtractInitialItems} —— 从网络抽齐开工材料；</li>
 *   <li>{@link CraftingCpuHelper#extractPatternInputs} / {@link CraftingCpuHelper#reinjectPatternInputs}
 *       —— 按样板取/退输入；</li>
 *   <li>{@link CraftingCpuHelper#calculatePatternPower} —— 每次推样板的 AE 消耗；</li>
 *   <li>{@link CraftingLink} + {@code CraftingService.addLink} —— 任务链接与「取消」联动；</li>
 *   <li>{@link ListCraftingInventory} —— CPU 内部库存 / 等待表。</li>
 * </ul>
 *
 * <h2>任务生命周期</h2>
 * <pre>
 *   终端下单 → CraftingService.submitJob(target=自习室) → thunderbolt 路由到
 *   ExtendedCraftingCpuCluster.submitJob → 本类 trySubmitJob
 *     ├─ 校验：已忙 / 未上线 / 存储不足 → CPU_BUSY / CPU_OFFLINE / CPU_TOO_SMALL
 *     ├─ 从网络把 plan.usedItems() 抽进 inventory（缺料则整体退回并报 MISSING_INGREDIENT）
 *     └─ 建 CraftingLink（requester==null 时 standalone，玩家下单就是这种）
 *   每 tick（由 thunderbolt 的 CraftingService mixin 调 tickCraftingLogic）：
 *     ├─ 有任务且 link 被取消 → cancel()
 *     ├─ 否则按 (并行数+1) 的预算把样板 push 给 ICraftingProvider，
 *     │  同时把这些样板的预期产出登记进 waitingFor
 *     └─ 产出由 CraftingService.insertIntoCpus 送回 insert()：
 *         · 是最终产物 → 走 link 交给请求方（standalone 时交给网络存储）
 *         · 是中间产物 → 进 inventory，供后续样板使用
 *   最终产物交完 → finishJob(true)：markDone + 剩余物退回网络
 * </pre>
 *
 * <p><b>未验证项</b>（诚实标注，见 {@code docs/TODO.md}）：
 * <ol>
 *   <li>「剩余时间」为估算值（按剩余样板数 ÷ 每 tick 可推样板数）；外部机器（样板供应器
 *       推给机器、机器慢慢做）会让估算偏乐观。</li>
 *   <li>任务持久化只覆盖「区块卸载 / 存档重载」，未覆盖「CPU 方块被拆」时的中间产物掉落
 *       完整性（会尽量退回网络，网络不可用时才掉落物品实体）。</li>
 * </ol>
 */
public final class StudyRoomCraftingLogic {

    /** 任务 NBT 根键。 */
    private static final String NBT_JOB = "studyroom_job";

    private final BlazeStudyRoomBlockEntity host;

    /** 已从网络抽出、等待被样板消耗的物品。 */
    private final ListCraftingInventory inventory;
    /** 已推样板、等待回流的产物（含容器残留物）。 */
    private final ListCraftingInventory waitingFor;
    /** 待执行样板 → 剩余次数。用 LinkedHashMap 保证遍历顺序稳定（便于复现问题）。 */
    private final Map<IPatternDetails, Long> tasks = new LinkedHashMap<>();

    @Nullable
    private CraftingLink link;
    @Nullable
    private GenericStack finalOutput;
    private long remainingAmount;
    /** 本任务预计要交付的总件数（用于进度百分比）。 */
    private long totalItems;
    /** 已回流件数。 */
    private long doneItems;
    /** 本任务占用的存储字节（提交时按 plan.bytes() 预留）。 */
    private long reservedBytes;
    private long startNanos;
    private long frozenElapsedNanos;
    /** 任务开始时的「总预计秒数」，用于让剩余时间每秒真的倒数（0.16.3 修「定住」）。 */
    private long estimatedTotalSeconds = -1L;
    /** 上一次「等待表有变化」的 tick，供 thunderbolt 判断要不要刷新终端。 */
    private long lastModifiedTick = Long.MIN_VALUE;
    private boolean suspended;
    /** 世界尚未加载时暂存的 NBT（样板解码需要 Level，放到 tick 里做）。 */
    @Nullable
    private CompoundTag pendingJobTag;

    public StudyRoomCraftingLogic(BlazeStudyRoomBlockEntity host) {
        this.host = host;
        this.inventory = new ListCraftingInventory(this::markModified);
        this.waitingFor = new ListCraftingInventory(this::markModified);
    }

    private void markModified(AEKey what) {
        this.lastModifiedTick = TickHandler.instance().getCurrentTick();
        this.host.setChanged();
    }

    // ==================================================================
    // ==== 查询 ====
    // ==================================================================

    public boolean hasJob() {
        return this.finalOutput != null;
    }

    public long getReservedBytes() {
        return this.hasJob() ? this.reservedBytes : 0L;
    }

    public boolean isJobSuspended() {
        return this.hasJob() && this.suspended;
    }

    public void setJobSuspended(boolean suspended) {
        if (this.hasJob()) {
            this.suspended = suspended;
        }
    }

    public long getLastModifiedTick() {
        return this.lastModifiedTick;
    }

    public boolean isCantStoreItems() {
        return !this.hasJob() && !this.inventory.list.isEmpty();
    }

    @Nullable
    public CraftingJobStatus getJobStatus() {
        if (this.finalOutput == null) {
            return null;
        }
        long total = Math.max(this.totalItems, this.doneItems);
        long progress = Math.min(this.doneItems, total);
        return new CraftingJobStatus(this.finalOutput, total, progress, elapsedNanos());
    }

    /**
     * 「剩余时间」估算（秒）。没有任务时返回 {@code -1}（Jade 显示 {@code --}）。
     *
     * <p>口径：剩余样板次数 ÷ 每 tick 能推的样板数（{@code 并行数 + 1}）÷ 20。
     * <b>这是估算</b>：样板供应器推给外部机器、机器加工耗时都会让它偏乐观。
     */
    public long estimatedRemainingSeconds() {
        if (this.finalOutput == null) {
            return -1L;
        }
        resolvePendingJob();

        // 0.16.3：先算「剩余样板 ÷ 并行」这个瞬时值（只在样板被消化时才会跳变）。
        long remainingPatterns = 0L;
        for (long v : this.tasks.values()) {
            if (v > 0) {
                remainingPatterns += v;
            }
        }
        long raw;
        if (remainingPatterns <= 0L) {
            raw = 0L;
        } else {
            int perTick = Math.max(1, this.host.getCoProcessors() + 1);
            long ticks = (remainingPatterns + perTick - 1L) / perTick;
            raw = (ticks + 19L) / 20L;
        }

        // 再从「总预计 - 已经过」算一个倒数值，两者取大：
        // 这样单样板任务也能看到 3→2→1→0 的变化（原来这里恒为 0，Jade 看着像"定住"）。
        if (this.estimatedTotalSeconds < 0L) {
            this.estimatedTotalSeconds = raw;
        }
        long elapsedSeconds = elapsedNanos() / 1_000_000_000L;
        long countingDown = Math.max(0L, this.estimatedTotalSeconds - elapsedSeconds);
        return Math.max(raw, countingDown);
    }

    private long elapsedNanos() {
        if (this.finalOutput == null || this.startNanos == 0L) {
            return this.frozenElapsedNanos;
        }
        return Math.max(0L, System.nanoTime() - this.startNanos);
    }

    // ==================================================================
    // ==== 合成状态界面要的数据（逐物品「已存 / 进行中 / 待处理」）====
    // ==================================================================

    /**
     * 合成状态界面（AE2 的 {@code CraftingStatusScreen}）要的完整状态。
     *
     * <p>没有任务时返回 {@link CraftingStatus#EMPTY} —— 与 AE2 原版 CPU
     * 在空闲时发给客户端的那一份完全一致（空明细 + 进度 0），界面会把列表清空、取消按钮变灰。
     *
     * <p><b>为什么必须自己造这一份</b>：界面的明细来自服务端推的
     * {@code CraftingStatusPacket}，而 AE2 只在 {@code CraftingCPUMenu} 持有
     * {@code CraftingCPUCluster} 时才会推；我们这台 CPU 不是那个类型，所以原本
     * 界面拿到的是 {@code CraftingStatus.EMPTY}（只有总进度、没有逐物品列表）。
     * 数值口径全部对齐 AE2 的 {@code CraftingStatus.create(...)}：
     * <ul>
     *   <li>{@code elapsedTime} = 已用纳秒（界面的 ETA = elapsed / 已完成 × 剩余）；</li>
     *   <li>{@code startItemCount} = 任务预计总件数，{@code remainingItemCount} = 剩余件数；</li>
     *   <li>{@code entries} = {@link #buildStatusEntries()}。</li>
     * </ul>
     */
    public CraftingStatus buildStatus() {
        if (this.finalOutput == null) {
            return CraftingStatus.EMPTY;
        }
        long start = Math.max(this.totalItems, this.doneItems);
        long remaining = Math.max(0L, start - this.doneItems);
        return new CraftingStatus(true, elapsedNanos(), remaining, start, buildStatusEntries(),
                this.suspended);
    }

    /**
     * 逐物品明细：每个 {@link AEKey} 的 <b>已存 / 进行中 / 待处理</b> 三列。
     *
     * <p>口径与 AE2 {@code CraftingCpuLogic} 的三个同名查询一一对应
     * （界面上的三行 tooltip 分别是「从存储提取 / 合成中 / 计划中」）：
     * <ul>
     *   <li><b>已存 stored</b> —— {@link #inventory}：已从网络抽出、等着被样板消耗的料；</li>
     *   <li><b>进行中 active</b> —— {@link #waitingFor}：样板已推给机器、等着回流的产物
     *       （含提交时计划里「已存在、直接交付」的 emittedItems）；</li>
     *   <li><b>待处理 pending</b> —— 还没推出去的样板次数 × 每个产出，即
     *       {@code CraftingCpuLogic#getPendingOutputs} 的口径（该处同样不乘 amountPerUnit）。</li>
     * </ul>
     *
     * <p>三列全为 0 的条目会被丢掉（与 AE2 客户端 {@code isDeleted()} 的语义一致），
     * 这样「料已被吃掉」的物品不会留在列表里显示 0/0/0。
     *
     * <p>serial 直接用下标：本实现每次推的都是 {@code fullStatus=true} 的全量状态，
     * 客户端 {@code postUpdate} 在全量时会丢弃旧表重建，serial 不需要跨包稳定。
     */
    public List<CraftingStatusEntry> buildStatusEntries() {
        if (this.finalOutput == null) {
            return List.of();
        }
        Map<AEKey, long[]> byKey = new LinkedHashMap<>();
        for (it.unimi.dsi.fastutil.objects.Object2LongMap.Entry<AEKey> entry : this.inventory.list) {
            addAmount(byKey, entry.getKey(), 0, entry.getLongValue());
        }
        for (it.unimi.dsi.fastutil.objects.Object2LongMap.Entry<AEKey> entry : this.waitingFor.list) {
            addAmount(byKey, entry.getKey(), 1, entry.getLongValue());
        }
        for (Map.Entry<IPatternDetails, Long> task : this.tasks.entrySet()) {
            long times = task.getValue();
            if (times <= 0L) {
                continue;
            }
            for (GenericStack output : task.getKey().getOutputs()) {
                addAmount(byKey, output.what(), 2, output.amount() * times);
            }
        }

        List<CraftingStatusEntry> entries = new ArrayList<>(byKey.size());
        long serial = 0L;
        for (Map.Entry<AEKey, long[]> entry : byKey.entrySet()) {
            long[] amounts = entry.getValue();
            if (amounts[0] == 0L && amounts[1] == 0L && amounts[2] == 0L) {
                continue;
            }
            entries.add(new CraftingStatusEntry(serial++, entry.getKey(), amounts[0], amounts[1], amounts[2]));
        }
        return entries;
    }

    /** 往 {@code [stored, active, pending]} 的第 {@code column} 列累加。 */
    private static void addAmount(Map<AEKey, long[]> byKey, AEKey key, int column, long amount) {
        if (key == null || amount == 0L) {
            return;
        }
        byKey.computeIfAbsent(key, k -> new long[3])[column] += amount;
    }

    // ==================================================================
    // ==== 提交任务 ====
    // ==================================================================

    public ICraftingSubmitResult trySubmitJob(IGrid grid, ICraftingPlan plan, IActionSource src,
            @Nullable ICraftingRequester requester) {
        if (this.finalOutput != null) {
            return CraftingSubmitResult.CPU_BUSY;
        }
        if (!this.host.isActive()) {
            return CraftingSubmitResult.CPU_OFFLINE;
        }
        if (plan.bytes() > this.host.getAvailableStorage()) {
            return CraftingSubmitResult.CPU_TOO_SMALL;
        }
        // 上一轮可能留下残余（正常情况 tick 里已退回网络）。
        storeItems();

        GenericStack missing = CraftingCpuHelper.tryExtractInitialItems(plan, grid, this.inventory, src);
        if (missing != null) {
            return CraftingSubmitResult.missingIngredient(missing);
        }

        UUID craftId = UUID.randomUUID();
        // requester == null 时 standalone = true：AE2 的原版 CPU 也是这么做的
        // （玩家在合成终端下单，产出进网络存储，不交给某个请求方）。
        this.link = new CraftingLink(CraftingCpuHelper.generateLinkData(craftId, requester == null, false), this.host);
        this.finalOutput = plan.finalOutput();
        this.remainingAmount = this.finalOutput.amount();
        this.reservedBytes = Math.max(0L, plan.bytes());
        this.doneItems = 0L;
        this.totalItems = 0L;
        this.suspended = false;
        this.waitingFor.clear();
        this.tasks.clear();

        for (it.unimi.dsi.fastutil.objects.Object2LongMap.Entry<AEKey> entry : plan.emittedItems()) {
            this.waitingFor.insert(entry.getKey(), entry.getLongValue(), Actionable.MODULATE);
            this.totalItems += entry.getLongValue();
        }
        for (Map.Entry<IPatternDetails, Long> entry : plan.patternTimes().entrySet()) {
            long times = entry.getValue();
            this.tasks.merge(entry.getKey(), times, Long::sum);
            for (GenericStack output : entry.getKey().getOutputs()) {
                this.totalItems += output.amount() * times * (long) output.what().getAmountPerUnit();
            }
        }

        this.startNanos = System.nanoTime();
        this.estimatedTotalSeconds = -1L;
        this.frozenElapsedNanos = 0L;
        this.lastModifiedTick = TickHandler.instance().getCurrentTick();
        this.host.setChanged();

        if (requester != null) {
            CraftingLink linkReq = new CraftingLink(CraftingCpuHelper.generateLinkData(craftId, false, true), requester);
            if (grid.getCraftingService() instanceof CraftingService craftingService) {
                craftingService.addLink(this.link);
                craftingService.addLink(linkReq);
            }
            return CraftingSubmitResult.successful(linkReq);
        }
        return CraftingSubmitResult.successful(null);
    }

    // ==================================================================
    // ==== 每 tick 推进 ====
    // ==================================================================

    public long tick(IEnergyService energy, ICraftingService craftingService) {
        resolvePendingJob();
        if (!this.host.isActive()) {
            return this.lastModifiedTick;
        }
        if (this.finalOutput == null) {
            storeItems();
        } else if (this.link != null && this.link.isCanceled()) {
            cancel();
        } else if (!this.suspended) {
            int remainingOps = this.host.getCoProcessors() + 1;
            while (remainingOps > 0) {
                int pushed = executeCrafting(remainingOps, energy, craftingService);
                if (pushed <= 0) {
                    break;
                }
                remainingOps -= pushed;
            }
        }
        return this.lastModifiedTick;
    }

    /**
     * 按样板推单。结构与 AE2 {@code CraftingCpuLogic#executeCrafting} 一致：
     * 一个样板在一轮里最多推一次（{@code getProviders} 的迭代器按 provider 数量封顶），
     * 并行数体现在「一轮能处理几个不同的样板」。
     */
    private int executeCrafting(int maxPatterns, IEnergyService energy, ICraftingService craftingService) {
        if (!(craftingService instanceof CraftingService service)) {
            return 0;
        }
        if (this.finalOutput == null) {
            return 0;
        }
        Level level = this.host.getLevel();
        int pushedPatterns = 0;
        Iterator<Map.Entry<IPatternDetails, Long>> it = this.tasks.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<IPatternDetails, Long> task = it.next();
            if (task.getValue() <= 0L) {
                it.remove();
                continue;
            }
            IPatternDetails details = task.getKey();
            KeyCounter expectedOutputs = new KeyCounter();
            KeyCounter expectedContainerItems = new KeyCounter();
            KeyCounter[] craftingContainer = CraftingCpuHelper.extractPatternInputs(details, this.inventory, level,
                    expectedOutputs, expectedContainerItems);
            if (craftingContainer == null) {
                continue;
            }
            Iterator<ICraftingProvider> providers = service.getProviders(details).iterator();
            while (true) {
                ICraftingProvider chosen = null;
                while (providers.hasNext()) {
                    ICraftingProvider candidate = providers.next();
                    if (candidate.isBusy()) {
                        continue;
                    }
                    double patternPower = CraftingCpuHelper.calculatePatternPower(craftingContainer);
                    if (energy.extractAEPower(patternPower, Actionable.SIMULATE, PowerMultiplier.CONFIG) < patternPower
                            - 0.01D) {
                        continue;
                    }
                    if (!candidate.pushPattern(details, craftingContainer)) {
                        continue;
                    }
                    energy.extractAEPower(patternPower, Actionable.MODULATE, PowerMultiplier.CONFIG);
                    chosen = candidate;
                    break;
                }
                if (chosen == null) {
                    CraftingCpuHelper.reinjectPatternInputs(this.inventory, craftingContainer);
                    break;
                }

                pushedPatterns++;
                // 注意：这些登记必须在 pushPattern 成功之后 —— 提前登记会让「推失败」的样板
                // 在 waitingFor 里留下永远收不到的假需求。
                for (it.unimi.dsi.fastutil.objects.Object2LongMap.Entry<AEKey> output : expectedOutputs) {
                    this.waitingFor.insert(output.getKey(), output.getLongValue(), Actionable.MODULATE);
                }
                for (it.unimi.dsi.fastutil.objects.Object2LongMap.Entry<AEKey> container : expectedContainerItems) {
                    this.waitingFor.insert(container.getKey(), container.getLongValue(), Actionable.MODULATE);
                }
                this.host.setChanged();

                long left = task.getValue() - 1L;
                if (left <= 0L) {
                    it.remove();
                    break;
                }
                task.setValue(left);
                if (pushedPatterns >= maxPatterns) {
                    return pushedPatterns;
                }
                expectedOutputs.reset();
                expectedContainerItems.reset();
                craftingContainer = CraftingCpuHelper.extractPatternInputs(details, this.inventory, level,
                        expectedOutputs, expectedContainerItems);
                if (craftingContainer == null) {
                    break;
                }
            }
        }
        return pushedPatterns;
    }

    // ==================================================================
    // ==== 产物回流（由 CraftingService.insertIntoCpus 调用）====
    // ==================================================================

    public long insert(@Nullable AEKey what, long amount, Actionable mode) {
        if (what == null || this.finalOutput == null || amount <= 0L) {
            return 0L;
        }
        long awaiting = this.waitingFor.extract(what, amount, Actionable.SIMULATE);
        if (awaiting <= 0L) {
            return 0L;
        }
        if (amount > awaiting) {
            amount = awaiting;
        }
        if (mode == Actionable.MODULATE) {
            this.waitingFor.extract(what, amount, Actionable.MODULATE);
            this.doneItems += amount;
            this.host.setChanged();
        }

        long inserted = amount;
        if (what.matches(this.finalOutput)) {
            // standalone（玩家下单）时 tie 为 null，link.insert 返回 0 ——
            // 与 AE2 一致：物品留在网络里，CPU 仍然认为已交付。
            inserted = this.link == null ? 0L : this.link.insert(what, amount, mode);
            if (mode == Actionable.MODULATE) {
                this.remainingAmount = Math.max(0L, this.remainingAmount - amount);
                if (this.remainingAmount <= 0L) {
                    finishJob(true);
                }
            }
        } else if (mode == Actionable.MODULATE) {
            this.inventory.insert(what, amount, Actionable.MODULATE);
        }
        return inserted;
    }

    public long getWaitingFor(AEKey what) {
        return this.finalOutput == null ? 0L : this.waitingFor.extract(what, Long.MAX_VALUE, Actionable.SIMULATE);
    }

    public void addWaitingKeys(Set<AEKey> waitingKeys) {
        if (this.finalOutput == null) {
            return;
        }
        for (it.unimi.dsi.fastutil.objects.Object2LongMap.Entry<AEKey> entry : this.waitingFor.list) {
            waitingKeys.add(entry.getKey());
        }
    }

    /** 把 CPU 内部残余退回网络存储（只在没有任务时调用）。 */
    public void storeItems() {
        if (this.finalOutput != null || this.inventory.list.isEmpty()) {
            return;
        }
        IGrid grid = this.host.getGrid();
        if (grid == null) {
            return;
        }
        MEStorage storage = grid.getStorageService().getInventory();
        IActionSource src = this.host.actionSource();
        // KeyCounter 只实现 Iterable，不是 Collection —— 先做一份快照再边遍历边改 value。
        var snapshot = new ArrayList<it.unimi.dsi.fastutil.objects.Object2LongMap.Entry<AEKey>>();
        this.inventory.list.forEach(snapshot::add);
        for (it.unimi.dsi.fastutil.objects.Object2LongMap.Entry<AEKey> entry : snapshot) {
            long inserted = storage.insert(entry.getKey(), entry.getLongValue(), Actionable.MODULATE, src);
            entry.setValue(entry.getLongValue() - inserted);
        }
        this.inventory.list.removeZeros();
        this.host.setChanged();
    }

    // ==================================================================
    // ==== 取消 / 结束 ====
    // ==================================================================

    public void cancel() {
        if (this.finalOutput != null) {
            finishJob(false);
        }
    }

    private void finishJob(boolean success) {
        CraftingLink oldLink = this.link;
        if (oldLink != null) {
            if (success) {
                oldLink.markDone();
            } else {
                oldLink.cancel();
            }
        }
        this.frozenElapsedNanos = elapsedNanos();
        this.startNanos = 0L;
        this.estimatedTotalSeconds = -1L;
        this.waitingFor.clear();
        this.tasks.clear();
        this.finalOutput = null;
        this.remainingAmount = 0L;
        this.reservedBytes = 0L;
        this.link = null;
        if (success) {
            this.host.onJobFinished();
        }
        this.lastModifiedTick = TickHandler.instance().getCurrentTick();
        this.host.setChanged();
        storeItems();
    }

    /**
     * 方块被拆 / 区块卸载时调用：取消任务并把能退的退回去。
     *
     * @param dropToWorld 网络不可用时是否把残余物品掉落到世界（拆方块时为 true）
     */
    public void onHostRemoved(Level level, boolean dropToWorld) {
        resolvePendingJob();
        cancel();
        storeItems();
        if (dropToWorld && level != null && !this.inventory.list.isEmpty()) {
            var snapshot = new ArrayList<it.unimi.dsi.fastutil.objects.Object2LongMap.Entry<AEKey>>();
            this.inventory.list.forEach(snapshot::add);
            for (it.unimi.dsi.fastutil.objects.Object2LongMap.Entry<AEKey> entry : snapshot) {
                if (entry.getKey() instanceof AEItemKey itemKey) {
                    ItemStack stack = itemKey.toStack((int) Math.min(Integer.MAX_VALUE, entry.getLongValue()));
                    while (!stack.isEmpty()) {
                        ItemStack part = stack.split(Math.min(stack.getCount(), stack.getMaxStackSize()));
                        net.minecraft.world.level.block.Block.popResource(level, this.host.getBlockPos(), part);
                    }
                }
            }
            this.inventory.list.clear();
        }
    }

    // ==================================================================
    // ==== 持久化 ====
    // ==================================================================

    public void writeToNBT(CompoundTag tag, Provider registries) {
        if (this.finalOutput == null) {
            return;
        }
        CompoundTag job = new CompoundTag();
        job.put("finalOutput", GenericStack.writeTag(registries, this.finalOutput));
        job.putLong("remainingAmount", this.remainingAmount);
        job.putLong("reservedBytes", this.reservedBytes);
        job.putLong("totalItems", this.totalItems);
        job.putLong("doneItems", this.doneItems);
        job.putLong("elapsedNanos", elapsedNanos());
        job.putBoolean("suspended", this.suspended);
        job.put("waitingFor", this.waitingFor.writeToNBT(registries));
        job.put("inventory", this.inventory.writeToNBT(registries));
        CompoundTag linkTag = new CompoundTag();
        if (this.link != null) {
            this.link.writeToNBT(linkTag);
            job.put("link", linkTag);
        }
        ListTag list = new ListTag();
        for (Map.Entry<IPatternDetails, Long> entry : this.tasks.entrySet()) {
            CompoundTag item = entry.getKey().getDefinition().toTag(registries);
            item.putLong("#count", entry.getValue());
            list.add(item);
        }
        job.put("tasks", list);
        tag.put(NBT_JOB, job);
    }

    /** 只把 NBT 存起来；样板解码需要 Level，推迟到 {@link #resolvePendingJob()}。 */
    public void readFromNBT(CompoundTag tag, Provider registries) {
        if (tag.contains(NBT_JOB, 10)) {
            this.pendingJobTag = tag.getCompound(NBT_JOB);
        } else {
            this.pendingJobTag = null;
            this.finalOutput = null;
            this.link = null;
            this.tasks.clear();
            this.waitingFor.clear();
            this.inventory.clear();
        }
    }

    /** thunderbolt 在把本簇纳入 CPU 列表前会先调它 —— 那时 Level 一定可用。 */
    public void prepareForCraftingService() {
        resolvePendingJob();
    }

    /** 把暂存的任务 NBT 真正解码成运行期状态。任何异常都只丢任务，不让方块实体崩掉。 */
    private void resolvePendingJob() {
        if (this.pendingJobTag == null) {
            return;
        }
        CompoundTag job = this.pendingJobTag;
        Level level = this.host.getLevel();
        if (level == null) {
            return;
        }
        this.pendingJobTag = null;
        try {
            Provider registries = level.registryAccess();
            GenericStack output = GenericStack.readTag(registries, job.getCompound("finalOutput"));
            if (output == null) {
                throw new IllegalStateException("存档里的任务没有最终产物");
            }
            this.finalOutput = output;
            this.remainingAmount = job.getLong("remainingAmount");
            this.reservedBytes = job.getLong("reservedBytes");
            this.totalItems = job.getLong("totalItems");
            this.doneItems = job.getLong("doneItems");
            this.suspended = job.getBoolean("suspended");
            this.frozenElapsedNanos = job.getLong("elapsedNanos");
            this.startNanos = System.nanoTime();
            this.waitingFor.readFromNBT(job.getList("waitingFor", 10), registries);
            this.inventory.readFromNBT(job.getList("inventory", 10), registries);
            this.link = job.contains("link", 10) ? new CraftingLink(job.getCompound("link"), this.host) : null;
            this.tasks.clear();
            ListTag list = job.getList("tasks", 10);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag item = list.getCompound(i);
                AEItemKey patternKey = AEItemKey.fromTag(registries, item);
                long count = item.getLong("#count");
                IPatternDetails details = PatternDetailsHelper.decodePattern(patternKey, level);
                if (details == null || count <= 0L) {
                    EntropyTech.LOGGER.warn("[entropy_tech] 烈焰人自习室：存档任务里的样板 {} 无法解码，已丢弃该样板",
                            patternKey);
                    continue;
                }
                this.tasks.merge(details, count, Long::sum);
            }
            this.lastModifiedTick = TickHandler.instance().getCurrentTick();
            EntropyTech.LOGGER.info("[entropy_tech] 烈焰人自习室：已恢复存档中的合成任务（最终产物 {}，剩余样板 {} 种）",
                    output, this.tasks.size());
        } catch (RuntimeException e) {
            EntropyTech.LOGGER.error("[entropy_tech] 烈焰人自习室：恢复合成任务失败，任务已丢弃", e);
            this.finalOutput = null;
            this.link = null;
            this.tasks.clear();
            this.waitingFor.clear();
        }
    }

    /** 供 thunderbolt 的 {@code restoreCraftingLinks} 用：把存档里的任务链接重新挂回 CraftingService。 */
    @Nullable
    public CraftingLink getLink() {
        return this.link;
    }
}
