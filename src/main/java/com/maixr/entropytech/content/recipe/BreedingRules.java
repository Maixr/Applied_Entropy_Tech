package com.maixr.entropytech.content.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * 陨石繁育仓的「概率 / 并行」参数。
 *
 * <p><b>数值零变化</b>：{@link #DEFAULT} 与 0.16.9 {@code MeteorBreedingChamberBlockEntity}
 * 里写死的公式完全等价：
 * <pre>
 *   概率：total &lt; 10 → 0.25；10 ≤ total ≤ 64 → 0.25 + (total-10)/54 × 0.75；total &gt; 64 → 1.0
 *   并行：total ≤ 64 → 1；total &gt; 64 → min(64, floor((total/64)^3))
 * </pre>
 * 搬运方式是「公式参数化」，不是把结果抄一遍：{@link #chanceAt(int)} / {@link #parallelAt(int)}
 * 就是旧公式的逐字实现，只是常量来自这份数据。
 *
 * @param minChance         活性陨少于 linearStart 时的概率
 * @param linearStart       线性段起点（旧代码 10）
 * @param linearEnd         线性段终点（旧代码 64）
 * @param maxChance         线性段顶到 maxChance（旧代码 1.0）
 * @param parallelThreshold 并行阈值（旧代码 64）
 * @param parallelExponent  并行指数（旧代码 3.0）
 * @param parallelMax       并行上限（旧代码 64）
 */
public record BreedingRules(double minChance, int linearStart, int linearEnd, double maxChance,
        int parallelThreshold, double parallelExponent, int parallelMax) {

    /** 0.16.9 的硬编码公式参数（搬迁基线）。 */
    public static final BreedingRules DEFAULT =
            new BreedingRules(0.25, 10, 64, 1.0, 64, 3.0, 64);

    public static final Codec<BreedingRules> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.doubleRange(0.0, 1.0).optionalFieldOf("min_chance", DEFAULT.minChance())
                    .forGetter(BreedingRules::minChance),
            Codec.intRange(0, 4096).optionalFieldOf("linear_start", DEFAULT.linearStart())
                    .forGetter(BreedingRules::linearStart),
            Codec.intRange(0, 4096).optionalFieldOf("linear_end", DEFAULT.linearEnd())
                    .forGetter(BreedingRules::linearEnd),
            Codec.doubleRange(0.0, 1.0).optionalFieldOf("max_chance", DEFAULT.maxChance())
                    .forGetter(BreedingRules::maxChance),
            Codec.intRange(0, 4096).optionalFieldOf("parallel_threshold", DEFAULT.parallelThreshold())
                    .forGetter(BreedingRules::parallelThreshold),
            Codec.doubleRange(0.0, 8.0).optionalFieldOf("parallel_exponent", DEFAULT.parallelExponent())
                    .forGetter(BreedingRules::parallelExponent),
            Codec.intRange(1, 4096).optionalFieldOf("parallel_max", DEFAULT.parallelMax())
                    .forGetter(BreedingRules::parallelMax))
            .apply(inst, BreedingRules::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, BreedingRules> STREAM_CODEC = StreamCodec.of(
            (buf, r) -> {
                buf.writeDouble(r.minChance());
                buf.writeVarInt(r.linearStart());
                buf.writeVarInt(r.linearEnd());
                buf.writeDouble(r.maxChance());
                buf.writeVarInt(r.parallelThreshold());
                buf.writeDouble(r.parallelExponent());
                buf.writeVarInt(r.parallelMax());
            },
            buf -> new BreedingRules(
                    buf.readDouble(), buf.readVarInt(), buf.readVarInt(), buf.readDouble(),
                    buf.readVarInt(), buf.readDouble(), buf.readVarInt()));

    /** 产出概率（0..1）。公式与 0.16.9 的 {@code chance()} 逐字等价。 */
    public double chanceAt(int total) {
        if (total <= 0) {
            return 0.0;
        }
        if (total < linearStart) {
            return minChance;
        }
        int capped = Math.min(total, linearEnd);
        double span = Math.max(1, linearEnd - linearStart);
        double t = (capped - linearStart) / span;
        return minChance + t * (maxChance - minChance);
    }

    /** 每次反应的并行数。公式与 0.16.9 的 {@code parallel()} 逐字等价。 */
    public int parallelAt(int total) {
        if (total <= 0) {
            return 0;
        }
        if (total <= parallelThreshold) {
            return 1;
        }
        double p = Math.pow(total / (double) parallelThreshold, parallelExponent);
        return (int) Math.max(1, Math.min(parallelMax, Math.floor(p)));
    }
}
