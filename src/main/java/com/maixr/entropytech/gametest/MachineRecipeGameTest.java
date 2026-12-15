package com.maixr.entropytech.gametest;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.registry.EntropyBlocks;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * 回归：四台机器的合成配方必须真的从 JSON 加载进来。
 *
 * <p>配方是纯数据，写错 id 不会崩、也不会在测试里报错 —— 只会「JEI 里查不到 / 合成不了」。
 * 所以这里直接遍历 RecipeManager，确认四个产物各有一条 shaped 配方。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MachineRecipeGameTest {

    private static final String EMPTY = "empty";

    private MachineRecipeGameTest() {
    }

    @GameTest(template = EMPTY)
    public static void allFourMachinesHaveRecipes(GameTestHelper helper) {
        List<net.minecraft.world.item.Item> expected = List.of(
                EntropyBlocks.METEOR_BREEDING_CHAMBER.asItem(),
                EntropyBlocks.POOR_METEOR_CATALYST_ROOM.asItem(),
                EntropyBlocks.RICH_METEOR_CATALYST_ROOM.asItem(),
                EntropyBlocks.CENTRIFUGAL_DEGRADATION_ROOM.asItem());

        var manager = helper.getLevel().getServer().getRecipeManager();
        StringBuilder missing = new StringBuilder();
        for (var item : expected) {
            boolean found = false;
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
                missing.append("\n  - ").append(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item));
            }
        }
        if (missing.length() > 0) {
            helper.fail("以下机器没有加载到 shaped 配方：" + missing);
            return;
        }
        helper.succeed();
    }
}