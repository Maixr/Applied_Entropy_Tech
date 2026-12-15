package com.maixr.entropytech.content.meteor;

import appeng.block.AEBaseEntityBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

/** 离心降解室方块（POWERED 决定 on/off 模型；朝向交给 AE2 策略，不再自己 add FACING）。 */
public class CentrifugalDegradationRoomBlock extends AEBaseEntityBlock<CentrifugalDegradationRoomBlockEntity> {

    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    public CentrifugalDegradationRoomBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.defaultBlockState()
                .setValue(FACING, net.minecraft.core.Direction.NORTH)
                .setValue(POWERED, false));
    }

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
        if (level.getBlockEntity(pos) instanceof CentrifugalDegradationRoomBlockEntity be) {
            be.updatePoweredState();
        }
    }

    /**
     * 右键打开界面。
     *
     * <p>历史缺陷：0.15.1 首版忘了覆写这个方法，方块继承了 AE2 的默认行为 →
     * 右键毫无反应（没有报错、日志也干净，所以自动化测试全绿也没发现）。
     */
    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
            net.minecraft.world.entity.player.Player player, net.minecraft.world.phys.BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof CentrifugalDegradationRoomBlockEntity be) {
            // 0.18.0：菜单构造 / initMenu 的异常不许冒到服务端线程（否则玩家被静默踢掉）
            return MachineInteraction.openMenuSafely("离心降解室", level, () ->
                    appeng.menu.MenuOpener.open(CentrifugalDegradationRoomMenu.TYPE, player,
                            appeng.menu.locator.MenuLocators.forBlockEntity(be)));
        }
        return super.useWithoutItem(state, level, pos, player, hit);
    }
    @Override
    protected BlockState updateBlockStateFromBlockEntity(BlockState currentState,
            CentrifugalDegradationRoomBlockEntity be) {
        return currentState.setValue(POWERED, be.isPoweredNow());
    }
}