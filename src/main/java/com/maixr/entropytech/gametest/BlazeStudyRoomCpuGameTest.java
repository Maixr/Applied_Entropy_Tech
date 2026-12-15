package com.maixr.entropytech.gametest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.crafting.BlazeStudyRoomBlockEntity;
import com.maixr.entropytech.content.machine.PrimitiveDriveBlockEntity;
import com.maixr.entropytech.registry.EntropyBlocks;

import appeng.api.config.Actionable;
import appeng.api.config.CpuSelectionMode;
import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.CraftingJobStatus;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.crafting.ICraftingService;
import appeng.api.networking.crafting.ICraftingSimulationRequester;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.core.network.clientbound.CraftingStatusPacket;
import appeng.me.helpers.MachineSource;
import appeng.menu.me.crafting.CraftingCPUMenu;
import appeng.menu.me.crafting.CraftingStatus;
import appeng.menu.me.crafting.CraftingStatusEntry;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 烈焰人自习室 = <b>真正的合成 CPU</b>（阶段 A）的验收测试。
 *
 * <p>四条测试分别对应四个硬指标：
 * <ol>
 *   <li>{@link #studyRoomJoinsGridAndAppearsAsCpu} —— 接进 ME 网络（占 1 频道）并出现在
 *       {@code ICraftingService.getCpus()}。</li>
 *   <li>{@link #heatLevelScalesStorageAndParallel} —— 加热档位实时决定
 *       {@code getAvailableStorage()} / {@code getCoProcessors()}
 *       （256B/0、1024B/2、4096B/4）。</li>
 *   <li>{@link #cpuRunsCraftingJobToCompletion} —— 真提交一个「1 木板 → 4 木棍」的合成任务：
 *       输入真的从网络抽出、样板真的推给 {@code ICraftingProvider}、产出真的回流、
 *       最终产物真的落到网络里。</li>
 *   <li>{@link #cpuCancelReturnsInputsAndGoesIdle} —— 取消后状态回到待机、材料退回网络。</li>
 * </ol>
 *
 * <h2>两个「必须等」的地方（否则测试会假红）</h2>
 * <ol>
 *   <li><b>等网络安定</b>：节点建立 → 寻路重算 → 频道分配 → 存储挂载，都在服务器 tick 里推进，
 *       刚摆下去就断言必然失败（{@link #SETTLE_TICKS}）。</li>
 *   <li><b>等合成缓存刷新</b>：AE2 的 {@code NetworkCraftingSimulationState} 在<b>没有玩家动作源</b>时
 *       读的是 {@code IStorageService.getCachedInventory()}（缓存快照，不是实时库存）。
 *       刚 insert 完木板立刻算计划，缓存里还是 0 → 计划退化成「缺料模拟计划」
 *       （{@code plan.simulation() == true}）→ {@code submitJob} 直接返回 INCOMPLETE_PLAN。
 *       这就是本轮第一次跑测试时的真实失败原因。</li>
 * </ol>
 *
 * <h2>为什么「推样板」用一个测试替身，而不是摆分子装配室</h2>
 * 属于本模组这一段的是：抽料 → 推样板 → 登记等待 → 接收产出 → 交付。
 * 「样板推出去以后机器多久做出产物」属于 AE2 / 机器的代码。用一个
 * {@link DelayedProvider}（立即接受样板、产出延后一个 pump 周期送回网络）能把这层
 * 时间不确定性拿掉，让测试稳定地只检验我们这一段；送回网络走的是<b>真实路径</b>
 * （{@code grid.getStorageService().getInventory().insert(...)}
 * → {@code CraftingServiceStorage} → {@code CraftingService.insertIntoCpus} → CPU.insert），
 * 而不是直接调 CPU 的内部方法。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BlazeStudyRoomCpuGameTest {

    private static final String EMPTY = "empty";

    /** 网络里东西摆好后等多久（寻路重算 + 频道分配 + 存储挂载）。 */
    private static final int SETTLE_TICKS = 40;
    /** 插入物品后等多久再算合成计划（等 AE2 的库存缓存刷新）。 */
    private static final int CACHE_REFRESH_TICKS = 10;

    private BlazeStudyRoomCpuGameTest() {
    }

    // ==================================================================
    // ① 入网 + 出现在 CPU 列表
    // ==================================================================

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public static void studyRoomJoinsGridAndAppearsAsCpu(GameTestHelper helper) {
        BlockPos cellPos = new BlockPos(1, 1, 1);
        BlockPos cpuPos = new BlockPos(2, 1, 1);
        helper.setBlock(cellPos, AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.setBlock(cpuPos, EntropyBlocks.BLAZE_STUDY_ROOM.block());
        setHeat(helper, cpuPos, BlazeBurnerBlock.HeatLevel.FADING);

        helper.runAfterDelay(SETTLE_TICKS, () -> {
            BlazeStudyRoomBlockEntity be = helper.getBlockEntity(cpuPos);
            if (be == null) {
                helper.fail("烈焰人自习室方块实体缺失");
                return;
            }
            IGridNode node = be.getActionableNode();
            if (node == null) {
                helper.fail("自习室没有网格节点（getActionableNode() == null）——"
                        + "可能 IN_WORLD_GRID_NODE_HOST 能力没登记，或节点没在首 tick 建立");
                return;
            }
            IGrid grid = node.getGrid();
            int nodes = 0;
            for (IGridNode ignored : grid.getNodes()) {
                nodes++;
            }
            if (nodes < 2) {
                helper.fail("自习室没有和能量元件连成一张网：节点数=" + nodes);
                return;
            }
            if (!node.isActive()) {
                helper.fail("自习室节点不在线（isActive=false）：isPowered=" + node.isPowered()
                        + " channels=" + node.getUsedChannels() + "/" + node.getMaxChannels()
                        + " meetsChannelRequirements=" + node.meetsChannelRequirements()
                        + " gridBooted=" + node.hasGridBooted());
                return;
            }
            if (!node.meetsChannelRequirements() || node.getUsedChannels() < 1) {
                helper.fail("自习室没有占到频道：used=" + node.getUsedChannels()
                        + "（应 >= 1，说明 REQUIRE_CHANNEL 生效）");
                return;
            }

            ICraftingService craftingService = grid.getCraftingService();
            boolean found = false;
            for (ICraftingCPU cpu : craftingService.getCpus()) {
                if (cpu == be) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                StringBuilder listing = new StringBuilder();
                for (ICraftingCPU cpu : craftingService.getCpus()) {
                    listing.append(" [").append(cpu.getClass().getSimpleName()).append(']');
                }
                helper.fail("自习室没有出现在终端 CPU 列表里（getCpus() 里共 "
                        + craftingService.getCpus().size() + " 台：" + listing + "）"
                        + "—— thunderbolt 的 ExtendedCraftingCpuClusterProvider 可能没被识别");
                return;
            }
            helper.succeed();
        });
    }

    // ==================================================================
    // ② 加热档位 → 存储 / 并行
    // ==================================================================

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public static void heatLevelScalesStorageAndParallel(GameTestHelper helper) {
        BlockPos cpuPos = new BlockPos(1, 1, 1);
        helper.setBlock(cpuPos, EntropyBlocks.BLAZE_STUDY_ROOM.block());

        helper.runAfterDelay(5, () -> {
            BlazeStudyRoomBlockEntity be = helper.getBlockEntity(cpuPos);
            if (be == null) {
                helper.fail("烈焰人自习室方块实体缺失");
                return;
            }
            // 冻结燃料逻辑：否则 BlazeBurnerBlockEntity.tick() 每 tick 会按燃料把 HEAT_LEVEL 改回去，
            // 手动设的档位活不过一 tick（Create 的既有行为，不是 bug）。
            be.isCreative = true;

            String failure = checkHeat(helper, cpuPos, be, BlazeBurnerBlock.HeatLevel.NONE, 256L, 0);
            if (failure == null) {
                failure = checkHeat(helper, cpuPos, be, BlazeBurnerBlock.HeatLevel.KINDLED, 1024L, 2);
            }
            if (failure == null) {
                failure = checkHeat(helper, cpuPos, be, BlazeBurnerBlock.HeatLevel.SEETHING, 4096L, 4);
            }
            if (failure != null) {
                helper.fail(failure);
                return;
            }
            helper.succeed();
        });
    }

    /** 改档位并断言存储/并行；返回 null 表示通过。 */
    private static String checkHeat(GameTestHelper helper, BlockPos pos, BlazeStudyRoomBlockEntity be,
            BlazeBurnerBlock.HeatLevel heat, long expectedStorage, int expectedParallel) {
        setHeat(helper, pos, heat);
        if (be.storageBytes() != expectedStorage) {
            return "档位 " + heat + " 的存储应为 " + expectedStorage + "B，实际 " + be.storageBytes() + "B";
        }
        if (be.parallel() != expectedParallel) {
            return "档位 " + heat + " 的并行应为 " + expectedParallel + "，实际 " + be.parallel();
        }
        if (be.getAvailableStorage() != expectedStorage) {
            return "档位 " + heat + " 空闲时 getAvailableStorage() 应为 " + expectedStorage
                    + "，实际 " + be.getAvailableStorage();
        }
        if (be.getCoProcessors() != expectedParallel) {
            return "档位 " + heat + " 的 getCoProcessors() 应为 " + expectedParallel
                    + "，实际 " + be.getCoProcessors();
        }
        return null;
    }

    private static void setHeat(GameTestHelper helper, BlockPos pos, BlazeBurnerBlock.HeatLevel heat) {
        BlockState state = helper.getBlockState(pos);
        if (state.hasProperty(BlazeBurnerBlock.HEAT_LEVEL) && state.getValue(BlazeBurnerBlock.HEAT_LEVEL) != heat) {
            helper.getLevel().setBlock(helper.absolutePos(pos),
                    state.setValue(BlazeBurnerBlock.HEAT_LEVEL, heat), 3);
        }
    }

    // ==================================================================
    // ③ 真跑一个合成任务
    // ==================================================================

    @GameTest(template = EMPTY, timeoutTicks = 600)
    public static void cpuRunsCraftingJobToCompletion(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos cellPos = new BlockPos(1, 1, 1);
        BlockPos cpuPos = new BlockPos(2, 1, 1);
        BlockPos drivePos = new BlockPos(3, 1, 1);

        helper.setBlock(cellPos, AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.setBlock(cpuPos, EntropyBlocks.BLAZE_STUDY_ROOM.block());
        helper.setBlock(drivePos, EntropyBlocks.PRIMITIVE_DRIVE.block());
        setHeat(helper, cpuPos, BlazeBurnerBlock.HeatLevel.SEETHING);

        helper.runAfterDelay(SETTLE_TICKS, () -> {
            BlazeStudyRoomBlockEntity be = helper.getBlockEntity(cpuPos);
            var drive = helper.getBlockEntity(drivePos);
            if (be == null || !(drive instanceof PrimitiveDriveBlockEntity primDrive)) {
                helper.fail("方块实体缺失：自习室=" + be + " 驱动器=" + drive);
                return;
            }
            // 冻结燃料逻辑后必须【重新】设档位：摆下去到现在的 40 tick 里，
            // BlazeBurnerBlockEntity.tick() 已经按「没燃料」把 HEAT_LEVEL 改回 NONE 了
            // （Create 的既有行为）。不重设就会拿到 256B/0 并行而不是 4096B/4。
            be.isCreative = true;
            setHeat(helper, cpuPos, BlazeBurnerBlock.HeatLevel.SEETHING);
            IGridNode node = be.getActionableNode();
            if (node == null || !node.isActive()) {
                helper.fail("自习室节点不在线，无法提交任务");
                return;
            }
            IGrid grid = node.getGrid();
            // 给驱动器插一张 1k 元件 —— 网络才有地方存木板
            primDrive.getInternalInventory().setItemDirect(0, new ItemStack(AEItems.ITEM_CELL_1K.asItem(), 1));

            helper.runAfterDelay(20, () -> {
                IActionSource src = new MachineSource(be);
                MEStorage storage = grid.getStorageService().getInventory();
                AEItemKey planks = AEItemKey.of(Items.OAK_PLANKS);
                AEItemKey sticks = AEItemKey.of(Items.STICK);
                if (storage.insert(planks, 1L, Actionable.MODULATE, src) != 1L) {
                    helper.fail("网络存储没接收木板 —— 驱动器没有挂载 1k 元件，"
                            + "后面的抽料断言就没意义");
                    return;
                }

                // 一个「1 木板 → 4 木棍」的处理样板，注册成全局样板供应器
                ItemStack patternStack = PatternDetailsHelper.encodeProcessingPattern(
                        List.of(new GenericStack(planks, 1L)),
                        List.of(new GenericStack(sticks, 4L)));
                IPatternDetails details = PatternDetailsHelper.decodePattern(patternStack, level);
                if (details == null) {
                    helper.fail("样板解码失败");
                    return;
                }
                DelayedProvider provider = new DelayedProvider(details);
                grid.getCraftingService().addGlobalCraftingProvider(provider);

                helper.runAfterDelay(CACHE_REFRESH_TICKS, () -> {
                    long cached = grid.getStorageService().getCachedInventory().get(planks);
                    if (cached < 1L) {
                        helper.fail("AE2 的库存缓存里看不到木板（cached=" + cached
                                + "）—— 等再久也没用，说明存储挂载本身有问题");
                        return;
                    }
                    ICraftingService craftingService = grid.getCraftingService();
                    Future<ICraftingPlan> future = craftingService.beginCraftingCalculation(
                            level, () -> src, sticks, 4L, CalculationStrategy.REPORT_MISSING_ITEMS);
                    pollPlan(helper, future, 40, plan -> {
                        if (plan.simulation()) {
                            helper.fail("算出来的是「缺料模拟计划」（simulation=true，缺 "
                                    + plan.missingItems().size() + " 种料），无法提交");
                            return;
                        }
                        ICraftingSubmitResult result = craftingService.submitJob(plan, null, be, true, src);
                        if (!result.successful()) {
                            helper.fail("提交合成任务失败：" + result.errorCode());
                            return;
                        }
                        if (!be.isBusy()) {
                            helper.fail("提交成功但 isBusy() 仍为 false");
                            return;
                        }
                        CraftingJobStatus status = be.getJobStatus();
                        if (status == null) {
                            helper.fail("有任务但 getJobStatus() 为 null");
                            return;
                        }
                        if (status.totalItems() <= 0L) {
                            helper.fail("任务总件数应 > 0，实际 " + status.totalItems());
                            return;
                        }
                        if (be.getAvailableStorage() != 4096L - plan.bytes()) {
                            helper.fail("有任务时 getAvailableStorage() 应扣掉预留字节：期望 "
                                    + (4096L - plan.bytes()) + "，实际 " + be.getAvailableStorage());
                            return;
                        }
                        pump(helper, storage, src, provider, be, planks, 60);
                    });
                });
            });
        });
    }

    /**
     * 每 2 tick：把上一次推样板产生的产出送回网络（走真实插入路径），
     * 直到任务结束或次数用尽。真实世界里「做出产物再插回网络」的是机器 / 接口。
     */
    private static void pump(GameTestHelper helper, MEStorage storage, IActionSource src,
            DelayedProvider provider, BlazeStudyRoomBlockEntity be, AEItemKey planks, int remaining) {
        provider.flush(storage, src);

        if (!be.isBusy()) {
            if (be.getJobStatus() != null) {
                helper.fail("isBusy()==false 但 getJobStatus() 仍非 null");
                return;
            }
            long sticks = storage.extract(AEItemKey.of(Items.STICK), 4L, Actionable.SIMULATE, src);
            if (sticks != 4L) {
                helper.fail("任务结束但网络里只有 " + sticks + "/4 个木棍（产出没有真正交付）");
                return;
            }
            long leftoverPlanks = storage.extract(planks, Long.MAX_VALUE, Actionable.SIMULATE, src);
            if (leftoverPlanks != 0L) {
                helper.fail("任务结束后网络里还剩 " + leftoverPlanks + " 个木板（输入没有被消耗）");
                return;
            }
            if (be.getAvailableStorage() != 4096L) {
                helper.fail("任务结束后存储没有全部释放：getAvailableStorage()=" + be.getAvailableStorage());
                return;
            }
            // Jade 第一行「已完成」的数据来源（完成后的 100 tick 内为 FINISHED）
            if (be.cpuState() != BlazeStudyRoomBlockEntity.CpuState.FINISHED) {
                helper.fail("任务刚完成，cpuState() 应为 FINISHED，实际 " + be.cpuState());
                return;
            }
            // Jade 第二行 mm:ss 的格式化
            String bad = checkFormat();
            if (bad != null) {
                helper.fail(bad);
                return;
            }
            helper.succeed();
            return;
        }
        if (remaining <= 0) {
            helper.fail("合成任务在超时前没有完成；isBusy=" + be.isBusy()
                    + " jobStatus=" + be.getJobStatus()
                    + " 已推样板=" + provider.pushedPatterns
                    + " 已送产出=" + provider.deliveredStacks);
            return;
        }
        helper.runAfterDelay(2, () -> pump(helper, storage, src, provider, be, planks, remaining - 1));
    }

    // ==================================================================
    // ④ 取消
    // ==================================================================

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public static void cpuCancelReturnsInputsAndGoesIdle(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos cellPos = new BlockPos(1, 1, 1);
        BlockPos cpuPos = new BlockPos(2, 1, 1);
        BlockPos drivePos = new BlockPos(3, 1, 1);

        helper.setBlock(cellPos, AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.setBlock(cpuPos, EntropyBlocks.BLAZE_STUDY_ROOM.block());
        helper.setBlock(drivePos, EntropyBlocks.PRIMITIVE_DRIVE.block());
        setHeat(helper, cpuPos, BlazeBurnerBlock.HeatLevel.KINDLED);

        helper.runAfterDelay(SETTLE_TICKS, () -> {
            BlazeStudyRoomBlockEntity be = helper.getBlockEntity(cpuPos);
            var drive = helper.getBlockEntity(drivePos);
            if (be == null || !(drive instanceof PrimitiveDriveBlockEntity primDrive)) {
                helper.fail("方块实体缺失");
                return;
            }
            be.isCreative = true;
            setHeat(helper, cpuPos, BlazeBurnerBlock.HeatLevel.KINDLED);
            IGridNode node = be.getActionableNode();
            if (node == null || !node.isActive()) {
                helper.fail("自习室节点不在线");
                return;
            }
            IGrid grid = node.getGrid();
            primDrive.getInternalInventory().setItemDirect(0, new ItemStack(AEItems.ITEM_CELL_1K.asItem(), 1));

            helper.runAfterDelay(20, () -> {
                IActionSource src = new MachineSource(be);
                MEStorage storage = grid.getStorageService().getInventory();
                AEItemKey planks = AEItemKey.of(Items.OAK_PLANKS);
                AEItemKey sticks = AEItemKey.of(Items.STICK);
                if (storage.insert(planks, 1L, Actionable.MODULATE, src) != 1L) {
                    helper.fail("网络存储没接收木板");
                    return;
                }
                ItemStack patternStack = PatternDetailsHelper.encodeProcessingPattern(
                        List.of(new GenericStack(planks, 1L)),
                        List.of(new GenericStack(sticks, 4L)));
                IPatternDetails details = PatternDetailsHelper.decodePattern(patternStack, level);
                if (details == null) {
                    helper.fail("样板解码失败");
                    return;
                }
                // 故意不注册任何供应器：样板进不了任何机器，任务会停在「等机器」，
                // 正好用来测取消（不会被瞬间做完）。
                ICraftingService craftingService = grid.getCraftingService();
                craftingService.addGlobalCraftingProvider(new DelayedProvider(details) {
                    @Override
                    public boolean pushPattern(IPatternDetails pattern, KeyCounter[] craftingContainer) {
                        return false;
                    }
                });

                helper.runAfterDelay(CACHE_REFRESH_TICKS, () -> {
                    long cached = grid.getStorageService().getCachedInventory().get(planks);
                    if (cached < 1L) {
                        helper.fail("AE2 的库存缓存里看不到木板（cached=" + cached + "）");
                        return;
                    }
                    Future<ICraftingPlan> future = craftingService.beginCraftingCalculation(
                            level, () -> src, sticks, 4L, CalculationStrategy.REPORT_MISSING_ITEMS);
                    pollPlan(helper, future, 40, plan -> {
                        if (plan.simulation()) {
                            helper.fail("算出来的是「缺料模拟计划」，无法提交");
                            return;
                        }
                        ICraftingSubmitResult result = craftingService.submitJob(plan, null, be, true, src);
                        if (!result.successful()) {
                            helper.fail("提交合成任务失败：" + result.errorCode());
                            return;
                        }
                        if (!be.isBusy()) {
                            helper.fail("任务刚提交就不忙了（isBusy=false），取消测试无意义");
                            return;
                        }
                        helper.runAfterDelay(10, () -> {
                            be.cancelJob();
                            if (be.isBusy()) {
                                helper.fail("cancelJob() 之后 isBusy() 仍为 true");
                                return;
                            }
                            if (be.getJobStatus() != null) {
                                helper.fail("cancelJob() 之后 getJobStatus() 仍非 null");
                                return;
                            }
                            helper.runAfterDelay(10, () -> {
                                long back = storage.extract(planks, Long.MAX_VALUE, Actionable.SIMULATE, src);
                                if (back != 1L) {
                                    helper.fail("取消后木板没有退回网络：网络里只有 " + back + " 个");
                                    return;
                                }
                                if (be.getAvailableStorage() != 1024L) {
                                    helper.fail("取消后存储没有释放：getAvailableStorage()="
                                            + be.getAvailableStorage());
                                    return;
                                }
                                if (be.cpuState() != BlazeStudyRoomBlockEntity.CpuState.IDLE) {
                                    helper.fail("取消后 cpuState() 应为 IDLE，实际 " + be.cpuState());
                                    return;
                                }
                                if (be.estimatedRemainingSeconds() != -1L) {
                                    helper.fail("没有任务时剩余时间应为 -1（Jade 显示 --），实际 "
                                            + be.estimatedRemainingSeconds());
                                    return;
                                }
                                helper.succeed();
                            });
                        });
                    });
                });
            });
        });
    }

    // ==================================================================
    // ⑤ 合成状态界面：逐物品明细（0.16.6）
    // ==================================================================

    /**
     * 「合成状态」界面里应该能看到逐物品的 <b>已存 / 进行中 / 待处理</b>。
     *
     * <p>场景：网络里 1 根原木，样板「1 原木 → 4 木板」+「1 木板 → 4 木棍」，目标 4 根木棍。
     * 供应器收下样板但<b>永不把产物送回来</b>，所以任务停在「等机器」，状态可稳定断言。
     *
     * <p>分两段断言，把三列都覆盖到：
     * <ol>
     *   <li><b>提交后（同一 tick，还没推样板）</b>：「已存」= 抽进 CPU 的材料、「进行中」= 计划里
     *       已存在直接交付的料、「待处理」= 剩余样板次数的产出 —— 与 {@code ICraftingPlan}
     *       的 usedItems / emittedItems / patternTimes 一一对应（AE2 自己的口径）。</li>
     *   <li><b>5 tick 后（第一条样板已推出去、产物没回来）</b>：原木被吃掉后该从列表里消失；
     *       木板的「进行中」≥ 4、「待处理」归 0；木棍仍是「待处理 = 4」。</li>
     * </ol>
     * 另外把状态包真的编解码一次 —— 客户端收到的就是这个 {@code CraftingStatusPacket}，
     * 编码都过不去的话界面照样是空的。
     */
    @GameTest(template = EMPTY, timeoutTicks = 600)
    public static void craftingStatusShowsPerItemDetails(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos cellPos = new BlockPos(1, 1, 1);
        BlockPos cpuPos = new BlockPos(2, 1, 1);
        BlockPos drivePos = new BlockPos(3, 1, 1);

        helper.setBlock(cellPos, AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.setBlock(cpuPos, EntropyBlocks.BLAZE_STUDY_ROOM.block());
        helper.setBlock(drivePos, EntropyBlocks.PRIMITIVE_DRIVE.block());
        setHeat(helper, cpuPos, BlazeBurnerBlock.HeatLevel.SEETHING);

        helper.runAfterDelay(SETTLE_TICKS, () -> {
            BlazeStudyRoomBlockEntity be = helper.getBlockEntity(cpuPos);
            var drive = helper.getBlockEntity(drivePos);
            if (be == null || !(drive instanceof PrimitiveDriveBlockEntity primDrive)) {
                helper.fail("方块实体缺失：自习室=" + be + " 驱动器=" + drive);
                return;
            }
            be.isCreative = true;
            setHeat(helper, cpuPos, BlazeBurnerBlock.HeatLevel.SEETHING);
            IGridNode node = be.getActionableNode();
            if (node == null || !node.isActive()) {
                helper.fail("自习室节点不在线，无法提交任务");
                return;
            }
            IGrid grid = node.getGrid();
            primDrive.getInternalInventory().setItemDirect(0, new ItemStack(AEItems.ITEM_CELL_1K.asItem(), 1));

            helper.runAfterDelay(20, () -> {
                IActionSource src = new MachineSource(be);
                MEStorage storage = grid.getStorageService().getInventory();
                AEItemKey log = AEItemKey.of(Items.OAK_LOG);
                AEItemKey planks = AEItemKey.of(Items.OAK_PLANKS);
                AEItemKey sticks = AEItemKey.of(Items.STICK);
                if (storage.insert(log, 1L, Actionable.MODULATE, src) != 1L) {
                    helper.fail("网络存储没接收原木 —— 后面的抽料断言就没意义");
                    return;
                }

                IPatternDetails planksPattern = PatternDetailsHelper.decodePattern(PatternDetailsHelper.encodeProcessingPattern(
                        List.of(new GenericStack(log, 1L)),
                        List.of(new GenericStack(planks, 4L))), level);
                IPatternDetails sticksPattern = PatternDetailsHelper.decodePattern(PatternDetailsHelper.encodeProcessingPattern(
                        List.of(new GenericStack(planks, 1L)),
                        List.of(new GenericStack(sticks, 4L))), level);
                if (planksPattern == null || sticksPattern == null) {
                    helper.fail("样板解码失败");
                    return;
                }
                ICraftingService craftingService = grid.getCraftingService();
                // 两个供应器都「收下样板但永不回流产物」：任务会一直停在等机器
                craftingService.addGlobalCraftingProvider(new DelayedProvider(planksPattern));
                craftingService.addGlobalCraftingProvider(new DelayedProvider(sticksPattern));

                helper.runAfterDelay(CACHE_REFRESH_TICKS, () -> {
                    long cached = grid.getStorageService().getCachedInventory().get(log);
                    if (cached < 1L) {
                        helper.fail("AE2 的库存缓存里看不到原木（cached=" + cached + "）");
                        return;
                    }
                    Future<ICraftingPlan> future = craftingService.beginCraftingCalculation(
                            level, () -> src, sticks, 4L, CalculationStrategy.REPORT_MISSING_ITEMS);
                    pollPlan(helper, future, 40, plan -> {
                        if (plan.simulation()) {
                            helper.fail("算出来的是「缺料模拟计划」");
                            return;
                        }
                        ICraftingSubmitResult result = craftingService.submitJob(plan, null, be, true, src);
                        if (!result.successful()) {
                            helper.fail("提交合成任务失败：" + result.errorCode());
                            return;
                        }

                        // ---- 阶段 1：提交后同一 tick（还没推样板）----
                        String failure = checkStatusAgainstPlan(be, plan, log, planks, sticks);
                        if (failure != null) {
                            helper.fail(failure);
                            return;
                        }
                        String wireFailure = checkStatusPacketRoundTrip(level, be);
                        if (wireFailure != null) {
                            helper.fail(wireFailure);
                            return;
                        }

                        // ---- 阶段 2：第一条样板已推出去、产物没回来 ----
                        helper.runAfterDelay(5, () -> {
                            String afterPush = checkStatusAfterFirstPush(be, log, planks, sticks);
                            if (afterPush != null) {
                                helper.fail(afterPush);
                                return;
                            }
                            helper.succeed();
                        });
                    });
                });
            });
        });
    }

    // ==================================================================
    // ⑥ 界面上的「取消」要真的到达 cancelJob()（0.16.6）
    // ==================================================================

    /**
     * 「合成状态」界面上的取消按钮：{@code CraftingCPUMenu.cancelCrafting()} 在客户端只发
     * {@code sendClientAction("cancelCrafting")}，服务端那一半原本是 {@code else if (this.cpu != null)}
     * —— 我们的 CPU 不可能是 {@code CraftingCPUCluster}，那个字段恒为 null，所以点了没反应。
     *
     * <p>这条测试直接把「界面选中了这台 CPU」这一步喂给菜单（{@code setCPU} 是 protected，
     * 用反射调同一个入口），然后调菜单的 {@code cancelCrafting()}，断言任务真的被取消。
     *
     * <p>顺带验「不劫持别人的 CPU」：先切到一个不是我们的 {@link ICraftingCPU}，再点取消，
     * 自习室的任务必须<b>还在</b>（说明 {@code @Unique} 缓存已释放、调用回到了原版分支）。
     */
    @GameTest(template = EMPTY, timeoutTicks = 400)
    public static void craftingStatusMenuCancelReachesCancelJob(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos cellPos = new BlockPos(1, 1, 1);
        BlockPos cpuPos = new BlockPos(2, 1, 1);
        BlockPos drivePos = new BlockPos(3, 1, 1);

        helper.setBlock(cellPos, AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.setBlock(cpuPos, EntropyBlocks.BLAZE_STUDY_ROOM.block());
        helper.setBlock(drivePos, EntropyBlocks.PRIMITIVE_DRIVE.block());
        setHeat(helper, cpuPos, BlazeBurnerBlock.HeatLevel.KINDLED);

        helper.runAfterDelay(SETTLE_TICKS, () -> {
            BlazeStudyRoomBlockEntity be = helper.getBlockEntity(cpuPos);
            var drive = helper.getBlockEntity(drivePos);
            if (be == null || !(drive instanceof PrimitiveDriveBlockEntity primDrive)) {
                helper.fail("方块实体缺失");
                return;
            }
            be.isCreative = true;
            setHeat(helper, cpuPos, BlazeBurnerBlock.HeatLevel.KINDLED);
            IGridNode node = be.getActionableNode();
            if (node == null || !node.isActive()) {
                helper.fail("自习室节点不在线");
                return;
            }
            IGrid grid = node.getGrid();
            primDrive.getInternalInventory().setItemDirect(0, new ItemStack(AEItems.ITEM_CELL_1K.asItem(), 1));

            helper.runAfterDelay(20, () -> {
                IActionSource src = new MachineSource(be);
                MEStorage storage = grid.getStorageService().getInventory();
                AEItemKey planks = AEItemKey.of(Items.OAK_PLANKS);
                AEItemKey sticks = AEItemKey.of(Items.STICK);
                if (storage.insert(planks, 1L, Actionable.MODULATE, src) != 1L) {
                    helper.fail("网络存储没接收木板");
                    return;
                }
                IPatternDetails details = PatternDetailsHelper.decodePattern(PatternDetailsHelper.encodeProcessingPattern(
                        List.of(new GenericStack(planks, 1L)),
                        List.of(new GenericStack(sticks, 4L))), level);
                if (details == null) {
                    helper.fail("样板解码失败");
                    return;
                }
                ICraftingService craftingService = grid.getCraftingService();
                // 拒绝推样板：任务停在「等机器」，正好用来测取消
                craftingService.addGlobalCraftingProvider(new DelayedProvider(details) {
                    @Override
                    public boolean pushPattern(IPatternDetails pattern, KeyCounter[] craftingContainer) {
                        return false;
                    }
                });

                helper.runAfterDelay(CACHE_REFRESH_TICKS, () -> {
                    Future<ICraftingPlan> future = craftingService.beginCraftingCalculation(
                            level, () -> src, sticks, 4L, CalculationStrategy.REPORT_MISSING_ITEMS);
                    pollPlan(helper, future, 40, plan -> {
                        if (plan.simulation()) {
                            helper.fail("算出来的是「缺料模拟计划」");
                            return;
                        }
                        ICraftingSubmitResult result = craftingService.submitJob(plan, null, be, true, src);
                        if (!result.successful()) {
                            helper.fail("提交合成任务失败：" + result.errorCode());
                            return;
                        }
                        if (!be.isBusy()) {
                            helper.fail("任务刚提交就不忙了（isBusy=false），取消测试无意义");
                            return;
                        }
                        helper.runAfterDelay(5, () -> checkMenuCancel(helper, be));
                    });
                });
            });
        });
    }

    /** 构造一张 {@code CraftingCPUMenu}（宿主就是用自习室方块实体），走 setCPU → 取消 → 断言。 */
    private static void checkMenuCancel(GameTestHelper helper, BlazeStudyRoomBlockEntity be) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        // AEBaseMenu 只要求宿主是 BlockEntity/IPart/ItemMenuHost；用自习室方块实体当宿主，
        // 构造器里 te instanceof CraftingBlockEntity 为假 → 不会自动 setCPU，正好由下面手工喂。
        CraftingCPUMenu menu = new CraftingCPUMenu(CraftingCPUMenu.TYPE, 42, player.getInventory(), be);

        java.lang.reflect.Method setCpu;
        try {
            setCpu = CraftingCPUMenu.class.getDeclaredMethod("setCPU", ICraftingCPU.class);
            setCpu.setAccessible(true);
        } catch (ReflectiveOperationException e) {
            helper.fail("找不到 CraftingCPUMenu.setCPU(ICraftingCPU)：" + e);
            return;
        }

        final boolean[] othersCancelled = { false };
        ICraftingCPU notOurs = new ICraftingCPU() {
            @Override
            public boolean isBusy() {
                return false;
            }

            @Override
            public CraftingJobStatus getJobStatus() {
                return null;
            }

            @Override
            public void cancelJob() {
                othersCancelled[0] = true;
            }

            @Override
            public long getAvailableStorage() {
                return 0L;
            }

            @Override
            public int getCoProcessors() {
                return 0;
            }

            @Override
            public Component getName() {
                return Component.literal("not-a-study-room");
            }

            @Override
            public CpuSelectionMode getSelectionMode() {
                return CpuSelectionMode.ANY;
            }
        };

        try {
            // ① 选中自习室 → mixin 接管
            setCpu.invoke(menu, be);

            // ② 切到「不是我们的 CPU」→ 必须释放，取消动作回到原版（cpu 字段为 null，什么也不做）
            setCpu.invoke(menu, notOurs);
            menu.cancelCrafting();
            if (!be.isBusy()) {
                helper.fail("界面已切到别的 CPU，但 cancelCrafting() 仍把自习室的任务取消了（缓存没释放）");
                return;
            }
            if (othersCancelled[0]) {
                helper.fail("原版 cpu 字段为 null 时不该调用别的 CPU 的 cancelJob()");
                return;
            }

            // ③ 再选回自习室 → 取消必须真的到达 cancelJob()
            setCpu.invoke(menu, be);
            menu.cancelCrafting();
            if (be.isBusy()) {
                helper.fail("界面取消没有到达 cancelJob()：isBusy() 仍为 true");
                return;
            }
            if (be.getJobStatus() != null) {
                helper.fail("界面取消后 getJobStatus() 仍非 null");
                return;
            }
            helper.succeed();
        } catch (ReflectiveOperationException e) {
            helper.fail("反射调用 setCPU 失败：" + e.getCause());
        }
    }

    // ==================================================================
    // 合成状态的断言工具
    // ==================================================================

    /** 在明细里按 key 找条目（{@code AEKey} 的 equals 是按值比较的）；没有返回 null。 */
    private static CraftingStatusEntry findEntry(CraftingStatus status, AEKey what) {
        for (CraftingStatusEntry entry : status.getEntries()) {
            if (what.equals(entry.getWhat())) {
                return entry;
            }
        }
        return null;
    }

    /**
     * 阶段 1：提交后立刻比对明细 vs {@code ICraftingPlan} 的三张表
     * （usedItems → 已存、emittedItems → 进行中、patternTimes × 产出 → 待处理）。
     */
    private static String checkStatusAgainstPlan(BlazeStudyRoomBlockEntity be, ICraftingPlan plan,
            AEItemKey log, AEItemKey planks, AEItemKey sticks) {
        CraftingStatus status = be.buildCraftingStatus();
        if (!status.isFullStatus()) {
            return "合成状态应为 fullStatus=true（界面的列表靠全量包重建），实际 false";
        }
        List<CraftingStatusEntry> entries = status.getEntries();
        if (entries.isEmpty()) {
            return "合成状态明细为空 —— 界面就只剩总进度、取消按钮也点不动（正是本轮要修的 bug）";
        }
        if (status.getStartItemCount() <= 0L) {
            return "任务总件数应 > 0（界面 ETA 的分母），实际 " + status.getStartItemCount();
        }
        if (status.getRemainingItemCount() > status.getStartItemCount()) {
            return "剩余件数 " + status.getRemainingItemCount() + " 大于总件数 " + status.getStartItemCount();
        }

        Map<AEKey, long[]> expected = new HashMap<>();
        for (it.unimi.dsi.fastutil.objects.Object2LongMap.Entry<AEKey> entry : plan.usedItems()) {
            add(expected, entry.getKey(), 0, entry.getLongValue());
        }
        for (it.unimi.dsi.fastutil.objects.Object2LongMap.Entry<AEKey> entry : plan.emittedItems()) {
            add(expected, entry.getKey(), 1, entry.getLongValue());
        }
        for (Map.Entry<IPatternDetails, Long> task : plan.patternTimes().entrySet()) {
            for (GenericStack output : task.getKey().getOutputs()) {
                add(expected, output.what(), 2, output.amount() * task.getValue());
            }
        }

        int nonZero = 0;
        for (Map.Entry<AEKey, long[]> entry : expected.entrySet()) {
            long[] amounts = entry.getValue();
            if (amounts[0] == 0L && amounts[1] == 0L && amounts[2] == 0L) {
                continue;
            }
            nonZero++;
            CraftingStatusEntry actual = findEntry(status, entry.getKey());
            if (actual == null) {
                return "明细里缺少 " + entry.getKey() + "（应有 已存/进行中/待处理 = "
                        + amounts[0] + "/" + amounts[1] + "/" + amounts[2] + "）";
            }
            String bad = compareAmounts("提交后", entry.getKey(), actual, amounts[0], amounts[1], amounts[2]);
            if (bad != null) {
                return bad;
            }
        }
        if (entries.size() != nonZero) {
            return "明细条目数应等于非空物品数 " + nonZero + "，实际 " + entries.size()
                    + "（三列全 0 的条目必须过滤掉）";
        }

        // 硬编码抽查：万一「照抄 plan」的口径写错了（比如把 stored/active 弄反），上面那套会跟着错，
        // 这里用三个确定的数字兜一层。
        CraftingStatusEntry logEntry = findEntry(status, log);
        if (logEntry == null || logEntry.getStoredAmount() != 1L) {
            return "原木的 已存(stored) 应为 1（plan 抽了 1 根），实际 "
                    + (logEntry == null ? "条目缺失" : logEntry.getStoredAmount());
        }
        CraftingStatusEntry planksEntry = findEntry(status, planks);
        if (planksEntry == null || planksEntry.getPendingAmount() != 4L) {
            return "木板的 待处理(pending) 应为 4（1 次「原木→4 木板」），实际 "
                    + (planksEntry == null ? "条目缺失" : planksEntry.getPendingAmount());
        }
        CraftingStatusEntry sticksEntry = findEntry(status, sticks);
        if (sticksEntry == null || sticksEntry.getPendingAmount() != 4L) {
            return "木棍的 待处理(pending) 应为 4（1 次「木板→4 木棍」），实际 "
                    + (sticksEntry == null ? "条目缺失" : sticksEntry.getPendingAmount());
        }
        if (sticksEntry.getActiveAmount() != 0L) {
            return "还没推任何样板，木棍的 进行中(active) 应为 0，实际 " + sticksEntry.getActiveAmount();
        }
        return null;
    }

    /** 阶段 2：第一条样板（原木 → 木板）已推出去、产物没回来时的明细。 */
    private static String checkStatusAfterFirstPush(BlazeStudyRoomBlockEntity be,
            AEItemKey log, AEItemKey planks, AEItemKey sticks) {
        CraftingStatus status = be.buildCraftingStatus();
        if (findEntry(status, log) != null) {
            return "原木已被样板吃掉，三列全 0 的条目应被过滤，实际还在明细里";
        }
        CraftingStatusEntry planksEntry = findEntry(status, planks);
        if (planksEntry == null) {
            return "木板应出现在明细里（样板已推出、产物未回流）";
        }
        if (planksEntry.getStoredAmount() != 0L) {
            return "木板的 已存(stored) 应为 0（料已被样板吃进），实际 " + planksEntry.getStoredAmount();
        }
        if (planksEntry.getActiveAmount() < 4L) {
            return "木板的 进行中(active) 应 ≥ 4（1 次样板推出 = 4 木板在等回流），实际 "
                    + planksEntry.getActiveAmount();
        }
        if (planksEntry.getPendingAmount() != 0L) {
            return "木板的 待处理(pending) 应为 0（「原木→木板」的样板已推完），实际 "
                    + planksEntry.getPendingAmount();
        }
        CraftingStatusEntry sticksEntry = findEntry(status, sticks);
        if (sticksEntry == null) {
            return "木棍应出现在明细里（待处理）";
        }
        if (sticksEntry.getPendingAmount() != 4L) {
            return "木棍的 待处理(pending) 应为 4，实际 " + sticksEntry.getPendingAmount();
        }
        if (sticksEntry.getActiveAmount() != 0L || sticksEntry.getStoredAmount() != 0L) {
            return "木棍还没开始做，已存/进行中 应为 0/0，实际 "
                    + sticksEntry.getStoredAmount() + "/" + sticksEntry.getActiveAmount();
        }
        return null;
    }

    /**
     * 把状态包真的编解码一遍 —— 客户端收到的就是这个 {@code CraftingStatusPacket}，
     * 编码都过不去的话界面照样是空的。同时验证明细里的 {@code AEKey} 能过线。
     */
    private static String checkStatusPacketRoundTrip(ServerLevel level, BlazeStudyRoomBlockEntity be) {
        CraftingStatus status = be.buildCraftingStatus();
        io.netty.buffer.ByteBuf raw = io.netty.buffer.Unpooled.buffer();
        try {
            RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(raw, level.registryAccess());
            CraftingStatusPacket.STREAM_CODEC.encode(buffer, new CraftingStatusPacket(77, status));
            CraftingStatusPacket decoded = CraftingStatusPacket.STREAM_CODEC.decode(buffer);
            if (decoded.containerId() != 77) {
                return "状态包解码后 containerId 变了：" + decoded.containerId();
            }
            CraftingStatus back = decoded.status();
            if (back.getEntries().size() != status.getEntries().size()) {
                return "状态包解码后条目数从 " + status.getEntries().size() + " 变成 " + back.getEntries().size();
            }
            for (int i = 0; i < back.getEntries().size(); i++) {
                CraftingStatusEntry sent = status.getEntries().get(i);
                CraftingStatusEntry got = back.getEntries().get(i);
                if (sent.getWhat() == null || !sent.getWhat().equals(got.getWhat())) {
                    return "状态包解码后第 " + i + " 条的物品键变了：" + sent.getWhat() + " → " + got.getWhat();
                }
                String bad = compareAmounts("状态包解码后", sent.getWhat(), got,
                        sent.getStoredAmount(), sent.getActiveAmount(), sent.getPendingAmount());
                if (bad != null) {
                    return bad;
                }
            }
        } catch (RuntimeException e) {
            return "合成状态包编解码失败（客户端会收不到明细）：" + e;
        } finally {
            raw.release();
        }
        return null;
    }

    /** 往 {@code [已存, 进行中, 待处理]} 的第 {@code column} 列累加（与生产代码同口径）。 */
    private static void add(Map<AEKey, long[]> byKey, AEKey key, int column, long amount) {
        if (key == null || amount == 0L) {
            return;
        }
        byKey.computeIfAbsent(key, k -> new long[3])[column] += amount;
    }

    private static String compareAmounts(String phase, AEKey what, CraftingStatusEntry actual,
            long stored, long active, long pending) {
        if (actual.getStoredAmount() != stored
                || actual.getActiveAmount() != active
                || actual.getPendingAmount() != pending) {
            return phase + " " + what + " 的 已存/进行中/待处理 应为 " + stored + "/" + active + "/" + pending
                    + "，实际 " + actual.getStoredAmount() + "/" + actual.getActiveAmount()
                    + "/" + actual.getPendingAmount();
        }
        return null;
    }


    // ==================================================================
    // ==== 工具 ====
    // ==================================================================

    /** 校验 Jade 第二行的 mm:ss 格式化；返回 null 表示通过。 */
    private static String checkFormat() {
        // 3600 秒 = 60:00（不是 59:59）；封顶在 99:59，所以 6000 秒显示 99:59
        String[][] cases = { { "0", "00:00" }, { "59", "00:59" }, { "90", "01:30" },
                { "3599", "59:59" }, { "3600", "60:00" }, { "6000", "99:59" } };
        for (String[] c : cases) {
            String actual = BlazeStudyRoomBlockEntity.formatMmSs(Long.parseLong(c[0]));
            if (!c[1].equals(actual)) {
                return "formatMmSs(" + c[0] + ") 应为 " + c[1] + "，实际 " + actual;
            }
        }
        return null;
    }

    /** 轮询一个异步合成计划；每 2 tick 试一次，最多 {@code attempts} 次。 */
    private static void pollPlan(GameTestHelper helper, Future<ICraftingPlan> future, int attempts,
            java.util.function.Consumer<ICraftingPlan> onReady) {
        ICraftingPlan plan;
        try {
            plan = future.get(0L, TimeUnit.MILLISECONDS);
        } catch (ExecutionException e) {
            helper.fail("合成计划计算异常：" + e.getCause());
            return;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            helper.fail("合成计划计算被中断");
            return;
        } catch (java.util.concurrent.TimeoutException e) {
            plan = null;
        }
        if (plan != null) {
            onReady.accept(plan);
            return;
        }
        if (attempts <= 0) {
            helper.fail("合成计划在超时前没有算出来");
            return;
        }
        helper.runAfterDelay(2, () -> pollPlan(helper, future, attempts - 1, onReady));
    }

    /**
     * 测试用的样板供应器替身：立即接受样板（模拟「机器收下了」），
     * 把产出<b>排队</b>到下一次 pump 才送回网络。
     *
     * <p>为什么不能当场送回：CPU 是在 {@code pushPattern} 返回<b>之后</b>才把预期产出登记进
     * waitingFor 的（与 AE2 原版顺序一致）。当场送回会因为「没有人在等」被丢弃；
     * 真实机器的产出也是隔 tick 才回来的。
     */
    private static class DelayedProvider implements ICraftingProvider {

        private final IPatternDetails details;
        private final List<GenericStack> pending = new ArrayList<>();
        private int pushedPatterns;
        private int deliveredStacks;

        private DelayedProvider(IPatternDetails details) {
            this.details = details;
        }

        @Override
        public List<IPatternDetails> getAvailablePatterns() {
            return List.of(this.details);
        }

        @Override
        public boolean pushPattern(IPatternDetails pattern, KeyCounter[] craftingContainer) {
            this.pushedPatterns++;
            for (GenericStack output : pattern.getOutputs()) {
                this.pending.add(output);
            }
            return true;
        }

        @Override
        public boolean isBusy() {
            return false;
        }

        /** 把排队的产出插进网络（真实路径：会先被合成 CPU 收走）。 */
        void flush(MEStorage storage, IActionSource src) {
            if (this.pending.isEmpty()) {
                return;
            }
            List<GenericStack> toSend = new ArrayList<>(this.pending);
            this.pending.clear();
            for (GenericStack stack : toSend) {
                long inserted = storage.insert(stack.what(), stack.amount(), Actionable.MODULATE, src);
                if (inserted > 0L) {
                    this.deliveredStacks++;
                }
            }
        }
    }
}
