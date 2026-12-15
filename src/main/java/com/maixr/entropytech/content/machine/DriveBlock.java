package com.maixr.entropytech.content.machine;

import appeng.api.orientation.IOrientationStrategy;
import appeng.api.orientation.OrientationStrategies;
import appeng.block.AEBaseEntityBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 磁盘驱动器方块 —— 四个档次（2/4/6/8 格）共用这一个类。
 *
 * <p><b>为什么不再用 blockstate 属性表示"哪个格子插了元件"</b>：
 * 2 格时用两个布尔属性只需 2^2 = 4 种变体，但 8 格就是 2^8 = 256 种，
 * 再乘 6 朝向 × 4 spin = <b>6144 个 blockstate 变体</b>，无论维护还是加载都不现实。
 * 因此槽位外观改由 {@code DriveSlotsRenderer}（BlockEntityRenderer）绘制 ——
 * 它直接读方块实体的 {@code getCellItem(slot)}，槽位数与朝向都不再影响 blockstate。
 *
 * <p>保留 {@link OrientationStrategies#full()}：驱动器内部有左右之分（两列），
 * 需要 facing + spin 才能把元件格摆正。
 */
public class DriveBlock extends AEBaseEntityBlock<PrimitiveDriveBlockEntity> {

    private final DriveTier tier;

    public DriveBlock(Properties props, DriveTier tier) {
        super(props);
        this.tier = tier;
    }

    /** 本方块属于哪个档次（槽位数 / 贴图目录）。 */
    public DriveTier getTier() {
        return this.tier;
    }

    @Override
    public IOrientationStrategy getOrientationStrategy() {
        return OrientationStrategies.full();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hitResult) {
        if (level.getBlockEntity(pos) instanceof PrimitiveDriveBlockEntity drive) {
            if (!level.isClientSide) {
                drive.openMenu(player);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useWithoutItem(state, level, pos, player, hitResult);
    }
}
