package com.maixr.entropytech.content.block;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

/**
 * 残陨矿 —— 挖开掉陨石粉，小概率崩出一块活性陨（挖到活性陨时会炸一下）。
 *
 * <h2>为什么掉落写在代码里而不是战利品表</h2>
 * 需求是「3~12 个陨石粉 + 1% 活性陨，两者都吃时运」。
 * 战利品表能表达数量区间和时运加成，但「按等级提高百分比概率」没有现成 provider，
 * 硬凑要么造假数据、要么写自定义战利品函数 —— 都不如两行纯函数直接。
 * 抽成 {@link #dustCount} / {@link #rollLiving} 之后还能被 GameTest 直接测。
 *
 * <h2>爆炸顺序</h2>
 * 先炸、再掉东西。反过来的话冲击波会把刚掉出来的陨石粉和活性陨掀飞甚至炸没，
 * 玩家会觉得「爆了但什么都没拿到」。
 */
public class CanyunOreBlock extends Block {

    /** 陨石粉数量区间（不含时运加成）。 */
    public static final int MIN_DUST = 3;
    public static final int MAX_DUST = 12;
    /** 活性陨基础概率；每级时运再 +1%。 */
    public static final float LIVING_BASE_CHANCE = 0.01F;
    /** 爆炸半径。 */
    public static final float EXPLOSION_RADIUS = 3.0F;

    private static Item skyDustCache;
    private static Item livingCache;

    public CanyunOreBlock(Properties properties) {
        super(properties);
    }

    private static Item skyDust() {
        if (skyDustCache == null) {
            skyDustCache = net.minecraft.core.registries.BuiltInRegistries.ITEM
                    .get(ResourceLocation.parse("ae2:sky_dust"));
        }
        return skyDustCache;
    }

    private static Item living() {
        if (livingCache == null) {
            livingCache = net.minecraft.core.registries.BuiltInRegistries.ITEM
                    .get(ResourceLocation.parse("entropy_tech:living_yunkuang"));
        }
        return livingCache;
    }

    /**
     * 陨石粉数量：3~12 均匀，再叠加时运（每级 0~level 的额外加成，和原版矿石一个手感）。
     * 纯函数，测试里喂固定 seed 就能断言范围。
     */
    public static int dustCount(RandomSource random, int fortune) {
        int base = MIN_DUST + random.nextInt(MAX_DUST - MIN_DUST + 1);
        int bonus = fortune <= 0 ? 0 : random.nextInt(fortune + 1);
        return base + bonus;
    }

    /** 是否掉活性陨：1% 基础，每级时运 +1%。 */
    public static boolean rollLiving(RandomSource random, int fortune) {
        float chance = LIVING_BASE_CHANCE * (1 + Math.max(0, fortune));
        return random.nextFloat() < chance;
    }

    /** 读工具上的时运等级；没有工具返回 0。 */
    public static int fortuneOf(Level level, ItemStack tool) {
        if (tool == null || tool.isEmpty()) {
            return 0;
        }
        var registry = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        return EnchantmentHelper.getItemEnchantmentLevel(
                registry.getHolderOrThrow(Enchantments.FORTUNE), tool);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        // 这里只出陨石粉；活性陨在 playerDestroy 里单独掉（那边才知道要不要先爆炸）
        Item dust = skyDust();
        if (dust == Items.AIR) {
            return List.of();
        }
        int fortune = fortuneOf(params.getLevel(), params.getOptionalParameter(LootContextParams.TOOL));
        return List.of(new ItemStack(dust, dustCount(params.getLevel().random, fortune)));
    }

    @Override
    public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state, BlockEntity blockEntity,
                              ItemStack tool) {
        if (level.isClientSide) {
            super.playerDestroy(level, player, pos, state, blockEntity, tool);
            return;
        }
        int fortune = fortuneOf(level, tool);
        boolean living = rollLiving(level.random, fortune);

        if (living) {
            // 先炸，再掉东西 —— 否则冲击波会把奖励掀飞
            level.explode(null, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                    EXPLOSION_RADIUS, Level.ExplosionInteraction.NONE);
        }

        super.playerDestroy(level, player, pos, state, blockEntity, tool);

        if (living) {
            Item item = living();
            if (item != Items.AIR) {
                Block.popResource(level, pos, new ItemStack(item));
            }
        }
    }

    /** 方便测试：这个方块能不能被徒手挖出东西（原版矿石语义 —— 需要正确工具）。 */
    public static boolean dropsWith(ServerLevel level, BlockPos pos, BlockState state, Player player) {
        return state.canHarvestBlock(level, pos, player);
    }
}
