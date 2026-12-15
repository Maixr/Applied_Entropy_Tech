package com.maixr.entropytech.gametest;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.registry.EntropyItems;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 陨算盘：物品注册 + 合成表（上排木棍，下两排交错 3 杂质 + 3 纯质）。 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MeteorAbacusGameTest {

    private static final String EMPTY = "empty";

    private MeteorAbacusGameTest() {
    }

    @GameTest(template = EMPTY)
    public static void registeredWithRecipe(GameTestHelper helper) {
        var item = EntropyItems.METEOR_ABACUS.get();
        if (BuiltInRegistries.ITEM.getKey(item).compareTo(EntropyTech.id("meteor_abacus")) != 0) {
            helper.fail("陨算盘没有注册成 entropy_tech:meteor_abacus");
            return;
        }

        boolean found = false;
        var manager = helper.getLevel().getServer().getRecipeManager();
        for (RecipeHolder<?> holder : manager.getRecipes()) {
            if (holder.value() instanceof ShapedRecipe shaped) {
                ItemStack result = shaped.getResultItem(helper.getLevel().registryAccess());
                if (!result.isEmpty() && result.is(item)) {
                    found = true;
                    break;
                }
            }
        }
        if (!found) {
            helper.fail("陨算盘没有加载到 shaped 配方");
            return;
        }
        helper.succeed();
    }
}