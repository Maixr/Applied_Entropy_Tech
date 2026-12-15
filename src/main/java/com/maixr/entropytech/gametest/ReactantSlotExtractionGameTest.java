package com.maixr.entropytech.gametest;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.meteor.CatalystRoomBlockEntity;
import com.maixr.entropytech.content.meteor.MeteorBreedingChamberBlockEntity;
import com.maixr.entropytech.registry.EntropyBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * 回归：反应物槽（活性陨 / 陨石粉）只许进、不许被自动化抽走。
 *
 * <p>历史缺陷：繁育仓把 0..2 号槽（活性陨×2 + 陨石粉）当成 {@code canExtract=true} 暴露给
 * {@code Capabilities.ItemHandler.BLOCK}，ME 接口/物流管道会把反应物当产物抽走，
 * 表现就是"自动化一开，机器里的活性陨和陨石粉被搬空"。催化室的输入槽也有同一处缺陷。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ReactantSlotExtractionGameTest {

    private static final String EMPTY = "empty";

    private ReactantSlotExtractionGameTest() {
    }

    @GameTest(template = EMPTY)
    public static void breedingChamberReactantsCannotBePulled(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, EntropyBlocks.METEOR_BREEDING_CHAMBER.block());

        IItemHandler handler = helper.getLevel().getCapability(
                Capabilities.ItemHandler.BLOCK, helper.absolutePos(pos), Direction.UP);
        if (handler == null) {
            helper.fail("繁育仓没有暴露物品能力");
            return;
        }
        var be = helper.getBlockEntity(pos);
        if (!(be instanceof MeteorBreedingChamberBlockEntity room)) {
            helper.fail("方块实体类型不对：" + be);
            return;
        }
        ItemStack living = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM
                .get(EntropyTech.id("living_yunkuang")), 16);
        room.getInventory().setItemDirect(0, living.copy());
        room.getInventory().setItemDirect(1, living.copy());
        room.getInventory().setItemDirect(2, new ItemStack(appeng.core.definitions.AEItems.SKY_DUST.get(), 16));

        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack taken = handler.extractItem(slot, 1, false);
            if (!taken.isEmpty()) {
                helper.fail("槽 " + slot + " 抽出了反应物 " + taken + " —— 反应物槽不该可抽取");
                return;
            }
        }
        if (room.getInventory().getStackInSlot(0).getCount() != 16
                || room.getInventory().getStackInSlot(2).getCount() != 16) {
            helper.fail("抽取尝试后反应物数量被改了");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void catalystRoomInputCannotBePulled(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, EntropyBlocks.RICH_METEOR_CATALYST_ROOM.block());

        IItemHandler handler = helper.getLevel().getCapability(
                Capabilities.ItemHandler.BLOCK, helper.absolutePos(pos), Direction.UP);
        if (handler == null) {
            helper.fail("催化室没有暴露物品能力");
            return;
        }
        var be = helper.getBlockEntity(pos);
        if (!(be instanceof CatalystRoomBlockEntity room)) {
            helper.fail("方块实体类型不对：" + be);
            return;
        }
        ItemStack living = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM
                .get(EntropyTech.id("living_yunkuang")), 8);
        room.getInventory().setItemDirect(0, living.copy());

        ItemStack taken = handler.extractItem(0, 1, false);
        if (!taken.isEmpty()) {
            helper.fail("催化室输入槽抽出了 " + taken + " —— 输入槽不该可抽取");
            return;
        }
        helper.succeed();
    }
}