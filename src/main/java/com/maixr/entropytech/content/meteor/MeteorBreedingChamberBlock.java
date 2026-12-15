package com.maixr.entropytech.content.meteor;

import appeng.block.AEBaseEntityBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** 陨石繁育仓（方块）。 */
public class MeteorBreedingChamberBlock extends AEBaseEntityBlock<MeteorBreedingChamberBlockEntity> {

    /** 水平朝向（四个方向）。 */
    /** 通电状态（决定用 on/off 模型）。 */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty POWERED =
            net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED;

    public static final net.minecraft.world.level.block.state.properties.DirectionProperty FACING =
            net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;

    public MeteorBreedingChamberBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.defaultBlockState()
                .setValue(FACING, net.minecraft.core.Direction.NORTH)
                .setValue(POWERED, false));
    }

    /** AE2 会在节点就绪时调用它，把方块状态刷成 on/off 模型。 */
    /** 照 IO 端口：邻居变化时刷新一次通电状态。 */
    @Override
    protected void neighborChanged(net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.Block neighborBlock, net.minecraft.core.BlockPos neighborPos,
            boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (level.getBlockEntity(pos) instanceof MeteorBreedingChamberBlockEntity be) {
            be.updatePoweredState();
        }
    }

    @Override
    protected net.minecraft.world.level.block.state.BlockState updateBlockStateFromBlockEntity(
            net.minecraft.world.level.block.state.BlockState currentState, MeteorBreedingChamberBlockEntity be) {
        return currentState.setValue(POWERED, be.isPoweredNow());
    }

    /** AE2 标准水平朝向策略：属性由 AE2 提供（HORIZONTAL_FACING），我们不再自己 add。 */
    @Override
    public appeng.api.orientation.IOrientationStrategy getOrientationStrategy() {
        return appeng.api.orientation.OrientationStrategies.horizontalFacing();
    }

    @Override
    protected void createBlockStateDefinition(
            net.minecraft.world.level.block.state.StateDefinition.Builder<net.minecraft.world.level.block.Block,
                    net.minecraft.world.level.block.state.BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(POWERED);
    }



    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof MeteorBreedingChamberBlockEntity be) {
            // 0.18.0：菜单构造 / initMenu 的异常不许冒到服务端线程（否则玩家被静默踢掉）
            return MachineInteraction.openMenuSafely("陨石繁育仓", level, () ->
                    appeng.menu.MenuOpener.open(MeteorBreedingChamberMenu.TYPE, player,
                            appeng.menu.locator.MenuLocators.forBlockEntity(be)));
        }
        return super.useWithoutItem(state, level, pos, player, hit);
    }
}
