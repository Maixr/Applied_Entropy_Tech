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
 * 原始人调试终端方块：右键打开<b>所在网络</b>的 ME 终端界面。
 *
 * <p><b>「紧贴接入网络」</b>：这个方块自己不是线缆，只有主节点，
 * 必须紧贴另一个网络节点（线缆 / 控制器 / 机器）放置才能连上网；
 * 节点不在线时（没贴网络，或网络没给频道）拒绝打开界面并给出提示，
 * 这样玩家不会打开一个空网络。
 */
public class PrimitiveTerminalBlock extends AEBaseEntityBlock<PrimitiveTerminalBlockEntity> {

    public PrimitiveTerminalBlock(Properties props) {
        super(props);
    }

    /**
     * 朝向：正面（贴图正面 = 模型 north 面）朝向玩家，与原始磁盘驱动器一致。
     *
     * <p><b>为什么用 {@link OrientationStrategies#full()} 而不是 {@code facing()}</b>
     * —— 两者摆放语义完全不同（已逐行读 AE2 源码确认）：
     * <ul>
     *   <li>{@code facing()} → {@code FacingStrategy.getStateForPlacement}：
     *       {@code setFacing(state, context.getClickedFace())}，把 FACING 设成
     *       <b>玩家点击的那个面</b>（即贴着相邻方块的那一面）→ 正面朝<b>背对玩家</b>，屏幕朝里；</li>
     *   <li>{@code full()} → {@code FacingWithSpinStrategy.getStateForPlacement}：
     *       {@code forward = context.getHorizontalDirection().getOpposite()}，
     *       FACING 指向<b>玩家所看的方向</b> → 正面朝向玩家；
     *       玩家俯视/仰视超过 65° 时自动改用 UP/DOWN。</li>
     * </ul>
     * 驱动器用的就是 {@code full()}，终端沿用同一套语义，屏幕才会朝玩家、手感也一致。
     *
     * <p>多出的 spin 对终端无副作用：{@code setOrientation} 固定把 {@code up} 对齐世界 UP，
     * 所以 {@code #top} 始终在顶面、{@code #side} 在水平侧面，只有正/背面绕垂直轴转
     * —— 顺带让玩家能手动转终端。
     */
    @Override
    public IOrientationStrategy getOrientationStrategy() {
        return OrientationStrategies.full();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hitResult) {
        if (level.getBlockEntity(pos) instanceof PrimitiveTerminalBlockEntity terminal) {
            if (!level.isClientSide) {
                if (!terminal.getMainNode().isOnline()) {
                    // 没有紧贴接入网络（或网络没给它频道）：不打开界面。
                    terminal.logOfflineDiagnostics(player);
                    player.displayClientMessage(PrimitiveTerminalUnstable.notOnlineMessage(), true);
                } else {
                    terminal.openMenu(player);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
        return super.useWithoutItem(state, level, pos, player, hitResult);
    }
}
