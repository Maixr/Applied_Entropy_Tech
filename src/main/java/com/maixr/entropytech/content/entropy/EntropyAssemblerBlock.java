package com.maixr.entropytech.content.entropy;

import appeng.block.AEBaseEntityBlock;

import net.minecraft.core.BlockPos;

/**
 * 逆熵装配反应室（方块）。
 *
 * <p>逻辑全在 {@link EntropyAssemblerBlockEntity}；本类只负责方块本体与朝向。
 * 贴图是「黑化的分子装配室」（{@code entropy_assembler_side/top/front}）。
 */
public class EntropyAssemblerBlock extends AEBaseEntityBlock<EntropyAssemblerBlockEntity> {

    public EntropyAssemblerBlock(Properties properties) {
        super(properties);
    }

    /**
     * 镂空模型必须声明「不产生遮挡形状」。
     *
     * <p>AE2 的 {@code AEBaseEntityBlock} 会把机器当成完整立方体，
     * 于是相邻方块贴着我们的那一面会被剔除（表现为"能看到相邻方块内部/缝隙"）。
     * 返回空形状后，邻居的面就会正常渲染 —— 和原版玻璃同样的机制。
     */
    @Override
    public net.minecraft.world.phys.shapes.VoxelShape getOcclusionShape(
            net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.BlockGetter level, BlockPos pos) {
        return net.minecraft.world.phys.shapes.Shapes.empty();
    }

    /** 允许天光穿透（玻璃同样返回 true）。 */
    @Override
    public boolean propagatesSkylightDown(net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.entity.player.Player player, net.minecraft.world.phys.BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof EntropyAssemblerBlockEntity assembler) {
            if (!level.isClientSide) {
                assembler.openMenu(player);
            }
            return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useWithoutItem(state, level, pos, player, hit);
    }

}