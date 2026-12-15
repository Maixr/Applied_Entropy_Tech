package com.maixr.entropytech.gametest;

import java.util.List;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.registry.EntropyBlocks;

import appeng.core.definitions.BlockDefinition;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 方块被破坏时能否掉落自己。
 *
 * <h2>为什么需要这条测试</h2>
 * {@code Block.getDrops(...)} 依赖方块的<b>战利品表</b>
 * （{@code data/<ns>/loot_table/blocks/<name>.json}）。
 * 没有战利品表时它返回<b>空列表</b> —— 不报错、不告警、日志干净，
 * 玩家挖掉方块却发现<strong>什么都不掉</strong>，只能重新合成。
 *
 * <p>本模组曾经只有 {@code primitive_generator} 有战利品表（那是为发电机单独加的），
 * 其余方块全部缺失。这条测试把「每个可合成方块都必须掉落自己」钉死。
 *
 * <p><b>为什么用 {@code getDrops} 而不是「真的挖一下」</b>：
 * {@code getDrops} 是 {@code Block.popResourceFromDestruction} / 爆炸掉落 /
 * 玩家挖掘三条路径的共同底层，测它等于同时覆盖三条路径。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BlockDropGameTest {

    private BlockDropGameTest() {
    }

    /** 应当能掉落自己的方块。 */
    private static List<BlockDefinition<?>> blocks() {
        return List.of(
                EntropyBlocks.PRIMITIVE_CONTROLLER,
                EntropyBlocks.FLAWED_CONTROLLER,
                EntropyBlocks.ROUGH_CONTROLLER,
                EntropyBlocks.SIMPLE_CONTROLLER,
                EntropyBlocks.PRIMITIVE_DRIVE,
                EntropyBlocks.FLAWED_DRIVE,
                EntropyBlocks.ROUGH_DRIVE,
                EntropyBlocks.SIMPLE_DRIVE,
                EntropyBlocks.PRIMITIVE_TERMINAL,
                EntropyBlocks.PRIMITIVE_GENERATOR,
                // 本轮新增的两个终端
                EntropyBlocks.FLAWED_PATTERN_TERMINAL,
                EntropyBlocks.ROUGH_CRAFTING_TERMINAL);
    }

    /**
     * <b>核心</b>：每个方块都必须至少掉出一个自己。
     *
     * <p>用真实的 {@code serverLevel} 与方块状态，走的就是玩家挖掘时的同一段逻辑。
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void everyBlockDropsItself(GameTestHelper helper) {
        var level = helper.getLevel();
        StringBuilder missing = new StringBuilder();

        for (BlockDefinition<?> def : blocks()) {
            Block block = def.block();
            BlockState state = block.defaultBlockState();
            BlockPos pos = new BlockPos(1, 1, 1);
            // getDrops 需要方块实体在场时才会附加「拆解数据」，
            // 但这里只关心「掉不掉自己」，所以放一个真实方块即可。
            helper.setBlock(pos, block);

            List<ItemStack> drops = Block.getDrops(helper.getBlockState(pos), level, pos,
                    helper.getBlockEntity(pos));

            boolean dropsItself = false;
            for (ItemStack drop : drops) {
                if (def.is(drop)) {
                    dropsItself = true;
                    break;
                }
            }
            if (!dropsItself) {
                var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block);
                missing.append("\n  - ").append(id).append("：掉落物=")
                        .append(drops.isEmpty() ? "（空）" : drops.toString());
            }

            // 清掉，避免影响下一个
            helper.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR);
        }

        if (missing.length() > 0) {
            helper.fail("以下方块被破坏时<b>不会掉落自己</b>：" + missing
                    + "\n（缺 data/entropy_tech/loot_table/blocks/<方块名>.json。"
                    + "没有战利品表时 getDrops 返回空列表 —— 不报错、日志干净，"
                    + "玩家挖掉才发现什么都不掉。）");
            return;
        }
        helper.succeed();
    }
}
