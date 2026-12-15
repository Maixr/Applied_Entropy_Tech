package com.maixr.entropytech.content.crafting;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.registry.EntropyBlocks;
import com.maixr.entropytech.registry.EntropyItems;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * 陨算盘右键烈焰人燃烧室 → 转化为烈焰人自习室（原方块被替换，保留朝向与加热档位）。
 *
 * <p>用户 2026-11-16 定：手持右键；参照 Create 的 item_application 语义（应用物消耗 1 个，创造模式不消耗）。
 */
@EventBusSubscriber(modid = EntropyTech.MOD_ID)
public final class AbacusConversion {

    public static final String BURNER_ID = "create:blaze_burner";

    private AbacusConversion() {
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        if (convert(event.getLevel(), event.getPos(), event.getEntity(), event.getItemStack())) {
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
        }
    }

    /** @return 是否发生了转化（供事件与 GameTest 共用）。 */
    public static boolean convert(Level level, BlockPos pos, Player player, ItemStack held) {
        if (level == null || level.isClientSide() || held == null
                || !held.is(EntropyItems.METEOR_ABACUS.get())) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (!BURNER_ID.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString())) {
            return false;
        }

        BlockState converted = EntropyBlocks.BLAZE_STUDY_ROOM.block().defaultBlockState();
        if (state.hasProperty(BlazeBurnerBlock.FACING) && converted.hasProperty(BlazeBurnerBlock.FACING)) {
            converted = converted.setValue(BlazeBurnerBlock.FACING, state.getValue(BlazeBurnerBlock.FACING));
        }
        if (state.hasProperty(BlazeBurnerBlock.HEAT_LEVEL) && converted.hasProperty(BlazeBurnerBlock.HEAT_LEVEL)) {
            converted = converted.setValue(BlazeBurnerBlock.HEAT_LEVEL, state.getValue(BlazeBurnerBlock.HEAT_LEVEL));
        }
        level.setBlock(pos, converted, 3);
        if (player == null || !player.isCreative()) {
            held.shrink(1);
        }
        return true;
    }
}