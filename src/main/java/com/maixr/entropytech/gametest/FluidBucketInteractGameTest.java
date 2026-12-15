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
 * C2 回归：流体能力的注入/抽出（桶右键、流体管道、ME 流体接口都走这一层）。
 *
 * <p>{@code FluidTankSlot} 的 {@code onClick} 与方块层的 {@code FluidUtil} 兜底最终都落到
 * {@code getFluidHandler()}，所以这里在能力层测注入/抽出与"抽不存在的流体"的反例。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FluidBucketInteractGameTest {

    private static final String EMPTY = "empty";

    private FluidBucketInteractGameTest() {
    }

    @GameTest(template = EMPTY)
    public static void fillsDrainsAndRejectsOtherFluid(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, EntropyBlocks.POOR_METEOR_CATALYST_ROOM.block());

        var be = helper.getBlockEntity(pos);
        if (!(be instanceof CatalystRoomBlockEntity room)) {
            helper.fail("方块实体类型不对：" + be);
            return;
        }
        IFluidHandler tank = room.getFluidHandler();

        int accepted = tank.fill(new FluidStack(Fluids.WATER, 1_000), IFluidHandler.FluidAction.EXECUTE);
        if (accepted != 1_000) {
            helper.fail("一桶水（1000 mB）应被全部接受，实际 " + accepted);
            return;
        }
        if (room.getFluidAmount() != 1_000) {
            helper.fail("槽内应为 1000 mB，实际 " + room.getFluidAmount());
            return;
        }

        FluidStack drained = tank.drain(new FluidStack(Fluids.WATER, 400), IFluidHandler.FluidAction.EXECUTE);
        if (drained.getAmount() != 400) {
            helper.fail("抽出 400 mB 失败，实际 " + drained.getAmount());
            return;
        }
        if (room.getFluidAmount() != 600) {
            helper.fail("抽出后应剩 600 mB，实际 " + room.getFluidAmount());
            return;
        }

        // 反例：槽里是水，抽岩浆不得拿走任何东西
        FluidStack lava = tank.drain(new FluidStack(Fluids.LAVA, 100), IFluidHandler.FluidAction.EXECUTE);
        if (!lava.isEmpty()) {
            helper.fail("反例失败：抽出了不存在的岩浆 " + lava.getAmount() + " mB");
            return;
        }
        if (room.getFluidAmount() != 600) {
            helper.fail("反例失败：抽岩浆把水量改了 → " + room.getFluidAmount());
            return;
        }
        helper.succeed();
    }
}