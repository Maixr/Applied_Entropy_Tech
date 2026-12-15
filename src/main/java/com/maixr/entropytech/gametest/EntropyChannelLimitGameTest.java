package com.maixr.entropytech.gametest;

import appeng.api.networking.GridFlags;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.machine.PrimitiveTerminalBlockEntity;
import com.maixr.entropytech.registry.EntropyBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 频道行为回归：把「每面 2 频道」这条设计约束钉成可执行断言。
 *
 * <h2>为什么值得单独测</h2>
 * 实机出现过「设备紧贴控制器却显示『缺少频道』」。定位后确认这不是 bug，而是
 * <b>设计使然</b>：{@code GridNode.setControllerRoute} 在父节点是控制器时把
 * {@code highestSimilarAncestor} 置空，于是<b>紧贴控制器的那一个节点</b>成为整条
 * 子树瓶颈检查的根，我们的 mixin 把它的 {@code getMaxChannels()} 压到 2 ——
 * 也就是「从控制器某一个面引出的整段，一共只有 2 个频道名额」，而不是每根线缆各 2 个。
 *
 * <p>这条约束很容易在改动 mixin / 控制器方块后静默失效（比如变成 8 或 0），
 * 所以用测试把它固定下来：<b>同一面第 3 台需频道设备必须拿不到频道</b>。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EntropyChannelLimitGameTest {

    private EntropyChannelLimitGameTest() {
    }

    /** 同一面上前 2 台设备拿到频道，第 3 台必须拿不到（缺少频道）。 */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void thirdDeviceOnSameFaceGetsNoChannel(GameTestHelper helper) {
        BlockPos ctrlPos = new BlockPos(1, 1, 1);
        BlockPos genPos = new BlockPos(1, 1, 2);

        helper.setBlock(ctrlPos, EntropyBlocks.PRIMITIVE_CONTROLLER.block());
        helper.setBlock(genPos, EntropyBlocks.PRIMITIVE_GENERATOR.block());

        BlockPos[] devs = {
                new BlockPos(2, 1, 1),
                new BlockPos(3, 1, 1),
                new BlockPos(4, 1, 1),
        };
        for (BlockPos p : devs) {
            helper.setBlock(p, EntropyBlocks.PRIMITIVE_TERMINAL.block());
        }

        helper.runAfterDelay(200, () -> {
            int[] used = new int[3];
            boolean[] meets = new boolean[3];
            for (int i = 0; i < 3; i++) {
                PrimitiveTerminalBlockEntity t = helper.getBlockEntity(devs[i]);
                if (t == null || t.getGridNode() == null) {
                    helper.fail("第 " + i + " 台终端没有网格节点");
                    return;
                }
                IGridNode n = t.getGridNode();
                used[i] = n.getUsedChannels();
                meets[i] = n.meetsChannelRequirements();
            }

            // 前两台必须拿到频道（同一面共 2 个名额）。
            if (!meets[0] || !meets[1]) {
                helper.fail("同一面前 2 台设备应拿到频道，实际 meets=" + meets[0] + "," + meets[1]
                        + " used=" + used[0] + "," + used[1]);
                return;
            }
            // 第 3 台必须拿不到 —— 这正是「每面 2 频道」的语义。
            if (meets[2]) {
                helper.fail("第 3 台设备不应拿到频道（每面仅 2 个名额），但它 meets=true, used=" + used[2]
                        + "。若你刚刚放宽了 CHANNELS_PER_CONNECTION，这条断言需要同步更新");
                return;
            }
            helper.succeed();
        });
    }

    /** 无控制器时走 ad-hoc：设备应能拿到频道（上限为 ChannelMode 的 8）。 */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void adHocNetworkGivesChannels(GameTestHelper helper) {
        BlockPos genPos = new BlockPos(1, 1, 1);
        BlockPos termPos = new BlockPos(2, 1, 1);
        helper.setBlock(genPos, EntropyBlocks.PRIMITIVE_GENERATOR.block());
        helper.setBlock(termPos, EntropyBlocks.PRIMITIVE_TERMINAL.block());

        helper.runAfterDelay(200, () -> {
            PrimitiveTerminalBlockEntity t = helper.getBlockEntity(termPos);
            if (t == null || t.getGridNode() == null) {
                helper.fail("终端没有网格节点");
                return;
            }
            IGridNode n = t.getGridNode();
            IGrid g = n.getGrid();
            if (!n.meetsChannelRequirements()) {
                helper.fail("无控制器网络里终端应满足频道要求，实际 used=" + n.getUsedChannels()
                        + " max=" + n.getMaxChannels()
                        + " controllerState=" + g.getPathingService().getControllerState());
                return;
            }
            if (!n.isPowered()) {
                helper.fail("无控制器网络里终端应已供能（发电机紧贴）");
                return;
            }
            helper.succeed();
        });
    }

    /**
     * 发电机速率常量必须是 10.0，且在该负载下网络确实"有电"。
     *
     * <p><b>为什么不直接断言 avgInjection >= 10</b>：{@code avgInjection} 反映的是
     * <b>实际被消耗掉的电量</b>，不是发电机的额定出力 —— AE2 只在有需求时注入
     * （{@code EnergyService.onServerEndTick → injectPower(getRate())}，但注入会被
     * requester 收走，未消耗的部分不累加进平均值）。空载时它接近 0 是正常现象。
     *
     * <p>所以这里分两步：① 直接读常量值（编译期常量，可防回退）；
     * ② 给一个已知负载（控制器 2.0 + 终端 1.0 = 3.0），断言网络仍被判定为有电 ——
     * 若发电量被降到负载以下，这条会失败。
     */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void generatorRateSupportsRealLoad(GameTestHelper helper) {
        // ① 额定出力常量不得回退。
        helper.assertValueEqual(10.0D,
                com.maixr.entropytech.content.generator.PrimitiveGeneratorBlockEntity.RATE,
                "发电机额定出力应为 10.0 AE/tick");

        // ② 带负载时网络必须真的有电。
        BlockPos genPos = new BlockPos(1, 1, 1);
        BlockPos termPos = new BlockPos(2, 1, 1);
        helper.setBlock(genPos, EntropyBlocks.PRIMITIVE_GENERATOR.block());
        helper.setBlock(termPos, EntropyBlocks.PRIMITIVE_TERMINAL.block());

        helper.runAfterDelay(150, () -> {
            com.maixr.entropytech.content.generator.PrimitiveGeneratorBlockEntity gen =
                    helper.getBlockEntity(genPos);
            PrimitiveTerminalBlockEntity term = helper.getBlockEntity(termPos);
            if (gen == null || gen.getGridNode() == null) {
                helper.fail("发电机没有网格节点");
                return;
            }
            IGrid g = gen.getGridNode().getGrid();
            if (!g.getEnergyService().isNetworkPowered()) {
                helper.fail("带负载时网络应被判定为有电，实际 isNetworkPowered=false");
                return;
            }
            if (term == null || term.getGridNode() == null || !term.getGridNode().isOnline()) {
                helper.fail("终端应已在线（发电量足够支撑其闲置耗电）");
                return;
            }
            helper.succeed();
        });
    }

    /**
     * <b>电力预算回归</b>：满配（控制器 2.0 + 驱动器 1.0 + 终端 1.0 = 4.0）时，
     * 发电机 10.0 必须让网络<b>长时间</b>保持有电，缓冲不能见底。
     *
     * <p>实机曾出现「终端报『设备供能不足』」而频道正常 —— 现场数据是
     * {@code avgInjection=0.55 < avgUsage=1.44}、{@code isNetworkPowered=false}。
     * 这条测试把「额定出力必须覆盖满配负载」钉死，防止以后调参把发电量降回去。
     */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void fullLoadStaysPoweredOverTime(GameTestHelper helper) {
        BlockPos genPos = new BlockPos(1, 1, 1);
        BlockPos ctrlPos = new BlockPos(2, 1, 1);
        BlockPos drivePos = new BlockPos(3, 1, 1);
        BlockPos termPos = new BlockPos(4, 1, 1);

        helper.setBlock(genPos, EntropyBlocks.PRIMITIVE_GENERATOR.block());
        helper.setBlock(ctrlPos, EntropyBlocks.PRIMITIVE_CONTROLLER.block());
        helper.setBlock(drivePos, EntropyBlocks.PRIMITIVE_DRIVE.block());
        helper.setBlock(termPos, EntropyBlocks.PRIMITIVE_TERMINAL.block());

        // 等足够久：让 EnergyService 完成公开状态切换（需要连续 30 tick 有电）,
        // 再给一段观察期确认没有掉电。
        helper.runAfterDelay(400, () -> {
            com.maixr.entropytech.content.generator.PrimitiveGeneratorBlockEntity gen =
                    helper.getBlockEntity(genPos);
            PrimitiveTerminalBlockEntity term = helper.getBlockEntity(termPos);
            if (gen == null || gen.getGridNode() == null) {
                helper.fail("发电机没有网格节点");
                return;
            }
            IGrid g = gen.getGridNode().getGrid();
            var es = g.getEnergyService();

            // 额定出力必须 >= 满配负载（4.0），否则缓冲迟早见底。
            if (com.maixr.entropytech.content.generator.PrimitiveGeneratorBlockEntity.RATE < 4.0) {
                helper.fail("发电机额定出力 " + com.maixr.entropytech.content.generator.PrimitiveGeneratorBlockEntity.RATE
                        + " 低于满配负载 4.0，会持续掉电");
                return;
            }
            if (!es.isNetworkPowered()) {
                helper.fail("满配运行 400 tick 后网络仍被判为无电：avgInjection=" + es.getAvgPowerInjection()
                        + " avgUsage=" + es.getAvgPowerUsage()
                        + " stored=" + es.getStoredPower() + "/" + es.getMaxStoredPower());
                return;
            }
            if (term == null || term.getGridNode() == null || !term.getGridNode().isOnline()) {
                helper.fail("满配下终端应保持在线");
                return;
            }
            // 发电机必须真的被 EnergyService 收走（否则永远不注入）。
            if (gen.getGridNode().getService(appeng.api.networking.energy.IPassiveEnergyGenerator.class) == null) {
                helper.fail("发电机的 IPassiveEnergyGenerator 服务没有挂到网格节点上，永远不会注入电力");
                return;
            }
            helper.succeed();
        });
    }

    private static int count(IGrid grid) {
        int n = 0;
        for (IGridNode ignored : grid.getNodes()) {
            n++;
        }
        return n;
    }
}
