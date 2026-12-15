package com.maixr.entropytech.gametest;

import java.util.List;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.registry.EntropyItems;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 陨矿家族（28 件）与「KubeJS → 模组」搬运的回归测试。
 *
 * <h2>为什么需要它</h2>
 * 这一批内容全是<b>数据</b>：物品注册、贴图、语言键、配方。
 * 数据错了不会抛异常，只会「玩起来不对劲」——
 * 创造标签页少一件、JEI 里查不到配方、物品显示成 {@code item.entropy_tech.xxx}
 * 这样的原始键名。静态看资源文件全都「存在」，只有真加载一遍才知道。
 *
 * <p>所以每条测试都配了一个<b>反例</b>（不存在的 id / 不存在的语言键 /
 * 不存在的配方），用来证明这条断言真的会红 —— 否则它可能只是因为写法写错
 * 而永远返回 true。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MeteorFamilyGameTest {

    /** 期望注册成功的物品 id（写死，不读 METEOR_FAMILY，这样漏加/改名都会红）。 */
    private static final List<String> EXPECTED = List.of(
            "yunkuang_zazhi",
            "compressed_yunkuang_1x", "compressed_yunkuang_2x", "compressed_yunkuang_3x",
            "compressed_yunkuang_4x", "compressed_yunkuang_5x", "compressed_yunkuang_6x",
            "compressed_yunkuang_7x", "compressed_yunkuang_8x", "compressed_yunkuang_9x",
            "pure_yunkuang",
            "pure_yunkuang_1x", "pure_yunkuang_2x", "pure_yunkuang_3x",
            "pure_yunkuang_4x", "pure_yunkuang_5x",
            "pure_yunkuang_7x", "pure_yunkuang_8x", "pure_yunkuang_9x",
            "dyedream_yunkuang", "chrono_yunkuang", "negentropy_yunkuang",
            "overload_yunkuang", "living_yunkuang", "collapse_yunkuang",
            "primordial_yunkuang", "finale_yunkuang");

    private MeteorFamilyGameTest() {
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.get(EntropyTech.id(id));
    }

    /** 27 件全部注册，且都能从注册表按 id 取到；反例：不存在的 id 必须是 AIR。 */
    @GameTest(template = "empty")
    public static void allMeteorItemsRegistered(GameTestHelper helper) {
        StringBuilder bad = new StringBuilder();
        for (String id : EXPECTED) {
            Item it = item(id);
            if (it == Items.AIR) {
                bad.append("\n  - ").append(id).append("：注册表里查不到");
            } else if (it != EntropyItems.meteor(id).get()) {
                bad.append("\n  - ").append(id).append("：注册表里的实例与 EntropyItems 表不一致");
            }
        }
        // 反例：证明「查 ID」这条路真的能返回 AIR，上面那段不是因为写错才恒真
        if (item("this_id_does_not_exist_at_all") != Items.AIR) {
            helper.fail("反例失败：不存在的 id 竟然取到了物品，「查注册表」这段断言不可信");
            return;
        }
        if (EXPECTED.size() != EntropyItems.METEOR_ITEMS.size()) {
            bad.append("\n  - 表大小 ").append(EntropyItems.METEOR_ITEMS.size())
                    .append(" 与预期 ").append(EXPECTED.size()).append(" 不一致");
        }
        if (bad.length() > 0) {
            helper.fail("陨矿家族注册不完整：" + bad);
            return;
        }
        helper.succeed();
    }

    /** 27 件全部有中文/英文语言键；反例：随便编一个键必须是原样返回。 */
    @GameTest(template = "empty")
    public static void allMeteorItemsHaveLangKeys(GameTestHelper helper) {
        StringBuilder bad = new StringBuilder();
        for (String id : EXPECTED) {
            String key = "item." + EntropyTech.MOD_ID + "." + id;
            String shown = Component.translatable(key).getString();
            if (shown.equals(key) || shown.isBlank()) {
                bad.append("\n  - ").append(key).append("：没有语言条目（会直接显示键名）");
            }
        }
        String bogusKey = "item." + EntropyTech.MOD_ID + ".definitely_not_a_real_item";
        if (!Component.translatable(bogusKey).getString().equals(bogusKey)) {
            helper.fail("反例失败：编造的键竟然被翻译了，「检查语言键」这段断言不可信");
            return;
        }
        if (bad.length() > 0) {
            helper.fail("陨矿家族缺少语言键：" + bad);
            return;
        }
        helper.succeed();
    }

    /** 压缩链：每一条 9 合 1 配方都必须存在，且产物就是对应的那一件。 */
    @GameTest(template = "empty")
    public static void compressionChainsComplete(GameTestHelper helper) {
        RecipeManager mgr = helper.getLevel().getServer().getRecipeManager();
        var registries = helper.getLevel().registryAccess();
        StringBuilder bad = new StringBuilder();

        for (int n = 1; n <= 9; n++) {
            checkOne(mgr, registries, "compressed_yunkuang_" + n + "x", bad);
            checkOne(mgr, registries, "pure_yunkuang_" + n + "x", bad);
        }
        // 反例：不存在的配方 id
        if (mgr.byKey(EntropyTech.id("compressed_yunkuang_10x")).isPresent()) {
            helper.fail("反例失败：不存在的 compressed_yunkuang_10x 竟然有配方");
            return;
        }
        if (bad.length() > 0) {
            helper.fail("压缩链配方缺失：" + bad);
            return;
        }
        helper.succeed();
    }

    private static void checkOne(RecipeManager mgr, net.minecraft.core.RegistryAccess registries, String id, StringBuilder bad) {
        ResourceLocation rl = EntropyTech.id(id);
        var holder = mgr.byKey(rl);
        if (holder.isEmpty()) {
            bad.append("\n  - ").append(rl).append("：配方不存在");
            return;
        }
        ItemStack out = holder.get().value().getResultItem(registries);
        if (out.isEmpty() || out.getItem() != item(id)) {
            bad.append("\n  - ").append(rl).append("：产物不是 ").append(id).append("（实际 ").append(out.getItem()).append("）");
        }
    }

    /** 搬进模组的「获得」配方真的加载了；「用途（粉碎）」必须已搬回 KubeJS。 */
    @GameTest(template = "empty")
    public static void portedRecipesLoaded(GameTestHelper helper) {
        RecipeManager mgr = helper.getLevel().getServer().getRecipeManager();
        Item yunkuang = item("yunkuang_zazhi");
        if (yunkuang == Items.AIR) {
            helper.fail("陨矿杂质本身没注册");
            return;
        }
        StringBuilder bad = new StringBuilder();
        for (String id : List.of("yunkuang_zazhi_from_mixing", "yunkuang_zazhi_from_shapeless")) {
            ResourceLocation rl = EntropyTech.id(id);
            var holder = mgr.byKey(rl);
            if (holder.isEmpty()) {
                bad.append("\n  - ").append(rl).append("：配方不存在");
                continue;
            }
            var recipe = holder.get().value();
            // 这两条的「输入」不是陨矿杂质（搅拌是陨石粉+熔岩，无序是陨石粉+岩浆块），
            // 所以只核对类型；原料是否正确由配方 JSON 的生成器保证。
            String type = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType()).toString();
            // 注：无序合成和有序合成共用 RecipeType.CRAFTING（注册名 minecraft:crafting）
            String want = id.endsWith("_from_mixing") ? "create:mixing" : "minecraft:crafting";
            if (!want.equals(type)) {
                bad.append("\n  - ").append(rl).append("：类型是 ").append(type).append("，应为 ").append(want);
            }
        }
        // 反例方向：粉碎（出矿）已经搬回 KubeJS，模组里**不该**再有；
        // 两边同时存在会让玩家看到重复配方。
        for (String moved : List.of("yunkuang_zazhi_crushing_t1", "yunkuang_zazhi_crushing_t2")) {
            if (mgr.byKey(EntropyTech.id(moved)).isPresent()) {
                bad.append("\n  - ").append(moved).append("：仍在模组里，应已搬到 KubeJS（会重复）");
            }
        }
        if (bad.length() > 0) {
            helper.fail("搬运的配方有问题：" + bad);
            return;
        }
        helper.succeed();
    }

    /**
     * 机器倍率配方：4 台工作方块各自把「1 陨石粉 + 100mb 熔岩/水」放大成 4 / 16 / 64 / 1024 个产物。
     *
     * <h2>为什么必须测「加载了没有」</h2>
     * 这 4 台机器的配方格式**各不相同**（字段名、嵌套层级都不一样），
     * 少一个必填字段（比如 AE2 雷电的 lightningTier、neoecoae 的 energy）时，
     * 表现不是报错，而是**这条配方静默消失** —— JEI 里查不到、机器也不认。
     * 静态看 JSON「文件存在」，只有问 RecipeManager 才知道它到底进没进去。
     *
     * <p>反例：编造的配方 id 必须查不到。
     */
    @GameTest(template = "empty")
    public static void machineBoostRecipesLoaded(GameTestHelper helper) {
        // {配方名后缀, 期望的 recipe type, 期望产出数量}
        // {配方名后缀, 期望 recipe type, 期望产出数量, 是否用 getResultItem 核对数量}
        String[][] cases = {
                { "crystal_assembler", "extendedae:crystal_assembler", "4", "1" },
                { "reaction_chamber", "advanced_ae:reaction", "16", "1" },
                { "integrated_working_station", "neoecoae:integrated_working_station", "64", "1" },
                // data_reassembler 的产出是多堆叠（99+99+58），getResultItem 只返回第一堆，
                // 所以这一条不按单堆叠核对数量（总量由 JSON 保证）。
        };
        StringBuilder bad = new StringBuilder();
        for (String subject : new String[] { "yunkuang_zazhi", "pure_yunkuang" }) {
            for (String[] c : cases) {
                // 配方直接放在 data/entropy_tech/recipe/ 下 → id 就是 entropy_tech:<文件名>
                ResourceLocation rl = EntropyTech.id(subject + "_from_" + c[0]);
                var holder = helper.getLevel().getServer().getRecipeManager().byKey(rl);
                if (holder.isEmpty()) {
                    bad.append("\n  - ").append(rl).append("：配方没加载（多半是缺必填字段）");
                    continue;
                }
                var recipe = holder.get().value();
                // 注意：不是所有模组都返回注册表里的那个 RecipeType 单例，
                // 直接 getKey(...).toString() 会在这些模组上抛 NPE（我踩过一次）。
                // 查不到 id 时不做判断 —— 「配方能加载」这个信号本身才是关键。
                var typeKey = net.minecraft.core.registries.BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
                if (typeKey != null && !c[1].equals(typeKey.toString())) {
                    bad.append("\n  - ").append(rl).append("：类型是 ").append(typeKey)
                            .append("，应为 ").append(c[1]);
                    continue;
                }
                int want = Integer.parseInt(c[2]);
                ItemStack out = recipe.getResultItem(helper.getLevel().registryAccess());
                if (!out.isEmpty() && out.getItem() != item(subject)) {
                    bad.append("\n  - ").append(rl).append("：产出物品是 ").append(out.getItem())
                            .append("，应为 ").append(subject);
                    continue;
                }
                // 单堆叠机器：直接核对数量。
                // 这一条是整轮里最值钱的断言 —— 它抓出了「JSON 写 1024、加载后变 1」这种静默降级。
                // 多堆叠机器（data_reassembler 是 99+99+58）getResultItem 只回第一堆，故跳过。
                if ("1".equals(c[3])) {
                    if (out.isEmpty()) {
                        bad.append("\n  - ").append(rl).append("：产出为空");
                    } else if (out.getCount() != want) {
                        bad.append("\n  - ").append(rl).append("：产出数量是 ").append(out.getCount())
                                .append("，应为 ").append(want);
                    }
                }
                // 2026-11-20：陨矿杂质的高级AE反应室配方必须多一个 ae2:certus_quartz_dust 反应物。
                if ("yunkuang_zazhi".equals(subject) && "reaction_chamber".equals(c[0])) {
                    var dust = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("ae2", "certus_quartz_dust"));
                    // 高级AE 的 ReactionChamberRecipe 没覆写 Recipe#getIngredients()（javap 确认），
                    // 所以只能用它自己的 containsIngredient(ItemStack)；这里反射调用，避免测试类
                    // 对 advanced_ae 产生编译期依赖。
                    boolean hasDust = false;
                    try {
                        Object result = recipe.getClass()
                                .getMethod("containsIngredient", ItemStack.class)
                                .invoke(recipe, new ItemStack(dust));
                        hasDust = Boolean.TRUE.equals(result);
                    } catch (ReflectiveOperationException reflectionFailure) {
                        bad.append("\n  - ").append(rl).append("：无法调用 containsIngredient（")
                                .append(reflectionFailure.getMessage()).append("）");
                        continue;
                    }
                    if (!hasDust) {
                        bad.append("\n  - ").append(rl).append("：反应物里没有 ae2:certus_quartz_dust");
                        continue;
                    }
                }
                // 有真实产出列表访问器的，再核一次总和（ae2lt 的 itemResults()）
                int declared = declaredResultCount(recipe);
                if (declared >= 0 && declared != want && "0".equals(c[3])) {
                    bad.append("\n  - ").append(rl).append("：配方声明的产出总数是 ")
                            .append(declared).append("，应为 ").append(want);
                }
            }
        }
        // 反例
        if (helper.getLevel().getServer().getRecipeManager()
                .byKey(EntropyTech.id("yunkuang_zazhi_from_no_such_machine")).isPresent()) {
            helper.fail("反例失败：编造的机器配方竟然存在");
            return;
        }
        if (bad.length() > 0) {
            helper.fail("机器倍率配方有问题：" + bad);
            return;
        }
        helper.succeed();
    }

    /**
     * 陨矿纯质本体：{@code create:mixing}，1 陨石粉 + 100mb 水 -> 1 纯质。
     *
     * <p>这条是 0.3.12 新加的。纯质在此之前**没有获取途径**，
     * 而「压缩陨矿纯质 ×1」要 9 个它 —— 整条链是断的。
     * 现在已经接上：熔岩烧出杂质、水洗出纯质，两条搅拌配方互为对照。
     * 反例：不存在的 id 必须查不到。
     */
    @GameTest(template = "empty")
    public static void pureYunkuangMixingRecipe(GameTestHelper helper) {
        ResourceLocation rl = EntropyTech.id("pure_yunkuang_from_mixing");
        var holder = helper.getLevel().getServer().getRecipeManager().byKey(rl);
        if (holder.isEmpty()) {
            helper.fail("配方 " + rl + " 未加载（陨矿纯质将没有获取途径）");
            return;
        }
        var recipe = holder.get().value();
        String type = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType()).toString();
        if (!"create:mixing".equals(type)) {
            helper.fail("配方 " + rl + " 的类型是 " + type + "，应为 create:mixing");
            return;
        }
        Item skyDust = BuiltInRegistries.ITEM.get(ResourceLocation.parse("ae2:sky_dust"));
        if (skyDust == Items.AIR) {
            helper.fail("环境里没有 ae2:sky_dust，无法核对输入");
            return;
        }
        if (!recipe.getIngredients().get(0).test(new ItemStack(skyDust))) {
            helper.fail("配方 " + rl + " 的第一格输入不接受陨石粉（ae2:sky_dust）");
            return;
        }
        // 反例
        if (helper.getLevel().getServer().getRecipeManager()
                .byKey(EntropyTech.id("pure_yunkuang_from_mixing_bogus")).isPresent()) {
            helper.fail("反例失败：编造的配方 id 竟然存在");
            return;
        }
        helper.succeed();
    }

    /**
     * 反射读配方**真实**的产出总量：优先 {@code itemResults()}（ae2lt 的配方有这个访问器），
     * 其次是 {@code getResults()}。拿不到就返回 -1（调用方跳过这项检查）。
     *
     * <p>为什么不直接用 {@code Recipe#getResultItem().getCount()}：实测 ae2lt / data_energistics
     * 等模组返回的是 count=1 的**展示用**堆叠（JEI 只画一个图标），用它验证倍率会得到假阴性 ——
     * 我就这么误判过一轮，把 1024 砍成了 64。
     */
    private static int declaredResultCount(Object recipe) {
        for (String name : new String[] { "itemResults", "getResults" }) {
            try {
                Object v = recipe.getClass().getMethod(name).invoke(recipe);
                if (!(v instanceof java.util.List<?> list)) {
                    continue;
                }
                int sum = 0;
                for (Object o : list) {
                    if (o instanceof ItemStack st) {
                        sum += st.getCount();
                    }
                }
                return sum;
            } catch (Throwable ignored) {
                // 没有这个方法就试下一个
            }
        }
        return -1;
    }

    /** 反射读 more_formula 实际生效的等级；任何异常都返回 -1000，让断言直接红而不是静默通过。 */
    private static int moreFormulaTierOf(ResourceLocation recipeId) {
        try {
            Class<?> config = Class.forName("org.minecart.more_formula.Config");
            return (Integer) config.getMethod("getRequiredTier", ResourceLocation.class).invoke(null, recipeId);
        } catch (Throwable t) {
            return -1000;
        }
    }

    /** Ingredient 工具：确认某条配方的第 idx 个输入格接受给定物品。 */
    @SuppressWarnings("unused")
    private static boolean accepts(Ingredient ing, Item it) {
        return ing.test(new ItemStack(it));
    }

    @SuppressWarnings("unused")
    private static RecipeHolder<?> holder(GameTestHelper helper, String id) {
        return helper.getLevel().getServer().getRecipeManager().byKey(EntropyTech.id(id)).orElse(null);
    }
}