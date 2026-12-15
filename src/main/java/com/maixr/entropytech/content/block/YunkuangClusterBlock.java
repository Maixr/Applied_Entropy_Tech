package com.maixr.entropytech.content.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 十字交叉模型的装饰方块（像草/树苗那样），用来给纯物品套一个「方块形态」。
 *
 * <h2>为什么需要它</h2>
 * AE2 的熵变配方只认方块状态：ae2cs 的熵变反应仓里明确写了
 * <pre>
 *   if (key instanceof AEItemKey itemKey &amp;&amp; itemKey.getItem() instanceof BlockItem bi) {
 *       state = bi.getBlock().defaultBlockState();
 *   }
 * </pre>
 * 也就是<b>输入槽里的物品必须是 BlockItem</b>，否则永远匹配不到配方。
 * 所以「压缩陨矿纯质 6x」从纯物品改成了这个方块的方块物品。
 *
 * <h2>为什么不挡人</h2>
 * 它只是为了让机器认得出来，正常玩法不会去摆放它。
 * 没有碰撞箱、空手即破、随便放哪儿都能立住 —— 免得玩家误放之后还要挖掉。
 */
public class YunkuangClusterBlock extends Block {

    /**
     * 轮廓/选中框——必须有体积。
     *
     * <p>踩过的坑：这里一开始写的是 {@code Shapes.empty()}，结果方块**放下去点不中**：
     * 射线检测用的是 shape，空 shape 等于「没有可点击区域」，
     * 于是既没有选中框、也挖不掉，玩家只能看着它杵在那儿。
     * 用原版 {@code BushBlock} 的那个 4x4 立柱框即可（不挡路由 {@code noCollission()} 保证）。
     */
    private static final VoxelShape SHAPE = Block.box(2.0D, 0.0D, 2.0D, 14.0D, 13.0D, 14.0D);

    public YunkuangClusterBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected boolean canSurvive(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos) {
        // 原版草方块要求脚下是泥土类；这里放开，允许贴在任意方块上
        return true;
    }
}