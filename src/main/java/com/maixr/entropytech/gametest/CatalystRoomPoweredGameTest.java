package com.maixr.entropytech.gametest;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.meteor.CatalystRoomBlock;
import com.maixr.entropytech.content.meteor.CatalystRoomBlockEntity;
import com.maixr.entropytech.registry.EntropyBlocks;

import appeng.core.definitions.AEBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * B1 回归：通电判定与贴图切换。
 *
 * <p>历史症状：机器接在<b>有电</b>的 AE 网络上却永远不亮 —— 因为 AE 电网供电时机器是从电网直抽的，
 * 内部缓存一直是 0，而 {@code isPoweredNow()} 判的是内部缓存。修法是每 tick
 * {@code fillInternalFromGrid()} 把电网电量灌进内部缓存。
 *
 * <p>所以这里断言两件事：
 * 1) 挨着创造能量仓 → {@code isPoweredNow()} 为真，且方块状态的 {@code powered} 真的变 true；
 * 2) 反例：孤零零一台机器 → 永远不亮。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CatalystRoomPoweredGameTest {

    private static final String EMPTY = "empty";

    private CatalystRoomPoweredGameTest() {
    }

    private static boolean poweredState(GameTestHelper helper, BlockPos pos) {
        BlockState state = helper.getBlockState(pos);
        return state.hasProperty(CatalystRoomBlock.POWERED) && state.getValue(CatalystRoomBlock.POWERED);
    }

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public static void switchesOnWhenGridHasPower(GameTestHelper helper) {
        BlockPos energyPos = new BlockPos(1, 1, 1);
        BlockPos machinePos = new BlockPos(2, 1, 1);
        helper.setBlock(energyPos, AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.setBlock(machinePos, EntropyBlocks.RICH_METEOR_CATALYST_ROOM.block());

        helper.runAfterDelay(120, () -> {
            var be = helper.getBlockEntity(machinePos);
            if (!(be instanceof CatalystRoomBlockEntity room)) {
                helper.fail("方块实体类型不对：" + be);
                return;
            }
            if (!room.isPoweredNow()) {
                helper.fail("接在有电网络上 isPoweredNow() 仍为 false（内部缓存 "
                        + room.getAECurrentPower() + "）—— fillInternalFromGrid 没跑或节点没连上");
                return;
            }
            if (!poweredState(helper, machinePos)) {
                helper.fail("isPoweredNow()=true 但方块状态 powered 仍是 false —— updatePoweredState/markForUpdate 没生效");
                return;
            }
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public static void staysOffWithoutPower(GameTestHelper helper) {
        BlockPos machinePos = new BlockPos(1, 1, 1);
        helper.setBlock(machinePos, EntropyBlocks.RICH_METEOR_CATALYST_ROOM.block());

        helper.runAfterDelay(120, () -> {
            var be = helper.getBlockEntity(machinePos);
            if (!(be instanceof CatalystRoomBlockEntity room)) {
                helper.fail("方块实体类型不对：" + be);
                return;
            }
            if (room.isPoweredNow()) {
                helper.fail("反例失败：没有电源却判定为带电（内部缓存 " + room.getAECurrentPower() + "）");
                return;
            }
            if (poweredState(helper, machinePos)) {
                helper.fail("反例失败：没有电源却显示通电贴图");
                return;
            }
            helper.succeed();
        });
    }
}