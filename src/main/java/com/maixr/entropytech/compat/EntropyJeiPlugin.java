package com.maixr.entropytech.compat;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.registry.EntropyBlocks;
import com.maixr.entropytech.registry.EntropyItems;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * JEI 集成 —— 给特殊物品挂介绍页（JEI 里查询物品时显示的那一页）。
 *
 * <p>内容只放两样东西：<b>怎么拿到</b>（配方）和<b>一小段故事</b>。
 * 不放内部 id、配置路径、实现细节 —— 玩家不需要看这些。
 *
 * <p>关于熵变反应仓的配方：AE2 的熵变配方由 {@code ae2jeiintegration} 提供分类，
 * 但那一页只出现在「熵变机械臂」这个催化剂下面。为了让玩家在<b>查物品</b>时也能看到，
 * 这里额外给逆熵陨挂一页说明。
 *
 * <p>JEI 是 compileOnly：没装 JEI 时这个类不会被加载。
 */
@JeiPlugin
public class EntropyJeiPlugin implements IModPlugin {

    @Override
    public ResourceLocation getPluginUid() {
        return EntropyTech.id("jei_plugin");
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new com.maixr.entropytech.compat.jei.MeteorBreedingCategory(
                registration.getJeiHelpers().getGuiHelper()));
        registration.addRecipeCategories(new com.maixr.entropytech.compat.jei.CatalystPoorCategory(
                registration.getJeiHelpers().getGuiHelper()));
        registration.addRecipeCategories(new com.maixr.entropytech.compat.jei.CatalystRichCategory(
                registration.getJeiHelpers().getGuiHelper()));
        registration.addRecipeCategories(new com.maixr.entropytech.compat.jei.CentrifugalCategory(
                registration.getJeiHelpers().getGuiHelper()));
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(
                new net.minecraft.world.item.ItemStack(EntropyBlocks.METEOR_BREEDING_CHAMBER.asItem()),
                com.maixr.entropytech.compat.jei.MeteorBreedingCategory.TYPE);

        // 催化室：贫陨 / 富陨两台都是催化剂
        registration.addRecipeCatalyst(
                new net.minecraft.world.item.ItemStack(EntropyBlocks.POOR_METEOR_CATALYST_ROOM.asItem()),
                com.maixr.entropytech.compat.jei.CatalystPoorCategory.TYPE);
        registration.addRecipeCatalyst(
                new net.minecraft.world.item.ItemStack(EntropyBlocks.RICH_METEOR_CATALYST_ROOM.asItem()),
                com.maixr.entropytech.compat.jei.CatalystRichCategory.TYPE);

        // 离心降解室：一个方块一个分类
        registration.addRecipeCatalyst(
                new net.minecraft.world.item.ItemStack(EntropyBlocks.CENTRIFUGAL_DEGRADATION_ROOM.asItem()),
                com.maixr.entropytech.compat.jei.CentrifugalCategory.TYPE);
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        registerMachineRecipes(registration);
        info(registration, "finale_yunkuang",
                "在末地传送门中投入：",
                "  1 个 压缩陨矿杂质 7x",
                "  1 个 压缩陨矿纯质 7x",
                "门会把两份材料一起吞掉，",
                "然后吐出一枚终焉陨，悬在门上方。",
                "",
                "它落下来的时候没有声音，",
                "像有人替世界关掉了一盏灯。");

        info(registration, "dyedream_yunkuang",
                "在染梦裂隙中投入：",
                "  1 个 压缩陨矿杂质 5x",
                "  1 个 压缩陨矿纯质 5x",
                "裂隙会吞掉材料，再把它吐出来。",
                "",
                "有人醒来之后手里就多了这一块，",
                "他说他记得梦里下过一场石头雨。");

        info(registration, "negentropy_yunkuang",
                "获取方式 · 熵变反应仓",
                "把「压缩陨矿纯质 6x」放进熵变反应仓的输入槽，",
                "把机器切到「熵减」模式，等它跑完即可。",
                "",
                "熵减不是凭空造物 ——",
                "它只是把这六层压进去的东西，" +
                "重新排成了一种更冷、更安静的次序。");

        info(registration, "living_yunkuang",
                "它好像一直在看这边。",
                "",
                "把它带在身上的人说，偶尔会听到一句话，",
                "然后很久都不再有动静。");

        // 陨石繁育仓：机制说明（概率 / 并行 / 耗能）
        add(registration, EntropyBlocks.METEOR_BREEDING_CHAMBER.asItem(),
                "陨石繁育仓 · 工作机制",
                "",
                "左侧两格放「活性陨」——它们不会被消耗，",
                "只用来决定产出概率与并行数。",
                "箭头上方一格放「陨石粉」，每轮消耗 1 个。",
                "右侧输出新的活性陨。",
                "",
                "概率：活性陨少于 10 个时 25%；",
                "  10 → 64 个线性升到 100%；超过 64 恒为 100%。",
                "并行：总数超过 64 后按 (总数/64)^3 增长，",
                "  64 → 1、128 → 8、192 → 27。",
                "",
                "耗能：基础 100 AE / 100 tick。",
                "  加速卡：耗时减半、耗电翻倍；",
                "  能源卡：缓存翻倍、耗电减半。",
                "支持 ME 网络供电与 FE 线缆供电。",
                "",
                "配方 id：entropy_tech:meteor_breeding_chamber_living_yunkuang",
                "（数据包 / KubeJS 可增删改，改完自动生效）");

        add(registration, EntropyBlocks.POOR_METEOR_CATALYST_ROOM.asItem(),
                "贫陨催化室 · 工作机制",
                "",
                "投入：1 个活性陨 + 1000 mB 水（水槽 10 B）。",
                "产出：从「铁镐能挖」的陨孕矿里随机取一种。",
                "",
                "基础概率：每种矿 15%。",
                "把某种陨孕矿放进箭头下方的期望槽，",
                "该矿每 1 个 +2% 概率（最多到 100%），期望槽物品不消耗。",
                "",
                "耗能：4000 AE 缓存，每次 100 AE，基础 100 tick。",
                "卡槽 4 个：加速 / 能源 / 红石。",
                "",
                "配方 id：entropy_tech:catalyst_room_poor_meteor_*",
                "（数据包 / KubeJS 可增删改，改完自动生效）");

        add(registration, EntropyBlocks.RICH_METEOR_CATALYST_ROOM.asItem(),
                "富陨催化室 · 工作机制",
                "",
                "投入：1 个活性陨 + 1000 mB 水（水槽 10 B）。",
                "产出：从「钻石镐才能挖」的陨孕矿里随机取一种。",
                "",
                "基础概率：每种矿 15%。",
                "把某种陨孕矿放进期望槽，每 1 个 +2% 概率（最多 100%），不被消耗。",
                "",
                "耗能：20000 AE 缓存，每次 800 AE，基础 100 tick。",
                "卡槽 6 个：加速 / 能源 / 红石。",
                "",
                "配方 id：entropy_tech:catalyst_room_rich_meteor_*",
                "（数据包 / KubeJS 可增删改，改完自动生效）");

        add(registration, EntropyBlocks.CENTRIFUGAL_DEGRADATION_ROOM.asItem(),
                "离心降解室 · 工作机制",
                "",
                "投入：1 个陨孕矿（meteor_*），一次消耗 1000 FE（= 500 AE）。",
                "产出：3 个对应粗矿；50% +3、25% +3、10% +5；",
                "  30% 再加 3 个同色系、15% 再加 3 个；12.5% 额外 1 个陨石粉。",
                "特殊种类（荧石/染梦石英/红宝石/风行者）走固定组合。",
                "",
                "PH（酸碱度）：n = 非金属加工数 − 金属加工数，",
                "  n≥0 时 PH = 7 + lg(1+n)，n<0 时 PH = 7 − lg(1−n)。",
                "  所以加工越多、PH 变化越慢（对数曲线），范围 0–14。",
                "  PH 每偏离 7 一档：金属快 1.5 倍 / 非金属慢 1.5 倍（反之亦然）。",
                "",
                "5 个卡槽：加速 / 能源 / 红石；支持 ME 与 FE 供电、侧边自动弹出。",
                "",
                "配方 id：entropy_tech:centrifugal_degradation_meteor_*",
                "（数据包 / KubeJS 可增删改，改完自动生效）");

        // 6x 现在是方块物品，不在家族物品表里，单独挂一页
        add(registration, EntropyBlocks.PURE_YUNKUANG_6X.item().get(),
                "这是一块「压得过头」的陨矿纯质。",
                "它只在熵变反应仓里有意义：切到熵减，它会变成逆熵陨。");
    }

    /**
     * 三台机器的加工配方<b>全部来自 {@code RecipeManager}</b>（0.17.0）。
     *
     * <p>JEI 在每次收到配方同步时都会重新调用 {@link #registerRecipes}，此时客户端世界已经存在，
     * 所以这里直接读 {@code Minecraft.getInstance().level} 的配方表：
     * 数据包 / KubeJS 增删改 {@code data/entropy_tech/recipe/*.json}，JEI 面板自动跟着变，
     * <b>不再回读任何硬编码矿池</b>。
     *
     * <p>拿不到客户端世界（极端时序）时退化成空列表并打日志 —— 下一次配方同步会重试，
     * 不会把旧数据混进来。
     */
    private static void registerMachineRecipes(IRecipeRegistration registration) {
        var poor = new java.util.ArrayList<com.maixr.entropytech.content.recipe.CatalystRoomRecipe>();
        var rich = new java.util.ArrayList<com.maixr.entropytech.content.recipe.CatalystRoomRecipe>();
        var centrifugal =
                new java.util.ArrayList<com.maixr.entropytech.content.recipe.CentrifugalDegradationRecipe>();
        var breeding = new java.util.ArrayList<com.maixr.entropytech.content.recipe.MeteorBreedingRecipe>();

        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) {
            EntropyTech.LOGGER.warn("[JEI] 客户端世界尚未就绪，机器配方列表暂为空（下次配方同步会重试）");
        } else {
            com.maixr.entropytech.content.recipe.EntropyRecipeLookup.invalidateCache();
            for (var holder :
                    com.maixr.entropytech.content.recipe.EntropyRecipeLookup.catalystForTier(level, false)) {
                poor.add(holder.value());
            }
            for (var holder :
                    com.maixr.entropytech.content.recipe.EntropyRecipeLookup.catalystForTier(level, true)) {
                rich.add(holder.value());
            }
            for (var holder : com.maixr.entropytech.content.recipe.EntropyRecipeLookup.centrifugalAll(level)) {
                centrifugal.add(holder.value());
            }
            for (var holder : com.maixr.entropytech.content.recipe.EntropyRecipeLookup.breedingAll(level)) {
                breeding.add(holder.value());
            }
        }

        registration.addRecipes(com.maixr.entropytech.compat.jei.CatalystPoorCategory.TYPE, poor);
        registration.addRecipes(com.maixr.entropytech.compat.jei.CatalystRichCategory.TYPE, rich);
        registration.addRecipes(com.maixr.entropytech.compat.jei.CentrifugalCategory.TYPE, centrifugal);
        registration.addRecipes(com.maixr.entropytech.compat.jei.MeteorBreedingCategory.TYPE, breeding);
    }

    private static void info(IRecipeRegistration registration, String itemId, String... lines) {
        var def = EntropyItems.meteor(itemId);
        if (def == null) {
            return;
        }
        add(registration, def.get(), lines);
    }

    private static void add(IRecipeRegistration registration, Item item, String... lines) {
        Component[] components = new Component[lines.length];
        for (int i = 0; i < lines.length; i++) {
            components[i] = Component.literal(lines[i]);
        }
        registration.addIngredientInfo(item, components);
    }
}
