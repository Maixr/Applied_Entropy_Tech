package com.maixr.entropytech.gametest;

import java.util.Optional;

import com.maixr.entropytech.EntropyTech;

import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 配方回归：两条「材料二选一」的发电机配方，在任意环境下必须<b>恰好命中一条</b>。
 *
 * <p>这是数据驱动配方最容易出的错：两条互为补集的 {@code neoforge:item_exists}
 * 条件若写反（或都写成正/反），结果是 0 条或 2 条同时生效 ——
 * 而这两种情况在源码里都看不出来，只有把资源包真的加载一遍才知道。
 * 所以这里直接向服务端的 {@code RecipeManager} 按 id 取配方并核对材料。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RecipeGameTest {

    private static final ResourceLocation CTRL = EntropyTech.id("primitive_controller");
    private static final ResourceLocation GEN = EntropyTech.id("primitive_generator");
    private static final ResourceLocation GEN_FALLBACK = EntropyTech.id("primitive_generator_amethyst_fallback");

    private RecipeGameTest() {
    }

    /** 取一条 shaped 配方，读它 pattern 第 row 行第 col 列的 Ingredient。 */
    private static Ingredient at(GameTestHelper helper, ResourceLocation id, int row, int col) {
        Optional<RecipeHolder<?>> holder = helper.getLevel().getServer().getRecipeManager().byKey(id);
        if (holder.isEmpty()) {
            helper.fail("配方 " + id + " 未加载");
            return Ingredient.EMPTY;
        }
        if (!(holder.get().value() instanceof ShapedRecipe shaped)) {
            helper.fail("配方 " + id + " 不是 shaped（实际 " + holder.get().value().getClass().getSimpleName() + "）");
            return Ingredient.EMPTY;
        }
        NonNullList<Ingredient> ing = shaped.getIngredients();
        int width = shaped.getWidth();
        if (width <= 0) {
            helper.fail("配方 " + id + " 的 width 为 " + width);
            return Ingredient.EMPTY;
        }
        int idx = row * width + col;
        if (idx < 0 || idx >= ing.size()) {
            helper.fail("配方 " + id + " 索引越界 idx=" + idx + " size=" + ing.size());
            return Ingredient.EMPTY;
        }
        return ing.get(idx);
    }

    private static boolean accepts(Ingredient ing, Item item) {
        return ing.test(new ItemStack(item));
    }

    /**
     * 控制器：中间一排必须是<b>原始人列处理器</b>（不再是原始人列计算版）。
     */
    @GameTest(template = "empty")
    public static void controllerMiddleRowIsProcessor(GameTestHelper helper) {
        // 从注册表按 id 拿物品，避免硬编码类引用
        var processorItem = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(EntropyTech.id("entropy_processor"));
        var tabletItem = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(EntropyTech.id("entropy_calc_tablet"));
        if (processorItem == Items.AIR) {
            helper.fail("entropy_processor 未注册");
            return;
        }

        for (int col = 0; col < 3; col++) {
            Ingredient middle = at(helper, CTRL, 1, col);
            if (!accepts(middle, processorItem)) {
                helper.fail("控制器配方第 2 行第 " + (col + 1) + " 列不是原始人列处理器");
                return;
            }
            if (tabletItem != Items.AIR && accepts(middle, tabletItem)) {
                helper.fail("控制器配方第 " + (col + 1) + " 列仍接受原始人列计算版，应已换成处理器");
                return;
            }
        }
        helper.succeed();
    }

    /** 发电机：两条补集配方必须恰好加载一条，且中心材料符合预期。 */
    @GameTest(template = "empty")
    public static void generatorHasExactlyOneCenterMaterial(GameTestHelper helper) {
        var mgr = helper.getLevel().getServer().getRecipeManager();
        boolean hasDream = mgr.byKey(GEN).isPresent();
        boolean hasAmethyst = mgr.byKey(GEN_FALLBACK).isPresent();

        if (hasDream == hasAmethyst) {
            helper.fail("发电机配方应恰好加载一条，实际 dreammod 版=" + hasDream + " 紫水晶版=" + hasAmethyst
                    + "（两条 neoforge:item_exists 条件互为补集，同时出现或同时消失都说明条件写反了）");
            return;
        }

        ResourceLocation effective = hasDream ? GEN : GEN_FALLBACK;
        var centerItem = net.minecraft.core.registries.BuiltInRegistries.ITEM
                .get(ResourceLocation.fromNamespaceAndPath(hasDream ? "dreammod" : "minecraft",
                        hasDream ? "dream_crystal_block" : "amethyst_block"));
        if (centerItem == Items.AIR) {
            // 环境里没有梦晶块却是 dreammod 版生效，说明条件判错了
            helper.fail("生效的是 " + effective + "，但对应物品不在注册表里 —— 条件判断有误");
            return;
        }

        // 深色中心在第 2 行第 2 列（pattern "cfc"/"cqc"/"iii" 的中心）
        Ingredient center = at(helper, effective, 1, 1);
        if (!accepts(center, centerItem)) {
            helper.fail("生效配方 " + effective + " 的中心材料与预期物品不符");
            return;
        }
        var processorItem = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(EntropyTech.id("entropy_processor"));
        if (!accepts(at(helper, effective, 0, 1), processorItem)) {
            helper.fail("发电机配方第 1 行中间不是原始人列处理器");
            return;
        }
        helper.succeed();
    }
}
