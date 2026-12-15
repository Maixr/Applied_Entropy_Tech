package com.maixr.entropytech.content.recipe;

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
 * 陨石繁育仓的一条配方：<b>1 个陨石粉 → N 个活性陨</b>（活性陨作为"催化"不消耗）。
 *
 * <h2>JSON 字段</h2>
 * <table border="1">
 *   <tr><th>字段</th><th>类型</th><th>必填</th><th>含义</th></tr>
 *   <tr><td>{@code input}</td><td>Ingredient</td><td>是</td><td>被消耗的原料（旧代码写死 {@code ae2:sky_dust}）</td></tr>
 *   <tr><td>{@code catalyst}</td><td>Ingredient</td><td>否</td><td>催化物（旧代码写死活性陨，不消耗，只按数量算概率/并行）</td></tr>
 *   <tr><td>{@code output}</td><td>物品栈</td><td>是</td><td>产物（每次成功产出该栈的数量 × 成功次数）</td></tr>
 *   <tr><td>{@code rules}</td><td>对象</td><td>否</td><td>概率 / 并行参数（默认 = 0.16.9 的公式参数，见 {@link BreedingRules#DEFAULT}）</td></tr>
 *   <tr><td>{@code energy}</td><td>long</td><td>否（默认 100）</td><td>每次反应的 AE 能耗（旧 {@code ENERGY_PER_OPERATION}）</td></tr>
 *   <tr><td>{@code time}</td><td>int</td><td>否（默认 100）</td><td>基础 tick（加速卡对半）</td></tr>
 * </table>
 *
 * <p>注意：<b>缓存容量</b>（旧 4000 AE，能源卡翻倍）是机器本体参数，不在这条配方里。
 */
public record MeteorBreedingRecipe(Ingredient input, Ingredient catalyst, ItemStack output,
        BreedingRules rules, long energy, int time) implements Recipe<SingleRecipeInput> {

    /** 0.16.9 {@code MeteorBreedingChamberBlockEntity.ENERGY_PER_OPERATION}。 */
    public static final long DEFAULT_ENERGY = 100L;
    /** 0.16.9 {@code BASE_TICKS}。 */
    public static final int DEFAULT_TIME = 100;

    public static final MapCodec<MeteorBreedingRecipe> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            Ingredient.CODEC_NONEMPTY.fieldOf("input").forGetter(MeteorBreedingRecipe::input),
            Ingredient.CODEC_NONEMPTY.optionalFieldOf("catalyst", Ingredient.EMPTY)
                    .forGetter(MeteorBreedingRecipe::catalyst),
            ItemStack.CODEC.fieldOf("output").forGetter(MeteorBreedingRecipe::output),
            BreedingRules.CODEC.optionalFieldOf("rules", BreedingRules.DEFAULT)
                    .forGetter(MeteorBreedingRecipe::rules),
            Codec.LONG.optionalFieldOf("energy", 0L).forGetter(MeteorBreedingRecipe::energy),
            Codec.INT.optionalFieldOf("time", DEFAULT_TIME).forGetter(MeteorBreedingRecipe::time))
            .apply(inst, MeteorBreedingRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, MeteorBreedingRecipe> STREAM_CODEC =
            StreamCodec.composite(
                    Ingredient.CONTENTS_STREAM_CODEC, MeteorBreedingRecipe::input,
                    Ingredient.CONTENTS_STREAM_CODEC, MeteorBreedingRecipe::catalyst,
                    ItemStack.STREAM_CODEC, MeteorBreedingRecipe::output,
                    BreedingRules.STREAM_CODEC, MeteorBreedingRecipe::rules,
                    ByteBufCodecs.VAR_INT.map(Integer::longValue, Long::intValue), MeteorBreedingRecipe::energy,
                    ByteBufCodecs.VAR_INT, MeteorBreedingRecipe::time,
                    MeteorBreedingRecipe::new);

    @Override
    public long energy() {
        return energy > 0 ? energy : DEFAULT_ENERGY;
    }

    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        return this.input.test(input.getItem(0));
    }

    @Override
    public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider registries) {
        return output.copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return output.copy();
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return EntropyRecipes.BREEDING_CHAMBER_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return EntropyRecipes.BREEDING_CHAMBER_TYPE.get();
    }
}
