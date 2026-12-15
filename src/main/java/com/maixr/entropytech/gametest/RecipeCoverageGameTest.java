package com.maixr.entropytech.gametest;

import java.util.List;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.registry.EntropyBlocks;

import appeng.core.definitions.BlockDefinition;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 每个可合成的方块都<b>真的</b>能被合成出来。
 *
 * <h2>为什么需要这条测试</h2>
 * 配方缺失是<b>静态看起来完全正常</b>的缺陷：方块注册了、模型齐全、贴图漂亮、
 * 放下来也能用 —— 但玩家在 JEI/配方书里找不到它，等于「有方块拿不到」。
 * 只有真去问 {@link RecipeManager}「有没有产出这个物品的配方」才能发现。
 *
 * <p>本模组曾经就漏了三个控制器与三个驱动器的配方（先做出了方块，配方后补），
 * 期间任何人都能正常测试其它功能而不察觉。
 *
 * <h2>为什么查「产出物品」而不是「配方 id 存在」</h2>
 * 配方文件名不保证等于产物（例如 {@code primitive_generator_amethyst_fallback.json}
 * 是同一产物的备用配方）。直接问「哪些配方产出这个物品」才是玩家视角：
 * 只要有一条，玩家就能做出来。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RecipeCoverageGameTest {

    private RecipeCoverageGameTest() {
    }

    /**
     * 应当有配方的方块 —— <b>必须与实际存在的配方严格一致</b>。
     *
     * <p>用户明确要求：只保留他点名的配方，其余（粗糙/缺陷/简易控制器与驱动器、
     * 两个新终端、三个样板）<b>全部删除</b>，因为那些内容还没定配方。
     * 因此这里只列真正有配方的方块 —— 把没配方的方块留在清单里会让测试常红，
     * 而那会把「真的有方块缺配方」这个真信号淹没掉。
     */
    private static List<BlockDefinition<?>> craftable() {
        return List.of(
                EntropyBlocks.PRIMITIVE_CONTROLLER,
                EntropyBlocks.PRIMITIVE_DRIVE,
                EntropyBlocks.PRIMITIVE_TERMINAL,
                EntropyBlocks.PRIMITIVE_GENERATOR);
    }

    /** 数一数有多少条配方产出给定物品。 */
    private static int countRecipesProducing(RecipeManager manager, GameTestHelper helper,
            net.minecraft.world.item.Item item) {
        // 1.21.1 的 RecipeManager 没有 registryAccess()，要从 Level 取。
        var registries = helper.getLevel().registryAccess();
        int n = 0;
        for (RecipeHolder<?> h : manager.getRecipes()) {
            if (h.value().getResultItem(registries).is(item)) {
                n++;
            }
        }
        return n;
    }

    /**
     * <b>核心</b>：每个可合成方块至少有一条产出它的配方。
     */
    @GameTest(template = "empty")
    public static void everyCraftableBlockHasARecipe(GameTestHelper helper) {
        RecipeManager manager = helper.getLevel().getServer().getRecipeManager();
        StringBuilder missing = new StringBuilder();
        for (BlockDefinition<?> def : craftable()) {
            var item = def.asItem();
            if (item == null) {
                missing.append("\n  - ").append(desc(def)).append("：没有对应物品！");
                continue;
            }
            if (countRecipesProducing(manager, helper, item) == 0) {
                missing.append("\n  - ").append(desc(def))
                        .append("：没有任何配方产出它（玩家无法获得）");
            }
        }
        if (missing.length() > 0) {
            helper.fail("以下方块缺少配方：" + missing
                    + "\n（配方缺失不会报错，方块看起来一切正常，但玩家拿不到。）");
            return;
        }
        helper.succeed();
    }

    private static String desc(BlockDefinition<?> def) {
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(def.block());
        return id.toString();
    }

}
