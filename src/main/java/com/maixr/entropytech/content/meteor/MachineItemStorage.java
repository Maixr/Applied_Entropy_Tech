package com.maixr.entropytech.content.meteor;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.util.inv.AppEngInternalInventory;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * 把机器的一组输入槽暴露给 ME 网络（接口/样板供应器可以"推"进来）。
 *
 * <p>照 {@code EntropyStorage} 的写法：{@code getAvailableStacks} 报存量、
 * {@code insert} 写入、{@code extract} 允许网络抽走输入槽里的东西。
 */
public class MachineItemStorage implements MEStorage {

    private final AppEngInternalInventory inv;
    private final int firstSlot;
    private final int slotCount;
    private final Component description;
    private final boolean allowInsert;
    private final boolean allowExtract;

    public MachineItemStorage(AppEngInternalInventory inv, int firstSlot, int slotCount, Component description) {
        this(inv, firstSlot, slotCount, description, true, true);
    }

    public MachineItemStorage(AppEngInternalInventory inv, int firstSlot, int slotCount, Component description,
            boolean allowInsert, boolean allowExtract) {
        this.allowInsert = allowInsert;
        this.allowExtract = allowExtract;
        this.inv = inv;
        this.firstSlot = firstSlot;
        this.slotCount = slotCount;
        this.description = description;
    }

    @Override
    public Component getDescription() {
        return description;
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        for (int i = 0; i < slotCount; i++) {
            ItemStack stack = inv.getStackInSlot(firstSlot + i);
            if (!stack.isEmpty()) {
                out.add(AEItemKey.of(stack), stack.getCount());
            }
        }
    }

    @Override
    public long insert(AEKey key, long amount, Actionable mode, IActionSource source) {
        if (!allowInsert || amount <= 0 || !(key instanceof AEItemKey itemKey)) {
            return 0;
        }
        ItemStack proto = itemKey.toStack(1);
        long remaining = amount;
        long accepted = 0;
        for (int i = 0; i < slotCount && remaining > 0; i++) {
            int slot = firstSlot + i;
            ItemStack current = inv.getStackInSlot(slot);
            if (current.isEmpty()) {
                int moved = (int) Math.min(remaining, proto.getMaxStackSize());
                if (mode == Actionable.MODULATE) {
                    inv.setItemDirect(slot, itemKey.toStack(moved));
                }
                accepted += moved;
                remaining -= moved;
            } else if (ItemStack.isSameItemSameComponents(current, proto)) {
                int space = current.getMaxStackSize() - current.getCount();
                int moved = (int) Math.min(remaining, space);
                if (moved > 0) {
                    if (mode == Actionable.MODULATE) {
                        ItemStack copy = current.copy();
                        copy.grow(moved);
                        inv.setItemDirect(slot, copy);
                    }
                    accepted += moved;
                    remaining -= moved;
                }
            }
        }
        return accepted;
    }

    @Override
    public long extract(AEKey key, long amount, Actionable mode, IActionSource source) {
        if (!allowExtract || amount <= 0 || !(key instanceof AEItemKey itemKey)) {
            return 0;
        }
        long remaining = amount;
        long taken = 0;
        for (int i = 0; i < slotCount && remaining > 0; i++) {
            int slot = firstSlot + i;
            ItemStack current = inv.getStackInSlot(slot);
            if (current.isEmpty() || !itemKey.matches(current)) {
                continue;
            }
            int moved = (int) Math.min(remaining, current.getCount());
            if (mode == Actionable.MODULATE) {
                ItemStack copy = current.copy();
                copy.shrink(moved);
                inv.setItemDirect(slot, copy.isEmpty() ? ItemStack.EMPTY : copy);
            }
            taken += moved;
            remaining -= moved;
        }
        return taken;
    }
}
