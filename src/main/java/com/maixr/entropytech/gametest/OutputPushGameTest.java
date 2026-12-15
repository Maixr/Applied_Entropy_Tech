package com.maixr.entropytech.gametest;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.meteor.CatalystRoomBlockEntity;
import com.maixr.entropytech.content.meteor.OutputPusher;
import com.maixr.entropytech.registry.EntropyBlocks;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A3 回归：输出槽的自动弹出。
 *
 * <p>两条断言把这个功能钉住：
 * 1) 面向有容器的方向 → 产物真的进箱子，且数量守恒（不多不少，不复制）；
 * 2) 面向空气的方向 → 一件都不推（证明推的是"配置的方向"，不是"随手六面都推"）。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class OutputPushGameTest {

    private static final String EMPTY = "empty";

    private OutputPushGameTest() {
    }

    private static CatalystRoomBlockEntity room(GameTestHelper helper, BlockPos pos) {
        var be = helper.getBlockEntity(pos);
        if (!(be instanceof CatalystRoomBlockEntity r)) {
            throw new IllegalStateException("不是催化室方块实体：" + be);
        }
        return r;
    }

    @GameTest(template = EMPTY)
    public static void pushesIntoAdjacentChest(GameTestHelper helper) {
        BlockPos machinePos = new BlockPos(1, 1, 1);
        BlockPos chestRel = machinePos.relative(Direction.NORTH);
        helper.setBlock(machinePos, EntropyBlocks.RICH_METEOR_CATALYST_ROOM.block());
        helper.setBlock(chestRel, Blocks.CHEST);

        CatalystRoomBlockEntity room = room(helper, machinePos);
        room.getInventory().setItemDirect(2, new ItemStack(Items.STONE, 5));

        OutputPusher.push(helper.getLevel(), helper.absolutePos(machinePos),
                room.getInventory(), 2, 16, List.of(Direction.NORTH));

        int inChest = 0;
        if (helper.getBlockEntity(chestRel) instanceof ChestBlockEntity chest) {
            for (int i = 0; i < chest.getContainerSize(); i++) {
                ItemStack st = chest.getItem(i);
                if (!st.isEmpty()) {
                    inChest += st.getCount();
                }
            }
        }
        if (inChest != 5) {
            helper.fail("箱子应收到 5 块石头，实际 " + inChest);
            return;
        }
        if (!room.getInventory().getStackInSlot(2).isEmpty()) {
            helper.fail("推完之后输出槽 2 应为空，实际还剩 "
                    + room.getInventory().getStackInSlot(2));
            return;
        }
        helper.succeed();
    }

    /** 方向指向空气时一件都不许推（反例：防止"六面 indiscriminate push"）。 */
    @GameTest(template = EMPTY)
    public static void doesNotPushIntoEmptySide(GameTestHelper helper) {
        BlockPos machinePos = new BlockPos(1, 1, 1);
        helper.setBlock(machinePos, EntropyBlocks.RICH_METEOR_CATALYST_ROOM.block());

        CatalystRoomBlockEntity room = room(helper, machinePos);
        room.getInventory().setItemDirect(2, new ItemStack(Items.STONE, 5));

        OutputPusher.push(helper.getLevel(), helper.absolutePos(machinePos),
                room.getInventory(), 2, 16, List.of(Direction.SOUTH));

        ItemStack still = room.getInventory().getStackInSlot(2);
        if (still.getCount() != 5) {
            helper.fail("反例失败：朝空气方向推掉了物品，剩余 " + still.getCount());
            return;
        }
        helper.succeed();
    }
}