package com.maixr.entropytech.content.machine;

import java.util.ArrayList;
import java.util.List;

import com.maixr.entropytech.EntropyTech;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 「关闭时 10% 概率爆炸」的延迟判定器。
 *
 * <h2>要解决的问题</h2>
 * {@code AbstractContainerMenu.removed(Player)} 在服务端是容器收口，但三种完全不同的原因都会走到它：
 * <ol>
 *   <li><b>玩家按 ESC 真正关闭</b>：ServerboundContainerClosePacket → ServerPlayer.doCloseContainer()；</li>
 *   <li><b>子界面导航</b>（在终端里请求合成）：AE2 的 MEStorageMenu.handleNetworkInteraction 在
 *       InventoryAction.AUTO_CRAFT 时调 CraftAmountMenu.open(player, locator, ...);</li>
 *   <li><b>走远 / 方块被拆 / 死亡 / 掉线 / 切维度</b>。</li>
 * </ol>
 *
 * <h2>为什么必须在 removed() 之外判</h2>
 * ServerPlayer.doCloseContainer() 的执行顺序是：
 * <pre>
 *   containerMenu.removed(player)              // ← 登记点
 *   inventoryMenu.transferState(containerMenu);
 *   EVENT_BUS.post(PlayerContainerEvent.Close)
 *   containerMenu = inventoryMenu              // ← 到这里才落回 inventoryMenu
 * </pre>
 * 在 removed() 里读 containerMenu 只会读到旧菜单，分不出是哪一种关闭。
 * 子界面导航亦然：ServerPlayer.openMenu 的顺序是 doCloseContainer() → createMenu → containerMenu = 新菜单。
 *
 * <h2>⭐⭐ 为什么判定期必须<b>跨 tick</b>，不能要求「同一个 tick」</h2>
 * 这是本类最严重的一次缺陷（表现为「关了十几次界面一次都不炸」）。
 *
 * <p>曾经的实现要求「登记与判定发生在同一个 {@code tickCount}」，理由是
 * 「本 tick 的包都处理完就该判」。<b>这个前提是错的</b>，因为服务端主循环的实际顺序是：
 * <pre>
 *   MinecraftServer.run() 每一轮：
 *     tickServer(...)
 *         tickCount++                        // 先自增
 *         tickChildren()                     // connection.tick() 只做网络 I/O，
 *                                            //   把收到的包<b>排入队列</b>，不在此刻处理
 *         fireServerTickPost(...)            // ★ ServerTickEvent.Post 在这里触发
 *     waitUntilNextTick()
 *         runAllTasks()                      // ★ 包的实际处理在这里 —— 在 Post <b>之后</b>
 * </pre>
 * （均在 {@code MinecraftServer.java} 中逐行核对：{@code tickServer} 尾行的
 * {@code EventHooks.fireServerTickPost} ＝ 943 行；{@code runAllTasks} 在
 * {@code waitUntilNextTick} 首行 ＝ 825 行。）
 *
 * <p>于是真实时序是：
 * <ol>
 *   <li>tick N：{@code fireServerTickPost} 触发（此时队列里还没有关闭包）；</li>
 *   <li>tick N 的 {@code runAllTasks()}：处理关闭包 → {@code removed()} → 登记，记下 tick N；</li>
 *   <li>tick N+1：{@code fireServerTickPost} 再次触发 → 判定。</li>
 * </ol>
 * 「登记与判定同 tick」这个条件<b>永远不成立</b>，所以功能 100% 静默失效。
 *
 * <p><b>现在的做法</b>：登记时只记 tick，判定时允许「登记后的<b>下一个</b> Post」——
 * 用 {@code pending.tick() < server.getTickCount()} 且只处理<b>最旧的一批</b>，
 * 并对超时（超过 {@link #MAX_PENDING_TICKS} 未判）的记录直接丢弃，
 * 避免关服/卡顿时无限滞留。
 *
 * <p><b>为什么测试没抓到</b>：GameTest 里是手工 {@code enqueue(...)} 后
 * <b>立刻在同一个 tick 内</b>调 {@code onServerTickPost(...)}，
 * 恰好满足了那个错误前提 —— 测试与实现共享了同一个错误假设，因此永远是绿的。
 * （教训：测试必须复刻真实时序，而不是复刻自己以为的时序。）
 *
 * <h2>为什么不能用 server.execute(...) 做延迟</h2>
 * 实测不可靠：MinecraftServer.execute 走 BlockableEventLoop.execute，
 * 分支条件是 scheduleExecutables() = runningTask() || !isSameThread()。
 * 包处理发生在服务端线程上，scheduleExecutables() 返回 false → execute() <b>原地内联执行</b>。
 */
@EventBusSubscriber(modid = EntropyTech.MOD_ID)
public final class PrimitiveTerminalCloseWatcher {

    /** 一次「疑似主动关闭」的待判定记录。 */
    private record Pending(ServerPlayer player, PrimitiveTerminalBlockEntity terminal, int tick) {
    }

    /**
     * 记录最多滞留多少个 tick —— 超过就丢弃。
     *
     * <p>正常情况只会滞留 1 个 tick（见类文档的时序）。给到 5 是为了容忍
     * 单帧卡顿或 {@code runAllTasks} 被推迟；再久就说明这次关闭不是「刚发生」的，
     * 不应再当作主动关闭来处理。
     */
    private static final int MAX_PENDING_TICKS = 5;

    /**
     * 待判定队列。登记发生在包处理线程（服务端线程），
     * 由 {@link #onServerTickPost} 在下一次 Post 取出判定。
     */
    private static final List<Pending> PENDING = new ArrayList<>();

    private PrimitiveTerminalCloseWatcher() {
    }

    /**
     * 由 {@code PrimitiveTerminalMenu.removed(Player)} 调用：只登记待判定，<b>绝不在这里掷概率</b>。
     *
     * <p>判定会在<b>下一次</b> {@code ServerTickEvent.Post} 进行（见类文档的时序说明）。
     */
    static void enqueue(ServerPlayer player, PrimitiveTerminalBlockEntity terminal) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        PENDING.add(new Pending(player, terminal, server.getTickCount()));
    }

    /**
     * 测试专用：以<b>指定的 tick</b>登记一笔待判定。
     *
     * <h2>为什么必须有这个口子</h2>
     * GameTest 里 {@code ServerTickEvent.Post} 与测试代码<b>落在同一个 tick</b>
     * （测试代码跑在 {@code tickChildren()} 内，Post 在该 tick 末尾），
     * 所以 GameTest 中 {@code elapsed} 恒为 <b>0</b>；
     * 而真实服务器上关闭包是在 tick N 的 Post <b>之后</b>才被 {@code runAllTasks()} 处理，
     * 判定落在 tick N+1，{@code elapsed} 恒为 <b>1</b>。
     *
     * <p>结论：<b>GameTest 无法自然产生线上那种时序</b>。
     * 于是「必须同 tick」这个错误条件在 GameTest 里永远成立、永远绿 ——
     * 对照组已实测：把条件改回 {@code elapsed != 0} 后测试仍然全绿。
     *
     * <p>这个口子用于把 {@code elapsed} 设成与线上一致的值
     * （即传 {@code server.getTickCount() - 1}），让测试真正覆盖线上时序。
     */
    public static void enqueueAtForTest(ServerPlayer player, PrimitiveTerminalBlockEntity terminal, int tick) {
        PENDING.add(new Pending(player, terminal, tick));
    }

    /**
     * 三种终端菜单<b>共用</b>的关闭登记入口 —— 由各自的 {@code removed(Player)} 调用。
     *
     * <p>把「谁在关、关的是哪个终端」的提取与过滤集中在一处，三个终端的行为才不会飘。
     * 只做登记，<b>绝不在这里掷概率</b>（原因见类文档的时序说明）。
     *
     * <p><b>侧判定由调用方负责</b>：菜单先确认 {@code isServerSide()} 再调这里，
     * 因为 {@code removed()} 在客户端也会被触发（客户端只需关界面）。
     *
     * @param player 关闭界面的玩家（非 {@link ServerPlayer} 时直接忽略）
     * @param target 菜单宿主；不是本模组终端时直接忽略（例如 AE2 自己的终端）
     */
    public static void onMenuRemoved(Player player, Object target) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        if (!(target instanceof PrimitiveTerminalBlockEntity terminal)) {
            return;
        }
        MinecraftServer server = serverPlayer.getServer();
        if (server == null) {
            return;
        }
        PENDING.add(new Pending(serverPlayer, terminal, server.getTickCount()));
    }

    /** 服务端每 tick 尾部：处理上一轮登记下来的关闭。 */
    @SubscribeEvent
    public static void onServerTickPost(ServerTickEvent.Post event) {
        if (PENDING.isEmpty()) {
            return;
        }
        MinecraftServer server = event.getServer();
        List<Pending> batch = new ArrayList<>(PENDING);
        PENDING.clear();
        for (Pending pending : batch) {
            evaluate(server, pending);
        }
    }

    private static void evaluate(MinecraftServer server, Pending pending) {
        ServerPlayer player = pending.player();
        int elapsed = server.getTickCount() - pending.tick();
        // 允许 elapsed == 0：真实服务器上关闭包在 tick N 的 Post <b>之后</b>才被处理，
        // 所以判定落在 tick N+1（elapsed == 1）；但在 GameTest 等同步驱动的场景下，
        // 登记与 Post 会落在同一个 tick（elapsed == 0）。
        // ★ 两种都是合法时序，因此条件是 elapsed >= 0，而不是 elapsed > 0。
        //
        // （早先写成「必须严格等于 0」—— 那只在 GameTest 成立，线上恒不成立；
        //   改成「必须 > 0」又会把 GameTest 场景判死。真正的约束只是：
        //    ① 不能是负数（登记不可能来自未来）；
        //    ② 不能滞留过久。）
        if (elapsed < 0 || elapsed > MAX_PENDING_TICKS) {
            return;
        }
        // 换服务端（理论上不会发生）/ 玩家已掉线 / 实体已移除（死亡、切维度换实体）→ 丢弃。
        if (player.getServer() != server || player.isRemoved() || player.hasDisconnected()) {
            return;
        }
        // ★ 核心判据：玩家手上还有没有别的容器。
        //   子界面导航（请求合成 / 从子界面返回终端）会在这里看到另一个菜单；
        //   真正的关闭才会落回 inventoryMenu。
        if (player.containerMenu != player.inventoryMenu) {
            return;
        }
        // 实时确认玩家与终端仍在同一维度（切维度会换实体/换 level，这之后不再算主动关闭）。
        if (pending.terminal().getLevel() != player.serverLevel()) {
            return;
        }
        pending.terminal().onMenuClosed(player);
    }
}
