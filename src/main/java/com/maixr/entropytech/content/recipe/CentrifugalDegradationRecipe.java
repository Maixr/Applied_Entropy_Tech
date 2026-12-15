package com.maixr.entropytech.content.recipe;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import com.maixr.entropytech.registry.EntropyRecipes;

import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;

/**
 * 离心降解室的一条配方：<b>一种陨孕矿 → 一批粗矿 / 特殊组合</b>。
 *
 * <h2>JSON 字段</h2>
 * <table border="1">
 *   <tr><th>字段</th><th>类型</th><th>必填</th><th>含义</th></tr>
 *   <tr><td>{@code input}</td><td>Ingredient</td><td>是</td><td>输入（通常是 {@code entropy_tech:meteor_*}，也可以写标签）</td></tr>
 *   <tr><td>{@code family}</td><td>string</td><td>否</td><td>材质族（同色系奖励只从同族里挑）；空串 = 自成一族</td></tr>
 *   <tr><td>{@code outputs}</td><td>候选列表</td><td>是</td><td>按顺序取第一个能解析出物品的候选为主产物，见 {@link #resolveOutputs()}</td></tr>
 *   <tr><td>{@code chances}</td><td>对象</td><td>否</td><td>副产物概率（默认 = 0.16.9 硬编码值，见 {@link CentrifugalChances#DEFAULT}）</td></tr>
 *   <tr><td>{@code energy}</td><td>long</td><td>否（默认 500）</td><td>每次操作的 AE 能耗（旧 {@code AE_PER_OPERATION}）</td></tr>
 *   <tr><td>{@code time}</td><td>int</td><td>否（默认 100）</td><td>基础 tick（PH 与加速卡在此基础上再乘/除）</td></tr>
 * </table>
 *
 * <h2>{@code outputs} 的语义（与 0.16.9 {@code CentrifugalOreData} 一一对应）</h2>
 * <ul>
 *   <li><b>普通矿</b>：写一串候选（标签 → 直名 → 方块），机器取第一个能解析出物品的，
 *       数量来自该条 {@code count}（旧代码固定 3）；后面的候选只在前面都缺失时才用。
 *       标签字段是 {@code tag_id}（不是 {@code tag}），原因见 {@link OreCandidate} 的类注释。</li>
 *   <li><b>特殊组合</b>（荧石 / 染梦石英 / 红宝石 / 风行者）：主产物之后同一条列表里再写
 *       {@code "bonus": true} 的条目，机器会把它们作为固定组合一起产出（目标物品不存在则跳过）。</li>
 * </ul>
 */
public record CentrifugalDegradationRecipe(Ingredient input, String family, List<OreCandidate> outputs,
        CentrifugalChances chances, long energy, int time) implements Recipe<SingleRecipeInput> {

    /** 0.16.9 {@code CentrifugalDegradationRoomBlockEntity.AE_PER_OPERATION}（1000 FE / 2）。 */
    public static final long DEFAULT_ENERGY = 500L;
    /** 0.16.9 {@code BASE_TICKS}。 */
    public static final int DEFAULT_TIME = 100;

    public static final MapCodec<CentrifugalDegradationRecipe> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            Ingredient.CODEC_NONEMPTY.fieldOf("input").forGetter(CentrifugalDegradationRecipe::input),
            Codec.STRING.optionalFieldOf("family", "").forGetter(CentrifugalDegradationRecipe::family),
            OreCandidate.CODEC.listOf().fieldOf("outputs").forGetter(CentrifugalDegradationRecipe::outputs),
            CentrifugalChances.CODEC.optionalFieldOf("chances", CentrifugalChances.DEFAULT)
                    .forGetter(CentrifugalDegradationRecipe::chances),
            Codec.LONG.optionalFieldOf("energy", 0L).forGetter(CentrifugalDegradationRecipe::energy),
            Codec.INT.optionalFieldOf("time", DEFAULT_TIME).forGetter(CentrifugalDegradationRecipe::time))
            .apply(inst, CentrifugalDegradationRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, CentrifugalDegradationRecipe> STREAM_CODEC =
            StreamCodec.composite(
                    Ingredient.CONTENTS_STREAM_CODEC, CentrifugalDegradationRecipe::input,
                    ByteBufCodecs.STRING_UTF8, CentrifugalDegradationRecipe::family,
                    OreCandidate.STREAM_CODEC.apply(ByteBufCodecs.list()), CentrifugalDegradationRecipe::outputs,
                    CentrifugalChances.STREAM_CODEC, CentrifugalDegradationRecipe::chances,
                    ByteBufCodecs.VAR_INT.map(Integer::longValue, Long::intValue), CentrifugalDegradationRecipe::energy,
                    ByteBufCodecs.VAR_INT, CentrifugalDegradationRecipe::time,
                    CentrifugalDegradationRecipe::new);

    @Override
    public long energy() {
        return energy > 0 ? energy : DEFAULT_ENERGY;
    }

    /**
     * 本配方的实际产出：第一条「能解析出物品」的候选 = 主产物（数量 = 该条 count），
     * 其后所有 {@code bonus = true} 且能解析的候选追加在后面。
     *
     * <p>与 0.16.9 的 {@code specialOutputs(key)} + {@code resolve(key)} 组合等价：
     * 特殊组合里「主产物缺失 → 第二条顶上」的旧行为也保留（因为候选是按顺序取的）。
     */
    public List<ItemStack> resolveOutputs() {
        List<ItemStack> resolved = new ArrayList<>();
        int mainIndex = -1;
        for (int i = 0; i < outputs.size(); i++) {
            ItemStack stack = outputs.get(i).resolve();
            if (!stack.isEmpty()) {
                resolved.add(stack);
                mainIndex = i;
                break;
            }
        }
        if (mainIndex < 0) {
            return List.of();
        }
        for (int i = mainIndex + 1; i < outputs.size(); i++) {
            OreCandidate candidate = outputs.get(i);
            if (!candidate.bonus()) {
                continue;
            }
            ItemStack stack = candidate.resolve();
            if (!stack.isEmpty()) {
                resolved.add(stack);
            }
        }
        return resolved;
    }

    /** 主产物原型的栈（没有可解析候选时返回空栈）。 */
    public ItemStack resolveMain() {
        List<ItemStack> resolved = resolveOutputs();
        return resolved.isEmpty() ? ItemStack.EMPTY : resolved.get(0);
    }

    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        return this.input.test(input.getItem(0));
    }

    @Override
    public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider registries) {
        return resolveMain();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return resolveMain();
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return EntropyRecipes.CENTRIFUGAL_DEGRADATION_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return EntropyRecipes.CENTRIFUGAL_DEGRADATION_TYPE.get();
    }
}
