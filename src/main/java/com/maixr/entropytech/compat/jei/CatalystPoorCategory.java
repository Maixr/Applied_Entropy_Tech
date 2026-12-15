package com.maixr.entropytech.compat.jei;

import com.maixr.entropytech.content.recipe.CatalystRoomRecipe;
import com.maixr.entropytech.registry.EntropyBlocks;

import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.RecipeType;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** 贫陨催化室（铁镐级）。 */
public class CatalystPoorCategory extends CatalystCategoryBase {

    public static final RecipeType<CatalystRoomRecipe> TYPE = RecipeType.create(
            "entropy_tech", "catalyst_room_poor", CatalystRoomRecipe.class);

    public CatalystPoorCategory(IGuiHelper helper) {
        super(helper, new ItemStack(EntropyBlocks.POOR_METEOR_CATALYST_ROOM.asItem()), false);
    }

    @Override
    public RecipeType<CatalystRoomRecipe> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("gui.entropy_tech.catalyst_room_poor");
    }
}
