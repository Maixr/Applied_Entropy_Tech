package com.maixr.entropytech.gametest;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.crafting.AbacusConversion;
import com.maixr.entropytech.content.crafting.BlazeStudyRoomBlockEntity;
import com.maixr.entropytech.registry.EntropyBlocks;
import com.maixr.entropytech.registry.EntropyItems;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 陨算盘右键烈焰人燃烧室 → 烈焰人自习室（保留加热档位、消耗算盘）。 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BlazeStudyRoomConversionGameTest {

    private static final String EMPTY = "empty";

    private BlazeStudyRoomConversionGameTest() {
    }

    @GameTest(template = EMPTY)
    public static void abacusTurnsBurnerIntoStudyRoom(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, com.simibubi.create.AllBlocks.BLAZE_BURNER.get());
        helper.getLevel().setBlock(helper.absolutePos(pos),
                helper.getBlockState(pos).setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.KINDLED), 3);

        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        ItemStack abacus = new ItemStack(EntropyItems.METEOR_ABACUS.get(), 1);

        boolean converted = AbacusConversion.convert(helper.getLevel(), helper.absolutePos(pos), player, abacus);
        if (!converted) {
            helper.fail("右键转化没有发生（方块 id 或物品判断没命中）");
            return;
        }
        if (!helper.getBlockState(pos).is(EntropyBlocks.BLAZE_STUDY_ROOM.block())) {
            helper.fail("方块没有被替换成烈焰人自习室：" + helper.getBlockState(pos));
            return;
        }
        if (helper.getBlockState(pos).getValue(BlazeBurnerBlock.HEAT_LEVEL) != BlazeBurnerBlock.HeatLevel.KINDLED) {
            helper.fail("加热档位没有被保留");
            return;
        }
        if (abacus.getCount() != 0) {
            helper.fail("陨算盘应被消耗 1 个，实际剩 " + abacus.getCount());
            return;
        }
        var be = helper.getBlockEntity(pos);
        if (!(be instanceof BlazeStudyRoomBlockEntity room)) {
            helper.fail("方块实体不是自习室：" + be);
            return;
        }
        if (room.storageBytes() != 1024L || room.parallel() != 2) {
            helper.fail("加热态应为 1024B / 2 并行，实际 " + room.storageBytes() + "B / " + room.parallel());
            return;
        }
        helper.succeed();
    }
}