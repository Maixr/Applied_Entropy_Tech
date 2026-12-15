package com.maixr.entropytech.gametest;

import java.util.List;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.entropy.EntropyUncrafting;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 拆解映射的回归测试 —— 覆盖「产出匹配 / 数量语义 / 3×3 落位 / 无序配方」。
 *
 * <p>这些规则是整台机器的核心，放在 GameTest 里断言比进游戏手点可靠得多。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EntropyUncraftingGameTest {

    private EntropyUncraftingGameTest() {
    }

    /** 有序配方：箱子 = 8 木板外圈，必须落在 9 格的外圈 8 格。 */
    @GameTest(template = "empty")
    public static void shapedChestMapping(GameTestHelper helper) {
        var level = helper.getLevel();
        ItemStack chest = new ItemStack(Items.CHEST);
        List<Recipe<?>> recipes = EntropyUncrafting.findRecipes(level, chest);
        if (recipes.isEmpty()) {
            helper.fail("箱子竟然找不到任何拆解配方");
            return;
        }
        Recipe<?> recipe = recipes.get(0);
        if (EntropyUncrafting.inputCost(recipe, level) != 1) {
            helper.fail("箱子配方产出 1，消耗量应为 1");
            return;
        }
        ItemStack[] grid = EntropyUncrafting.mapToGrid(recipe, 0);
        int filled = 0;
        for (int i = 0; i < grid.length; i++) {
            if (!grid[i].isEmpty()) {
                filled++;
                if (!grid[i].is(net.minecraft.tags.ItemTags.PLANKS)) {
                    helper.fail("第 " + i + " 格不是木板: " + grid[i]);
                    return;
                }
                if (grid[i].getCount() != 1) {
                    helper.fail("第 " + i + " 格数量应为 1，实际 " + grid[i].getCount());
                    return;
                }
            }
        }
        if (filled != 8) {
            helper.fail("箱子应有 8 个原料格，实际 " + filled);
            return;
        }
        // 中心那格必须是空的（箱子配方中心留空）
        if (!grid[4].isEmpty()) {
            helper.fail("箱子配方中心应为空，实际 " + grid[4]);
            return;
        }
        helper.succeed();
    }

    /** 数量语义：1 原木 → 4 木板，反过来必须凑够 4 块才能拆。 */
    @GameTest(template = "empty")
    public static void countSemantics(GameTestHelper helper) {
        var level = helper.getLevel();
        ItemStack threePlanks = new ItemStack(Items.OAK_PLANKS, 3);
        if (!EntropyUncrafting.findRecipes(level, threePlanks).isEmpty()) {
            helper.fail("只有 3 块木板也能拆出原木，数量判定错了");
            return;
        }
        ItemStack fourPlanks = new ItemStack(Items.OAK_PLANKS, 4);
        List<Recipe<?>> recipes = EntropyUncrafting.findRecipes(level, fourPlanks);
        if (recipes.isEmpty()) {
            helper.fail("4 块木板应该能拆");
            return;
        }
        for (Recipe<?> recipe : recipes) {
            if (EntropyUncrafting.inputCost(recipe, level) != 4) {
                helper.fail("木板配方产出 4，消耗量应为 4，实际 " + EntropyUncrafting.inputCost(recipe, level));
                return;
            }
        }
        helper.succeed();
    }

    /** 无序配方：书 = 3 纸 + 1 皮革，按顺序铺在 0..3 格。 */
    @GameTest(template = "empty")
    public static void shapelessMapping(GameTestHelper helper) {
        var level = helper.getLevel();
        List<Recipe<?>> recipes = EntropyUncrafting.findRecipes(level, new ItemStack(Items.BOOK));
        if (recipes.isEmpty()) {
            helper.fail("书找不到拆解配方");
            return;
        }
        ItemStack[] grid = EntropyUncrafting.mapToGrid(recipes.get(0), 0);
        int filled = 0;
        for (ItemStack stack : grid) {
            if (!stack.isEmpty()) {
                filled++;
            }
        }
        if (filled != 4) {
            helper.fail("书应有 4 个原料格，实际 " + filled);
            return;
        }
        // 前 4 格必须都非空（无序配方顺序铺）
        for (int i = 0; i < 4; i++) {
            if (grid[i].isEmpty()) {
                helper.fail("无序配方第 " + i + " 格不该为空");
                return;
            }
        }
        helper.succeed();
    }

    /**
     * 不变式：查出来的配方，产出物品必须<b>就是</b>输入物品。
     *
     * <p>原来想断言「钻石没有配方」，结果被现实打脸 —— 这个 355 模组的包里有模组
     * 给钻石加了工作台配方。所以改成断言真正的规则：反查结果必须自洽。
     */
    @GameTest(template = "empty")
    public static void resultsAlwaysMatchInput(GameTestHelper helper) {
        var level = helper.getLevel();
        var samples = new net.minecraft.world.item.Item[] {
                Items.DIAMOND, Items.DIRT, Items.STICK, Items.IRON_INGOT, Items.CHEST
        };
        for (var item : samples) {
            ItemStack input = new ItemStack(item, 64);
            var found = EntropyUncrafting.findRecipes(level, input);
            for (Recipe<?> recipe : found) {
                ItemStack result = recipe.getResultItem(level.registryAccess());
                if (!result.is(item)) {
                    helper.fail(item + " 的反查里混进了产出 " + result + " 的配方");
                    return;
                }
                if (result.getCount() > input.getCount()) {
                    helper.fail(item + " 查到了产出数量超过输入数量的配方: " + result);
                    return;
                }
            }
        }
        // 空输入必须查不到任何东西
        if (!EntropyUncrafting.findRecipes(level, ItemStack.EMPTY).isEmpty()) {
            helper.fail("空输入竟然查到了配方");
            return;
        }
        helper.succeed();
    }

    /** 标签原料轮换：同一个配方换 cycle 应该可能换出不同代表物品（至少不崩、数量恒 1）。 */
    @GameTest(template = "empty")
    public static void ingredientCycleStaysValid(GameTestHelper helper) {
        var level = helper.getLevel();
        List<Recipe<?>> recipes = EntropyUncrafting.findRecipes(level, new ItemStack(Items.CHEST));
        if (recipes.isEmpty()) {
            helper.fail("箱子配方缺失，无法测轮换");
            return;
        }
        for (int cycle = 0; cycle < 8; cycle++) {
            ItemStack[] grid = EntropyUncrafting.mapToGrid(recipes.get(0), cycle);
            for (ItemStack stack : grid) {
                if (!stack.isEmpty() && stack.getCount() != 1) {
                    helper.fail("cycle=" + cycle + " 出现数量不是 1 的格: " + stack);
                    return;
                }
            }
        }
        helper.succeed();
    }
}