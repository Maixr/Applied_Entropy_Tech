package com.maixr.entropytech.gametest;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.registry.EntropyBlocks;
import com.maixr.entropytech.registry.EntropyItems;

import appeng.recipes.entropy.EntropyMode;
import appeng.recipes.entropy.EntropyRecipe;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 熵变反应仓配方（压缩陨矿纯质 6x → 逆熵陨）的回归测试。
 *
 * <h2>这条链上有三个静默失败点</h2>
 * <ol>
 *   <li>6x 还是普通物品时，机器的配方永远匹配不到（它只从 {@link BlockItem} 反推方块状态）；</li>
 *   <li>方块注册名和物品注册名不一致时，配方 id 就写不对；</li>
 *   <li>{@code mode} 写成 heat 时，配方在「熵减」档下不出现，玩家会以为没生效。</li>
 * </ol>
 * 三条都不会报错，只会「放进去没反应」。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EntropyChamberRecipeGameTest {

    private EntropyChamberRecipeGameTest() {
    }

    /** 6x 纯质必须是方块物品，且方块注册名与物品注册名一致。 */
    @GameTest(template = "empty")
    public static void pure6xIsABlockItem(GameTestHelper helper) {
        var id = ResourceLocation.parse("entropy_tech:pure_yunkuang_6x");
        var block = BuiltInRegistries.BLOCK.get(id);
        if (block == net.minecraft.world.level.block.Blocks.AIR) {
            helper.fail("方块 entropy_tech:pure_yunkuang_6x 没注册");
            return;
        }
        if (EntropyBlocks.PURE_YUNKUANG_6X.block() != block) {
            helper.fail("注册表里的方块和 EntropyBlocks 字段不是同一个实例");
            return;
        }
        var item = BuiltInRegistries.ITEM.get(id);
        if (!(item instanceof BlockItem blockItem)) {
            helper.fail("entropy_tech:pure_yunkuang_6x 的物品不是 BlockItem（机器永远匹配不到配方）");
            return;
        }
        if (blockItem.getBlock() != block) {
            helper.fail("方块物品指向的方块不对");
            return;
        }
        // 反例：它不该再作为普通物品出现在陨矿家族表里（否则就是两个同 id 物品）
        if (EntropyItems.meteor("pure_yunkuang_6x") != null) {
            helper.fail("pure_yunkuang_6x 还在陨矿家族物品表里，会和方块物品抢同一个注册名");
            return;
        }
        helper.succeed();
    }

    /** 熵变配方必须存在、模式是 cool（熵减）、产出逆熵陨。 */
    @GameTest(template = "empty")
    public static void entropyRecipeLoaded(GameTestHelper helper) {
        var holder = helper.getLevel().getServer().getRecipeManager()
                .byKey(EntropyTech.id("entropy/pure_6x_to_negentropy"));
        if (holder.isEmpty()) {
            helper.fail("配方 entropy_tech:entropy/pure_6x_to_negentropy 没加载（JSON 结构不对？）");
            return;
        }
        if (!(holder.get().value() instanceof EntropyRecipe recipe)) {
            helper.fail("配方类型不是 ae2:entropy");
            return;
        }
        if (recipe.getMode() != EntropyMode.COOL) {
            helper.fail("配方模式是 " + recipe.getMode() + "，应为 COOL（熵减）");
            return;
        }
        var drops = recipe.getOutput().drops();
        if (drops.isEmpty()) {
            helper.fail("配方没有任何物品产出");
            return;
        }
        var first = drops.get(0);
        if (BuiltInRegistries.ITEM.getKey(first.getItem())
                .equals(ResourceLocation.parse("entropy_tech:negentropy_yunkuang")) == false) {
            helper.fail("产出是 " + first.getItem() + "，应为熵逆陨（negentropy_yunkuang）");
            return;
        }
        helper.succeed();
    }
}
