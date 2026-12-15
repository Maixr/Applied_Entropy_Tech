package com.maixr.entropytech.content.meteor;

import appeng.util.inv.AppEngInternalInventory;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * 把机器输出槽里的东西推进相邻容器（AE2 的"自动弹出"）。
 *
 * <p>每次调度<b>只推 1 件</b>：避免整组搬运时与容器写入/槽位清理之间的竞态，
 * 也不会出现"弹出一件、容器里多一组"的刷物品问题。
 */
public final class OutputPusher {

    private OutputPusher() {
    }

    public static void push(ServerLevel level, BlockPos pos, AppEngInternalInventory inv,
            int firstSlot, int slotCount, Iterable<Direction> sides) {
        if (level == null) {
            return;
        }
        for (Direction side : sides) {
            BlockPos target = pos.relative(side);
            IItemHandler handler = level.getCapability(
                    Capabilities.ItemHandler.BLOCK, target, side.getOpposite());
            if (handler == null) {
                continue;
            }
            for (int i = 0; i < slotCount; i++) {
                int slot = firstSlot + i;
                ItemStack stack = inv.getStackInSlot(slot);
                if (stack.isEmpty()) {
                    continue;
                }
                // 5C：尽量全部推出
                int guard = 0;
                while (guard++ < 64 && !inv.getStackInSlot(slot).isEmpty()
                        && tryMoveOne(handler, inv, slot, inv.getStackInSlot(slot))) {
                    // 继续推
                }
            }
        }
    }

    /** 尝试把该槽的 1 件物品塞进容器；成功则扣减机器槽位。 */
    private static boolean tryMoveOne(IItemHandler handler, AppEngInternalInventory inv,
            int slot, ItemStack stack) {
        ItemStack one = stack.copyWithCount(1);
        for (int target = 0; target < handler.getSlots(); target++) {
            ItemStack existing = handler.getStackInSlot(target);
            if (!existing.isEmpty()) {
                if (!ItemStack.isSameItemSameComponents(existing, one)) {
                    continue;
                }
                if (existing.getCount() >= Math.min(handler.getSlotLimit(target), existing.getMaxStackSize())) {
                    continue;
                }
            }
            ItemStack remainder = handler.insertItem(target, one, false);
            if (!remainder.isEmpty()) {
                continue;   // 这个槽塞不进，换下一个
            }
            // 只有确认容器接收成功后才扣减机器槽位
            ItemStack current = inv.getStackInSlot(slot);
            if (!current.isEmpty()) {
                ItemStack after = current.copy();
                after.shrink(1);
                inv.setItemDirect(slot, after.isEmpty() ? ItemStack.EMPTY : after);
            }
            return true;
        }
        return false;
    }
}
