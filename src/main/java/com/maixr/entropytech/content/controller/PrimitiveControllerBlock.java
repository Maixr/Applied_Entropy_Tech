package com.maixr.entropytech.content.controller;

import com.maixr.entropytech.registry.EntropyBlocks;

import appeng.block.networking.ControllerBlock;
import appeng.blockentity.networking.ControllerBlockEntity;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;
import appeng.menu.me.networktool.NetworkStatusMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 控制器方块 —— 四个档次共用（原始 / 粗糙 / 缺陷 / 简易）。
 *
 * <p><b>为什么方块可以继承 {@link ControllerBlock} 而不违反约束</b>：约束要求的是
 * <b>方块实体</b>复用 {@code ControllerBlockEntity} 本身。方块类型与实体类型是两件独立的事
 * —— {@code EntropyBlockEntities} 把实体类型直接绑到 {@code ControllerBlockEntity.class}，
 * 这里继承 {@link ControllerBlock} 只是为了拿到两个状态属性与「破坏时把
 * {@code blockentity_data} 写进掉落物」的 AE2 行为，让控制器重放后
 * {@code savedData}（频道路由）得以还原。
 *
 * <h2>⭐ 衔接纹理（本来完全没有，本轮修好）</h2>
 * AE2 的 {@link ControllerBlock} 用 {@code CONTROLLER_TYPE} 属性表达多方块外形：
 * {@code block}（单块）/ {@code column_x|y|z}（某轴上的柱体）/ {@code inside_a|b}（≥2 轴上的内部块），
 * blockstate 据此切换模型，从而让连成一排的控制器看起来是一根连续的柱子。
 *
 * <p><b>但 AE2 的判定只认它自己</b>：
 * <pre>
 *   // appeng.block.networking.ControllerBlock
 *   private static boolean isController(LevelAccessor level, int x, int y, int z) {
 *       return level.getBlockState(new BlockPos(x, y, z)).is(AEBlocks.CONTROLLER.block());
 *   }
 * </pre>
 * 也就是说：<b>本模组的控制器在 AE2 眼里从来不是「相邻的控制器」</b> ——
 * 无论怎么摆，{@code CONTROLLER_TYPE} 永远是 {@code block}，
 * 连成一排也不会有任何衔接效果（这正是用户反馈的问题）。
 *
 * <p><b>修法</b>：{@code getControllerType} 是 AE2 的 {@code private} 方法，无法覆盖，
 * 所以本类自己重新实现一份等价逻辑，只把「什么算控制器」改为
 * {@link PrimitiveControllerChannelSupport#isController(BlockState)} ——
 * 即<b>本模组的任意档次控制器都算</b>，因此同档次、跨档次都能衔接成柱。
 * 判定维度、{@code inside_a/b} 的坐标奇偶规则等细节逐条照抄 AE2，保证外形规则一致。
 *
 * <p><b>刻意不与 AE2 原版控制器衔接</b>：那两者的频道/电力模型完全不同，
 * 混拼会让玩家误以为它们属于同一个多方块。分开判定语义更清晰。
 */
public class PrimitiveControllerBlock extends ControllerBlock {

    public PrimitiveControllerBlock() {
        super();
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.entropytech$controllerType(this.defaultBlockState(), context.getLevel(),
                context.getClickedPos());
    }

    @Override
    public BlockState updateShape(BlockState state, Direction facing, BlockState facingState, LevelAccessor level,
            BlockPos pos, BlockPos facingPos) {
        // 邻居变化时重算外形：这样才能在玩家扩展/拆掉柱体时立刻切换衔接纹理。
        return this.entropytech$controllerType(state, level, pos);
    }

    /**
     * 方块被放下时重算外形。
     *
     * <p><b>为什么光有 {@code getStateForPlacement} 不够</b>：那条路径只有
     * 「玩家手持物品右键放置」才会走。而 {@code /setblock}、结构生成（含 GameTest 的
     * {@code helper.setBlock}）、以及任何直接调 {@code Level.setBlock} 的代码
     * <b>都不经过它</b> —— 它们走 {@code LevelChunk.setBlockState()}，
     * 那里调用的是 {@link net.minecraft.world.level.block.Block#onPlace}。
     *
     * <p>缺了这个钩子会造成一个<b>很容易漏掉的不一致</b>：
     * 玩家手动摆柱子能看到衔接纹理，但用指令/结构/复制粘贴摆出来的柱子永远是单块外观。
     * （这也是本模组的 GameTest 一开始失败的原因 —— 测试用 {@code helper.setBlock}，
     * 恰好走的是这条没有覆盖的路径，于是测出了真实缺陷。）
     *
     * <p>注意 {@code onPlace} 里直接 {@code setBlock} 会重入，所以只改状态属性；
     * {@code level.setBlock(pos, newState, 2)} 的标志 2 = 只发给客户端、不触发邻居更新，
     * 避免无限递归。
     */
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (level.isClientSide) {
            return;
        }
        BlockState updated = this.entropytech$controllerType(state, level, pos);
        if (updated != state) {
            // 标志 2：更新客户端、不引发邻居 {@code updateShape} 连锁（否则会递归）。
            level.setBlock(pos, updated, 2);
        }
    }

    /**
     * 计算多方块外形 —— 与 AE2 的 {@code getControllerType} 等价，
     * 唯一区别是「相邻方块算不算控制器」的判定口径（见类文档）。
     */
    private BlockState entropytech$controllerType(BlockState baseState, LevelAccessor level, BlockPos pos) {
        ControllerRenderType type = ControllerRenderType.block;

        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        boolean xx = isOurController(level, x - 1, y, z) && isOurController(level, x + 1, y, z);
        boolean yy = isOurController(level, x, y - 1, z) && isOurController(level, x, y + 1, z);
        boolean zz = isOurController(level, x, y, z - 1) && isOurController(level, x, y, z + 1);

        if (xx && !yy && !zz) {
            type = ControllerRenderType.column_x;
        } else if (!xx && yy && !zz) {
            type = ControllerRenderType.column_y;
        } else if (!xx && !yy && zz) {
            type = ControllerRenderType.column_z;
        } else if ((xx ? 1 : 0) + (yy ? 1 : 0) + (zz ? 1 : 0) >= 2) {
            // AE2 用「坐标绝对值之和的奇偶」决定内部块用 a 还是 b，
            // 目的是让相邻的内部块错开、拼出连续的内部纹理。这里照抄。
            int v = (Math.abs(x) + Math.abs(y) + Math.abs(z)) % 2;
            type = v == 0 ? ControllerRenderType.inside_a : ControllerRenderType.inside_b;
        }

        return baseState.setValue(CONTROLLER_TYPE, type);
    }

    /** 该位置是不是<b>本模组</b>的控制器（任意档次）。 */
    private static boolean isOurController(LevelAccessor level, int x, int y, int z) {
        return PrimitiveControllerChannelSupport.isController(
                level.getBlockState(new BlockPos(x, y, z)));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hitResult) {
        if (level.getBlockEntity(pos) instanceof ControllerBlockEntity be) {
            if (!level.isClientSide) {
                MenuOpener.open(NetworkStatusMenu.CONTROLLER_TYPE, player, MenuLocators.forBlockEntity(be));
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useWithoutItem(state, level, pos, player, hitResult);
    }
}
