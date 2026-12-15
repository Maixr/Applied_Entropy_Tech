package com.maixr.entropytech.compat.jei;

import com.maixr.entropytech.content.recipe.CatalystRoomRecipe;
import com.maixr.entropytech.registry.EntropyBlocks;

import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.RecipeType;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** 富陨催化室（钻石镐级）。 */
public class CatalystRichCategory extends CatalystCategoryBase {

    public static final RecipeType<CatalystRoomRecipe> TYPE = RecipeType.create(
            "entropy_tech", "catalyst_room_rich", CatalystRoomRecipe.class);

    public CatalystRichCategory(IGuiHelper helper) {
        super(helper, new ItemStack(EntropyBlocks.RICH_METEOR_CATALYST_ROOM.asItem()), true);
    }

    @Override
    public RecipeType<CatalystRoomRecipe> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("gui.entropy_tech.catalyst_room_rich");
    }
}
