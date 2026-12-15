package com.maixr.entropytech.gametest;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.meteor.CatalystRoomBlockEntity;
import com.maixr.entropytech.content.meteor.CatalystRoomMenu;
import com.maixr.entropytech.content.meteor.CentrifugalDegradationRoomBlockEntity;
import com.maixr.entropytech.content.meteor.CentrifugalDegradationRoomMenu;
import com.maixr.entropytech.content.meteor.MachineInteraction;
import com.maixr.entropytech.content.meteor.MeteorBreedingChamberBlockEntity;
import com.maixr.entropytech.content.meteor.MeteorBreedingChamberMenu;
import com.maixr.entropytech.registry.EntropyBlocks;

import java.lang.reflect.Method;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 问题 3「与本模组机器交互时偶发被踢出服务器（没有崩溃日志）」的回归与防御测试（0.18.0）。
 *
 * <h2>为什么要单独测「菜单构造」和「右键」</h2>
 * 静默掉线的典型形态是某个包处理 / 菜单构造 / 交互回调抛异常后被吞成一次 disconnect：
 * 既不写 crash-report，也不一定在 {@code latest.log} 里留堆栈。而现有的 130 条测试
 * 全部只测<b>方块实体数据层</b>，从来没有真的走过
 * {@code useWithoutItem → MenuOpener.open → 菜单构造器 → initMenu} 这条链路。
 *
 * <h2>这里覆盖三件事</h2>
 * <ol>
 *   <li>三台机器的菜单<b>服务端构造</b>各一次（直接 {@code new XxxMenu(...)}），断言不抛异常；</li>
 *   <li>对着方块<b>模拟一次右键</b>（反射调 {@code useWithoutItem}），断言不抛异常；</li>
 *   <li>{@link MachineInteraction#openMenuSafely} 的防御语义：动作抛异常 → 返回 PASS 而不是把异常抛出去。</li>
 * </ol>
 *
 * <p><b>⚠️ 关于「被踢」的根因</b>：本轮没有拿到现场的 {@code logs/latest.log}，
 * 因此<b>无法断言</b>问题 3 的根因已定位。本测试保证的是「即使构造/交互抛异常，
 * 也不会冒到服务端把玩家踢掉」这一层防御确实生效（见 {@code docs/TODO.md} 的 ⚠️ 条目）。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MeteorMachineMenuSafetyGameTest {

    private static final String EMPTY = "empty";

    private MeteorMachineMenuSafetyGameTest() {
    }

    /** 1) 三台机器的菜单在服务端各构造一次，断言不抛异常。 */
    @GameTest(template = EMPTY)
    public static void menusConstructOnServerWithoutThrowing(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        BlockPos poorPos = new BlockPos(1, 1, 1);
        BlockPos richPos = new BlockPos(3, 1, 1);
        BlockPos breedingPos = new BlockPos(5, 1, 1);
        BlockPos centPos = new BlockPos(7, 1, 1);
        helper.setBlock(poorPos, EntropyBlocks.POOR_METEOR_CATALYST_ROOM.block());
        helper.setBlock(richPos, EntropyBlocks.RICH_METEOR_CATALYST_ROOM.block());
        helper.setBlock(breedingPos, EntropyBlocks.METEOR_BREEDING_CHAMBER.block());
        helper.setBlock(centPos, EntropyBlocks.CENTRIFUGAL_DEGRADATION_ROOM.block());

        var poorBe = helper.getBlockEntity(poorPos);
        var richBe = helper.getBlockEntity(richPos);
        var breedingBe = helper.getBlockEntity(breedingPos);
        var centBe = helper.getBlockEntity(centPos);
        if (!(poorBe instanceof CatalystRoomBlockEntity poor)
                || !(richBe instanceof CatalystRoomBlockEntity rich)
                || !(breedingBe instanceof MeteorBreedingChamberBlockEntity breeding)
                || !(centBe instanceof CentrifugalDegradationRoomBlockEntity cent)) {
            helper.fail("方块实体类型不对：" + poorBe + " / " + richBe + " / " + breedingBe + " / " + centBe);
            return;
        }

        try {
            // 贫陨 / 富陨：两个 MenuType 都构造一次（升级槽数量由 BE 决定）
            new CatalystRoomMenu(CatalystRoomMenu.TYPE_POOR, 1, player.getInventory(), poor);
            new CatalystRoomMenu(CatalystRoomMenu.TYPE_RICH, 2, player.getInventory(), rich);
            new MeteorBreedingChamberMenu(3, player.getInventory(), breeding);
            new CentrifugalDegradationRoomMenu(CentrifugalDegradationRoomMenu.TYPE, 4,
                    player.getInventory(), cent);
        } catch (Throwable t) {
            helper.fail("服务端构造菜单时抛异常（实机上这就是一次掉线）：" + t);
            return;
        }
        helper.succeed();
    }

    /** 1b) 构造完还要能<b>同步一次</b>——{@code broadcastChanges} 每 tick 都跑，是最容易 NPE 的地方。 */
    @GameTest(template = EMPTY)
    public static void menusBroadcastWithoutThrowing(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, EntropyBlocks.RICH_METEOR_CATALYST_ROOM.block());
        var be = helper.getBlockEntity(pos);
        if (!(be instanceof CatalystRoomBlockEntity room)) {
            helper.fail("方块实体类型不对：" + be);
            return;
        }
        try {
            CatalystRoomMenu menu = new CatalystRoomMenu(CatalystRoomMenu.TYPE_RICH, 1,
                    player.getInventory(), room);
            // 连续同步几次：第一次走空状态，后面走有进度/有流体的状态
            room.getInventory().setItemDirect(CatalystRoomBlockEntity.ACTIVE_SLOT,
                    new net.minecraft.world.item.ItemStack(
                            net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                                    EntropyTech.id("living_yunkuang")), 4));
            for (int i = 0; i < 3; i++) {
                menu.broadcastChanges();
            }
        } catch (Throwable t) {
            helper.fail("菜单 broadcastChanges 抛异常（实机上每 tick 一次，必被踢）：" + t);
            return;
        }
        helper.succeed();
    }

    /** 2) 对着方块模拟一次右键，断言不抛异常。 */
    @GameTest(template = EMPTY)
    public static void rightClickDoesNotThrow(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        var blocks = new net.minecraft.world.level.block.Block[] {
                EntropyBlocks.POOR_METEOR_CATALYST_ROOM.block(),
                EntropyBlocks.RICH_METEOR_CATALYST_ROOM.block(),
                EntropyBlocks.METEOR_BREEDING_CHAMBER.block(),
                EntropyBlocks.CENTRIFUGAL_DEGRADATION_ROOM.block(),
        };
        for (int i = 0; i < blocks.length; i++) {
            BlockPos pos = new BlockPos(1 + i * 2, 1, 3);
            helper.setBlock(pos, blocks[i]);
            BlockPos abs = helper.absolutePos(pos);
            BlockState state = helper.getBlockState(pos);
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false);
            InteractionResult result;
            try {
                Method use = findUseWithoutItem(blocks[i].getClass());
                if (use == null) {
                    helper.fail("找不到 " + blocks[i].getClass().getName()
                            + " 的 useWithoutItem —— 反射目标方法变了，测试需要更新");
                    return;
                }
                Object raw = use.invoke(blocks[i], state, helper.getLevel(), abs, player, hit);
                if (!(raw instanceof InteractionResult r)) {
                    helper.fail(blocks[i].getName().getString() + " 的右键没有返回 InteractionResult：" + raw);
                    return;
                }
                result = r;
            } catch (java.lang.reflect.InvocationTargetException e) {
                helper.fail("右键 " + blocks[i].getName().getString() + " 抛异常（实机上就是一次掉线）："
                        + e.getCause());
                return;
            } catch (Exception e) {
                helper.fail("反射调用 useWithoutItem 失败：" + e);
                return;
            }
            if (result == null) {
                helper.fail(blocks[i].getName().getString() + " 的右键返回了 null");
                return;
            }
        }
        helper.succeed();
    }

    /** 3) 防御层语义：动作抛异常时必须返回 PASS，而不是把异常抛给服务端线程。 */
    @GameTest(template = EMPTY)
    public static void openMenuSafelySwallowsExceptions(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, EntropyBlocks.METEOR_BREEDING_CHAMBER.block());
        Level level = helper.getLevel();

        InteractionResult ok = MachineInteraction.openMenuSafely("测试机", level, () -> {
        });
        if (ok != InteractionResult.CONSUME) {
            helper.fail("动作正常时应返回 CONSUME，实际 " + ok);
            return;
        }

        InteractionResult guarded = MachineInteraction.openMenuSafely("测试机", level, () -> {
            throw new IllegalStateException("故意抛异常，模拟菜单构造失败");
        });
        if (guarded != InteractionResult.PASS) {
            helper.fail("动作抛异常时应返回 PASS（避免整包断开），实际 " + guarded);
            return;
        }

        // 第三条：服务端分支必须真的执行动作（而不是被误当成客户端直接短路）
        boolean[] ran = new boolean[1];
        MachineInteraction.openMenuSafely("测试机", level, () -> ran[0] = true);
        if (!ran[0]) {
            helper.fail("服务端分支必须真的执行开界面动作");
            return;
        }
        helper.succeed();
    }

    /** 在类层次里找 {@code useWithoutItem}（它声明在 {@code BlockBehaviour} 上且是 protected）。 */
    private static Method findUseWithoutItem(Class<?> cls) {
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod("useWithoutItem", BlockState.class, Level.class,
                        BlockPos.class, Player.class, BlockHitResult.class);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
                // 继续往父类找
            }
        }
        return null;
    }
}
