package com.maixr.entropytech.gametest;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.meteor.CatalystOrePool;
import com.maixr.entropytech.content.meteor.CatalystRoomBlockEntity;
import com.maixr.entropytech.content.meteor.CatalystTier;
import com.maixr.entropytech.content.meteor.CentrifugalDegradationRoomBlockEntity;
import com.maixr.entropytech.content.meteor.CentrifugalOreData;
import com.maixr.entropytech.content.meteor.MeteorBreedingChamberBlockEntity;
import com.maixr.entropytech.content.recipe.CatalystRoomRecipe;
import com.maixr.entropytech.content.recipe.CentrifugalChances;
import com.maixr.entropytech.content.recipe.CentrifugalDegradationRecipe;
import com.maixr.entropytech.content.recipe.EntropyRecipeLookup;
import com.maixr.entropytech.content.recipe.MeteorBreedingRecipe;
import com.maixr.entropytech.registry.EntropyBlocks;
import com.maixr.entropytech.registry.EntropyRecipes;

import appeng.core.definitions.AEItems;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 0.17.0 回归：机器加工配方改成 <b>数据驱动（datapack recipe）</b> 之后的守卫测试。
 *
 * <p>搬迁要求是「数值零变化 + 真的能魔改」，所以这里钉四类东西：
 * <ol>
 *   <li><b>能按 id 查到</b>：三条新配方类型都真的在 {@link RecipeManager} 里，
 *       id 就是 {@code entropy_tech:<文件名>} —— 数据包按同路径覆盖、KubeJS {@code remove({id:...})}
 *       都依赖这一点；</li>
 *   <li><b>数值不变</b>：催化室两档的矿池顺序/概率/能耗/tick、离心室的 29 条映射（含 4 条特殊组合）
 *       与材质族、繁育仓的概率与并行公式，逐项对齐 0.16.9 的硬编码表；</li>
 *   <li><b>数据驱动真的生效</b>：机器确实按 {@code RecipeManager} 里的配方产出，
 *       给它一条「产物 = 钻石、概率 100%」的合成配方，它就必须吐钻石（旧矿池永远不会有钻石）；</li>
 *   <li><b>回退仍然可用</b>：把配方全部屏蔽后机器不崩、仍按旧矿池产出。</li>
 * </ol>
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MachineRecipeDataGameTest {

    private static final String EMPTY = "empty";

    private MachineRecipeDataGameTest() {
    }

    private static RecipeManager manager(GameTestHelper helper) {
        return helper.getLevel().getServer().getRecipeManager();
    }

    private static List<RecipeHolder<CatalystRoomRecipe>> catalyst(GameTestHelper helper, boolean rich) {
        EntropyRecipeLookup.invalidateCache();
        return EntropyRecipeLookup.catalystForTier(helper.getLevel(), rich);
    }

    private static String oreKeyOf(ItemStack stack) {
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        String path = id.getPath();
        return path.startsWith("meteor_") ? path.substring("meteor_".length()) : id.toString();
    }

    // ------------------------------------------------------------ 催化室

    /** 贫/富两档的每一条配方都能按 id 从 RecipeManager 查到（数据包覆盖 / KubeJS remove 的前提）。 */
    @GameTest(template = EMPTY)
    public static void catalystRoomRecipesAreQueryableById(GameTestHelper helper) {
        List<RecipeHolder<CatalystRoomRecipe>> poor = catalyst(helper, false);
        List<RecipeHolder<CatalystRoomRecipe>> rich = catalyst(helper, true);
        if (poor.size() != 15) {
            helper.fail("贫陨催化室应有 15 条 JSON 配方，实际 " + poor.size());
            return;
        }
        if (rich.size() != 14) {
            helper.fail("富陨催化室应有 14 条 JSON 配方，实际 " + rich.size());
            return;
        }
        RecipeManager manager = manager(helper);
        StringBuilder bad = new StringBuilder();
        for (List<RecipeHolder<CatalystRoomRecipe>> list : List.of(poor, rich)) {
            for (RecipeHolder<CatalystRoomRecipe> holder : list) {
                String id = holder.id().toString();
                if (!id.startsWith("entropy_tech:catalyst_room_")) {
                    bad.append("\n  - id 前缀不对：").append(id);
                }
                if (manager.byKey(holder.id()).isEmpty()) {
                    bad.append("\n  - RecipeManager 里查不到：").append(id);
                }
            }
        }
        if (bad.length() > 0) {
            helper.fail("催化室配方无法按 id 查到：" + bad);
            return;
        }
        helper.succeed();
    }

    /**
     * 贫/富两档的<b>抽取顺序</b>必须与 0.16.9 的硬编码矿池逐位一致。
     *
     * <p>抽取是「按顺序掷骰、先中者得」，顺序变了每种矿的实际概率分布就变了，
     * 所以这条比「数量对不对」更重要。
     */
    @GameTest(template = EMPTY)
    public static void catalystRoomOrderAndChancesMatchLegacyPool(GameTestHelper helper) {
        for (boolean rich : new boolean[] { false, true }) {
            List<String> legacy = CatalystOrePool.forTier(rich);
            List<RecipeHolder<CatalystRoomRecipe>> actual = catalyst(helper, rich);
            if (actual.size() != legacy.size()) {
                helper.fail((rich ? "富陨" : "贫陨") + "配方数 " + actual.size() + " != 旧矿池 " + legacy.size());
                return;
            }
            for (int i = 0; i < legacy.size(); i++) {
                CatalystRoomRecipe recipe = actual.get(i).value();
                String key = recipe.oreKey();
                if (!legacy.get(i).equals(key)) {
                    helper.fail((rich ? "富陨" : "贫陨") + "第 " + i + " 条应为 " + legacy.get(i)
                            + "（order 必须与 0.16.9 矿池顺序一致），实际 " + key);
                    return;
                }
                if (Math.abs(recipe.chance() - CatalystRoomBlockEntity.BASE_CHANCE) > 1.0E-9) {
                    helper.fail(key + " 的基础概率应为 " + CatalystRoomBlockEntity.BASE_CHANCE
                            + "，实际 " + recipe.chance());
                    return;
                }
                if (recipe.output().getCount() != 1) {
                    helper.fail(key + " 的产出数量应为 1，实际 " + recipe.output().getCount());
                    return;
                }
                long expectedEnergy = rich ? CatalystTier.RICH.energyPerOperation
                        : CatalystTier.POOR.energyPerOperation;
                if (recipe.energy() != expectedEnergy) {
                    helper.fail(key + " 的能耗应为 " + expectedEnergy + " AE，实际 " + recipe.energy());
                    return;
                }
                if (recipe.time() != CatalystRoomBlockEntity.BASE_TICKS) {
                    helper.fail(key + " 的基础 tick 应为 " + CatalystRoomBlockEntity.BASE_TICKS
                            + "，实际 " + recipe.time());
                    return;
                }
            }
        }
        helper.succeed();
    }

    /** 机器确实按 RecipeManager 的配方产出：塞一条「钻石 100%」的配方，它必须吐钻石。 */
    @GameTest(template = EMPTY)
    public static void catalystRoomUsesJsonRecipeOverFallback(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, EntropyBlocks.RICH_METEOR_CATALYST_ROOM.block());
        var be = helper.getBlockEntity(pos);
        if (!(be instanceof CatalystRoomBlockEntity room)) {
            helper.fail("方块实体类型不对：" + be);
            return;
        }
        if (!room.usesJsonRecipes()) {
            helper.fail("机器没有从 RecipeManager 读到任何 catalyst_room 配方（数据驱动没生效）");
            return;
        }
        List<RecipeHolder<CatalystRoomRecipe>> active = room.activeRecipes();
        // 富陨机器只能看到 rich 档的配方（gold 属于 rich，iron 属于 poor —— 也顺带证明档位过滤生效）
        boolean hasRichOre = active.stream().anyMatch(h -> "gold".equals(h.value().oreKey()));
        boolean hasPoorOre = active.stream().anyMatch(h -> "iron".equals(h.value().oreKey()));
        if (!hasRichOre || hasPoorOre) {
            helper.fail("富陨机器的 activeRecipes() 档位过滤不对（应含 gold、不含 iron）：" + active);
            return;
        }

        // 合成一条旧矿池永远不会产出的配方：钻石、100%
        RecipeHolder<CatalystRoomRecipe> synthetic = new RecipeHolder<>(
                EntropyTech.id("test_only_catalyst_diamond"),
                new CatalystRoomRecipe(CatalystTier.POOR, 0, new ItemStack(Items.DIAMOND), 1.0, 100, 100,
                        CatalystRoomRecipe.DEFAULT_EXPECTED_BONUS, CatalystRoomRecipe.DEFAULT_MAX_CHANCE));
        ItemStack picked = room.rollOutputFrom(List.of(synthetic));
        if (!picked.is(Items.DIAMOND)) {
            helper.fail("给它一条「钻石 100%」的配方却没有产出钻石，实际 " + picked);
            return;
        }
        // 反例：不给配方时必须回退旧矿池（不可能出钻石）
        ItemStack legacy = room.rollOutputFrom(List.of());
        if (!legacy.isEmpty() && legacy.is(Items.DIAMOND)) {
            helper.fail("回退路径产出了钻石 —— 这不是旧矿池的产物，说明回退逻辑读错了表");
            return;
        }
        helper.succeed();
    }

    /** 把 catalyst_room 配方全部屏蔽后：机器仍按旧矿池产出、不崩、不产出矿池外的物品。 */
    @GameTest(template = EMPTY)
    public static void catalystRoomFallsBackWhenRecipesRemoved(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, EntropyBlocks.RICH_METEOR_CATALYST_ROOM.block());
        var be = helper.getBlockEntity(pos);
        if (!(be instanceof CatalystRoomBlockEntity room)) {
            helper.fail("方块实体类型不对：" + be);
            return;
        }

        RecipeManager manager = manager(helper);
        List<RecipeHolder<?>> original = new ArrayList<>(manager.getRecipes());
        List<RecipeHolder<?>> filtered = new ArrayList<>();
        for (RecipeHolder<?> holder : original) {
            if (!(holder.value() instanceof CatalystRoomRecipe)) {
                filtered.add(holder);
            }
        }
        Set<String> allowed = new HashSet<>(CatalystOrePool.forTier(true));
        StringBuilder outside = new StringBuilder();
        int produced = 0;
        try {
            manager.replaceRecipes(filtered);
            EntropyRecipeLookup.invalidateCache();
            if (room.usesJsonRecipes()) {
                helper.fail("屏蔽配方后机器仍认为有 JSON 配方");
                return;
            }
            for (int i = 0; i < 200; i++) {
                ItemStack out = room.rollOutputFrom(room.activeRecipes());
                if (out.isEmpty()) {
                    continue;
                }
                produced++;
                String key = oreKeyOf(out);
                if (!allowed.contains(key)) {
                    outside.append("\n  - ").append(key);
                }
            }
            if (produced == 0) {
                helper.fail("屏蔽配方后 200 次抽取一个都没产出 —— 回退表没接上");
                return;
            }
            if (outside.length() > 0) {
                helper.fail("屏蔽配方后产出了旧矿池以外的物品：" + outside);
                return;
            }
        } finally {
            manager.replaceRecipes(original);
            EntropyRecipeLookup.invalidateCache();
        }
        helper.succeed();
    }

    // ------------------------------------------------------------ 离心降解室

    /** 29 条离心配方都能按 id 查到；产出映射（含 4 条特殊组合）与旧表逐条一致。 */
    @GameTest(template = EMPTY)
    public static void centrifugalRecipesMatchLegacyTable(GameTestHelper helper) {
        EntropyRecipeLookup.invalidateCache();
        List<RecipeHolder<CentrifugalDegradationRecipe>> all =
                EntropyRecipeLookup.centrifugalAll(helper.getLevel());
        List<String> keys = CentrifugalOreData.allKeys();
        if (all.size() != keys.size()) {
            helper.fail("离心配方应为 " + keys.size() + " 条（每个陨孕矿一条），实际 " + all.size());
            return;
        }
        RecipeManager manager = manager(helper);
        StringBuilder bad = new StringBuilder();
        for (String key : keys) {
            ResourceLocation id = EntropyTech.id("centrifugal_degradation_meteor_" + key);
            if (manager.byKey(id).isEmpty()) {
                bad.append("\n  - RecipeManager 里查不到：").append(id);
                continue;
            }
            CentrifugalDegradationRecipe recipe = null;
            for (RecipeHolder<CentrifugalDegradationRecipe> holder : all) {
                if (holder.id().equals(id)) {
                    recipe = holder.value();
                    break;
                }
            }
            if (recipe == null) {
                bad.append("\n  - 查询结果里没有：").append(id);
                continue;
            }
            if (recipe.energy() != CentrifugalDegradationRoomBlockEntity.AE_PER_OPERATION) {
                bad.append("\n  - ").append(key).append(" 能耗 ").append(recipe.energy())
                        .append(" != 旧 ").append(CentrifugalDegradationRoomBlockEntity.AE_PER_OPERATION);
            }
            if (recipe.time() != CentrifugalDegradationRoomBlockEntity.BASE_TICKS) {
                bad.append("\n  - ").append(key).append(" tick ").append(recipe.time())
                        .append(" != 旧 ").append(CentrifugalDegradationRoomBlockEntity.BASE_TICKS);
            }
            if (!recipe.chances().equals(CentrifugalChances.DEFAULT)) {
                bad.append("\n  - ").append(key).append(" 的副产物概率偏离了 0.16.9 的默认值");
            }

            List<ItemStack> legacySpecial = CentrifugalOreData.specialOutputs(key);
            List<ItemStack> jsonOutputs = recipe.resolveOutputs();
            if (!legacySpecial.isEmpty()) {
                if (jsonOutputs.size() != legacySpecial.size()) {
                    bad.append("\n  - ").append(key).append(" 特殊组合条数 ").append(jsonOutputs.size())
                            .append(" != 旧 ").append(legacySpecial.size());
                    continue;
                }
                for (int i = 0; i < legacySpecial.size(); i++) {
                    ItemStack old = legacySpecial.get(i);
                    ItemStack now = jsonOutputs.get(i);
                    if (!ItemStack.isSameItem(old, now) || old.getCount() != now.getCount()) {
                        bad.append("\n  - ").append(key).append(" 特殊组合[").append(i).append("] 旧=")
                                .append(old).append(" 新=").append(now);
                    }
                }
            } else {
                ItemStack oldMain = CentrifugalOreData.resolve(key);
                if (oldMain == null) {
                    // 旧表解析不出（本整合包没有该矿的粗矿/块）→ 0.16.9 里这台机器根本不转化它。
                    // 新配方也必须解析不出，才算「数值零变化」。
                    if (!jsonOutputs.isEmpty()) {
                        bad.append("\n  - ").append(key).append(" 旧表解析不出，新配方却解析出 ")
                                .append(jsonOutputs);
                    }
                    continue;
                }
                if (jsonOutputs.isEmpty()) {
                    bad.append("\n  - ").append(key).append(" 新配方解析不出主产物");
                    continue;
                }
                ItemStack newMain = jsonOutputs.get(0);
                if (!ItemStack.isSameItem(oldMain, newMain)) {
                    bad.append("\n  - ").append(key).append(" 主产物 旧=").append(oldMain)
                            .append(" 新=").append(newMain);
                }
                if (newMain.getCount() != CentrifugalDegradationRoomBlockEntity.BASE_OUTPUT) {
                    bad.append("\n  - ").append(key).append(" 主产物数量 ").append(newMain.getCount())
                            .append(" != 旧 ").append(CentrifugalDegradationRoomBlockEntity.BASE_OUTPUT);
                }
            }
        }
        if (bad.length() > 0) {
            helper.fail("离心配方与 0.16.9 硬编码表不一致：" + bad);
            return;
        }
        helper.succeed();
    }

    /** 材质族（同色系奖励的分组）必须与旧 FAMILIES 表逐一等价。 */
    @GameTest(template = EMPTY)
    public static void centrifugalFamiliesMatchLegacy(GameTestHelper helper) {
        EntropyRecipeLookup.invalidateCache();
        List<RecipeHolder<CentrifugalDegradationRecipe>> all =
                EntropyRecipeLookup.centrifugalAll(helper.getLevel());
        List<String> keys = CentrifugalOreData.allKeys();
        StringBuilder bad = new StringBuilder();
        for (int i = 0; i < keys.size(); i++) {
            for (int j = 0; j < keys.size(); j++) {
                String a = keys.get(i);
                String b = keys.get(j);
                boolean legacySame = CentrifugalOreData.familyOf(a).contains(b);
                CentrifugalDegradationRecipe ra = findRecipe(all, a);
                CentrifugalDegradationRecipe rb = findRecipe(all, b);
                if (ra == null || rb == null) {
                    bad.append("\n  - 缺配方：").append(ra == null ? a : b);
                    continue;
                }
                boolean jsonSame = !ra.family().isEmpty() && ra.family().equals(rb.family());
                if (legacySame != jsonSame) {
                    bad.append("\n  - ").append(a).append(" / ").append(b).append(" 旧同族=")
                            .append(legacySame).append(" 新同族=").append(jsonSame)
                            .append("（family=").append(ra.family()).append(" vs ").append(rb.family()).append("）");
                }
            }
        }
        if (bad.length() > 0) {
            helper.fail("材质族与 0.16.9 FAMILIES 不一致：" + bad);
            return;
        }
        helper.succeed();
    }

    private static CentrifugalDegradationRecipe findRecipe(
            List<RecipeHolder<CentrifugalDegradationRecipe>> all, String key) {
        ResourceLocation id = EntropyTech.id("centrifugal_degradation_meteor_" + key);
        for (RecipeHolder<CentrifugalDegradationRecipe> holder : all) {
            if (holder.id().equals(id)) {
                return holder.value();
            }
        }
        return null;
    }

    /** 离心机器确实按 RecipeManager 匹配配方（不是旧表）。 */
    @GameTest(template = EMPTY)
    public static void centrifugalMachineMatchesRecipeManager(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, EntropyBlocks.CENTRIFUGAL_DEGRADATION_ROOM.block());
        var be = helper.getBlockEntity(pos);
        if (!(be instanceof CentrifugalDegradationRoomBlockEntity room)) {
            helper.fail("方块实体类型不对：" + be);
            return;
        }
        EntropyRecipeLookup.invalidateCache();
        room.getInventory().setItemDirect(CentrifugalDegradationRoomBlockEntity.INPUT_SLOT,
                new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(EntropyTech.id("meteor_iron"))));
        var matched = room.matchingRecipe();
        if (matched.isEmpty()) {
            helper.fail("离心降解室没有从 RecipeManager 匹配到 meteor_iron 的配方");
            return;
        }
        ResourceLocation expected = EntropyTech.id("centrifugal_degradation_meteor_iron");
        if (!matched.get().id().equals(expected)) {
            helper.fail("匹配到的配方 id 应为 " + expected + "，实际 " + matched.get().id());
            return;
        }
        if (room.energyPerOperation() != CentrifugalDegradationRoomBlockEntity.AE_PER_OPERATION) {
            helper.fail("能耗来自配方后应与旧值相同（" + CentrifugalDegradationRoomBlockEntity.AE_PER_OPERATION
                    + "），实际 " + room.energyPerOperation());
            return;
        }
        if (room.getMaxProgress() != CentrifugalDegradationRoomBlockEntity.BASE_TICKS) {
            helper.fail("PH=7 时进程应为 " + CentrifugalDegradationRoomBlockEntity.BASE_TICKS
                    + " tick，实际 " + room.getMaxProgress());
            return;
        }
        helper.succeed();
    }

    // ------------------------------------------------------------ 陨石繁育仓

    /** 繁育仓配方能按 id 查到，且概率/并行公式与 0.16.9 逐点一致。 */
    @GameTest(template = EMPTY)
    public static void breedingRecipeMatchesLegacyFormula(GameTestHelper helper) {
        EntropyRecipeLookup.invalidateCache();
        RecipeManager manager = manager(helper);
        ResourceLocation id = EntropyTech.id("meteor_breeding_chamber_living_yunkuang");
        if (manager.byKey(id).isEmpty()) {
            helper.fail("RecipeManager 里查不到 " + id);
            return;
        }
        List<RecipeHolder<MeteorBreedingRecipe>> all = EntropyRecipeLookup.breedingAll(helper.getLevel());
        if (all.size() != 1) {
            helper.fail("繁育仓应只有 1 条加工配方，实际 " + all.size());
            return;
        }
        MeteorBreedingRecipe recipe = all.get(0).value();
        if (!all.get(0).id().equals(id)) {
            helper.fail("id 应为 " + id + "，实际 " + all.get(0).id());
            return;
        }
        if (recipe.energy() != MeteorBreedingChamberBlockEntity.ENERGY_PER_OPERATION) {
            helper.fail("能耗应为 " + MeteorBreedingChamberBlockEntity.ENERGY_PER_OPERATION
                    + "，实际 " + recipe.energy());
            return;
        }
        if (recipe.time() != MeteorBreedingChamberBlockEntity.BASE_TICKS) {
            helper.fail("基础 tick 应为 " + MeteorBreedingChamberBlockEntity.BASE_TICKS
                    + "，实际 " + recipe.time());
            return;
        }
        if (!recipe.input().test(new ItemStack(AEItems.SKY_DUST.get()))) {
            helper.fail("配方 input 应接受陨石粉");
            return;
        }
        net.minecraft.world.item.Item living = net.minecraft.core.registries.BuiltInRegistries.ITEM
                .get(EntropyTech.id("living_yunkuang"));
        if (!recipe.output().is(living)) {
            helper.fail("配方产出应为活性陨，实际 " + recipe.output());
            return;
        }
        StringBuilder bad = new StringBuilder();
        for (int total = 0; total <= 300; total++) {
            double expectedChance = oldChance(total);
            double actualChance = recipe.rules().chanceAt(total);
            if (Math.abs(expectedChance - actualChance) > 1.0E-9) {
                bad.append("\n  - 概率 total=").append(total).append(" 旧=").append(expectedChance)
                        .append(" 新=").append(actualChance);
            }
            int expectedParallel = oldParallel(total);
            int actualParallel = recipe.rules().parallelAt(total);
            if (expectedParallel != actualParallel) {
                bad.append("\n  - 并行 total=").append(total).append(" 旧=").append(expectedParallel)
                        .append(" 新=").append(actualParallel);
            }
        }
        if (bad.length() > 0) {
            helper.fail("繁育仓公式与 0.16.9 不一致：" + bad);
            return;
        }
        helper.succeed();
    }

    /** 机器真的按 JSON 配方匹配（原料 = 陨石粉）并采用配方里的能耗 / tick。 */
    @GameTest(template = EMPTY)
    public static void breedingMachineMatchesRecipeManager(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, EntropyBlocks.METEOR_BREEDING_CHAMBER.block());
        var be = helper.getBlockEntity(pos);
        if (!(be instanceof MeteorBreedingChamberBlockEntity room)) {
            helper.fail("方块实体类型不对：" + be);
            return;
        }
        EntropyRecipeLookup.invalidateCache();
        room.getInventory().setItemDirect(2, new ItemStack(AEItems.SKY_DUST.get()));
        var matched = room.matchingRecipe();
        if (matched.isEmpty()) {
            helper.fail("繁育仓没有从 RecipeManager 匹配到陨石粉的配方");
            return;
        }
        if (!matched.get().id().equals(EntropyTech.id("meteor_breeding_chamber_living_yunkuang"))) {
            helper.fail("匹配到的配方 id 不对：" + matched.get().id());
            return;
        }
        if (room.energyPerOperation() != MeteorBreedingChamberBlockEntity.ENERGY_PER_OPERATION) {
            helper.fail("能耗来自配方后应仍为 " + MeteorBreedingChamberBlockEntity.ENERGY_PER_OPERATION
                    + "，实际 " + room.energyPerOperation());
            return;
        }
        if (room.ticksPerOperation() != MeteorBreedingChamberBlockEntity.BASE_TICKS) {
            helper.fail("基础 tick 应仍为 " + MeteorBreedingChamberBlockEntity.BASE_TICKS
                    + "，实际 " + room.ticksPerOperation());
            return;
        }
        // 反例：没有活性陨时完全不工作（与 0.16.9 一致）
        if (room.chance() != 0.0 || room.parallel() != 0) {
            helper.fail("没有活性陨时 chance/parallel 应为 0，实际 " + room.chance() + "/" + room.parallel());
            return;
        }
        helper.succeed();
    }

    // ------------------------------------------------------------ 通用

    /** JEI 侧的数据源就是 RecipeManager：三条分类覆盖的列表都必须非空、且 id 全部可查。 */
    @GameTest(template = EMPTY)
    public static void jeiDataSourceIsRecipeManager(GameTestHelper helper) {
        EntropyRecipeLookup.invalidateCache();
        var level = helper.getLevel();
        var poor = EntropyRecipeLookup.catalystForTier(level, false);
        var rich = EntropyRecipeLookup.catalystForTier(level, true);
        var centrifugal = EntropyRecipeLookup.centrifugalAll(level);
        var breeding = EntropyRecipeLookup.breedingAll(level);
        if (poor.isEmpty() || rich.isEmpty() || centrifugal.isEmpty() || breeding.isEmpty()) {
            helper.fail("JEI 分类的数据源为空：poor=" + poor.size() + " rich=" + rich.size()
                    + " centrifugal=" + centrifugal.size() + " breeding=" + breeding.size());
            return;
        }
        RecipeManager manager = manager(helper);
        StringBuilder bad = new StringBuilder();
        List<RecipeHolder<?>> all = new ArrayList<>();
        all.addAll(rich);
        all.addAll(centrifugal);
        all.addAll(breeding);
        for (RecipeHolder<?> holder : all) {
            if (manager.byKey(holder.id()).isEmpty()) {
                bad.append("\n  - ").append(holder.id());
            }
        }
        if (bad.length() > 0) {
            helper.fail("JEI 数据源里有 RecipeManager 查不到的 id：" + bad);
            return;
        }
        helper.succeed();
    }

    /**
     * 三条配方的 {@code streamCodec} 必须真的能编解码一次。
     *
     * <p>GameTest 是专用服务端，没有客户端接收配方同步，所以「同步路径写错」不会在其它测试里暴露
     * —— 这里手工编码 → 解码 → 比对，把这条路径钉住。
     */

    /** 2026-11-25 用户要求：期望槽加成与概率上限必须是配方字段，而不是写死在机器里。 */
    @GameTest(template = EMPTY)
    public static void catalystChanceUsesRecipeFields(GameTestHelper helper) {
        var recipe = new com.maixr.entropytech.content.recipe.CatalystRoomRecipe(
                CatalystTier.POOR, 0, new ItemStack(Items.DIAMOND), 0.15, 100, 100,
                0.05, 0.5);
        double noBonus = recipe.chanceWith(0);
        if (Math.abs(noBonus - 0.15) > 1e-9) {
            helper.fail("没有期望槽时应为基础概率 0.15，实际 " + noBonus);
            return;
        }
        double threeItems = recipe.chanceWith(3);
        if (Math.abs(threeItems - 0.30) > 1e-9) {
            helper.fail("3 格期望槽应为 0.15 + 3×0.05 = 0.30，实际 " + threeItems);
            return;
        }
        double capped = recipe.chanceWith(100);
        if (Math.abs(capped - 0.5) > 1e-9) {
            helper.fail("应被 max_chance 0.5 封顶，实际 " + capped);
            return;
        }
        // 默认值必须等于 0.16.9 的写死常量，保证数值零变化
        if (Math.abs(com.maixr.entropytech.content.recipe.CatalystRoomRecipe.DEFAULT_EXPECTED_BONUS - 0.02) > 1e-9
                || Math.abs(com.maixr.entropytech.content.recipe.CatalystRoomRecipe.DEFAULT_MAX_CHANCE - 1.0) > 1e-9) {
            helper.fail("默认值被改动：expected_bonus 应为 0.02、max_chance 应为 1.0");
            return;
        }
        helper.succeed();
    }
    @GameTest(template = EMPTY)
    public static void recipeStreamCodecsRoundTrip(GameTestHelper helper) {
        EntropyRecipeLookup.invalidateCache();
        var level = helper.getLevel();
        List<String> problems = new ArrayList<>();

        // 注意：ItemStack 在 1.21.1 <b>没有</b> value equals（是 Object 的引用相等），
        // 所以逐字段比较 + isSameItemSameComponents，而不是依赖 record.equals。
        CatalystRoomRecipe catalyst = EntropyRecipeLookup.catalystForTier(level, false).get(0).value();
        CatalystRoomRecipe catalystBack = roundTrip(helper,
                EntropyRecipes.CATALYST_ROOM_SERIALIZER.get().streamCodec(), catalyst);
        String catalystDiff = catalystDiff(catalyst, catalystBack);
        if (!catalystDiff.isEmpty()) {
            problems.add("催化室配方编解码不一致（" + catalystDiff + "）：" + catalyst + " -> " + catalystBack);
        }

        CentrifugalDegradationRecipe centrifugal =
                EntropyRecipeLookup.centrifugalAll(level).get(0).value();
        CentrifugalDegradationRecipe centrifugalBack = roundTrip(helper,
                EntropyRecipes.CENTRIFUGAL_DEGRADATION_SERIALIZER.get().streamCodec(), centrifugal);
        String centrifugalDiff = centrifugalDiff(centrifugal, centrifugalBack);
        if (!centrifugalDiff.isEmpty()) {
            problems.add("离心配方编解码不一致（" + centrifugalDiff + "）：" + centrifugal + " -> "
                    + centrifugalBack);
        }

        MeteorBreedingRecipe breeding = EntropyRecipeLookup.breedingAll(level).get(0).value();
        MeteorBreedingRecipe breedingBack = roundTrip(helper,
                EntropyRecipes.BREEDING_CHAMBER_SERIALIZER.get().streamCodec(), breeding);
        String breedingDiff = breedingDiff(breeding, breedingBack);
        if (!breedingDiff.isEmpty()) {
            problems.add("繁育仓配方编解码不一致（" + breedingDiff + "）：" + breeding + " -> " + breedingBack);
        }

        if (!problems.isEmpty()) {
            helper.fail(String.join("\n", problems));
            return;
        }
        helper.succeed();
    }

    private static String catalystDiff(CatalystRoomRecipe a, CatalystRoomRecipe b) {
        StringBuilder diff = new StringBuilder();
        if (a.tier() != b.tier()) {
            diff.append(" tier");
        }
        if (a.order() != b.order()) {
            diff.append(" order");
        }
        if (Double.compare(a.chance(), b.chance()) != 0) {
            diff.append(" chance");
        }
        if (a.energy() != b.energy()) {
            diff.append(" energy");
        }
        if (a.time() != b.time()) {
            diff.append(" time");
        }
        if (!sameStack(a.output(), b.output())) {
            diff.append(" output");
        }
        return diff.toString();
    }

    private static String centrifugalDiff(CentrifugalDegradationRecipe a, CentrifugalDegradationRecipe b) {
        StringBuilder diff = new StringBuilder();
        if (!a.input().equals(b.input())) {
            diff.append(" input");
        }
        if (!a.family().equals(b.family())) {
            diff.append(" family");
        }
        if (!a.outputs().equals(b.outputs())) {
            diff.append(" outputs");
        }
        if (!a.chances().equals(b.chances())) {
            diff.append(" chances");
        }
        if (a.energy() != b.energy()) {
            diff.append(" energy");
        }
        if (a.time() != b.time()) {
            diff.append(" time");
        }
        return diff.toString();
    }

    private static String breedingDiff(MeteorBreedingRecipe a, MeteorBreedingRecipe b) {
        StringBuilder diff = new StringBuilder();
        if (!a.input().equals(b.input())) {
            diff.append(" input");
        }
        if (!a.catalyst().equals(b.catalyst())) {
            diff.append(" catalyst");
        }
        if (!sameStack(a.output(), b.output())) {
            diff.append(" output");
        }
        if (!a.rules().equals(b.rules())) {
            diff.append(" rules");
        }
        if (a.energy() != b.energy()) {
            diff.append(" energy");
        }
        if (a.time() != b.time()) {
            diff.append(" time");
        }
        return diff.toString();
    }

    private static boolean sameStack(ItemStack a, ItemStack b) {
        return a.getCount() == b.getCount() && ItemStack.isSameItemSameComponents(a, b);
    }

    private static <T> T roundTrip(GameTestHelper helper,
            net.minecraft.network.codec.StreamCodec<RegistryFriendlyByteBuf, T> codec, T value) {
        io.netty.buffer.ByteBuf raw = io.netty.buffer.Unpooled.buffer();
        try {
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(raw, helper.getLevel().registryAccess());
            codec.encode(buf, value);
            return codec.decode(buf);
        } finally {
            raw.release();
        }
    }

    /** 0.16.9 的概率公式（测试里重写一遍做对照，不从被测代码里取常量）。 */
    private static double oldChance(int total) {
        if (total <= 0) {
            return 0.0;
        }
        if (total > 64) {
            return 1.0;
        }
        if (total < 10) {
            return 0.25;
        }
        return 0.25 + (total - 10) / 54.0 * 0.75;
    }

    /** 0.16.9 的并行公式。 */
    private static int oldParallel(int total) {
        if (total <= 0) {
            return 0;
        }
        if (total <= 64) {
            return 1;
        }
        double p = Math.pow(total / 64.0, 3);
        return (int) Math.max(1, Math.min(64, Math.floor(p)));
    }
}
