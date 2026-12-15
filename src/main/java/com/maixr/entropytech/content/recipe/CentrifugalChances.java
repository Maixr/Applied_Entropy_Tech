package com.maixr.entropytech.content.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * 离心降解室的「副产物概率」参数。
 *
 * <p><b>数值零变化</b>：{@link #DEFAULT} 的每个字段都等于
 * 0.16.9 {@code CentrifugalDegradationRoomBlockEntity} 里的硬编码常量
 * （0.50/0.25/0.10 各 +3、+3、+5；同色系 30%/15% 各 +3；12.5% 陨石粉）。
 * 单条配方可以覆盖这些字段，但默认值就是旧值 —— 搬迁前后产出分布完全相同。
 *
 * <p>注意：PH 倍率（{@code bonusMultiplier()}）仍然是机器机制、不在这份数据里，
 * 它对这里的每个概率统一乘 1..2 后再夹到 1.0（与 0.16.9 一致）。
 */
public record CentrifugalChances(
        double extraChance1, int extraAmount1,
        double extraChance2, int extraAmount2,
        double extraChance3, int extraAmount3,
        double familyChance1, double familyChance2, int familyAmount,
        double dustChance) {

    /** 0.16.9 的硬编码值（搬迁基线，数值零变化）。 */
    public static final CentrifugalChances DEFAULT = new CentrifugalChances(
            0.50, 3,
            0.25, 3,
            0.10, 5,
            0.30, 0.15, 3,
            0.125);

    public static final Codec<CentrifugalChances> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.doubleRange(0.0, 1.0).optionalFieldOf("extra_chance_1", DEFAULT.extraChance1())
                    .forGetter(CentrifugalChances::extraChance1),
            Codec.intRange(0, 1024).optionalFieldOf("extra_amount_1", DEFAULT.extraAmount1())
                    .forGetter(CentrifugalChances::extraAmount1),
            Codec.doubleRange(0.0, 1.0).optionalFieldOf("extra_chance_2", DEFAULT.extraChance2())
                    .forGetter(CentrifugalChances::extraChance2),
            Codec.intRange(0, 1024).optionalFieldOf("extra_amount_2", DEFAULT.extraAmount2())
                    .forGetter(CentrifugalChances::extraAmount2),
            Codec.doubleRange(0.0, 1.0).optionalFieldOf("extra_chance_3", DEFAULT.extraChance3())
                    .forGetter(CentrifugalChances::extraChance3),
            Codec.intRange(0, 1024).optionalFieldOf("extra_amount_3", DEFAULT.extraAmount3())
                    .forGetter(CentrifugalChances::extraAmount3),
            Codec.doubleRange(0.0, 1.0).optionalFieldOf("family_chance_1", DEFAULT.familyChance1())
                    .forGetter(CentrifugalChances::familyChance1),
            Codec.doubleRange(0.0, 1.0).optionalFieldOf("family_chance_2", DEFAULT.familyChance2())
                    .forGetter(CentrifugalChances::familyChance2),
            Codec.intRange(0, 1024).optionalFieldOf("family_amount", DEFAULT.familyAmount())
                    .forGetter(CentrifugalChances::familyAmount),
            Codec.doubleRange(0.0, 1.0).optionalFieldOf("dust_chance", DEFAULT.dustChance())
                    .forGetter(CentrifugalChances::dustChance))
            .apply(inst, CentrifugalChances::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, CentrifugalChances> STREAM_CODEC = StreamCodec.of(
            (buf, c) -> {
                buf.writeDouble(c.extraChance1());
                buf.writeVarInt(c.extraAmount1());
                buf.writeDouble(c.extraChance2());
                buf.writeVarInt(c.extraAmount2());
                buf.writeDouble(c.extraChance3());
                buf.writeVarInt(c.extraAmount3());
                buf.writeDouble(c.familyChance1());
                buf.writeDouble(c.familyChance2());
                buf.writeVarInt(c.familyAmount());
                buf.writeDouble(c.dustChance());
            },
            buf -> new CentrifugalChances(
                    buf.readDouble(), buf.readVarInt(),
                    buf.readDouble(), buf.readVarInt(),
                    buf.readDouble(), buf.readVarInt(),
                    buf.readDouble(), buf.readDouble(), buf.readVarInt(),
                    buf.readDouble()));
}
