package com.maixr.entropytech.compat.jei;

import com.maixr.entropytech.content.recipe.CatalystRoomRecipe;

import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.IRecipeCategory;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;

/**
 * 催化室 JEI 分类基类：贫陨 / 富陨共用布局，<b>一条配方 = 一种陨孕矿</b>。
 *
 * <p>0.17.0 起配方面板的数据全部来自 {@code RecipeManager}（
 * {@code entropy_tech:catalyst_room} + {@code tier} 字段），
 * 不再读硬编码矿池 —— 数据包 / KubeJS 增删改 JSON，JEI 自动跟着变。
 */
public abstract class CatalystCategoryBase implements IRecipeCategory<CatalystRoomRecipe> {

    private static final ResourceLocation BG = ResourceLocation.fromNamespaceAndPath(
            "entropy_tech", "textures/gui/jei/catalyst_room_bg.png");

    protected final IDrawable background;
    protected final IDrawable icon;
    protected final boolean rich;

    protected CatalystCategoryBase(IGuiHelper helper, ItemStack iconStack, boolean rich) {
        this.background = helper.createDrawable(BG, 0, 0, 168, 84);
        this.icon = helper.createDrawableIngredient(VanillaTypes.ITEM_STACK, iconStack);
        this.rich = rich;
    }

    @Override
    public IDrawable getBackground() {
        return background;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    protected static ItemStack livingYunkuang() {
        return new ItemStack(BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath("entropy_tech", "living_yunkuang")));
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, CatalystRoomRecipe recipe, IFocusGroup focuses) {
        // 流体槽：JEI 原生流体槽，悬停自动显示水量（每次操作 1000 mB 水）
        builder.addSlot(RecipeIngredientRole.INPUT, 16, 17)
                .setFluidRenderer(1000, false, 16, 54)
                .addFluidStack(Fluids.WATER, 1000);

        builder.addSlot(RecipeIngredientRole.INPUT, 39, 38).addItemStack(livingYunkuang());
        // 期望槽：放这种矿可以提概率（每个 +2%）
        builder.addSlot(RecipeIngredientRole.INPUT, 62, 58).addItemStack(recipe.output().copy());

        var output = builder.addSlot(RecipeIngredientRole.OUTPUT, 89, 9).addItemStack(recipe.output().copy());
        output.addRichTooltipCallback((slots, tooltip) -> {
            tooltip.add(Component.literal("基础概率 " + percent(recipe.chance())));
            tooltip.add(Component.literal("期望槽每放 1 个该矿 +2%，最多 100%"));
            tooltip.add(Component.literal("每次操作 " + recipe.energy() + " AE / " + recipe.time() + " tick"));
        });
    }

    @Override
    public void draw(CatalystRoomRecipe recipe, IRecipeSlotsView slotsView, GuiGraphics guiGraphics,
            double mouseX, double mouseY) {
        var font = Minecraft.getInstance().font;
        String label = percent(recipe.chance());
        guiGraphics.drawString(font, label, 89 + (18 - font.width(label)) / 2, 29, 0x404040, false);
    }

    private static String percent(double value) {
        return Math.round(value * 100) + "%";
    }
}
