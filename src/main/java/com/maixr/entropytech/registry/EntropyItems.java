package com.maixr.entropytech.registry;

import java.util.function.Function;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.items.EntropyCalcTablet;
import com.maixr.entropytech.content.items.EntropyProcessor;

import appeng.core.definitions.ItemDefinition;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item.Properties;
import net.neoforged.bus.api.IEventBus;
import net.pedroksl.ae2addonlib.registry.ItemRegistry;

/**
 * 物品注册骨架 —— <b>items-dev 只写这个文件</b>。
 *
 * <p>继承 AE2AddonLib 的 {@link ItemRegistry}（它的 {@code item(...)} 等工厂方法是
 * {@code protected}，库的设计就是让你继承使用）。它负责 AE2 的
 * {@link ItemDefinition} 包装，并且本模组的创造模式标签页（{@link EntropyCreativeTab}）
 * 会自动收集这里注册的每一项，无需手工 {@code output.accept}。
 *
 * <p>用法：
 * <pre>
 * public static final ItemDefinition&lt;EntropyCalcTablet&gt; ENTROPY_CALC_TABLET =
 *         item("Entropy Calculation Tablet", "entropy_calc_tablet",
 *              p -&gt; new EntropyCalcTablet(p));
 * </pre>
 * 语言键固定为 {@code item.entropy_tech.<id>}（见 assets/entropy_tech/lang/*.json）。
 *
 * <p><b>先决条件</b>：本单例必须在 {@link EntropyBlocks} 注册方块之前初始化
 * （方块物品登记在 ItemRegistry 的 DeferredRegister 上）。{@link EntropyTech}
 * 的主构造里已经保证了顺序，<b>不要改动那个顺序</b>。
 */
public final class EntropyItems extends ItemRegistry {

    public static final EntropyItems INSTANCE = new EntropyItems();

    // =====================================================================
    //  陨算盘（触发「烈焰人燃烧室 → 烈焰人自习室」的转化工具）
    // =====================================================================
    public static final ItemDefinition<Item> METEOR_ABACUS =
            item("Meteor Abacus", "meteor_abacus", Item::new);

    // =====================================================================
    //  陨孕矿系列（29 种，物品形态；后续由特殊机器产出）
    // =====================================================================
    public static final ItemDefinition<Item> METEOR_IRON =
            item("Meteor Iron", "meteor_iron", Item::new);
    public static final ItemDefinition<Item> METEOR_COPPER =
            item("Meteor Copper", "meteor_copper", Item::new);
    public static final ItemDefinition<Item> METEOR_TIN =
            item("Meteor Tin", "meteor_tin", Item::new);
    public static final ItemDefinition<Item> METEOR_LEAD =
            item("Meteor Lead", "meteor_lead", Item::new);
    public static final ItemDefinition<Item> METEOR_SILVER =
            item("Meteor Silver", "meteor_silver", Item::new);
    public static final ItemDefinition<Item> METEOR_NICKEL =
            item("Meteor Nickel", "meteor_nickel", Item::new);
    public static final ItemDefinition<Item> METEOR_ZINC =
            item("Meteor Zinc", "meteor_zinc", Item::new);
    public static final ItemDefinition<Item> METEOR_ALUMINUM =
            item("Meteor Aluminum", "meteor_aluminum", Item::new);
    public static final ItemDefinition<Item> METEOR_OSMIUM =
            item("Meteor Osmium", "meteor_osmium", Item::new);
    public static final ItemDefinition<Item> METEOR_TITANIUM =
            item("Meteor Titanium", "meteor_titanium", Item::new);
    public static final ItemDefinition<Item> METEOR_TUNGSTEN =
            item("Meteor Tungsten", "meteor_tungsten", Item::new);
    public static final ItemDefinition<Item> METEOR_URANIUM =
            item("Meteor Uranium", "meteor_uranium", Item::new);
    public static final ItemDefinition<Item> METEOR_NAQUADAH =
            item("Meteor Naquadah", "meteor_naquadah", Item::new);
    public static final ItemDefinition<Item> METEOR_DRACONIUM =
            item("Meteor Draconium", "meteor_draconium", Item::new);
    public static final ItemDefinition<Item> METEOR_GOLD =
            item("Meteor Gold", "meteor_gold", Item::new);
    public static final ItemDefinition<Item> METEOR_COAL =
            item("Meteor Coal", "meteor_coal", Item::new);
    public static final ItemDefinition<Item> METEOR_REDSTONE =
            item("Meteor Redstone", "meteor_redstone", Item::new);
    public static final ItemDefinition<Item> METEOR_LAPIS_LAZULI =
            item("Meteor Lapis Lazuli", "meteor_lapis_lazuli", Item::new);
    public static final ItemDefinition<Item> METEOR_AMETHYST =
            item("Meteor Amethyst", "meteor_amethyst", Item::new);
    public static final ItemDefinition<Item> METEOR_RUBY =
            item("Meteor Ruby", "meteor_ruby", Item::new);
    public static final ItemDefinition<Item> METEOR_FLUORITE =
            item("Meteor Fluorite", "meteor_fluorite", Item::new);
    public static final ItemDefinition<Item> METEOR_CERTUS_QUARTZ =
            item("Meteor Certus Quartz", "meteor_certus_quartz", Item::new);
    public static final ItemDefinition<Item> METEOR_DYEDREAMQUARTZ =
            item("Meteor Dyedream Quartz", "meteor_dyedreamquartz", Item::new);
    public static final ItemDefinition<Item> METEOR_GLOWSTONE =
            item("Gestating Glowstone", "meteor_glowstone", Item::new);

    public static final ItemDefinition<Item> METEOR_DIAMOND =
            item("Meteor Diamond", "meteor_diamond", Item::new);
    public static final ItemDefinition<Item> METEOR_EMERALD =
            item("Meteor Emerald", "meteor_emerald", Item::new);
    public static final ItemDefinition<Item> METEOR_QUARTZ =
            item("Meteor Quartz", "meteor_quartz", Item::new);
    public static final ItemDefinition<Item> METEOR_NETHERITE =
            item("Meteor Netherite", "meteor_netherite", Item::new);
    public static final ItemDefinition<Item> METEOR_WINDRUNNER_CRYSTAL =
            item("Meteor Windrunner Crystal", "meteor_windrunner_crystal", Item::new);

    /** 恒熵元件外壳：与恒熵存储组件合成恒熵存储元件。 */
    public static final ItemDefinition<Item> ENTROPY_STORAGE_HOUSING =
            item("Entropy Storage Housing", "entropy_storage_housing", Item::new);

    /** 逆奇点：由奇点块在熵变反应室「熵减」获得。 */
    public static final ItemDefinition<Item> NEGI_SINGULARITY =
            item("Negentropy Singularity", "negi_singularity", Item::new);

    // =====================================================================
    //  恒熵存储组件 1k / 4k / 16k / 64k / 256k
    //  只是命名 —— 底层就是 AE2 的 BasicStorageCell，键类型换成熵。
    // =====================================================================

    // ---- 存储组件（合成材料，无功能）----

    public static final ItemDefinition<Item> ENTROPY_COMPONENT_1K =
            item("1k Entropy Storage Component", "entropy_storage_component_1k", Item::new);

    public static final ItemDefinition<Item> ENTROPY_COMPONENT_4K =
            item("4k Entropy Storage Component", "entropy_storage_component_4k", Item::new);

    public static final ItemDefinition<Item> ENTROPY_COMPONENT_16K =
            item("16k Entropy Storage Component", "entropy_storage_component_16k", Item::new);

    public static final ItemDefinition<Item> ENTROPY_COMPONENT_64K =
            item("64k Entropy Storage Component", "entropy_storage_component_64k", Item::new);

    public static final ItemDefinition<Item> ENTROPY_COMPONENT_256K =
            item("256k Entropy Storage Component", "entropy_storage_component_256k", Item::new);


    // =====================================================================
    //  内容 ①②（items-dev）—— 原始人列计算版 / 原始人列处理器
    // =====================================================================

    /**
     * 原始人列计算版：<b>一次性材料，没有耐久</b>。
     *
     * <p>刻意【不】调用 {@code durability(...)}：不写入 {@code DataComponents.MAX_DAMAGE}，
     * 因此 {@code isDamageableItem()} 恒 false、{@code getMaxDamage()} 恒 0。
     * 用法与 Create 的玫瑰石英一致——打磨时整个消耗掉 1 个。
     */
    public static final ItemDefinition<EntropyCalcTablet> ENTROPY_CALC_TABLET = item(
            "Entropy Calculation Tablet", "entropy_calc_tablet",
            p -> new EntropyCalcTablet(p));

    /**
     * 原始人列处理器：由计算版经 Create 原生砂纸打磨得到，1:1。
     * 配方是 {@code create:sandpaper_polishing}
     * （{@code data/entropy_tech/recipe/sandpaper_polishing/entropy_processor.json}），
     * 本模组不写任何自写打磨逻辑。
     */
    public static final ItemDefinition<EntropyProcessor> ENTROPY_PROCESSOR = item(
            "Entropy Processor", "entropy_processor",
            p -> new EntropyProcessor(p));

    // =====================================================================
    //  陨矿家族（meteor-dev）—— 陨矿杂质及其全部衍生陨石
    // =====================================================================

    /**
     * 陨矿家族总表：每行 {@code {注册名, 英文名, 中文名}}。
     *
     * <p>整族共用同一张「陨石粉」材质（{@code tools/gen_meteor_textures.mjs} 生成），
     * 全部是普通物品、堆叠 64、无特殊行为，所以用表驱动注册，
     * 避免 28 个几乎一样的手写字段出错。
     *
     * <p><b>顺序有意义</b>：{@link #METEOR_ITEMS} 的顺序与这里一一对应，
     * 创造模式标签页与测试都依赖它。新增成员请<b>追加在末尾</b>。
     */
    private static final String[][] METEOR_FAMILY = {
            { "yunkuang_zazhi", "Meteorite Impurity", "陨矿杂质" },
            { "compressed_yunkuang_1x", "Compressed Meteorite Impurity ×1", "压缩陨矿 ×1" },
            { "compressed_yunkuang_2x", "Compressed Meteorite Impurity ×2", "压缩陨矿 ×2" },
            { "compressed_yunkuang_3x", "Compressed Meteorite Impurity ×3", "压缩陨矿 ×3" },
            { "compressed_yunkuang_4x", "Compressed Meteorite Impurity ×4", "压缩陨矿 ×4" },
            { "compressed_yunkuang_5x", "Compressed Meteorite Impurity ×5", "压缩陨矿 ×5" },
            { "compressed_yunkuang_6x", "Compressed Meteorite Impurity ×6", "压缩陨矿 ×6" },
            { "compressed_yunkuang_7x", "Compressed Meteorite Impurity ×7", "压缩陨矿 ×7" },
            { "compressed_yunkuang_8x", "Compressed Meteorite Impurity ×8", "压缩陨矿 ×8" },
            { "compressed_yunkuang_9x", "Compressed Meteorite Impurity ×9", "压缩陨矿 ×9" },
            { "pure_yunkuang", "Pure Meteorite", "陨矿纯质" },
            { "pure_yunkuang_1x", "Compressed Pure Meteorite ×1", "压缩陨矿纯质 ×1" },
            { "pure_yunkuang_2x", "Compressed Pure Meteorite ×2", "压缩陨矿纯质 ×2" },
            { "pure_yunkuang_3x", "Compressed Pure Meteorite ×3", "压缩陨矿纯质 ×3" },
            { "pure_yunkuang_4x", "Compressed Pure Meteorite ×4", "压缩陨矿纯质 ×4" },
            { "pure_yunkuang_5x", "Compressed Pure Meteorite ×5", "压缩陨矿纯质 ×5" },
            // pure_yunkuang_6x 不在这里：它被做成了方块（YunkuangClusterBlock），
        // 由 EntropyBlocks.PURE_YUNKUANG_6X 自动生成的方块物品占用同一个注册名。
        // 原因见 EntropyBlocks 里那段注释（AE2 熵变配方的输入只能是方块）。
            { "pure_yunkuang_7x", "Compressed Pure Meteorite ×7", "压缩陨矿纯质 ×7" },
            { "pure_yunkuang_8x", "Compressed Pure Meteorite ×8", "压缩陨矿纯质 ×8" },
            { "pure_yunkuang_9x", "Compressed Pure Meteorite ×9", "压缩陨矿纯质 ×9" },
            { "dyedream_yunkuang", "Dyedream Meteorite", "染梦陨" },
            { "chrono_yunkuang", "Chrono Meteorite", "春秋陨" },
            { "negentropy_yunkuang", "Negentropic Meteorite", "逆熵陨" },
            { "overload_yunkuang", "Overloaded Meteorite", "过载陨" },
            { "living_yunkuang", "Living Meteorite", "活性陨" },
            { "collapse_yunkuang", "Collapsed Meteorite", "坍缩陨" },
            { "primordial_yunkuang", "Primordial Meteorite", "鸿蒙陨" },
            { "finale_yunkuang", "Finale Meteorite", "终焉陨" },
    };

    /**
     * 「维度钥匙」成员 —— 手持右键 {@code ae2:sky_stone_block} 传送到目标维度。
     *
     * <p>键是注册名，值是目的地。没列在这里的陨矿家族成员就是普通物品。
     * <p>注意：本表必须在 {@link #METEOR_ITEMS} 之前初始化（静态字段按声明顺序执行）。
     */
    private static final java.util.Map<String, com.maixr.entropytech.content.items.MeteorShardItem.Destination> METEOR_SHARDS =
            java.util.Map.of(
                    "dyedream_yunkuang", com.maixr.entropytech.content.items.MeteorShardItem.Destination.DYEDREAM,
                    "primordial_yunkuang", com.maixr.entropytech.content.items.MeteorShardItem.Destination.METEORITE_CLUSTER,
                    "finale_yunkuang", com.maixr.entropytech.content.items.MeteorShardItem.Destination.END,
                    "collapse_yunkuang", com.maixr.entropytech.content.items.MeteorShardItem.Destination.COLLAPSE_FLAT,
                    "chrono_yunkuang", com.maixr.entropytech.content.items.MeteorShardItem.Destination.HOME);

    /** 取某个陨矿家族成员的「维度钥匙」目的地；不是钥匙则返回 null（测试用）。 */
    public static com.maixr.entropytech.content.items.MeteorShardItem.Destination shardDestinationOf(String id) {
        return METEOR_SHARDS.get(id);
    }

    /**
     * 每个陨矿成员的 tooltip 小文案（一行）。
     *
     * <p>定位：<b>只写气氛，不写配方</b> —— 配方说明放 JEI 的介绍页。
     * <p>压缩系列 1x~9x 每一级都单独写，不用「压了 N 次」这种模板糊过去。
     */
    private static final java.util.Map<String, String> METEOR_LORE = java.util.Map.ofEntries(
            // ---- 基础 ----
            java.util.Map.entry("yunkuang_zazhi", "从天上掉下来的碎屑，带着一点金属的腥气。"),
            java.util.Map.entry("pure_yunkuang", "洗去杂质之后，它安静得像一块普通石头。"),

            // ---- 压缩杂质 1x~9x ----
            java.util.Map.entry("compressed_yunkuang_1x", "压了一次，碎石终于肯挤在一起。"),
            java.util.Map.entry("compressed_yunkuang_2x", "重压之下，棱角开始互相咬合。"),
            java.util.Map.entry("compressed_yunkuang_3x", "已经看不出它原本是散的。"),
            java.util.Map.entry("compressed_yunkuang_4x", "指腹按上去，能感觉到里面在较劲。"),
            java.util.Map.entry("compressed_yunkuang_5x", "比同体积的铁还压手。"),
            java.util.Map.entry("compressed_yunkuang_6x", "边缘渗出一点不属于石头的凉。"),
            java.util.Map.entry("compressed_yunkuang_7x", "内部传来极轻微的、持续的震颤。"),
            java.util.Map.entry("compressed_yunkuang_8x", "再压下去，就快不属于矿石了。"),
            java.util.Map.entry("compressed_yunkuang_9x", "九次之后，它安静得不像人间的东西。"),

            // ---- 压缩纯质 1x~9x ----
            java.util.Map.entry("pure_yunkuang_1x", "洗净的陨矿压成一整块，表面泛着淡光。"),
            java.util.Map.entry("pure_yunkuang_2x", "纯质再压一次，光变得更沉。"),
            java.util.Map.entry("pure_yunkuang_3x", "像一块被磨平的月相。"),
            java.util.Map.entry("pure_yunkuang_4x", "贴在手心，凉意慢慢往里渗。"),
            java.util.Map.entry("pure_yunkuang_5x", "对着光看，里面一丝杂质也无。"),
            java.util.Map.entry("pure_yunkuang_6x", "越纯越重，重得不太讲道理。"),
            java.util.Map.entry("pure_yunkuang_7x", "它开始对附近的光有一点回应。"),
            java.util.Map.entry("pure_yunkuang_8x", "纯到最后，连温度都懒得变。"),
            java.util.Map.entry("pure_yunkuang_9x", "九压纯质，一滴多余的东西都没有。"),

            // ---- 特殊陨 ----
            java.util.Map.entry("dyedream_yunkuang", "梦里见过的那块石头。"),
            java.util.Map.entry("chrono_yunkuang", "落魄谷中寒风吹。"),
            java.util.Map.entry("negentropy_yunkuang", "它在把周围的热一点点偷走。"),
            java.util.Map.entry("overload_yunkuang", "我见证了 9.2E 道极高压闪电。"),
            java.util.Map.entry("living_yunkuang", "它似乎会看着你。"),
            java.util.Map.entry("collapse_yunkuang", "被压成了一片，厚度只剩下一个念头。"),
            java.util.Map.entry("primordial_yunkuang", "比这个世界还早一点存在的东西。"),
            java.util.Map.entry("finale_yunkuang", "万古的尽头，只余一声轻响。"));

    // =====================================================================
    //  熵（entropy channel）—— 恒熵元件（1k / 4k / 16k / 64k / 256k）
    // =====================================================================

    /**
     * 恒熵元件的五个档位：{@code {注册名后缀, 英文名, AE2 存储档位}}。
     *
     * <p>贴图直接引用 AE2 原版的存储元件贴图（{@code ae2:item/item_storage_cell_<档位>}），
     * 不再复制一份 PNG —— 模型里写父级贴图即可。
     */
    private static final Object[][] ENTROPY_CELL_TIERS = {
            { "1k", "Entropy Storage Cell (1k)", appeng.items.storage.StorageTier.SIZE_1K },
            { "4k", "Entropy Storage Cell (4k)", appeng.items.storage.StorageTier.SIZE_4K },
            { "16k", "Entropy Storage Cell (16k)", appeng.items.storage.StorageTier.SIZE_16K },
            { "64k", "Entropy Storage Cell (64k)", appeng.items.storage.StorageTier.SIZE_64K },
            { "256k", "Entropy Storage Cell (256k)", appeng.items.storage.StorageTier.SIZE_256K },
    };

    /** 恒熵元件全部档位，顺序 1k → 256k。 */
    public static final java.util.List<ItemDefinition<com.maixr.entropytech.content.entropy.EntropyStorageCell>>
            ENTROPY_STORAGE_CELLS = registerEntropyCells();

    private static java.util.List<ItemDefinition<com.maixr.entropytech.content.entropy.EntropyStorageCell>>
            registerEntropyCells() {
        java.util.List<ItemDefinition<com.maixr.entropytech.content.entropy.EntropyStorageCell>> out =
                new java.util.ArrayList<>(ENTROPY_CELL_TIERS.length);
        for (Object[] row : ENTROPY_CELL_TIERS) {
            String suffix = (String) row[0];
            String english = (String) row[1];
            appeng.items.storage.StorageTier tier = (appeng.items.storage.StorageTier) row[2];
            out.add(item(english, "entropy_storage_cell_" + suffix,
                    p -> new com.maixr.entropytech.content.entropy.EntropyStorageCell(p, tier)));
        }
        return java.util.List.copyOf(out);
    }

    /** 取指定档位的恒熵元件（0 = 1k，4 = 256k）；测试与 JEI 用。 */
    public static ItemDefinition<com.maixr.entropytech.content.entropy.EntropyStorageCell> entropyStorageCell(int index) {
        return ENTROPY_STORAGE_CELLS.get(index);
    }

    /** 兜底：表里没写到的（理论上不会有）也给一句，避免 tooltip 空缺。 */
    private static String loreLine(String id) {
        return METEOR_LORE.getOrDefault(id, "一块不属于这里的石头。");
    }

    /**
     * 陨矿家族的全部物品（顺序同 {@link #METEOR_FAMILY}）。
     *
     * <p><b>注意初始化顺序</b>：本字段的初始化会调用 {@link #registerMeteorFamily()}，
     * 而那个方法要读 {@link #METEOR_SHARDS} / {@link #METEOR_LORE}。
     * Java 的静态字段按声明顺序初始化 —— 那两张表必须声明在本字段<b>之前</b>，
     * 否则方法里读到的还是 null（实测会把启动直接搞崩）。
     */
    public static final java.util.List<ItemDefinition<Item>> METEOR_ITEMS = registerMeteorFamily();

    /** 按注册名取陨矿成员（不含命名空间）；不存在返回 null。测试与 JEI 都用它。 */
    public static ItemDefinition<Item> meteor(String id) {
        for (ItemDefinition<Item> def : METEOR_ITEMS) {
            var key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(def.get());
            if (key != null && key.getPath().equals(id) && key.getNamespace().equals(EntropyTech.MOD_ID)) {
                return def;
            }
        }
        return null;
    }

    private static java.util.List<ItemDefinition<Item>> registerMeteorFamily() {
        java.util.List<ItemDefinition<Item>> out = new java.util.ArrayList<>(METEOR_FAMILY.length);
        for (String[] row : METEOR_FAMILY) {
            var shard = METEOR_SHARDS.get(row[0]);
            String line = loreLine(row[0]);
            String[] lore = line == null ? null : new String[] { line };
            if (shard != null) {
                // 维度钥匙：右键陨石方块传送（见 MeteorShardItem）
                out.add(item(row[1], row[0], p -> new com.maixr.entropytech.content.items.MeteorShardItem(
                        lore == null ? p : withLore(p, lore), shard)));
            } else if ("living_yunkuang".equals(row[0])) {
                // 活性陨：在物品栏里会说话（见 LivingYunkuangItem）
                out.add(item(row[1], row[0], p -> new com.maixr.entropytech.content.items.LivingYunkuangItem(
                        lore == null ? p : withLore(p, lore))));
            } else {
                out.add(item(row[1], row[0], lore == null
                        ? Item::new
                        : p -> new Item(withLore(p, lore))));
            }
        }
        return java.util.List.copyOf(out);
    }

    /** 给物品挂上 lore（tooltip 里那一行小文案）。 */
    private static Item.Properties withLore(Item.Properties properties, String[] lines) {
        java.util.List<net.minecraft.network.chat.Component> components = new java.util.ArrayList<>(lines.length);
        for (String line : lines) {
            components.add(net.minecraft.network.chat.Component.literal(line)
                    .withStyle(net.minecraft.ChatFormatting.GRAY));
        }
        return properties.component(net.minecraft.core.component.DataComponents.LORE,
                new net.minecraft.world.item.component.ItemLore(components));
    }

    private EntropyItems() {
        super(EntropyTech.MOD_ID);
    }

    /** 注册一个物品；注册名 = <b>modId 由本类自动补齐</b>。 */
    protected static <T extends Item> ItemDefinition<T> item(String englishName, String id,
            Function<Properties, T> factory) {
        return ItemRegistry.item(EntropyTech.MOD_ID, englishName, id, factory);
    }

    /** 注册一个 AE2 部件（Part）物品；需要时由内容模块使用。 */
    protected static <T extends appeng.api.parts.IPart> ItemDefinition<appeng.items.parts.PartItem<T>> part(
            String englishName, String id, Class<T> partClass,
            Function<appeng.api.parts.IPartItem<T>, T> factory) {
        return ItemRegistry.part(EntropyTech.MOD_ID, englishName, id, partClass, factory);
    }

    @Override
    public void register(IEventBus modEventBus) {
        super.register(modEventBus);
    }

}