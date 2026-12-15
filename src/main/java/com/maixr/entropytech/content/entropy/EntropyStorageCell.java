package com.maixr.entropytech.content.entropy;

import appeng.api.stacks.AEKey;
import appeng.items.storage.BasicStorageCell;
import appeng.items.storage.StorageTier;

import net.minecraft.world.item.Item;

/**
 * 恒熵元件 —— 只存「熵」的存储单元。
 *
 * <p>继承 AE2 的 {@link BasicStorageCell}，把 {@code keyType} 固定成
 * {@link EntropyKeyType}，于是它天然只接受熵（AE2 在单元层按类型过滤），
 * 驱动器、ME 箱子、便携元件那套逻辑全部免费获得。
 *
 * <p>按需求：<b>每个元件最多存 3 种熵</b>（{@code totalTypes = 3}），
 * 每种熵占一份类型额度（bytesPerType）。
 */
public final class EntropyStorageCell extends BasicStorageCell {

    /** 需求：每个恒熵元件最多 3 种类型。 */
    public static final int MAX_TYPES = 3;

    public EntropyStorageCell(Item.Properties properties, StorageTier tier) {
        // bytesPerType 取总字节的 1/128（和 Applied-Mekanistics 的做法一致），
        // 保证高等级元件不至于「一种熵就吃掉全部字节」。
        // ⚠ AE2 的 BasicStorageCell 构造第 3 个 int 是「KB」，内部会 ×1024 变成真实字节数
        //   （javap 确认：totalBytes = param * 1024）。直接传 tier.bytes() 会放大 1024 倍，
        //   所以这里除以 1024，1k 档才是 1024 字节。
        super(properties,
                tier.idleDrain(),
                Math.max(1, tier.bytes() / 1024),
                Math.max(1, tier.bytes() / 128),
                MAX_TYPES,
                EntropyKeyType.INSTANCE);
    }

    @Override
    public boolean isBlackListed(net.minecraft.world.item.ItemStack cell, AEKey key) {
        // 类型已经由 AEKeyType 限定，这里再兜一层：非熵一律不收。
        return !(key instanceof EntropyKey);
    }
}