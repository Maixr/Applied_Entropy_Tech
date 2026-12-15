package com.maixr.entropytech.gametest;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.meteor.CatalystRoomBlockEntity;
import com.maixr.entropytech.registry.EntropyBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * A2 回归：催化室必须通过 {@code Capabilities.ItemHandler.BLOCK} 暴露输入槽，
 * 且输入槽上限是 1024。
 *
 * <p>历史缺陷：没有注册该能力时，ME 接口 / 样板供应器 / 物流管道根本不会"吸附"这台机器，
 * 表现为"推不进去"，但机器自己的 inventory 明明是对的。所以断言必须走<b>能力</b>，
 * 不能直接读 {@code getInventory()} —— 直接读内部库存的老写法在这个 bug 下依然会通过。
 *
 * <p><b>0.18.0 更新（只加强，不放松）</b>：旧版这里断言「对外只暴露 1 个槽」，
 * 那句话本身描述的正是被用户报障的缺陷（只暴露输入段 → 管道/SFM 看不到 16 格输出，
 * 于是「抽不出东西」）。现在对外 handler 暴露<b>输入 0..1 + 输出 2..17 共 18 格</b>，
 * 所以槽位数断言改为 {@code CatalystRoomBlockEntity.SLOTS}；
 * 同时把「反例：输出槽不得被写入」从"没被污染"升级为"显式插入必须被拒"。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CatalystRoomItemPushGameTest {

    private static final String EMPTY = "empty";

    private CatalystRoomItemPushGameTest() {
    }

    @GameTest(template = EMPTY)
    public static void capabilityExposesInputSlot(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, EntropyBlocks.RICH_METEOR_CATALYST_ROOM.block());

        IItemHandler handler = helper.getLevel().getCapability(
                Capabilities.ItemHandler.BLOCK, helper.absolutePos(pos), Direction.UP);
        if (handler == null) {
            helper.fail("Capabilities.ItemHandler.BLOCK 没有转发到催化室 —— "
                    + "ME 接口/样板供应器/管道都推不进来（检查 EntropyTech.registerCapabilities）");
            return;
        }
        if (handler.getSlots() != CatalystRoomBlockEntity.SLOTS) {
            helper.fail("对外应暴露 " + CatalystRoomBlockEntity.SLOTS + " 个槽（输入 "
                    + CatalystRoomBlockEntity.INPUT_SLOT_COUNT + " + 输出 "
                    + CatalystRoomBlockEntity.OUTPUT_SLOT_COUNT + "），实际 " + handler.getSlots() + " 个");
            return;
        }
        if (handler.getSlotLimit(0) != 1024) {
            helper.fail("输入槽上限应为 1024，实际 " + handler.getSlotLimit(0));
            return;
        }

        Item living = BuiltInRegistries.ITEM.get(EntropyTech.id("living_yunkuang"));
        if (living == Items.AIR) {
            helper.fail("living_yunkuang 没注册，测试前提不成立");
            return;
        }
        ItemStack leftover = handler.insertItem(0, new ItemStack(living, 64), false);
        if (!leftover.isEmpty()) {
            helper.fail("插入 64 个活性陨被拒绝，剩余 " + leftover.getCount());
            return;
        }

        var be = helper.getBlockEntity(pos);
        if (!(be instanceof CatalystRoomBlockEntity room)) {
            helper.fail("方块实体类型不对：" + be);
            return;
        }
        ItemStack inSlot = room.getInventory().getStackInSlot(0);
        if (inSlot.isEmpty() || inSlot.getCount() != 64) {
            helper.fail("能力写入没有落到槽 0：实际 " + inSlot);
            return;
        }
        // 反例 1：输出槽（2..17）不得通过这个能力被写入
        if (!room.getInventory().getStackInSlot(CatalystRoomBlockEntity.OUTPUT_FIRST).isEmpty()) {
            helper.fail("反例失败：插入操作污染了输出槽 " + CatalystRoomBlockEntity.OUTPUT_FIRST);
            return;
        }
        // 反例 2（0.18.0 新增）：直接往输出段插入必须整份退回
        ItemStack intoOutput = handler.insertItem(CatalystRoomBlockEntity.OUTPUT_FIRST,
                new ItemStack(living, 4), false);
        if (intoOutput.getCount() != 4) {
            helper.fail("反例失败：输出槽接受了 " + (4 - intoOutput.getCount()) + " 个物品（应整份拒绝）");
            return;
        }
        if (!room.getInventory().getStackInSlot(CatalystRoomBlockEntity.OUTPUT_FIRST).isEmpty()) {
            helper.fail("反例失败：往输出段插入后槽位被改了");
            return;
        }
        helper.succeed();
    }
}