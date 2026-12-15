package com.maixr.entropytech.content.meteor;

import com.mojang.serialization.Codec;

import io.netty.buffer.ByteBuf;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;

/**
 * 贫陨 / 富陨催化室的两档参数。
 *
 * <p>0.17.0 起 {@link #CODEC} / {@link #STREAM_CODEC} 让 {@code tier} 字段可以直接写在
 * {@code entropy_tech:catalyst_room} 配方的 JSON 里（"poor" / "rich"）。
 *
 * <p><b>这里的字段属于「机器本体参数」，不属于「配方数据」</b>：
 * 能量缓存（{@link #powerBuffer}）、升级卡槽（{@link #upgradeSlots}）、流体容量（{@link #fluidCapacity}）
 * 由方块的档位决定，不随配方变化；每次操作的能耗 / 基础 tick 则由配方的
 * {@code energy} / {@code time} 决定（缺省值就是这里的两档数值，所以搬迁前后完全一致）。
 */
public enum CatalystTier implements StringRepresentable {
    POOR("poor_meteor_catalyst_room", 4, 4000L, 100L, false, 10_000),
    RICH("rich_meteor_catalyst_room", 6, 20000L, 800L, true, 50_000);

    /** JSON 里 {@code tier} 字段的取值（"poor" / "rich"）。 */
    public static final Codec<CatalystTier> CODEC = StringRepresentable.fromEnum(CatalystTier::values);

    /** 网络同步用（与 {@link #CODEC} 同一套字符串）。 */
    public static final StreamCodec<ByteBuf, CatalystTier> STREAM_CODEC =
            ByteBufCodecs.STRING_UTF8.map(CatalystTier::byName, CatalystTier::getSerializedName);

    public final String id;
    public final int upgradeSlots;
    public final long powerBuffer;
    public final long energyPerOperation;
    public final boolean rich;
    /** 流体槽容量（mB）：贫陨 10 B，富陨 50 B。 */
    public final int fluidCapacity;

    CatalystTier(String id, int upgradeSlots, long powerBuffer, long energyPerOperation, boolean rich,
            int fluidCapacity) {
        this.id = id;
        this.upgradeSlots = upgradeSlots;
        this.powerBuffer = powerBuffer;
        this.energyPerOperation = energyPerOperation;
        this.rich = rich;
        this.fluidCapacity = fluidCapacity;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    /** 按 JSON / 网络里的字符串取档位；不认识的值回落到 {@link #POOR}（不抛异常，避免坏数据包炸游戏）。 */
    public static CatalystTier byName(String name) {
        if (name != null) {
            for (CatalystTier tier : values()) {
                if (tier.getSerializedName().equals(name)) {
                    return tier;
                }
            }
        }
        return POOR;
    }
}
