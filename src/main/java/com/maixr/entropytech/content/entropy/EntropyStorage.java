package com.maixr.entropytech.content.entropy;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import net.minecraft.network.chat.Component;

/**
 * 把机器内部的熵缓存暴露成 ME 网络存储。
 *
 * <p>AE2 19 的扩展点是 {@link MEStorage}：
 * 网络通过 {@code getAvailableStacks} 看到存量，用 {@code extract}/{@code insert} 读写。
 * 必须由 {@code IStorageProvider#mountInventories} 挂到网格上，否则终端看不到。
 */
public class EntropyStorage implements MEStorage {

    private final EntropyAssemblerBlockEntity be;

    public EntropyStorage(EntropyAssemblerBlockEntity be) {
        this.be = be;
    }

    @Override
    public Component getDescription() {
        return Component.translatable("block.entropy_tech.entropy_assembler");
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        long amount = be.getEntropyBuffer();
        if (amount > 0) {
            out.add(EntropyKeys.of(EntropyVariant.ENTROPY), amount);
        }
    }

    @Override
    public long insert(AEKey key, long amount, Actionable mode, IActionSource source) {
        if (amount <= 0 || !(key instanceof EntropyKey)) {
            return 0;
        }
        long space = Math.max(0, be.getCapacityLimit() - be.getEntropyBuffer());
        long accepted = Math.min(amount, space);
        if (mode == Actionable.MODULATE && accepted > 0) {
            be.setEntropyBuffer(be.getEntropyBuffer() + accepted);
        }
        return accepted;
    }

    @Override
    public long extract(AEKey key, long amount, Actionable mode, IActionSource source) {
        if (amount <= 0 || !(key instanceof EntropyKey)) {
            return 0;
        }
        long have = be.getEntropyBuffer();
        long taken = Math.min(amount, have);
        if (mode == Actionable.MODULATE && taken > 0) {
            be.setEntropyBuffer(have - taken);
        }
        return taken;
    }
}