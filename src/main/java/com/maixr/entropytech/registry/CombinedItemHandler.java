package com.maixr.entropytech.registry;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * 把「输入槽」和「输出槽」拼成一个对外的物品处理器。
 *
 * <p>只暴露输入槽时，ME 接口 / 漏斗 / 管道看不到产物，因此无法抽取；
 * 拼接后：外部插入只进输入槽，外部抽取只出输出槽。
 */
public class CombinedItemHandler implements IItemHandler {

    private final IItemHandler input;
    private final IItemHandler output;

    public CombinedItemHandler(IItemHandler input, IItemHandler output) {
        this.input = input;
        this.output = output;
    }

    private boolean isInput(int slot) {
        return slot < input.getSlots();
    }

    @Override
    public int getSlots() {
        return input.getSlots() + output.getSlots();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return isInput(slot) ? input.getStackInSlot(slot) : output.getStackInSlot(slot - input.getSlots());
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (!isInput(slot)) {
            return stack;
        }
        return input.insertItem(slot, stack, simulate);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (isInput(slot)) {
            return ItemStack.EMPTY;
        }
        return output.extractItem(slot - input.getSlots(), amount, simulate);
    }

    @Override
    public int getSlotLimit(int slot) {
        return isInput(slot) ? input.getSlotLimit(slot) : output.getSlotLimit(slot - input.getSlots());
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return isInput(slot) && input.isItemValid(slot, stack);
    }
}
