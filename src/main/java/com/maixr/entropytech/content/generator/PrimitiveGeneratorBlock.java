package com.maixr.entropytech.content.generator;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import appeng.api.orientation.BlockOrientation;
import appeng.api.orientation.IOrientationStrategy;
import appeng.api.orientation.OrientationStrategies;
import appeng.api.orientation.RelativeSide;
import appeng.block.AEBaseEntityBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition.Builder;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 俺寻思能发电机方块 —— 结构与行为照抄 AE2 的
 * {@code appeng.block.networking.CrystalResonanceGeneratorBlock}：
 * <ul>
 *   <li>朝向策略 {@link OrientationStrategies#facing()}（6 个朝向，放置时朝玩家点击的那一面）；</li>
 *   <li>实现 {@link SimpleWaterloggedBlock}（可被水淹没，且水流逻辑正确）；</li>
 *   <li>造型是「底座 + 中间立柱 + 四边菱形柱」的非满方块，因此照抄原版重写了
 *       {@link #getShape}/{@link #getCollisionShape} 与 {@link #propagatesSkylightDown}；</li>
 *   <li>方块属性由注册处传入 {@code props().noOcclusion().forceSolidOn()}
 *       （{@code noOcclusion} 是这种非满方块不产生面剔除的必要条件）。</li>
 * </ul>
 * 贴图/模型是从 AE2 原版 {@code ae2:block/crystal_resonance_generator} 复制改名而来
 * （见回报中的路径对照清单），用户后续会自行替换。
 */
public class PrimitiveGeneratorBlock extends AEBaseEntityBlock<PrimitiveGeneratorBlockEntity>
        implements SimpleWaterloggedBlock {

    private static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    public PrimitiveGeneratorBlock(Properties props) {
        super(props);
        this.registerDefaultState(this.defaultBlockState().setValue(WATERLOGGED, false));
    }

    @Override
    protected void createBlockStateDefinition(Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(WATERLOGGED);
    }

    // ------------------------------------------------------------------ 造型（照抄原版）

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return getVoxelShape(state);
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return getVoxelShape(state);
    }

    @NotNull
    private VoxelShape getVoxelShape(BlockState state) {
        BlockOrientation orientation = this.getOrientation(state);
        Direction forward = orientation.getSide(RelativeSide.FRONT);

        double minX = 0.0;
        double minY = 0.0;
        double minZ = 0.0;
        double maxX = 1.0;
        double maxY = 1.0;
        double maxZ = 1.0;

        switch (forward) {
            case DOWN -> {
                minX = 0.125;
                minZ = 0.125;
                maxX = 0.875;
                maxZ = 0.875;
                minY = 0.0625;
                maxY = 1.0;
            }
            case EAST -> {
                minY = 0.125;
                minZ = 0.125;
                maxY = 0.875;
                maxZ = 0.875;
                minX = 0.0;
                maxX = 0.9375;
            }
            case NORTH -> {
                minX = 0.125;
                minY = 0.125;
                maxX = 0.875;
                maxY = 0.875;
                minZ = 0.0625;
                maxZ = 1.0;
            }
            case SOUTH -> {
                minX = 0.125;
                minY = 0.125;
                maxX = 0.875;
                maxY = 0.875;
                minZ = 0.0;
                maxZ = 0.9375;
            }
            case UP -> {
                minX = 0.125;
                minZ = 0.125;
                maxX = 0.875;
                maxZ = 0.875;
                minY = 0.0;
                maxY = 0.9375;
            }
            case WEST -> {
                minY = 0.125;
                minZ = 0.125;
                maxY = 0.875;
                maxZ = 0.875;
                minX = 0.0625;
                maxX = 1.0;
            }
            default -> {
                // 不会发生：Direction 只有六个值。
            }
        }

        return Shapes.create(new AABB(minX, minY, minZ, maxX, maxY, maxZ));
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter reader, BlockPos pos) {
        return true;
    }

    @Override
    public IOrientationStrategy getOrientationStrategy() {
        return OrientationStrategies.facing();
    }

    // ------------------------------------------------------------------ 含水（照抄原版）

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        FluidState fluidState = context.getLevel().getFluidState(context.getClickedPos());
        return super.getStateForPlacement(context).setValue(WATERLOGGED, fluidState.getType() == Fluids.WATER);
    }

    @Override
    public FluidState getFluidState(BlockState blockState) {
        return blockState.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(blockState);
    }

    @Override
    public BlockState updateShape(BlockState blockState, Direction facing, BlockState facingState, LevelAccessor level,
            BlockPos currentPos, BlockPos facingPos) {
        if (blockState.getValue(WATERLOGGED)) {
            level.scheduleTick(currentPos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return super.updateShape(blockState, facing, facingState, level, currentPos, facingPos);
    }
}
