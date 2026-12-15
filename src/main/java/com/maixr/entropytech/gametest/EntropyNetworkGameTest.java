package com.maixr.entropytech.gametest;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.blockentity.networking.ControllerBlockEntity;
import appeng.me.GridNode;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.generator.PrimitiveGeneratorBlockEntity;
import com.maixr.entropytech.content.machine.PrimitiveDriveBlockEntity;
import com.maixr.entropytech.registry.EntropyBlocks;
import com.maixr.entropytech.registry.EntropyBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 冒烟测试：证明本模组的方块<b>真的能连成一张 ME 网络</b>。
 *
 * <h2>为什么非要有这组测试</h2>
 * 本模组曾经有一个致命缺陷：方块实体没有登记
 * {@code AECapabilities.IN_WORLD_GRID_NODE_HOST}，导致 AE2 的
 * {@code InWorldGridNode#findInWorldConnections()} 找不到邻居 ——
 * 每个方块各自成为孤立的「1 节点网络」，表现为「发电机不产电、机器不收电、
 * 驱动器不读盘、控制器不延生频道」。
 *
 * <p>这个缺陷<b>静态检查完全看不出来</b>：jar 里文件齐全、字节码正确、没有异常、
 * 日志干净。只有真的把方块放进世界、真的去数「一张网里有几个节点」，才会暴露。
 * 所以这些断言全部围绕「节点是否真的互相连上」来写。
 *
 * <p>用 {@code runGameTestServer} 运行（headless 专用服务端）：
 * <pre>gradlew runGameTestServer</pre>
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EntropyNetworkGameTest {

    private EntropyNetworkGameTest() {
    }

    /** 模板：全用 {@code minecraft:empty}（结构为空，测试里自己摆方块）。 */
    private static final String EMPTY = "empty";

    /**
     * 数一张网里的节点数。
     *
     * <p>{@code IGrid#getNodes()} 返回的是 {@link Iterable}（不是 Collection），
     * 所以不能直接 {@code .size()} —— 必须自己遍历。
     */
    private static int nodeCount(IGrid grid) {
        int n = 0;
        for (IGridNode ignored : grid.getNodes()) {
            n++;
        }
        return n;
    }

    /**
     * <b>核心回归</b>：发电机 + 驱动器相邻放置后，必须处于<b>同一张网络</b>。
     *
     * <p>这就是那个致命缺陷的直接判据：修复前两者节点数各自为 1、
     * {@code getGrid()} 不同；修复后它们共享同一张网。
     */
    @GameTest(template = EMPTY, timeoutTicks = 200)
    public static void generatorAndDriveShareOneGrid(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();

        BlockPos genPos = new BlockPos(1, 1, 1);
        BlockPos drivePos = new BlockPos(2, 1, 1);

        helper.setBlock(genPos, EntropyBlocks.PRIMITIVE_GENERATOR.block());
        helper.setBlock(drivePos, EntropyBlocks.PRIMITIVE_DRIVE.block());

        helper.runAfterDelay(60, () -> {
            PrimitiveGeneratorBlockEntity gen = helper.getBlockEntity(genPos);
            PrimitiveDriveBlockEntity drive = helper.getBlockEntity(drivePos);

            IGridNode genNode = gen == null ? null : gen.getGridNode();
            IGridNode driveNode = drive == null ? null : drive.getGridNode();

            if (genNode == null) {
                helper.fail("发电机没有创建网格节点（getGridNode() == null）—— " +
                        "方块实体可能没登记 IN_WORLD_GRID_NODE_HOST，或实体类型未绑定");
                return;
            }
            if (driveNode == null) {
                helper.fail("驱动器没有创建网格节点（getGridNode() == null）");
                return;
            }

            IGrid genGrid = genNode.getGrid();
            IGrid driveGrid = driveNode.getGrid();

            int genSize = nodeCount(genGrid);
            int driveSize = nodeCount(driveGrid);

            if (genGrid != driveGrid) {
                helper.fail("发电机与驱动器【不在同一张网络】：" +
                        "发电机网络节点数=" + genSize + "，驱动器网络节点数=" + driveSize +
                        "。这正是 IN_WORLD_GRID_NODE_HOST 未登记的症状（各自孤立成 1 节点网络）");
                return;
            }

            if (genSize < 2) {
                helper.fail("相邻方块没有连成一张网：网络节点数=" + genSize + "（期望 >= 2）");
                return;
            }

            // 断言节点数恰好为 2：两个方块，没有多余连接。
            helper.assertValueEqual(2, genSize, "同一网络应恰好含 2 个节点");

            helper.succeed();
        });
    }

    /**
     * 发电机能给同一张网供电：放上发电机后，网络应被判定为「有电」。
     *
     * <p>直接验证用户报的「发电机不产电」：AE2 的
     * {@code EnergyService.onServerEndTick} 每 tick 注入 {@code getRate()}，
     * 累积若干 tick 后 {@code isNetworkPowered()} 必须为 true。
     */
    @GameTest(template = EMPTY, timeoutTicks = 300)
    public static void generatorPowersItsNetwork(GameTestHelper helper) {
        BlockPos genPos = new BlockPos(1, 1, 1);

        helper.setBlock(genPos, EntropyBlocks.PRIMITIVE_GENERATOR.block());

        // 等足够久让 EnergyService 注入并刷新 publicHasPower。
        helper.runAfterDelay(100, () -> {
            PrimitiveGeneratorBlockEntity gen = helper.getBlockEntity(genPos);
            if (gen == null) {
                helper.fail("发电机方块实体缺失");
                return;
            }
            IGridNode node = gen.getGridNode();
            if (node == null) {
                helper.fail("发电机没有网格节点");
                return;
            }

            IGrid grid = node.getGrid();
            double avgInjection = grid.getEnergyService().getAvgPowerInjection();

            if (avgInjection <= 0.0) {
                helper.fail("发电机没有向网络注入任何电力（avgPowerInjection=" + avgInjection +
                        "）—— IPassiveEnergyGenerator 可能没被 EnergyService 收走");
                return;
            }

            if (!grid.getEnergyService().isNetworkPowered()) {
                helper.fail("网络仍被判定为『无电』，尽管注入量=" + avgInjection);
                return;
            }

            helper.succeed();
        });
    }

    /**
     * 控制器与相邻设备连通，且控制器被 AE2 认成真正的控制器。
     *
     * <p>验证用户报的「控制器不向外延生频道」：
     * 若控制器与驱动器不在同一网络，或 {@code controllerState} 仍是
     * {@code NO_CONTROLLER}，说明控制器没被认出来。
     */
    @GameTest(template = EMPTY, timeoutTicks = 300)
    public static void controllerConnectsAndIsRecognized(GameTestHelper helper) {
        BlockPos ctrlPos = new BlockPos(1, 1, 1);
        BlockPos genPos = new BlockPos(1, 1, 2);
        BlockPos drivePos = new BlockPos(1, 1, 3);

        helper.setBlock(ctrlPos, EntropyBlocks.PRIMITIVE_CONTROLLER.block());
        helper.setBlock(genPos, EntropyBlocks.PRIMITIVE_GENERATOR.block());
        helper.setBlock(drivePos, EntropyBlocks.PRIMITIVE_DRIVE.block());

        helper.runAfterDelay(120, () -> {
            ControllerBlockEntity ctrl = helper.getBlockEntity(ctrlPos);
            if (ctrl == null) {
                helper.fail("控制器方块实体缺失（应为 appeng 的 ControllerBlockEntity）");
                return;
            }
            IGridNode ctrlNode = ctrl.getGridNode();
            if (ctrlNode == null) {
                helper.fail("控制器没有网格节点");
                return;
            }

            IGrid grid = ctrlNode.getGrid();
            int size = nodeCount(grid);

            if (size < 3) {
                helper.fail("控制器/发电机/驱动器没有连成一张网：节点数=" + size + "（期望 >= 3）");
                return;
            }

            if (grid.getPathingService().getControllerState()
                    == appeng.api.networking.pathing.ControllerState.NO_CONTROLLER) {
                helper.fail("AE2 没有把原始控制器认成控制器（controllerState=NO_CONTROLLER）—— " +
                        "方块实体必须复用 appeng 的 ControllerBlockEntity 本身");
                return;
            }

            helper.succeed();
        });
    }

    /**
     * <b>致命缺陷的反向断言</b>：不登记能力时，两个相邻方块会各自成为 1 节点网络。
     *
     * <p>这条测试用来证明上面三条断言「确实在检验真问题」——
     * 它断言「一张网里的节点数 > 1」，正因为修复前恒为 1 才需要它。
     * 若这条失败，说明整个网络连接机制又坏了。
     */
    @GameTest(template = EMPTY, timeoutTicks = 200)
    public static void adjacentSameTypeBlocksConnect(GameTestHelper helper) {
        BlockPos a = new BlockPos(1, 1, 1);
        BlockPos b = new BlockPos(2, 1, 1);

        helper.setBlock(a, EntropyBlocks.PRIMITIVE_DRIVE.block());
        helper.setBlock(b, EntropyBlocks.PRIMITIVE_DRIVE.block());

        helper.runAfterDelay(60, () -> {
            PrimitiveDriveBlockEntity beA = helper.getBlockEntity(a);
            if (beA == null || beA.getGridNode() == null) {
                helper.fail("驱动器 A 没有网格节点");
                return;
            }
            GridNode nodeA = (GridNode) beA.getGridNode();
            int size = nodeCount(nodeA.getGrid());

            if (size != 2) {
                helper.fail("两个相邻驱动器的网络节点数=" + size + "（期望恰好 2）—— " +
                        "若为 1 说明 IN_WORLD_GRID_NODE_HOST 能力没登记，相邻方块互相找不到");
                return;
            }

            helper.succeed();
        });
    }

    /** 驱动器确实挂载了元件槽（配合上面的联网断言，覆盖「磁盘不读取」）。 */
    @GameTest(template = EMPTY, timeoutTicks = 200)
    public static void driveExposesCellSlots(GameTestHelper helper) {
        BlockPos drivePos = new BlockPos(1, 1, 1);
        BlockPos genPos = new BlockPos(2, 1, 1);

        helper.setBlock(drivePos, EntropyBlocks.PRIMITIVE_DRIVE.block());
        helper.setBlock(genPos, EntropyBlocks.PRIMITIVE_GENERATOR.block());

        helper.runAfterDelay(80, () -> {
            PrimitiveDriveBlockEntity drive = helper.getBlockEntity(drivePos);
            if (drive == null) {
                helper.fail("驱动器方块实体缺失");
                return;
            }
            if (drive.getCellCount() != drive.getTier().slots()) {
                helper.fail("驱动器槽位数=" + drive.getCellCount() +
                        "，与档次 " + drive.getTier() + " 声明的 " + drive.getTier().slots() + " 不一致");
                return;
            }
            // 驱动器带 REQUIRE_CHANNEL：只有真正入网（拿到频道）才会 online。
            IGridNode node = drive.getGridNode();
            if (node == null) {
                helper.fail("驱动器没有网格节点");
                return;
            }
            if (!node.isPowered()) {
                helper.fail("驱动器所在网络仍未被判定为有电（isPowered=false）");
                return;
            }
            helper.succeed();
        });
    }

    /** 占位：保证测试目录不会因为没有可加载类而被跳过（并验证方块注册存在）。 */
    @GameTest(template = EMPTY, timeoutTicks = 100)
    public static void contentIsRegistered(GameTestHelper helper) {
        helper.setBlock(new BlockPos(1, 1, 1), Blocks.STONE);
        if (EntropyBlocks.PRIMITIVE_CONTROLLER == null
                || EntropyBlocks.PRIMITIVE_DRIVE == null
                || EntropyBlocks.PRIMITIVE_TERMINAL == null
                || EntropyBlocks.PRIMITIVE_GENERATOR == null) {
            helper.fail("有方块未注册");
            return;
        }
        if (EntropyBlockEntities.PRIMITIVE_DRIVE == null
                || EntropyBlockEntities.PRIMITIVE_GENERATOR == null) {
            helper.fail("有方块实体未注册");
            return;
        }
        helper.succeed();
    }
}
