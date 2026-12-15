package com.maixr.entropytech.content.recipe;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 离心降解配方里的「一个候选产出」：{@code item} 或 {@code tag} 二选一，加一个数量。
 *
 * <h2>为什么不用 {@code Ingredient}</h2>
 * {@code Ingredient} 在<b>加载期</b>就按注册表校验物品 id，写了一个整合包里不存在的物品
 * （例如「有 mekanism_utilities 才有荧石金粉」的特殊组合）会让<b>整条配方加载失败</b>。
 * 0.16.9 的 {@code CentrifugalOreData} 是<b>运行时</b>解析、缺物品就跳过，
 * 所以这里用「资源位置 + 运行时解析」保持同样的宽容度：
 * <pre>
 *   {"item":   "minecraft:glowstone_dust", "count": 9}
 *   {"tag_id": "c:raw_materials/iron",     "count": 3}
 *   {"item":   "mekanism_utilities:golden_redstone", "count": 1, "bonus": true}
 * </pre>
 * 物品不存在 → 该候选被跳过（不报错、不影响其它候选）。
 *
 * <h2>⚠ 为什么标签字段叫 {@code tag_id} 而不是 {@code tag}</h2>
 * 整合包里常见的「统一器」（如 Almost Unified）会<b>递归扫描配方 JSON</b>，
 * 把所有长得像 {@code Ingredient} 的 {@code {"tag": "..."}} 改写成某一个"官方"物品
 * （实测：{@code c:raw_materials/zinc} 有两个成员 anvilcraft / create，被改写成了 create 那个）。
 * 那样一来「取标签里第一个物品」的旧语义就被整合包悄悄改掉了 —— 而这台机器的产物应该是
 * <b>标签里第一个物品</b>（与 0.16.9 {@code CentrifugalOreData.firstFromTag} 一致）。
 * 换一个字段名后统一器认不出来，标签仍然在运行时解析，行为与旧版逐位一致。
 *
 * @param item  物品 id（可空，与 {@code tag} 二选一）
 * @param tag   物品标签（可空；命中取标签里<b>第一个</b>物品，与 0.16.9 的取法一致）
 * @param count 命中后的数量（主产物基线）
 * @param bonus 是否「主产物之外的固定组合」（见 {@link CentrifugalDegradationRecipe#resolveOutputs()}）
 */
public record OreCandidate(Optional<ResourceLocation> item, Optional<TagKey<Item>> tag, int count, boolean bonus) {

    public static final Codec<OreCandidate> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            ResourceLocation.CODEC.optionalFieldOf("item").forGetter(OreCandidate::item),
            // 字段名故意用 tag_id：见类注释（避免整合包统一器把标签改写成固定物品）
            TagKey.codec(Registries.ITEM).optionalFieldOf("tag_id").forGetter(OreCandidate::tag),
            Codec.intRange(1, 1024).optionalFieldOf("count", 1).forGetter(OreCandidate::count),
            Codec.BOOL.optionalFieldOf("bonus", false).forGetter(OreCandidate::bonus))
            .apply(inst, OreCandidate::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, OreCandidate> STREAM_CODEC = StreamCodec.of(
            (buf, candidate) -> {
                buf.writeBoolean(candidate.item().isPresent());
                if (candidate.item().isPresent()) {
                    ResourceLocation.STREAM_CODEC.encode(buf, candidate.item().get());
                }
                buf.writeBoolean(candidate.tag().isPresent());
                if (candidate.tag().isPresent()) {
                    ResourceLocation.STREAM_CODEC.encode(buf, candidate.tag().get().location());
                }
                buf.writeVarInt(candidate.count());
                buf.writeBoolean(candidate.bonus());
            },
            buf -> {
                Optional<ResourceLocation> item = buf.readBoolean()
                        ? Optional.of(ResourceLocation.STREAM_CODEC.decode(buf))
                        : Optional.empty();
                Optional<TagKey<Item>> tag = buf.readBoolean()
                        ? Optional.of(TagKey.create(Registries.ITEM, ResourceLocation.STREAM_CODEC.decode(buf)))
                        : Optional.empty();
                return new OreCandidate(item, tag, buf.readVarInt(), buf.readBoolean());
            });

    /** 便捷构造：按物品 id。 */
    public static OreCandidate ofItem(String itemId, int count, boolean bonus) {
        return new OreCandidate(Optional.of(ResourceLocation.parse(itemId)), Optional.empty(), count, bonus);
    }

    /** 便捷构造：按标签。 */
    public static OreCandidate ofTag(String tagId, int count, boolean bonus) {
        return new OreCandidate(Optional.empty(),
                Optional.of(TagKey.create(Registries.ITEM, ResourceLocation.parse(tagId))), count, bonus);
    }

    /**
     * 运行时解析成实际的栈；解析不出来（物品不存在 / 标签为空）返回 {@link ItemStack#EMPTY}。
     *
     * <p>标签取<b>第一个</b>物品 —— 与 0.16.9 {@code CentrifugalOreData.firstFromTag(...)} 一致。
     */
    public ItemStack resolve() {
        if (tag.isPresent()) {
            var items = BuiltInRegistries.ITEM.getTag(tag.get());
            if (items.isEmpty() || items.get().size() == 0) {
                return ItemStack.EMPTY;
            }
            ItemStack stack = new ItemStack(items.get().get(0).value());
            stack.setCount(count);
            return stack;
        }
        if (item.isPresent()) {
            Item found = BuiltInRegistries.ITEM.get(item.get());
            if (found == Items.AIR) {
                return ItemStack.EMPTY;
            }
            ItemStack stack = new ItemStack(found);
            stack.setCount(count);
            return stack;
        }
        return ItemStack.EMPTY;
    }
}
