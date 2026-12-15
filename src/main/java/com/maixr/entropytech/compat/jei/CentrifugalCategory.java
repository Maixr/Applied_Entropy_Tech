package com.maixr.entropytech.compat.jei;

import java.util.ArrayList;
import java.util.List;

import com.maixr.entropytech.content.recipe.CentrifugalChances;
import com.maixr.entropytech.content.recipe.CentrifugalDegradationRecipe;
import com.maixr.entropytech.content.recipe.EntropyRecipeLookup;
import com.maixr.entropytech.registry.EntropyBlocks;

import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import appeng.core.definitions.AEItems;

/**
 * 离心降解室的 JEI 分类：1 输入槽 + 产物槽，概率直接写在槽下方。
 *
 * <p>0.17.0 起配方面板的数据来自 {@code RecipeManager}
 * （{@code entropy_tech:centrifugal_degradation}）—— 每条配方自带
 * 主产物候选、固定组合、材质族与副产物概率；数据包 / KubeJS 改 JSON 后 JEI 自动跟着变。
 */
public class CentrifugalCategory implements IRecipeCategory<CentrifugalDegradationRecipe> {

    public static final RecipeType<CentrifugalDegradationRecipe> TYPE = RecipeType.create(
            "entropy_tech", "centrifugal_degradation_room", CentrifugalDegradationRecipe.class);

    private static final ResourceLocation BG = ResourceLocation.fromNamespaceAndPath(
            "entropy_tech", "textures/gui/jei/centrifugal_room_bg.png");

    private static final int INPUT_X = 8;
    private static final int INPUT_Y = 20;
    private static final int[] OUT_X = { 60, 92, 124, 156 };
    private static final int OUT_Y = 20;
    private static final int LABEL_Y = 42;

    private final IDrawable background;
    private final IDrawable icon;

    public CentrifugalCategory(IGuiHelper helper) {
        this.background = helper.createDrawable(BG, 0, 0, 192, 58);
        this.icon = helper.createDrawableIngredient(VanillaTypes.ITEM_STACK,
                new ItemStack(EntropyBlocks.CENTRIFUGAL_DEGRADATION_ROOM.asItem()));
    }

    @Override
    public RecipeType<CentrifugalDegradationRecipe> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("gui.entropy_tech.centrifugal_degradation_room");
    }

    @Override
    public IDrawable getBackground() {
        return background;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    /** 一个产物位：（候选物品列表, 概率标签, 悬浮说明）。 */
    private record Output(List<ItemStack> stacks, String chance, String detail) {
    }

    private static String percent(double value) {
        return Math.round(value * 100) + "%";
    }

    /** 同族其它配方的主产物（用于两个轮播槽；客户端从 RecipeManager 实时算，不在码里写死）。 */
    private static List<ItemStack> familyStacks(CentrifugalDegradationRecipe recipe) {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return List.of();
        }
        List<ItemStack> stacks = new ArrayList<>();
        for (CentrifugalDegradationRecipe member : EntropyRecipeLookup.familyMembers(level, recipe)) {
            ItemStack main = member.resolveMain();
            if (!main.isEmpty()) {
                stacks.add(main);
            }
        }
        return stacks;
    }

    private List<Output> outputs(CentrifugalDegradationRecipe recipe) {
        List<Output> list = new ArrayList<>();
        List<ItemStack> base = recipe.resolveOutputs();
        if (base.isEmpty()) {
            return list;
        }
        CentrifugalChances chances = recipe.chances();
        ItemStack main = base.get(0);
        list.add(new Output(List.of(main), "100%",
                "基础 " + main.getCount() + " 个；" + percent(chances.extraChance1()) + " 额外 +"
                        + chances.extraAmount1() + "、" + percent(chances.extraChance2()) + " 额外 +"
                        + chances.extraAmount2() + "、" + percent(chances.extraChance3()) + " 额外 +"
                        + chances.extraAmount3()));
        // 特殊组合（荧石 / 染梦石英 …）的固定副产物
        for (int i = 1; i < base.size(); i++) {
            list.add(new Output(List.of(base.get(i)), "固定", "特殊组合的固定副产物"));
        }
        List<ItemStack> family = familyStacks(recipe);
        if (!family.isEmpty()) {
            list.add(new Output(family, percent(chances.familyChance1()),
                    "从下列同族成员里随机取 1 个，给 " + chances.familyAmount() + " 个（轮播显示全部候选）"));
            list.add(new Output(family, percent(chances.familyChance2()),
                    "再随机取 1 个，再给 " + chances.familyAmount() + " 个（可与上面同一个）"));
        }
        list.add(new Output(List.of(new ItemStack(AEItems.SKY_DUST.get())), percent(chances.dustChance()),
                "额外 +1 个陨石粉"));
        return list;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, CentrifugalDegradationRecipe recipe, IFocusGroup focuses) {
        List<ItemStack> inputs = List.of(recipe.input().getItems());
        if (!inputs.isEmpty()) {
            builder.addSlot(RecipeIngredientRole.INPUT, INPUT_X, INPUT_Y).addItemStacks(inputs);
        }

        List<Output> outs = outputs(recipe);
        for (int i = 0; i < outs.size() && i < OUT_X.length; i++) {
            Output out = outs.get(i);
            var slot = builder.addSlot(RecipeIngredientRole.OUTPUT, OUT_X[i], OUT_Y);
            if (out.stacks().size() == 1) {
                slot.addItemStack(out.stacks().get(0));
            } else {
                slot.addItemStacks(out.stacks());
            }
            slot.addRichTooltipCallback((view, tooltip) -> {
                tooltip.add(Component.literal(out.chance() + " · " + out.detail()));
                if (out.chance().equals("100%")) {
                    tooltip.add(Component.literal("PH 越偏离 7，右侧副产物概率最高 ×2"));
                }
            });
        }
    }

    @Override
    public void draw(CentrifugalDegradationRecipe recipe, IRecipeSlotsView slotsView, GuiGraphics g,
            double mouseX, double mouseY) {
        var font = Minecraft.getInstance().font;
        List<Output> outs = outputs(recipe);
        for (int i = 0; i < outs.size() && i < OUT_X.length; i++) {
            String label = outs.get(i).chance();
            int w = font.width(label);
            g.drawString(font, label, OUT_X[i] + (18 - w) / 2, LABEL_Y, 0x404040, false);
        }
    }
}
