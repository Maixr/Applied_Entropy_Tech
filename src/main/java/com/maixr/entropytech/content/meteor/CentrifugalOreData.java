package com.maixr.entropytech.content.meteor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 离心降解室的「陨孕矿 → 粗矿」转化表 + 材质族 + 金属判定。
 *
 * <p>转化顺序（用户 2026-11 决定）：
 * <ol>
 *   <li>{@code c:raw_materials/<key>} 标签（原版与各模组添加的粗矿都走这条，例如 Mekanism 系）；</li>
 *   <li>{@code minecraft:raw_<key>} 直名；</li>
 *   <li>最后回退到「对应的块」：{@code c:storage_blocks/<key>} → {@code minecraft:<key>_block}（1 个）。</li>
 * </ol>
 * 三条都不命中 → 该种类<b>不转化</b>（机器待机、不消耗）。
 *
 * <p>金属判定：有锭（{@code c:ingots/<key>} 或 {@code minecraft:<key>_ingot"}）即为金属；
 * 它同时决定 PH 的推进方向（金属 k/=10、非金属 k*=10）。
 */
public final class CentrifugalOreData {

    /** 材质族：同族之间共享「同色系 +3/+3」奖励。未列出的 key 自成一族。 */
    private static final Map<String, List<String>> FAMILIES = new LinkedHashMap<>();

    static {
        FAMILIES.put("iron", List.of("iron", "nickel", "titanium", "tungsten", "aluminum", "lead"));
        FAMILIES.put("copper", List.of("copper", "tin", "zinc", "gold"));
        FAMILIES.put("precious", List.of("silver", "osmium", "naquadah", "draconium"));
        FAMILIES.put("gem", List.of("diamond", "emerald", "ruby", "amethyst", "quartz",
                "certus_quartz", "fluorite", "dyedreamquartz", "windrunner_crystal", "lapis_lazuli"));
        FAMILIES.put("radioactive", List.of("uranium"));
        FAMILIES.put("carbon", List.of("coal", "redstone", "glowstone", "netherite"));
    }

    /**
     * 特殊映射：这些 key 的「对应粗矿」不是单个物品，而是固定组合（用户 2026-11 指定）。
     * <p>数值只是<b>每次操作的主产物基线</b>，概率加成仍然生效并加在第一条上。
     * <p>目标 id 在整合包里不存在时会被跳过（例如测试环境只带 315 个 mod 的精简包）。
     */
    private static final Map<String, List<String[]>> SPECIAL = new LinkedHashMap<>();

    static {
        SPECIAL.put("glowstone", List.of(
                new String[] { "minecraft", "glowstone_dust", "9" },
                new String[] { "mekanism_utilities", "golden_redstone", "1" }));
        SPECIAL.put("dyedreamquartz", List.of(
                new String[] { "pasterdream", "dyedreamquartz", "5" },
                new String[] { "minecraft", "quartz", "1" }));
        SPECIAL.put("ruby", java.util.List.<String[]>of(
                new String[] { "anvilcraft", "ruby", "1" }));
        SPECIAL.put("windrunner_crystal", java.util.List.<String[]>of(
                new String[] { "pasterdream", "windrunner_crystal", "1" }));
    }

    private CentrifugalOreData() {
    }

    /** 从 {@code entropy_tech:meteor_<key>} 取出 {@code <key>}；不是陨孕矿则返回 null。 */
    public static String keyOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        return keyOf(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    public static String keyOf(ResourceLocation id) {
        if (id == null || !"entropy_tech".equals(id.getNamespace())) {
            return null;
        }
        String path = id.getPath();
        return path.startsWith("meteor_") ? path.substring("meteor_".length()) : null;
    }

    /** 该 key 是否可转化（能找到粗矿/块/特殊组合）。 */
    public static boolean isConvertible(String key) {
        return key != null && (resolve(key) != null || !specialOutputs(key).isEmpty());
    }

    /**
     * 特殊组合产出（每次操作的 主产物基线，第一条为「主产物」）。
     * <p>返回的是新构造的栈，调用方可以随意改数量；目标物品不存在时该条被跳过。
     */
    public static List<ItemStack> specialOutputs(String key) {
        List<ItemStack> out = new ArrayList<>();
        List<String[]> spec = SPECIAL.get(key);
        if (spec == null) {
            return out;
        }
        for (String[] entry : spec) {
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(entry[0], entry[1]));
            if (item == Items.AIR) {
                continue;
            }
            ItemStack stack = new ItemStack(item);
            stack.setCount(Integer.parseInt(entry[2]));
            out.add(stack);
        }
        return out;
    }

    /** 有锭 = 金属。 */
    public static boolean isMetal(String key) {
        if (key == null) {
            return false;
        }
        if (tagHasItems(TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "ingots/" + key)))) {
            return true;
        }
        Item ingot = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("minecraft", key + "_ingot"));
        return ingot != Items.AIR;
    }

    /** 转化目标（1 个的原型）；找不到返回 null。 */
    public static ItemStack resolve(String key) {
        if (key == null) {
            return null;
        }
        if (SPECIAL.containsKey(key)) {
            List<ItemStack> special = specialOutputs(key);
            return special.isEmpty() ? null : special.get(0).copy();
        }
        ItemStack raw = firstFromTag("raw_materials", key);
        if (raw != null) {
            return raw;
        }
        ItemStack direct = builtin("raw_" + key);
        if (direct != null) {
            return direct;
        }
        ItemStack block = firstFromTag("storage_blocks", key);
        if (block != null) {
            return block;
        }
        return builtin(key + "_block");
    }

    /** 同材质的其它可转化成员（不含自己）。 */
    public static List<String> familyOf(String key) {
        for (List<String> members : FAMILIES.values()) {
            if (members.contains(key)) {
                return members;
            }
        }
        return List.of(key);
    }

    /** 同族里随机挑一个「能转化且不是自己」的 key；没有就返回 null。 */
    public static String randomFamilyTarget(String key, net.minecraft.util.RandomSource random) {
        List<String> candidates = new ArrayList<>();
        for (String member : familyOf(key)) {
            if (!member.equals(key) && isConvertible(member)) {
                candidates.add(member);
            }
        }
        if (candidates.isEmpty()) {
            return null;
        }
        return candidates.get(random.nextInt(candidates.size()));
    }

    private static boolean tagHasItems(TagKey<Item> tag) {
        var items = BuiltInRegistries.ITEM.getTag(tag);
        return items.isPresent() && items.get().size() > 0;
    }

    private static ItemStack firstFromTag(String tagPrefix, String key) {
        TagKey<Item> tag = TagKey.create(Registries.ITEM,
                ResourceLocation.fromNamespaceAndPath("c", tagPrefix + "/" + key));
        var items = BuiltInRegistries.ITEM.getTag(tag);
        if (items.isEmpty() || items.get().size() == 0) {
            return null;
        }
        return new ItemStack(items.get().get(0).value());
    }

    private static ItemStack builtin(String path) {
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("minecraft", path));
        return item == Items.AIR ? null : new ItemStack(item);
    }

    /** 里氏日志用：当前全部可转化的 key。 */
    public static List<String> allKeys() {
        List<String> keys = new ArrayList<>();
        for (List<String> members : FAMILIES.values()) {
            for (String member : members) {
                if (!keys.contains(member)) {
                    keys.add(member);
                }
            }
        }
        return keys;
    }
}