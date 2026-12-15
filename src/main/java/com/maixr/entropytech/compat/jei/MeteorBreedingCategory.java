package com.maixr.entropytech.compat.jei;

import com.maixr.entropytech.content.recipe.MeteorBreedingRecipe;
import com.maixr.entropytech.registry.EntropyBlocks;

import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * 陨石繁育仓的 JEI 分类（背景直接从机器 UI 底图裁出）。
 *
 * <p>0.17.0 起配方来自 {@code RecipeManager}（{@code entropy_tech:meteor_breeding_chamber}）：
 * 原料 / 催化物 / 产物 / 概率与并行参数都在 JSON 里。
 */
public class MeteorBreedingCategory implements IRecipeCategory<MeteorBreedingRecipe> {

    public static final RecipeType<MeteorBreedingRecipe> TYPE = RecipeType.create(
            "entropy_tech", "meteor_breeding", MeteorBreedingRecipe.class);

    private static final ResourceLocation BG =
            ResourceLocation.fromNamespaceAndPath("entropy_tech", "textures/gui/jei/breeding_chamber_bg.png");

    private final IDrawable background;
    private final IDrawable icon;

    public MeteorBreedingCategory(IGuiHelper helper) {
        this.background = helper.createDrawable(BG, 0, 0, 90, 64);
        this.icon = helper.createDrawableIngredient(VanillaTypes.ITEM_STACK,
                new ItemStack(EntropyBlocks.METEOR_BREEDING_CHAMBER.asItem()));
    }

    @Override
    public RecipeType<MeteorBreedingRecipe> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("block.entropy_tech.meteor_breeding_chamber");
    }

    @Override
    public IDrawable getBackground() {
        return background;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    private static ItemStack firstOf(Ingredient ingredient) {
        ItemStack[] items = ingredient.getItems();
        return items.length == 0 ? ItemStack.EMPTY : items[0];
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, MeteorBreedingRecipe recipe, IFocusGroup focuses) {
        // UI 槽位坐标 − 裁剪起点 (36,18)，槽位比图标大 1px（底图是 18×18 格）
        ItemStack catalyst = firstOf(recipe.catalyst());
        builder.addSlot(RecipeIngredientRole.INPUT, 4, 14).addItemStack(catalyst);
        builder.addSlot(RecipeIngredientRole.INPUT, 4, 40).addItemStack(catalyst);
        builder.addSlot(RecipeIngredientRole.INPUT, 43, 5).addItemStack(firstOf(recipe.input()));
        var output = builder.addSlot(RecipeIngredientRole.OUTPUT, 69, 27).addItemStack(recipe.output().copy());
        output.addRichTooltipCallback((view, tooltip) -> {
            tooltip.add(Component.literal("概率 " + Math.round(recipe.rules().minChance() * 100)
                    + "% 起，活性陨越多越高"));
            tooltip.add(Component.literal("每次 " + recipe.energy() + " AE / " + recipe.time() + " tick"));
        });
    }
}
