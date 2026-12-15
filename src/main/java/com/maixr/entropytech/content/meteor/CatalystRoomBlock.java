package com.maixr.entropytech.content.meteor;

import appeng.block.AEBaseEntityBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** 贫陨 / 富陨催化室方块。 */
public class CatalystRoomBlock extends AEBaseEntityBlock<CatalystRoomBlockEntity> {

    /** 水平朝向（四个方向）。 */
    /** 通电状态（决定用 on/off 模型）。 */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty POWERED =
            net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED;

    public static final net.minecraft.world.level.block.state.properties.DirectionProperty FACING =
            net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;

    private final CatalystTier tier;

    public CatalystRoomBlock(Properties properties, CatalystTier tier) {
        super(properties);
        this.tier = tier;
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
        if (level.getBlockEntity(pos) instanceof CatalystRoomBlockEntity be) {
            be.updatePoweredState();
        }
    }

    @Override
    protected net.minecraft.world.level.block.state.BlockState updateBlockStateFromBlockEntity(
            net.minecraft.world.level.block.state.BlockState currentState, CatalystRoomBlockEntity be) {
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

    public CatalystTier getTier() {
        return tier;
    }



    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        // 手持桶 / 液体容器右键：先尝试补水或取水。
        // 0.18.0：这一段也包防御 —— FluidUtil 会走到我们自己注册的 IFluidHandler，
        // 一旦那里抛异常，交互链路会一路冒到服务器（表现就是"被踢"）。
        boolean[] handled = new boolean[1];
        MachineInteraction.guard("催化室流体桶交互", () -> handled[0] =
                net.neoforged.neoforge.fluids.FluidUtil.interactWithFluidHandler(
                        player, player.getUsedItemHand(), level, pos, null));
        if (handled[0]) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (level.getBlockEntity(pos) instanceof CatalystRoomBlockEntity be) {
            return MachineInteraction.openMenuSafely("催化室", level, () ->
                    appeng.menu.MenuOpener.open(tier == CatalystTier.POOR
                            ? CatalystRoomMenu.TYPE_POOR : CatalystRoomMenu.TYPE_RICH, player,
                            appeng.menu.locator.MenuLocators.forBlockEntity(be)));
        }
        return super.useWithoutItem(state, level, pos, player, hit);
    }
}
