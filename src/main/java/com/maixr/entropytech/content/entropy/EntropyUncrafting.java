package com.maixr.entropytech.content.entropy;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;

/**
 * 拆解映射 —— 把「一个成品」反查成「一份配方原料」。
 *
 * <h2>算法（照暮色森林拆解台的实测实现）</h2>
 * <ol>
 *   <li><b>全表扫</b> {@code RecipeManager.getRecipes()}，不做索引（配方是数据包内容，
 *       运行时可能被 KubeJS 动态改，建索引反而会读到旧数据）</li>
 *   <li>只认工作台配方：{@code CraftingRecipe}（有序 + 无序），并且
 *       {@code isIncomplete() == false}、{@code canCraftInDimensions(3,3)}、
 *       {@code getIngredients()} 非空</li>
 *   <li>产出匹配：<b>只比物品本体 + 数量</b>（{@code input.is(result.getItem()) &&
 *       input.getCount() >= result.getCount()}）—— 按需求无视 NBT/耐久/附魔</li>
 *   <li>映射到 3×3：
 *       <ul>
 *         <li>有序配方按原宽高、<b>行跨度固定 3</b>、左上锚定：{@code slot = x + y * 3}</li>
 *         <li>无序配方按 ingredients 顺序铺 slot 0..n-1</li>
 *         <li>标签原料挑一个代表物品（{@code ingredientCycle} 轮换），数量强制为 1</li>
 *       </ul></li>
 * </ol>
 *
 * <p><b>数量语义</b>：一次拆解消耗「一份配方」的成品量（= 配方产出数量），
 * 拿回配方里列出的原料各 1 个。所以「1 原木 → 4 木板」反过来是：
 * 放 4 块木板、消耗 4 块、拿回 1 根原木。
 */
public final class EntropyUncrafting {

    /** 3×3 输出格数量。 */
    public static final int GRID_SIZE = 9;

    private EntropyUncrafting() {
    }

    /**
     * 找出所有能产出 {@code input} 的工作台配方。
     *
     * @return 候选配方（可能为空），顺序与 {@code RecipeManager} 一致
     */
    public static List<Recipe<?>> findRecipes(Level level, ItemStack input) {
        List<Recipe<?>> out = new ArrayList<>();
        if (input.isEmpty()) {
            return out;
        }
        var registryAccess = level.registryAccess();
        for (RecipeHolder<?> holder : level.getRecipeManager().getRecipes()) {
            Recipe<?> recipe = holder.value();
            if (!(recipe instanceof CraftingRecipe)) {
                continue;
            }
            if (recipe.isIncomplete()) {
                continue;
            }
            if (!recipe.canCraftInDimensions(3, 3)) {
                continue;
            }
            NonNullList<Ingredient> ingredients = recipe.getIngredients();
            if (ingredients.isEmpty()) {
                continue;
            }
            ItemStack result = recipe.getResultItem(registryAccess);
            if (!matches(input, result)) {
                continue;
            }
            out.add(recipe);
        }
        // 优先使用「有序配方」：它保存了 3×3 布局；
        // 无序配方没有布局信息，会导致产物按数组顺序排列，看起来像"乱序"。
        out.sort(java.util.Comparator.comparingInt(r ->
                r instanceof net.minecraft.world.item.crafting.ShapedRecipe ? 0 : 1));
        return out;
    }

    /** 产出匹配：只比物品 + 数量，无视组件（NBT/耐久/附魔）。 */
    public static boolean matches(ItemStack input, ItemStack result) {
        return !input.isEmpty()
                && input.is(result.getItem())
                && input.getCount() >= result.getCount();
    }

    /** 一次拆解要消耗的成品数量 = 配方产出数量（至少 1）。 */
    public static int inputCost(Recipe<?> recipe, Level level) {
        int count = recipe.getResultItem(level.registryAccess()).getCount();
        return Math.max(1, count);
    }

    /**
     * 把一个配方映射到 3×3 的 9 个输出格。
     *
     * @param ingredientCycle 标签原料的轮换序号（同一标签里换一个代表物品）
     * @return 长度恒为 9 的数组，空格是 {@link ItemStack#EMPTY}
     */
    public static ItemStack[] mapToGrid(Recipe<?> recipe, int ingredientCycle) {
        ItemStack[] slots = new ItemStack[GRID_SIZE];
        java.util.Arrays.fill(slots, ItemStack.EMPTY);

        NonNullList<Ingredient> ingredients = recipe.getIngredients();
        ItemStack[] picked = new ItemStack[ingredients.size()];
        for (int i = 0; i < ingredients.size(); i++) {
            picked[i] = pickOne(ingredients.get(i), ingredientCycle);
        }

        if (recipe instanceof ShapedRecipe shaped) {
            int width = shaped.getWidth();
            int height = shaped.getHeight();
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int index = x + y * width;
                    if (index >= picked.length) {
                        continue;
                    }
                    slots[x + y * 3] = picked[index];
                }
            }
        } else {
            for (int i = 0; i < GRID_SIZE && i < picked.length; i++) {
                slots[i] = picked[i];
            }
        }
        return slots;
    }

    /**
     * 从一条 {@link Ingredient} 里挑一个代表物品（数量 1）。
     *
     * <p>标签原料（例如 {@code #c:ingots/iron}）会有多个候选，
     * 用 {@code cycle} 轮换，让界面能像暮色森林那样切换展示。
     */
    public static ItemStack pickOne(Ingredient ingredient, int cycle) {
        ItemStack[] candidates = ingredient.getItems();
        if (candidates.length == 0) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = candidates[Math.floorMod(cycle, candidates.length)].copy();
        stack.setCount(1);
        return stack;
    }
}