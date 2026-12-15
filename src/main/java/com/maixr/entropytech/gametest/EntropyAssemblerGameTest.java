package com.maixr.entropytech.gametest;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.entropy.EntropyAssemblerBlockEntity;
import com.maixr.entropytech.registry.EntropyBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 逆熵装配反应室的基础回归：能放下、方块实体类型正确、初始状态干净。
 *
 * <p>完整的拆解 + 产熵 + 自爆流程要在有电的 ME 网络里跑，留给后续的联网冒烟测试。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EntropyAssemblerGameTest {

    private EntropyAssemblerGameTest() {
    }

    /** 放下方块后必须能取到正确的方块实体，且初始缓存/引信都是 0。 */
    @GameTest(template = "empty")
    public static void blockPlaced(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, EntropyBlocks.ENTROPY_ASSEMBLER.block());
        var be = helper.getBlockEntity(pos);
        if (!(be instanceof EntropyAssemblerBlockEntity assembler)) {
            helper.fail("方块实体类型不对: " + be);
            return;
        }
        if (assembler.getEntropyBuffer() != 0) {
            helper.fail("初始熵缓存应为 0，实际 " + assembler.getEntropyBuffer());
            return;
        }
        if (assembler.getFuse() != 0) {
            helper.fail("初始引信应为 0，实际 " + assembler.getFuse());
            return;
        }
        if (assembler.getProgress() != 0) {
            helper.fail("初始进度应为 0，实际 " + assembler.getProgress());
            return;
        }
        if (assembler.getInput().size() != 1) {
            helper.fail("输入格应为 1，实际 " + assembler.getInput().size());
            return;
        }
        if (assembler.getOutput().size() != 9) {
            helper.fail("输出格应为 9，实际 " + assembler.getOutput().size());
            return;
        }
        helper.succeed();
    }

    /**
     * 缓存溢出 → 8 秒后自爆并移除自身。
     *
     * <p>测试里直接点燃引信（{@code forceOverflowFuseForTest}），
     * 等 200 tick 后断言方块已经不在。
     */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void overflowExplodes(GameTestHelper helper) {
        BlockPos pos = new BlockPos(4, 1, 4);
        helper.setBlock(pos, EntropyBlocks.ENTROPY_ASSEMBLER.block());
        var be = helper.getBlockEntity(pos);
        if (!(be instanceof EntropyAssemblerBlockEntity assembler)) {
            helper.fail("方块实体类型不对");
            return;
        }
        helper.runAfterDelay(20, assembler::forceOverflowFuseForTest);
        // 诊断：100 tick 后引信应该已经掉了 100
        helper.runAfterDelay(120, () -> {
            int fuse = assembler.getFuse();
            if (fuse == 160) {
                helper.fail("引信没有递减（机器根本没被 tick）—— fuse=" + fuse);
                return;
            }
            if (fuse <= 0) {
                helper.fail("引信已归零但方块还在（爆炸没执行）");
                return;
            }
        });
        helper.runAfterDelay(240, () -> {
            if (!helper.getLevel().getBlockState(helper.absolutePos(pos)).isAir()) {
                helper.fail("引信走完机器还在（应已自爆并移除自身）");
                return;
            }
            helper.succeed();
        });
    }

    /** 输出格必须拒绝插入（只读）。 */
    @GameTest(template = "empty")
    public static void outputIsReadOnly(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, EntropyBlocks.ENTROPY_ASSEMBLER.block());
        var be = helper.getBlockEntity(pos);
        if (!(be instanceof EntropyAssemblerBlockEntity assembler)) {
            helper.fail("方块实体类型不对");
            return;
        }
        var slot = assembler.getOutput();
        boolean allowed = slot.isItemValid(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE));
        if (allowed) {
            helper.fail("输出格竟然允许插入");
            return;
        }
        helper.succeed();
    }
}