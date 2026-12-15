package com.maixr.entropytech.gametest;

import java.util.Optional;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.registry.EntropyBlocks;
import com.maixr.entropytech.registry.EntropyItems;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.deployer.ItemApplicationRecipe;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.RecipeWrapper;

/**
 * 「陨算盘 → 烈焰人自习室」的 Create item_application <b>数据包配方</b>验收。
 *
 * <h2>这条配方为什么这样写</h2>
 * Create 的 {@link ItemApplicationRecipe#getMaxInputCount()} 是 2
 * （反编译确认：{@code protected int getMaxInputCount() { return 2; }}），
 * 所以 {@code ingredients} 只能两项：<b>槽 0 = 被加工物（烈焰人燃烧室）、槽 1 = 手持物（陨算盘）</b>。
 * Create 的 {@code matches(RecipeWrapper, Level)} 就是
 * {@code getProcessedItem().test(inv.getItem(0)) && getRequiredHeldItem().test(inv.getItem(1))}，
 * 顺序写反了配方永远不匹配 —— 所以下面同时断言「正序匹配、反序不匹配」。
 *
 * <h2>它和右键转化并存</h2>
 * 右键转化（{@code AbacusConversion}）是代码路径；这条配方是给
 * 部署器 / 机械手 / JEI 看的。两者互不依赖：配方掉了不影响右键，反之亦然。
 *
 * <h2>JEI 能不能查到</h2>
 * 配方进了 {@code RecipeManager} 之后，JEI 走 Create 自己的 JEI 分类
 * （{@code com.simibubi.create.compat.jei.category.ItemApplicationCategory}，已确认在 create jar 里）
 * 显示。GameTest 只能断言数据层（配方加载 + 能匹配），<b>JEI 界面本身未验证</b>。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BlazeStudyRoomRecipeGameTest {

    private static final String EMPTY = "empty";

    /** 配方 id：与文件路径 {@code data/entropy_tech/recipe/item_application/...} 一致。 */
    private static final ResourceLocation RECIPE_ID =
            ResourceLocation.fromNamespaceAndPath(EntropyTech.MOD_ID, "item_application/blaze_study_room_from_abacus");

    private BlazeStudyRoomRecipeGameTest() {
    }

    @GameTest(template = EMPTY)
    public static void itemApplicationRecipeLoadsAndMatches(GameTestHelper helper) {
        var level = helper.getLevel();
        Optional<RecipeHolder<?>> holder = level.getServer().getRecipeManager().byKey(RECIPE_ID);
        if (holder.isEmpty()) {
            helper.fail("配方管理里没有 " + RECIPE_ID + " —— data/entropy_tech/recipe 下那个 JSON 没被加载"
                    + "（检查 path/type 是否写错）");
            return;
        }
        if (!(holder.get().value() instanceof ItemApplicationRecipe recipe)) {
            helper.fail("配方类型不对：期望 create:item_application，实际 "
                    + holder.get().value().getClass().getName());
            return;
        }

        // 两项原料，顺序 = 被加工物 / 手持物
        if (recipe.getIngredients().size() != 2) {
            helper.fail("原料数应为 2（Create 的 item_application 上限就是 2），实际 "
                    + recipe.getIngredients().size());
            return;
        }
        ItemStack burner = new ItemStack(AllBlocks.BLAZE_BURNER.get());
        ItemStack abacus = new ItemStack(EntropyItems.METEOR_ABACUS.get());
        if (!recipe.getProcessedItem().test(burner)) {
            helper.fail("槽 0（被加工物）应接受 create:blaze_burner —— 现在不接受");
            return;
        }
        if (!recipe.getRequiredHeldItem().test(abacus)) {
            helper.fail("槽 1（手持物）应接受 entropy_tech:meteor_abacus —— 现在不接受");
            return;
        }

        ItemStack result = recipe.getResultItem(level.registryAccess());
        if (!result.is(EntropyBlocks.BLAZE_STUDY_ROOM.block().asItem())) {
            helper.fail("产物应为 entropy_tech:blaze_study_room，实际 " + result);
            return;
        }

        // 真实 matches：槽 0 = 燃烧室、槽 1 = 陨算盘
        ItemStackHandler handler = new ItemStackHandler(2);
        handler.setStackInSlot(0, burner.copy());
        handler.setStackInSlot(1, abacus.copy());
        if (!recipe.matches(new RecipeWrapper(handler), level)) {
            helper.fail("RecipeWrapper（槽0=烈焰人燃烧室、槽1=陨算盘）matches 应为 true —— 实际 false"
                    + "（原料顺序写反了？）");
            return;
        }

        // 反序必须不匹配：否则顺序写反也能「看起来能用」，会掩盖上面的问题
        handler.setStackInSlot(0, abacus.copy());
        handler.setStackInSlot(1, burner.copy());
        if (recipe.matches(new RecipeWrapper(handler), level)) {
            helper.fail("槽 0 = 陨算盘、槽 1 = 燃烧室 时不应匹配（说明原料顺序写反了）");
            return;
        }

        helper.succeed();
    }
}
