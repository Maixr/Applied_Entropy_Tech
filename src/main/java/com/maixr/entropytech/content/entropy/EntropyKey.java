package com.maixr.entropytech.content.entropy;

import java.util.List;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * ME 网络里的一份「熵」。
 *
 * <p>注意：{@code AEKey} 只描述<b>是什么</b>，不携带数量 —— 数量在 AE2 的
 * {@code GenericStack} 里。所以这里每个变体只有一个实例（见 {@link EntropyKeys}）。
 *
 * <p>实现要点（签名来自 AE2 19.2.18 的 {@code AEKey} 抽象面）：
 * <ul>
 *   <li>{@code toTag / loadKeyFromTag}：存档序列化，用 {@code {"v": "entropy_tech:xxx"}}</li>
 *   <li>{@code writeToPacket / readFromPacket}：网络同步，只写一个 ResourceLocation</li>
 *   <li>{@code hasComponents()} 恒 false —— 熵没有 NBT 部件，同 id 即同物</li>
 *   <li>{@code dropSecondary()} 恒 null —— 熵没有「副产物」概念</li>
 * </ul>
 */
public final class EntropyKey extends AEKey {

    /** 存档 / 数据包共用的字段名。 */
    public static final String TAG_VARIANT = "v";

    public static final MapCodec<EntropyKey> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance
            .group(ResourceLocation.CODEC.fieldOf(TAG_VARIANT).forGetter(EntropyKey::getId))
            .apply(instance, EntropyKeys::byId));

    private final EntropyVariant variant;
    private final ResourceLocation id;

    EntropyKey(EntropyVariant variant) {
        this.variant = variant;
        this.id = variant.keyId();
    }

    public EntropyVariant variant() {
        return variant;
    }

    @Override
    public AEKeyType getType() {
        return EntropyKeyType.INSTANCE;
    }

    @Override
    public ResourceLocation getId() {
        return id;
    }

    /** 用于分组/排序的「主键」：直接用变体 id。 */
    @Override
    public Object getPrimaryKey() {
        return id;
    }

    @Override
    public AEKey dropSecondary() {
        return null;
    }

    @Override
    public boolean hasComponents() {
        return false;
    }

    @Override
    public CompoundTag toTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putString(TAG_VARIANT, id.toString());
        return tag;
    }

    @Override
    public void writeToPacket(RegistryFriendlyByteBuf buf) {
        buf.writeResourceLocation(id);
    }

    @Override
    protected Component computeDisplayName() {
        return variant.displayName();
    }

    /** 熵不是实体物品，破坏 ME 存储时没有「掉落物」可丢。 */
    @Override
    public void addDrops(long amount, List<ItemStack> drops, Level level, BlockPos pos) {
        // 不产生掉落物
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof EntropyKey other && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return "EntropyKey{" + id + "}";
    }
}
