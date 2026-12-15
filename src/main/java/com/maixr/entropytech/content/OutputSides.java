package com.maixr.entropytech.content;

import java.util.EnumSet;

import appeng.api.orientation.RelativeSide;

import net.minecraft.nbt.CompoundTag;

/**
 * 输出方向（{@code IDirectionalOutputHost} 的 {@code allowedOutputs}）的存档编解码。
 *
 * <p>三台机器（繁育仓 / 两档催化室 / 反应室）都有同一份字段，之前<b>都没有写进 NBT</b>：
 * 玩家在面板里关掉某面，重进世界后又全开。这里用 6 位掩码存一个 int，
 * 空标签时返回各机器自己的默认值（催化室默认全开、反应室默认全关）。
 */
public final class OutputSides {

    /** NBT 键名：所有机器共用，避免各自漂移。 */
    public static final String TAG = "outputSides";

    private OutputSides() {
    }

    public static void save(CompoundTag tag, EnumSet<RelativeSide> sides) {
        tag.putInt(TAG, mask(sides));
    }

    /** 读到就用读到的；标签缺失时用机器自己的默认语义。 */
    public static EnumSet<RelativeSide> load(CompoundTag tag, EnumSet<RelativeSide> fallback) {
        if (!tag.contains(TAG)) {
            return fallback;
        }
        return fromMask(tag.getInt(TAG));
    }

    public static int mask(EnumSet<RelativeSide> sides) {
        int mask = 0;
        for (RelativeSide side : sides) {
            mask |= 1 << side.ordinal();
        }
        return mask;
    }

    public static EnumSet<RelativeSide> fromMask(int mask) {
        EnumSet<RelativeSide> sides = EnumSet.noneOf(RelativeSide.class);
        for (RelativeSide side : RelativeSide.values()) {
            if ((mask & (1 << side.ordinal())) != 0) {
                sides.add(side);
            }
        }
        return sides;
    }
}