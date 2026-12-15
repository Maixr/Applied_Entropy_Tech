package com.maixr.entropytech.content.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import com.maixr.entropytech.content.meteor.CatalystTier;
import com.maixr.entropytech.registry.EntropyRecipes;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;

/**
 * 催化室的一条配方：<b>某一档位下，某一种陨孕矿是一个可能产出</b>。
 *
 * <p>贫陨 / 富陨共用同一个配方 type（{@code entropy_tech:catalyst_room}），用 {@code tier} 区分，
 * 因为两台机器的机制完全相同、只是矿池与能耗不同。
 *
 * <h2>JSON 字段</h2>
 * <table border="1">
 *   <tr><th>字段</th><th>类型</th><th>必填</th><th>含义</th></tr>
 *   <tr><td>{@code tier}</td><td>"poor" / "rich"</td><td>是</td><td>哪一档（贫陨 / 富陨）</td></tr>
 *   <tr><td>{@code order}</td><td>int</td><td>否（默认 1000）</td><td>抽取顺序。档位内按 (order, 配方 id) 升序逐条判定概率</td></tr>
 *   <tr><td>{@code output}</td><td>物品栈</td><td>是</td><td>该矿（通常是 {@code entropy_tech:meteor_*}）</td></tr>
 *   <tr><td>{@code chance}</td><td>double 0..1</td><td>否（默认 0.15）</td><td>每次判定的基础概率</td></tr>
 *   <tr><td>{@code energy}</td><td>long</td><td>否（默认档位值）</td><td>每次操作的 AE 能耗（贫陨 100 / 富陨 800）</td></tr>
 *   <tr><td>{@code time}</td><td>int</td><td>否（默认 100）</td><td>每次操作的基础 tick（加速卡在此基础上对半）</td></tr>
 * </table>
 *
 * <h2>为什么 {@code order} 一定要在数据里</h2>
 * 抽取是「按顺序逐条掷骰，先中者得」，所以某一种矿的实际概率 =
 * {@code chance × Π(前面每条都没中)}。顺序变了分布就变了，因此顺序必须由数据决定，
 * 不能依赖「配方 id 的字母序」—— 0.16.9 是铁/铜/锡/铅…… 的固定顺序，搬迁时逐条写进了 {@code order}。
 */
public record CatalystRoomRecipe(CatalystTier tier, int order, ItemStack output, double chance, long energy, int time,
        double expectedBonus, double maxChance)
        implements Recipe<SingleRecipeInput> {

    /** 0.16.9 {@code CatalystRoomBlockEntity.BASE_CHANCE}。 */
    public static final double DEFAULT_CHANCE = 0.15;
    /** 没写 {@code time} 时的基础 tick（0.16.9 {@code BASE_TICKS}）。 */
    public static final int DEFAULT_TIME = 100;
    /** 没写 {@code order} 时的默认顺序（KubeJS / 数据包新加的矿排在后面）。 */
    public static final int DEFAULT_ORDER = 1000;
    /** 0.16.9 {@code CatalystRoomBlockEntity.BONUS_PER_ITEM}：期望槽每格加成。 */
    public static final double DEFAULT_EXPECTED_BONUS = 0.02;
    /** 默认概率上限（旧代码写死 1.0 = 100%）。 */
    public static final double DEFAULT_MAX_CHANCE = 1.0;

    public static final MapCodec<CatalystRoomRecipe> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            CatalystTier.CODEC.fieldOf("tier").forGetter(CatalystRoomRecipe::tier),
            Codec.INT.optionalFieldOf("order", DEFAULT_ORDER).forGetter(CatalystRoomRecipe::order),
            ItemStack.CODEC.fieldOf("output").forGetter(CatalystRoomRecipe::output),
            Codec.doubleRange(0.0, 1.0).optionalFieldOf("chance", DEFAULT_CHANCE)
                    .forGetter(CatalystRoomRecipe::chance),
            Codec.LONG.optionalFieldOf("energy", 0L).forGetter(CatalystRoomRecipe::energy),
            Codec.INT.optionalFieldOf("time", DEFAULT_TIME).forGetter(CatalystRoomRecipe::time),
            Codec.doubleRange(0.0, 1.0).optionalFieldOf("expected_bonus", DEFAULT_EXPECTED_BONUS)
                    .forGetter(CatalystRoomRecipe::expectedBonus),
            Codec.doubleRange(0.0, 1.0).optionalFieldOf("max_chance", DEFAULT_MAX_CHANCE)
                    .forGetter(CatalystRoomRecipe::maxChance))
            .apply(inst, CatalystRoomRecipe::new));

    /** 手写编解码：字段有 8 个，{@code StreamCodec.composite} 的参数列表在这里不好读，手写更直观。 */
    public static final StreamCodec<RegistryFriendlyByteBuf, CatalystRoomRecipe> STREAM_CODEC =
            StreamCodec.of(
                    (buf, recipe) -> {
                        CatalystTier.STREAM_CODEC.encode(buf, recipe.tier());
                        buf.writeVarInt(recipe.order());
                        ItemStack.STREAM_CODEC.encode(buf, recipe.output());
                        buf.writeDouble(recipe.chance());
                        buf.writeVarInt((int) recipe.energy());
                        buf.writeVarInt(recipe.time());
                        buf.writeDouble(recipe.expectedBonus());
                        buf.writeDouble(recipe.maxChance());
                    },
                    buf -> new CatalystRoomRecipe(
                            CatalystTier.STREAM_CODEC.decode(buf),
                            buf.readVarInt(),
                            ItemStack.STREAM_CODEC.decode(buf),
                            buf.readDouble(),
                            buf.readVarInt(),
                            buf.readVarInt(),
                            buf.readDouble(),
                            buf.readDouble()));
    /** 省略 {@code energy} 时用档位默认值（0.16.9 的 {@code CatalystTier.energyPerOperation}）。 */
    @Override
    public long energy() {
        return energy > 0 ? energy : tier.energyPerOperation;
    }

    /**
     * 期望槽里有 {@code expectedCount} 格该矿时的实际概率：
     * {@code min(max_chance, chance + expectedCount × expected_bonus)}。
     *
     * <p>公式放在配方里，机器与测试共用同一份实现 —— 用户 2026-11-25 要求这两个参数
     * 必须是配方字段（以前写死在 {@code CatalystRoomBlockEntity} 里）。
     */
    public double chanceWith(int expectedCount) {
        return Math.min(maxChance, chance + Math.max(0, expectedCount) * expectedBonus);
    }

    /** 本配方产出的陨孕矿 key（{@code entropy_tech:meteor_iron} → {@code iron}）；不是陨孕矿返回空串。 */
    public String oreKey() {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(output.getItem());
        if (id == null || !"entropy_tech".equals(id.getNamespace())) {
            return "";
        }
        String path = id.getPath();
        return path.startsWith("meteor_") ? path.substring("meteor_".length()) : "";
    }

    /** 催化室是按档位随机抽取的，机器不走 {@code getRecipeFor}；{@code matches} 只服务于调试/工具。 */
    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        return true;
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
        return EntropyRecipes.CATALYST_ROOM_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return EntropyRecipes.CATALYST_ROOM_TYPE.get();
    }
}
