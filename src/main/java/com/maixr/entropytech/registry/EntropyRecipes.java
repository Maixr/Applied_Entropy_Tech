package com.maixr.entropytech.registry;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.recipe.CatalystRoomRecipe;
import com.maixr.entropytech.content.recipe.CentrifugalDegradationRecipe;
import com.maixr.entropytech.content.recipe.MeteorBreedingRecipe;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 机器加工配方的 {@link RecipeType} / {@link RecipeSerializer} 注册处（0.17.0 新增）。
 *
 * <h2>三个配方类型</h2>
 * <table border="1">
 *   <tr><th>type（JSON 里的 {@code "type"}）</th><th>作用</th></tr>
 *   <tr><td>{@code entropy_tech:catalyst_room}</td><td>贫陨 / 富陨催化室（用 {@code tier} 字段区分两档）</td></tr>
 *   <tr><td>{@code entropy_tech:centrifugal_degradation}</td><td>离心降解室（陨孕矿 → 粗矿 / 特殊组合）</td></tr>
 *   <tr><td>{@code entropy_tech:meteor_breeding_chamber}</td><td>陨石繁育仓（陨石粉 → 活性陨）</td></tr>
 * </table>
 *
 * <p>注册方式与 AE2 自己的 {@code AERecipeTypes} / {@code AERecipeSerializers} 相同：
 * 两个 {@link DeferredRegister} 分别挂在 {@code minecraft:recipe_type} 与
 * {@code minecraft:recipe_serializer} 上，由 {@link #register(IEventBus)} 在模组构造期订阅。
 *
 * <p><b>注意</b>：JSON 里的 {@code "type"} 匹配的是 <b>serializer</b> 的注册名，不是 {@code RecipeType}；
 * 两者这里用同一个名字（{@code catalyst_room} 等），避免数据包作者混淆。
 */
public final class EntropyRecipes {

    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, EntropyTech.MOD_ID);
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, EntropyTech.MOD_ID);

    // ------------------------------------------------------------ 催化室

    public static final DeferredHolder<RecipeType<?>, RecipeType<CatalystRoomRecipe>> CATALYST_ROOM_TYPE =
            registerType("catalyst_room");

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<CatalystRoomRecipe>>
            CATALYST_ROOM_SERIALIZER = RECIPE_SERIALIZERS.register("catalyst_room",
                    () -> new RecipeSerializer<CatalystRoomRecipe>() {
                        @Override
                        public MapCodec<CatalystRoomRecipe> codec() {
                            return CatalystRoomRecipe.CODEC;
                        }

                        @Override
                        public StreamCodec<RegistryFriendlyByteBuf, CatalystRoomRecipe> streamCodec() {
                            return CatalystRoomRecipe.STREAM_CODEC;
                        }
                    });

    // ------------------------------------------------------------ 离心降解室

    public static final DeferredHolder<RecipeType<?>, RecipeType<CentrifugalDegradationRecipe>>
            CENTRIFUGAL_DEGRADATION_TYPE = registerType("centrifugal_degradation");

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<CentrifugalDegradationRecipe>>
            CENTRIFUGAL_DEGRADATION_SERIALIZER = RECIPE_SERIALIZERS.register("centrifugal_degradation",
                    () -> new RecipeSerializer<CentrifugalDegradationRecipe>() {
                        @Override
                        public MapCodec<CentrifugalDegradationRecipe> codec() {
                            return CentrifugalDegradationRecipe.CODEC;
                        }

                        @Override
                        public StreamCodec<RegistryFriendlyByteBuf, CentrifugalDegradationRecipe> streamCodec() {
                            return CentrifugalDegradationRecipe.STREAM_CODEC;
                        }
                    });

    // ------------------------------------------------------------ 陨石繁育仓

    public static final DeferredHolder<RecipeType<?>, RecipeType<MeteorBreedingRecipe>> BREEDING_CHAMBER_TYPE =
            registerType("meteor_breeding_chamber");

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<MeteorBreedingRecipe>>
            BREEDING_CHAMBER_SERIALIZER = RECIPE_SERIALIZERS.register("meteor_breeding_chamber",
                    () -> new RecipeSerializer<MeteorBreedingRecipe>() {
                        @Override
                        public MapCodec<MeteorBreedingRecipe> codec() {
                            return MeteorBreedingRecipe.CODEC;
                        }

                        @Override
                        public StreamCodec<RegistryFriendlyByteBuf, MeteorBreedingRecipe> streamCodec() {
                            return MeteorBreedingRecipe.STREAM_CODEC;
                        }
                    });

    private EntropyRecipes() {
    }

    /** 模组构造期调用：把两个 DeferredRegister 挂到 mod 事件总线。 */
    public static void register(IEventBus modEventBus) {
        RECIPE_TYPES.register(modEventBus);
        RECIPE_SERIALIZERS.register(modEventBus);
    }

    private static <T extends Recipe<?>> DeferredHolder<RecipeType<?>, RecipeType<T>> registerType(String name) {
        return RECIPE_TYPES.register(name, () -> RecipeType.simple(EntropyTech.id(name)));
    }
}
