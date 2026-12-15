package com.maixr.entropytech.content.meteor;

import javax.annotation.Nullable;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKey;

import com.maixr.entropytech.content.recipe.CatalystRoomRecipe;
import com.maixr.entropytech.content.recipe.EntropyRecipeLookup;
import com.maixr.entropytech.content.recipe.MeteorBreedingRecipe;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * 三台陨石机器的<b>配方驱动输入过滤</b>（0.18.0）。
 *
 * <h2>规则</h2>
 * 只有当 {@code RecipeManager} 里存在「以该物品为输入（或被该机器产出）」的本机配方时才允许插入。
 * 数据来源是 0.17.x 的数据驱动配方，统一经 {@link EntropyRecipeLookup} 读取
 * （它按 (Level, gameTime) 缓存一 tick，{@code /reload} 后下一 tick 自动生效）。
 *
 * <table border="1">
 *   <tr><th>机器</th><th>槽</th><th>判定</th></tr>
 *   <tr><td rowspan="2">贫 / 富催生室</td><td>0（活性陨）</td>
 *       <td>{@code entropy_tech:living_yunkuang} 且该档位存在催化室配方</td></tr>
 *   <tr><td>1（期望槽）</td><td>该物品必须是本档位某条配方的 {@code output}</td></tr>
 *   <tr><td rowspan="2">陨石繁育仓</td><td>0 / 1（活性陨 = 催化物）</td>
 *       <td>某条繁育配方的 {@code catalyst} 命中</td></tr>
 *   <tr><td>2（陨石粉 = 原料）</td><td>某条繁育配方的 {@code input} 命中</td></tr>
 *   <tr><td>离心降解室</td><td>0（输入）</td>
 *       <td>某条离心配方的 {@code input} 命中</td></tr>
 * </table>
 *
 * <h2>「一条配方都没有」时必须回退</h2>
 * 数据包可以把整类配方删光（{@code /reload} 后 {@code RecipeManager} 里一条都没有）。
 * 那时机器本身会回退 0.16.9 的硬编码表继续工作，<b>输入过滤也必须同步回退</b>，
 * 否则会出现「机器能干活、但什么都塞不进去」的死锁。回退口径：
 * <ul>
 *   <li>催生室：{@link CatalystOrePool}（贫陨 / 富陨各一份）</li>
 *   <li>离心室：{@code CentrifugalOreData.isConvertible(key)}（0.16.9 的转化表）</li>
 *   <li>繁育仓：原版陨石粉 {@code ae2:sky_dust} / 活性陨</li>
 * </ul>
 *
 * <h2>安全约束</h2>
 * 本类所有方法：{@code level == null}、空栈、{@code BuiltInRegistries} 查不到物品 ——
 * 一律返回 {@code false} 或走回退分支，<b>绝不抛异常</b>。
 * 这些方法会在管道线程 / capability 查询里被调用，抛异常等于给服务器制造一次崩溃。
 */
public final class MeteorRecipeFilter {

    /** 催化室的「活性陨」= 机器唯一认的反应物（催化室配方本身没有 input 字段）。 */
    private static final ResourceLocation LIVING_ID = ResourceLocation.fromNamespaceAndPath("entropy_tech",
            "living_yunkuang");

    /** 惰性解析：注册表在 mod 构造期还没冻结，静态字段初始化时取不到。 */
    private static Item livingItem;
    private static boolean livingLookupDone;

    private MeteorRecipeFilter() {
    }

    @Nullable
    private static Item livingItem() {
        if (!livingLookupDone) {
            livingLookupDone = true;
            livingItem = BuiltInRegistries.ITEM.get(LIVING_ID);
        }
        return livingItem;
    }

    /** 是否活性陨（{@code entropy_tech:living_yunkuang}）。 */
    public static boolean isLivingYunkuang(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        Item item = livingItem();
        return item != null && stack.is(item);
    }

    // ------------------------------------------------------------------ 催生室

    /**
     * 催生室槽 0（活性陨）是否可插入。
     *
     * <p>催化室配方没有 {@code input} 字段（它只描述「某档位下某矿是可能产出」），
     * 所以「以该物品为输入的配方」在这里的等价判定是：
     * <b>该档位存在至少一条催化室配方</b>（或回退池非空）→ 机器确实会用掉活性陨。
     * 档位配方被数据包删光且回退池为空时，机器不会运转，此时也拒绝插入 —— 不放进去白占格子。
     */
    public static boolean acceptsCatalystInput(@Nullable Level level, CatalystTier tier, ItemStack stack) {
        if (!isLivingYunkuang(stack)) {
            return false;
        }
        if (tier == null) {
            return false;
        }
        if (!EntropyRecipeLookup.catalystForTier(level, tier.rich).isEmpty()) {
            return true;
        }
        return !CatalystOrePool.forTier(tier.rich).isEmpty();
    }

    /**
     * 催生室槽 1（期望槽）是否可插入：必须是本档位某条配方能产出的那种陨孕矿。
     *
     * <p>没有 JSON 配方时按 0.16.9 的 {@link CatalystOrePool} 判定。
     */
    public static boolean acceptsExpectedOre(@Nullable Level level, CatalystTier tier, ItemStack stack) {
        if (stack == null || stack.isEmpty() || tier == null) {
            return false;
        }
        String key = oreKeyOf(stack);
        if (key.isEmpty()) {
            return false;
        }
        for (RecipeHolder<CatalystRoomRecipe> holder : EntropyRecipeLookup.catalystForTier(level, tier.rich)) {
            if (key.equals(holder.value().oreKey())) {
                return true;
            }
        }
        return CatalystOrePool.forTier(tier.rich).contains(key);
    }

    /**
     * 催生室流体槽是否接受该流体：<b>只认水与岩浆</b>。
     *
     * <p>催化室每次操作消耗 1000 mB，配方里没有流体字段（流体属于机器本体参数），
     * 所以这里用固定白名单而不是配方驱动 —— 用户 2026-12-10 的要求是「催化室的岩浆 / 水」。
     */
    public static boolean acceptsCatalystFluid(@Nullable AEKey key) {
        if (!(key instanceof AEFluidKey fluidKey)) {
            return false;
        }
        Fluid fluid;
        try {
            fluid = fluidKey.getFluid();
        } catch (RuntimeException e) {
            return false;
        }
        return fluid == Fluids.WATER || fluid == Fluids.LAVA;
    }

    /** {@code entropy_tech:meteor_<key>} → {@code key}；不是陨孕矿返回空串。 */
    public static String oreKeyOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return "";
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null || !"entropy_tech".equals(id.getNamespace())) {
            return "";
        }
        String path = id.getPath();
        return path.startsWith("meteor_") ? path.substring("meteor_".length()) : "";
    }

    // ------------------------------------------------------------------ 繁育仓

    /**
     * 繁育仓槽 0 / 1（催化物，不消耗）是否可插入。
     *
     * <p>规则：任意一条繁育配方声明了 {@code catalyst} 且命中即可。
     * 若所有配方都没写 {@code catalyst}（{@code Ingredient.EMPTY}），回退到 0.16.9 的「只认活性陨」。
     */
    public static boolean acceptsBreedingCatalyst(@Nullable Level level, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        boolean anyDeclared = false;
        for (RecipeHolder<MeteorBreedingRecipe> holder : EntropyRecipeLookup.breedingAll(level)) {
            var catalyst = holder.value().catalyst();
            if (catalyst == null || catalyst.isEmpty()) {
                continue;
            }
            anyDeclared = true;
            if (catalyst.test(stack)) {
                return true;
            }
        }
        return anyDeclared ? false : isLivingYunkuang(stack);
    }

    /**
     * 繁育仓槽 2（被消耗的原料）是否可插入。
     *
     * <p>规则：存在以该物品为 {@code input} 的繁育配方；一条配方都没有时回退 {@code ae2:sky_dust}。
     */
    public static boolean acceptsBreedingInput(@Nullable Level level, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (EntropyRecipeLookup.breedingFor(level, stack).isPresent()) {
            return true;
        }
        if (!EntropyRecipeLookup.breedingAll(level).isEmpty()) {
            return false;
        }
        // 回退：0.16.9 写死的原料
        return stack.is(appeng.core.definitions.AEItems.SKY_DUST.get());
    }

    // ------------------------------------------------------------------ 离心降解室

    /**
     * 离心降解室槽 0（输入）是否可插入。
     *
     * <p>规则：存在以该物品为 {@code input} 的离心配方；一条配方都没有时回退
     * {@code CentrifugalOreData.isConvertible(key)}。
     */
    public static boolean acceptsCentrifugalInput(@Nullable Level level, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (EntropyRecipeLookup.centrifugalFor(level, stack).isPresent()) {
            return true;
        }
        if (!EntropyRecipeLookup.centrifugalAll(level).isEmpty()) {
            return false;
        }
        return CentrifugalOreData.isConvertible(CentrifugalOreData.keyOf(stack));
    }
}
