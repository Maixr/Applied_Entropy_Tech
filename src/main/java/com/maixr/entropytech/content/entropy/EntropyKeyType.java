package com.maixr.entropytech.content.entropy;

import java.util.stream.Stream;

import com.maixr.entropytech.EntropyTech;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.AEKeyTypes;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;

/**
 * 「熵」这个存储类型本体 —— 和 AE2 自带的 {@code ae2:i}（物品）、{@code ae2:f}（流体）并列。
 *
 * <p><b>注册方式</b>：AE2 的类型不是 NeoForge 的 DeferredRegister，
 * 而是 {@code AEKeyTypes.register(AEKeyType)}（内部写进 AE2 自己的
 * {@code Registry<AEKeyType>}）。必须在 mod 构造期调用一次，见 {@link #register()}。
 *
 * <p>数值设定（按需求）：
 * <ul>
 *   <li>{@code getUnitSymbol() = "S"}，显示名「熵」</li>
 *   <li>{@code getAmountPerByte() = 8} —— 1 字节存 8 熵</li>
 *   <li>{@code getAmountPerOperation() = 1} —— 一次 IO 操作按 1 熵算</li>
 * </ul>
 */
public final class EntropyKeyType extends AEKeyType {

    public static final ResourceLocation ID = EntropyTech.id("entropy");

    /** 单例：AE2 的所有类型都是单例，按 {@link #ID} 在注册表里反查。 */
    public static final EntropyKeyType INSTANCE = new EntropyKeyType();

    private EntropyKeyType() {
        super(ID, EntropyKey.class,
                Component.translatableWithFallback("entropy_tech.key_type.entropy", "Entropy"));
    }

    /**
     * 把「熵」类型注册进 AE2。
     *
     * <p>必须在任何物品/方块使用它之前调用（{@code EntropyTech} 构造里的第一行），
     * 否则 AE2 反序列化时找不到类型。
     */
    public static void register() {
        AEKeyTypes.register(INSTANCE);
    }

    @Override
    public MapCodec<? extends AEKey> codec() {
        return EntropyKey.MAP_CODEC;
    }

    @Override
    public int getAmountPerOperation() {
        return 1;
    }

    @Override
    public int getAmountPerByte() {
        return 8;
    }

    @Override
    public int getAmountPerUnit() {
        return 1;
    }

    @Override
    public String getUnitSymbol() {
        return "S";
    }

    @Override
    public AEKey readFromPacket(RegistryFriendlyByteBuf buf) {
        ResourceLocation id = buf.readResourceLocation();
        return EntropyKeys.byId(id);
    }

    @Override
    public AEKey loadKeyFromTag(HolderLookup.Provider registries, CompoundTag tag) {
        ResourceLocation id = ResourceLocation.tryParse(tag.getString(EntropyKey.TAG_VARIANT));
        if (id == null || !EntropyKeys.exists(id)) {
            return null;
        }
        return EntropyKeys.byId(id);
    }

    /** 熵暂时不接入物品标签系统。 */
    @Override
    public Stream<TagKey<?>> getTagNames() {
        return Stream.empty();
    }
}
