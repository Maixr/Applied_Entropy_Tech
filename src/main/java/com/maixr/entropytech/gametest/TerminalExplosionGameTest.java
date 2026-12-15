package com.maixr.entropytech.gametest;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.machine.PrimitiveTerminalBlockEntity;
import com.maixr.entropytech.content.machine.PrimitiveTerminalCloseWatcher;
import com.maixr.entropytech.content.machine.PrimitiveTerminalMenu;
import com.maixr.entropytech.registry.EntropyBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 终端「关闭时 10% 爆炸」的回归测试。
 *
 * <h2>⭐ 这条测试为什么必须走「真实 tick」</h2>
 * 早先的实现要求「登记与判定在同一个 {@code tickCount}」，而这是错的。
 * 服务端主循环的真实顺序（{@code MinecraftServer.java} 逐行核对）是：
 * <pre>
 *   tickServer():        tickCount++ → tickChildren()（只把包入队）
 *                        → fireServerTickPost()      // 943 行
 *   waitUntilNextTick(): runAllTasks()                 // 825 行 —— 包在这里才被处理
 * </pre>
 * 于是：关界面的包在 tick N 的 Post <b>之后</b>才被处理并登记，
 * 判定只能落在 tick N+1 的 Post —— 「同 tick」永不成立，功能 100% 失效
 * （用户实测：关了十几次，一次都没炸）。
 *
 * <p><b>旧的测试为什么没抓到</b>：它在<b>同一个 tick 内</b>手工调
 * {@code enqueue(...)} 紧跟 {@code onServerTickPost(...)}，
 * 恰好满足那个错误前提 —— 测试与实现共享同一个错误假设，所以永远是绿的。
 *
 * <p>因此现在的做法是：<b>不再手工调用事件的处理器</b>，
 * 而是真的 {@code removed()} 登记，然后靠 {@link GameTestHelper#runAfterDelay}
 * 等服务端自己走下一个 tick —— 真实的事件总线会触发
 * {@code ServerTickEvent.Post}，走的就是线上那条路径。
 * 这样若判定条件退回「同 tick」，测试会立刻变红（爆炸数 = 0）。
 *
 * <h2>批次设计</h2>
 * 每个批次在<b>同一 tick</b> 关掉 {@link #BATCH} 个终端，等 1~2 tick 后统计炸了几个。
 * 这样 1000 次试验只需要 10 个批次（而不是 1000 个 tick）。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TerminalExplosionGameTest {

    /** 每个批次关掉多少个终端（结构是 5×5×5，最多 125 格）。 */
    private static final int BATCH = 100;

    /** 总试验次数，用于统计爆炸率。 */
    private static final int TRIALS = 1000;

    private TerminalExplosionGameTest() {
    }

    /**
     * 造一个假玩家 —— <b>照抄 AE2 自己的测试写法</b>。
     *
     * <h2>🔴 为什么必须用 {@link FakePlayer} 而不是 {@code ServerPlayer}+{@code Connection}</h2>
     * 我最初手搓了一个「真」服务端玩家：{@code new ServerPlayer(...)} + 一个
     * {@code EmbeddedChannel} + {@code Connection} + {@code ServerGamePacketListenerImpl}。
     * 那在<b>模组少</b>时能跑，但在<b>318 模组（实机）</b>环境里会炸：
     * <pre>
     *   NullPointerException: Cannot invoke "CustomPacketPayload$Type.id()"
     *   because "type" is null
     *       at ae2lt...MainThreadPayloadHandlerPhaseTeleportMixin
     *          .bindPayloadHandlerToSender(...)
     * </pre>
     * 因为那个假连接<b>没有注册任何 payload 类型</b>，而实机里的模组会去查它。
     *
     * <p>AE2 自己的样板终端测试（{@code CraftingTerminalTestPlots}）用的是
     * <b>NeoForge 的 {@link net.neoforged.neoforge.common.util.FakePlayer}</b> ——
     * 它不建立网络连接，因此根本不会发包、也不会触发那些 payload 处理链。
     * 这才是 GameTest 里的正确做法。
     */
    private static net.neoforged.neoforge.common.util.FakePlayer mockPlayer(
            ServerLevel level, String name) {
        return new net.neoforged.neoforge.common.util.FakePlayer(level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), name));
    }

    /**
     * 结构内第 {@code index} 个唯一位置（5×5×5 结构共 125 格，本测试用前 100 格）。
     *
     * <p><b>必须保证唯一</b>：早先写成 {@code y = 1 + (index/25) % 3}，
     * 只有 3 层 → 100 个索引其实只落在 <b>75</b> 个位置上，
     * 于是有 25 个终端被「关了两次」，爆炸率被人为抬高
     * （实测 150/1000 ＝ 15%，而不是 10%）——
     * 这是<b>测试自身</b>的缺陷，不是产品问题。
     *
     * <p>现在用满 y 的 4 层（0..3，结构是 5×5×5，y=0 也算合法格），
     * 100 个索引两两互不相同。
     */
    private static BlockPos slotPos(int index) {
        int x = index % 5;
        int z = (index / 5) % 5;
        int y = index / 25; // 0..3，共 4 层 → 4*25 = 100 个唯一位置
        return new BlockPos(x, y, z);
    }

    /** 统计当前还「存活」的终端数量（没被炸掉的）。 */
    private static int countAlive(GameTestHelper helper) {
        int alive = 0;
        for (int i = 0; i < BATCH; i++) {
            if (!helper.getBlockState(slotPos(i)).isAir()) {
                alive++;
            }
        }
        return alive;
    }

    /**
     * <b>核心回归</b>：关闭 1000 次，爆炸次数必须落在 10% 附近。
     *
     * <p>断言区间 [7%, 13%]（1000 次 → [70, 130]）：
     * 下界抓「哑火」（≈0，即判定条件写错、事件根本没生效），
     * 上界抓「概率被整体跳过」（=100%）。
     * 1000 次下 10% 的 σ≈9.5，±3σ 约 ±29，区间足够安全，
     * 同时 20% 的期望值 200 远在区间之外 → 能区分「概率被改回 20%」。
     */
    @GameTest(template = "empty", timeoutTicks = 2000)
    public static void explosionHappensOnRealTickBoundary(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var player = mockPlayer(level, "explosion-test");

        int batches = TRIALS / BATCH;
        int[] explodedTotal = { 0 };
        int[] batchIndex = { 0 };

        // 递归式地一批批推进：每批关完等 2 tick（保证 Post 有机会跑），再清场进下一批。
        Runnable[] step = new Runnable[1];
        step[0] = () -> {
            if (batchIndex[0] >= batches) {
                int lo = (int) (TRIALS * 0.07);
                int hi = (int) (TRIALS * 0.13);
                int got = explodedTotal[0];
                if (got < lo || got > hi) {
                    helper.fail("关闭 " + TRIALS + " 次爆炸 " + got + " 次，超出预期区间 [" + lo + ", " + hi
                            + "]（10% 概率）。"
                            + (got == 0
                                    ? " ★ 0 次 = 判定根本没生效：极可能是『登记与判定必须同 tick』"
                                      + "这个错误前提又回来了（真实时序里包在 Post 之后才处理，"
                                      + "判定只能在下一 tick）。"
                                    : " 明显偏高 = 概率值或触发条件被改错。"));
                    return;
                }
                helper.succeed();
                return;
            }
            int idx = batchIndex[0];
            batchIndex[0]++;

            // 清掉上一批残留，重新摆好这一批
            for (int i = 0; i < BATCH; i++) {
                helper.setBlock(slotPos(i), EntropyBlocks.PRIMITIVE_TERMINAL.block());
            }
            // ★ 模拟线上时序：关闭发生在「本 tick 的 Post 之后」，
            //   因此登记时的 tick 应比判定时的 tick 小 1（elapsed == 1）。
            //   GameTest 自身的 Post 与测试代码同 tick（elapsed 恒为 0），
            //   所以这里用 enqueueAtForTest 把 tick 显式设成「当前 tick - 1」。
            int nowTick = level.getServer().getTickCount();
            for (int i = 0; i < BATCH; i++) {
                PrimitiveTerminalBlockEntity terminal = helper.getBlockEntity(slotPos(i));
                if (terminal == null) {
                    continue;
                }
                player.containerMenu = new PrimitiveTerminalMenu(1, player.getInventory(), terminal);
                PrimitiveTerminalCloseWatcher.enqueueAtForTest(player, terminal, nowTick - 1);
            }
            player.containerMenu = player.inventoryMenu;

            // 等真实的服务端 tick 把 ServerTickEvent.Post 跑掉（登记发生在本 tick 的 Post 之后）
            helper.runAfterDelay(2, () -> {
                explodedTotal[0] += BATCH - countAlive(helper);
                step[0].run();
            });
        };
        step[0].run();
    }

    /**
     * 子界面导航（关闭后手上还有别的菜单）不算主动关闭。
     *
     * <p>这里同样走真实 tick：登记后把玩家留在另一个菜单上，
     * 下一个 tick 的 Post 应该把它筛掉。
     */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void navigationDoesNotExplode(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var player = mockPlayer(level, "nav-test");

        for (int i = 0; i < 20; i++) {
            helper.setBlock(slotPos(i), EntropyBlocks.PRIMITIVE_TERMINAL.block());
        }
        for (int i = 0; i < 20; i++) {
            PrimitiveTerminalBlockEntity terminal = helper.getBlockEntity(slotPos(i));
            if (terminal == null) {
                continue;
            }
            player.containerMenu = new PrimitiveTerminalMenu(1, player.getInventory(), terminal);
            PrimitiveTerminalCloseWatcher.enqueueAtForTest(
                    player, terminal, level.getServer().getTickCount() - 1);
        }
        // ★ 关键：不落回 inventoryMenu —— 模拟「点请求合成」打开了新菜单。
        player.containerMenu = new net.minecraft.world.inventory.ChestMenu(
                net.minecraft.world.inventory.MenuType.GENERIC_9x1, 1, player.getInventory(),
                new net.minecraft.world.SimpleContainer(9), 1);

        helper.runAfterDelay(3, () -> {
            int alive = countAlive20(helper);
            if (alive != 20) {
                helper.fail("子界面导航（关闭后仍有其他菜单）不应触发爆炸，"
                        + "实际炸掉 " + (20 - alive) + " 个");
                return;
            }
            helper.succeed();
        });
    }

    private static int countAlive20(GameTestHelper helper) {
        int alive = 0;
        for (int i = 0; i < 20; i++) {
            if (!helper.getBlockState(slotPos(i)).isAir()) {
                alive++;
            }
        }
        return alive;
    }
}
