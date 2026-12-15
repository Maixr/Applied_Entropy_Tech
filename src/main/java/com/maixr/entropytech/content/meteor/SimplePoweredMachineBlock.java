package com.maixr.entropytech.content.meteor;

import appeng.block.AEBaseEntityBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

/** 只用 on/off 贴图区分的机器方块（熵能催化室 / 离心降解室）。 */
public class SimplePoweredMachineBlock extends AEBaseEntityBlock<SimplePoweredMachineBlockEntity> {

    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    public SimplePoweredMachineBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.defaultBlockState()
                .setValue(FACING, Direction.NORTH)
                .setValue(POWERED, false));
    }

    /** AE2 标准水平朝向策略：属性由 AE2 提供（HORIZONTAL_FACING），我们不再自己 add。 */
    @Override
    public appeng.api.orientation.IOrientationStrategy getOrientationStrategy() {
        return appeng.api.orientation.OrientationStrategies.horizontalFacing();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(POWERED);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
            BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (level.getBlockEntity(pos) instanceof SimplePoweredMachineBlockEntity be) {
            be.updatePoweredState();
        }
    }

    @Override
    protected BlockState updateBlockStateFromBlockEntity(BlockState currentState, SimplePoweredMachineBlockEntity be) {
        return currentState.setValue(POWERED, be.isPoweredNow());
    }
}
