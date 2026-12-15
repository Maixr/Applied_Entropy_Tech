package com.maixr.entropytech.mixin;

import com.maixr.entropytech.content.crafting.BlazeStudyRoomBlockEntity;

import appeng.api.networking.crafting.ICraftingCPU;
import appeng.core.network.clientbound.CraftingStatusPacket;
import appeng.menu.AEBaseMenu;
import appeng.menu.me.crafting.CraftingCPUMenu;
import appeng.menu.me.crafting.CraftingStatus;
import appeng.menu.me.crafting.CraftingStatusEntry;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 让 AE2 的「合成状态」界面认得<b>烈焰人自习室</b>这台自定义合成 CPU。
 *
 * <h2>问题在哪（结论来自反编译的 AE2 19.2.18 源码 + javap）</h2>
 * <pre>
 *   CraftingCPUMenu.setCPU(ICraftingCPU c)
 *     if (c instanceof CraftingCPUCluster) { ...登记明细、加监听... }
 *     else { this.cpu = null; sendPacketToClient(new CraftingStatusPacket(containerId, CraftingStatus.EMPTY)); }
 * </pre>
 * 我们的 CPU（{@code BlazeStudyRoomBlockEntity}）必然不是 {@code CraftingCPUCluster}
 * —— 它继承 Create 的 {@code BlazeBurnerBlockEntity}，不可能同时是 AE2 的合成方块实体。
 * 于是走进 {@code else}：客户端只收到 {@code EMPTY} → 逐物品列表空白、取消按钮
 * （{@code active = !entries.isEmpty()}）永远是灰的；服务端 {@code cpu} 字段恒为 null →
 * {@code cancelCrafting()} 里的 {@code else if (this.cpu != null)} 永远不成立，「取消」点了没反应。
 *
 * <h2>注入点与「不影响原生 CPU」的依据</h2>
 * 四个方法都在 {@code setCPU} 认出来「这台是我的」之后才改道，判定条件只有一个：
 * <b>{@code cpu instanceof BlazeStudyRoomBlockEntity}</b>。
 * <ul>
 *   <li>{@code setCPU}：我们的 CPU → 自己造 {@link CraftingStatus} 并推包，然后 {@code ci.cancel()}
 *       跳过原版分支；<b>其它任何 CPU（含 {@code CraftingCPUCluster}）以及 null 都不 cancel</b>，
 *       原版方法体一字不改地执行。</li>
 *   <li>{@code broadcastChanges}：只在<b>自己接管过</b>（{@code @Unique} 字段非空）时才补推状态，
 *       否则整个方法直接 return，原版「{@code cpu != null} 才推」的逻辑原样跑。</li>
 *   <li>{@code cancelCrafting} / {@code toggleScheduling}：同样只在自己接管时改道；
 *       从我们的 CPU 切走时会把 {@code @Unique} 字段清掉，此后这两个动作又完全回到原版。</li>
 * </ul>
 * 另外：{@code setCPU} 的 HEAD 注入里对「不是我们的 CPU」<b>从不调用 ci.cancel()</b>，
 * 所以原生 CPU 的明细登记 / 监听注册 / 空状态包里一个字节都没被我们碰过。
 *
 * <h2>为什么不用 {@code @Shadow} 原版私有字段</h2>
 * 原版明细依赖 {@code IncrementalUpdateHelper} 的增量协议；我们每次推的都是
 * {@code fullStatus=true} 的全量状态（客户端在全量时会丢弃旧表重建），
 * 既不需要碰那几个私有字段，也不会和原版的增量状态机打架 —— 两条路径彼此不可见。
 *
 * <h2>未验证项</h2>
 * 专用服务端（GameTest）里能断言的是「明细数据对不对」「取消能不能到达 {@code cancelJob()}」；
 * <b>列表在客户端真的画出来、按钮真的能点，仍需进游戏确认</b>（见 docs/TODO.md）。
 */
@Mixin(CraftingCPUMenu.class)
public class CraftingCPUMenuStudyRoomMixin {

    /** 状态刷新的最长间隔（tick）：0.5 秒。没有变化时也按这个节奏补一包，让界面的 ETA 会走。 */
    @Unique
    private static final int ENTROPYTECH_STATUS_REFRESH_TICKS = 10;

    /** 当前这张菜单正在展示的自习室 CPU；null = 没接管，全部走原版。 */
    @Unique
    @Nullable
    private BlazeStudyRoomBlockEntity entropytech$studyRoomCpu;

    /** 距离上一次推包过了多少次 {@code broadcastChanges}。 */
    @Unique
    private int entropytech$sinceLastStatus = Integer.MAX_VALUE;

    /** 上一次推出去的明细指纹（FNV-1a 64），用来把重复的包掐掉。 */
    @Unique
    private long entropytech$lastStatusKey = Long.MIN_VALUE;

    // ==================================================================
    // ① 认出「这台 CPU 是我的」→ 自己造状态并推包
    // ==================================================================

    @Inject(method = "setCPU(Lappeng/api/networking/crafting/ICraftingCPU;)V", at = @At("HEAD"), cancellable = true)
    private void entropytech$setStudyRoomCpu(ICraftingCPU cpu, CallbackInfo ci) {
        AEBaseMenu menu = (AEBaseMenu) (Object) this;
        Player player = menu.getPlayer();
        if (player == null || player.level().isClientSide()) {
            return;
        }

        if (cpu instanceof BlazeStudyRoomBlockEntity room) {
            this.entropytech$studyRoomCpu = room;
            this.entropytech$sinceLastStatus = 0;
            this.entropytech$lastStatusKey = Long.MIN_VALUE;
            // 先把当前明细推过去：界面一选中这台 CPU 就有内容，而不是等到下一次物品变化
            entropytech$sendStatus(menu, room.buildCraftingStatus());
            // 跳过原版分支：原版会把 cpu 置 null 并发 EMPTY，正是我们要避免的
            ci.cancel();
            return;
        }

        // 不是我们的 CPU。只有在「之前接管过」时才需要擦掉自己的缓存；
        // 注意这里【绝不】ci.cancel()，原版逻辑必须原样执行。
        if (this.entropytech$studyRoomCpu != null) {
            this.entropytech$studyRoomCpu = null;
            this.entropytech$lastStatusKey = Long.MIN_VALUE;
            if (cpu == null) {
                // 原版在 cpu 字段本来就是 null 时不会发 EMPTY（c != this.cpu 为假），
                // 界面会把我们上一次的明细一直留着 —— 这里补一包把它清空。
                entropytech$sendStatus(menu, CraftingStatus.EMPTY);
            }
        }
    }

    // ==================================================================
    // ② 任务在跑的时候持续刷新（原版靠 CraftingCpuLogic 的监听推增量，我们没有那个监听）
    // ==================================================================

    @Inject(method = "broadcastChanges", at = @At("HEAD"))
    private void entropytech$broadcastStudyRoomStatus(CallbackInfo ci) {
        BlazeStudyRoomBlockEntity room = this.entropytech$studyRoomCpu;
        if (room == null) {
            return;
        }
        AEBaseMenu menu = (AEBaseMenu) (Object) this;
        Player player = menu.getPlayer();
        if (player == null || player.level().isClientSide()) {
            return;
        }

        // 方块被拆 / 区块卸载：别留悬空引用，顺手把界面清空
        if (room.isRemoved()) {
            this.entropytech$studyRoomCpu = null;
            this.entropytech$lastStatusKey = Long.MIN_VALUE;
            entropytech$sendStatus(menu, CraftingStatus.EMPTY);
            return;
        }

        CraftingCPUMenu self = (CraftingCPUMenu) (Object) this;
        self.schedulingMode = room.getSelectionMode();
        self.cantStoreItems = room.isCantStoreItems();

        CraftingStatus status = room.buildCraftingStatus();
        long key = entropytech$statusKey(status);
        if (key == this.entropytech$lastStatusKey
                && this.entropytech$sinceLastStatus < ENTROPYTECH_STATUS_REFRESH_TICKS) {
            this.entropytech$sinceLastStatus++;
            return;
        }
        this.entropytech$lastStatusKey = key;
        this.entropytech$sinceLastStatus = 0;
        entropytech$sendStatus(menu, status);
    }

    // ==================================================================
    // ③ 取消 / 暂停：改道到我们自己的引擎
    // ==================================================================

    /**
     * 界面上的「取消」：客户端那一半原样保留（{@code cancelCrafting()} 在客户端只做
     * {@code sendClientAction("cancelCrafting")}），所以这里只拦服务端。
     * 原版服务端分支是 {@code else if (this.cpu != null)}，我们的 cpu 字段恒为 null → 需要自己处理。
     */
    @Inject(method = "cancelCrafting", at = @At("HEAD"), cancellable = true)
    private void entropytech$cancelStudyRoomCrafting(CallbackInfo ci) {
        BlazeStudyRoomBlockEntity room = this.entropytech$studyRoomCpu;
        if (room == null) {
            return;
        }
        AEBaseMenu menu = (AEBaseMenu) (Object) this;
        Player player = menu.getPlayer();
        if (player == null || player.level().isClientSide()) {
            return;
        }
        room.cancelJob();
        ci.cancel();
    }

    /** 界面上的「暂停/继续」（{@code CraftingStatusScreen} 的 suspend 按钮）。 */
    @Inject(method = "toggleScheduling", at = @At("HEAD"), cancellable = true)
    private void entropytech$toggleStudyRoomScheduling(CallbackInfo ci) {
        BlazeStudyRoomBlockEntity room = this.entropytech$studyRoomCpu;
        if (room == null) {
            return;
        }
        AEBaseMenu menu = (AEBaseMenu) (Object) this;
        Player player = menu.getPlayer();
        if (player == null || player.level().isClientSide()) {
            return;
        }
        room.setJobSuspended(!room.isJobSuspended());
        ci.cancel();
    }

    /** 关界面：丢掉引用（原版在 cpu == null 时本来也没监听要摘）。 */
    @Inject(method = "removed", at = @At("HEAD"))
    private void entropytech$onRemoved(Player player, CallbackInfo ci) {
        this.entropytech$studyRoomCpu = null;
        this.entropytech$lastStatusKey = Long.MIN_VALUE;
    }

    // ==================================================================
    // ==== 工具 ====
    // ==================================================================

    /**
     * 推一份状态给这张菜单的玩家。
     *
     * <p>发送方式与 AE2 {@code AEBaseMenu#sendPacketToClient(ClientboundPacket)} 完全一致
     * （javap 实证：{@code ServerPlayer.connection.send(CustomPacketPayload)}）；
     * 区别只是本方在 mixin 里，而 {@code sendPacketToClient} 是 {@code protected final}
     * 且是继承来的方法，没法 {@code @Shadow}，所以照抄那四行。
     *
     * <p>{@code connection} 的空判断是给测试用的：界面单测里拿到的是 {@code Player} 而不是
     * {@code ServerPlayer}，本来就走不到这里；真正上线后的玩家 connection 一定非空。
     */
    @Unique
    private void entropytech$sendStatus(AEBaseMenu menu, CraftingStatus status) {
        if (menu.getPlayer() instanceof ServerPlayer serverPlayer && serverPlayer.connection != null) {
            serverPlayer.connection.send(new CraftingStatusPacket(menu.containerId, status));
        }
    }

    /**
     * 明细指纹：三列数字 + 剩余件数 + 挂起标志。
     *
     * <p>用 FNV-1a 64 而不是拼字符串，是为了每 tick 调用也不产生垃圾。
     * 同一个指纹且距上次推包不足 {@link #ENTROPYTECH_STATUS_REFRESH_TICKS} 就不发。
     */
    @Unique
    private long entropytech$statusKey(CraftingStatus status) {
        long hash = 1469598103934665603L;
        hash = (hash ^ status.getEntries().size()) * 1099511628211L;
        for (CraftingStatusEntry entry : status.getEntries()) {
            hash = (hash ^ entry.getStoredAmount()) * 1099511628211L;
            hash = (hash ^ entry.getActiveAmount()) * 1099511628211L;
            hash = (hash ^ entry.getPendingAmount()) * 1099511628211L;
        }
        hash = (hash ^ status.getRemainingItemCount()) * 1099511628211L;
        hash = (hash ^ (status.isSuspended() ? 1L : 0L)) * 1099511628211L;
        return hash;
    }
}
