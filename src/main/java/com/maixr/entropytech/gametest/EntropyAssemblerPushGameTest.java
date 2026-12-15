package com.maixr.entropytech.gametest;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.entropy.EntropyAssemblerBlockEntity;
import com.maixr.entropytech.registry.EntropyBlocks;

import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/**
 * 逆熵装配反应室的输出推送与容量卡测试。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EntropyAssemblerPushGameTest {

    private EntropyAssemblerPushGameTest() {
    }

    /** 勾选「向后（-Z）」弹出后，产物应该进相邻的箱子，而不是留在输出格里。 */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void pushesToSelectedSide(GameTestHelper helper) {
        BlockPos energyPos = new BlockPos(1, 1, 1);
        BlockPos machinePos = new BlockPos(2, 1, 1);
        BlockPos chestPos = new BlockPos(2, 1, 0);   // 机器的 -Z 方向

        helper.setBlock(energyPos, AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.setBlock(machinePos, EntropyBlocks.ENTROPY_ASSEMBLER.block());
        helper.setBlock(chestPos, Blocks.CHEST);

        helper.runAfterDelay(40, () -> {
            var be = helper.getBlockEntity(machinePos);
            if (!(be instanceof EntropyAssemblerBlockEntity assembler)) {
                helper.fail("方块实体类型不对");
                return;
            }
            // 只允许往 -Z 弹
            var side = assembler.getOrientation().getRelativeSide(Direction.NORTH);
            var sides = java.util.EnumSet.of(side);
            assembler.updateOutputSides(sides);
            assembler.getInput().setItemDirect(0, new ItemStack(Items.CHEST, 1));

            helper.runAfterDelay(220, () -> {
                int planksInChest = 0;
                if (helper.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
                    for (int i = 0; i < chest.getContainerSize(); i++) {
                        ItemStack st = chest.getItem(i);
                        if (!st.isEmpty() && st.is(net.minecraft.tags.ItemTags.PLANKS)) {
                            planksInChest += st.getCount();
                        }
                    }
                }
                if (planksInChest != 8) {
                    helper.fail("箱子应收到 8 块木板，实际 " + planksInChest);
                    return;
                }
                helper.succeed();
            });
        });
    }

    /** 容量卡每张让熵缓存上限翻倍。 */
    @GameTest(template = "empty")
    public static void capacityCardsDoubleBuffer(GameTestHelper helper) {
        BlockPos pos = new BlockPos(3, 1, 3);
        helper.setBlock(pos, EntropyBlocks.ENTROPY_ASSEMBLER.block());
        var be = helper.getBlockEntity(pos);
        if (!(be instanceof EntropyAssemblerBlockEntity assembler)) {
            helper.fail("方块实体类型不对");
            return;
        }
        long base = assembler.getCapacityLimit();
        assembler.getUpgrades().insertItem(0, new ItemStack(AEItems.CAPACITY_CARD), false);
        long one = assembler.getCapacityLimit();
        assembler.getUpgrades().insertItem(1, new ItemStack(AEItems.CAPACITY_CARD), false);
        long two = assembler.getCapacityLimit();

        if (one != base * 2) {
            helper.fail("1 张容量卡应翻倍：" + base + " -> " + one);
            return;
        }
        if (two != base * 4) {
            helper.fail("2 张容量卡应四倍：" + base + " -> " + two);
            return;
        }
        helper.succeed();
    }
}
