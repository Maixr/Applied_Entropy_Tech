package com.maixr.entropytech.gametest;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.meteor.CatalystRoomBlockEntity;
import com.maixr.entropytech.registry.EntropyBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * C1 回归：催化室流体容量必须按档位生效（贫陨 10 B / 富陨 50 B），且灌满后不再增长。
 *
 * <p>历史缺陷：{@code FLUID_CAPACITY} 常量写了却从不调用 {@code setCapacity(...)}，
 * 槽位表现为无限容量（灌 64 B 也照收）。所以这里必须有两条断言：
 * 一是两档容量必须<b>不同</b>（反例，证明容量真的按档位取值），
 * 二是灌满后再灌必须被拒绝。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CatalystRoomCapacityGameTest {

    private static final String EMPTY = "empty";
    private static final int POOR_CAPACITY = 10_000;
    private static final int RICH_CAPACITY = 50_000;

    private CatalystRoomCapacityGameTest() {
    }

    private static CatalystRoomBlockEntity room(GameTestHelper helper, BlockPos pos) {
        var be = helper.getBlockEntity(pos);
        if (!(be instanceof CatalystRoomBlockEntity r)) {
            throw new IllegalStateException("不是催化室方块实体：" + be);
        }
        return r;
    }

    /** 两档容量各自正确，且彼此不同。 */
    @GameTest(template = EMPTY)
    public static void capacityFollowsTier(GameTestHelper helper) {
        BlockPos poorPos = new BlockPos(1, 1, 1);
        BlockPos richPos = new BlockPos(4, 1, 1);
        helper.setBlock(poorPos, EntropyBlocks.POOR_METEOR_CATALYST_ROOM.block());
        helper.setBlock(richPos, EntropyBlocks.RICH_METEOR_CATALYST_ROOM.block());

        int poor = room(helper, poorPos).getFluidCapacity();
        int rich = room(helper, richPos).getFluidCapacity();

        if (poor != POOR_CAPACITY) {
            helper.fail("贫陨容量应为 " + POOR_CAPACITY + " mB，实际 " + poor);
            return;
        }
        if (rich != RICH_CAPACITY) {
            helper.fail("富陨容量应为 " + RICH_CAPACITY + " mB，实际 " + rich);
            return;
        }
        // 反例：两档若相等，说明容量没按档位取值，上面两条断言也就没意义了
        if (poor == rich) {
            helper.fail("反例失败：两档容量相同（" + poor + "），容量没有按档位取值");
            return;
        }
        helper.succeed();
    }

    /** 一次灌超量只接受容量，之后再灌 0，读数不增长。 */
    @GameTest(template = EMPTY)
    public static void fillStopsAtCapacity(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, EntropyBlocks.RICH_METEOR_CATALYST_ROOM.block());
        CatalystRoomBlockEntity room = room(helper, pos);
        IFluidHandler tank = room.getFluidHandler();

        int accepted = tank.fill(new FluidStack(Fluids.WATER, 60_000), IFluidHandler.FluidAction.EXECUTE);
        if (accepted != RICH_CAPACITY) {
            helper.fail("一次灌 60000 mB 应只接受 " + RICH_CAPACITY + "，实际接受 " + accepted
                    + "（setCapacity 未生效？）");
            return;
        }
        if (room.getFluidAmount() != RICH_CAPACITY) {
            helper.fail("槽内应" + RICH_CAPACITY + " mB，实际 " + room.getFluidAmount());
            return;
        }
        int extra = tank.fill(new FluidStack(Fluids.WATER, 1_000), IFluidHandler.FluidAction.EXECUTE);
        if (extra != 0) {
            helper.fail("已满还能灌进 " + extra + " mB，容量上限没有生效");
            return;
        }
        if (room.getFluidAmount() != RICH_CAPACITY) {
            helper.fail("满后再灌把读数改了：" + room.getFluidAmount());
            return;
        }
        helper.succeed();
    }
}