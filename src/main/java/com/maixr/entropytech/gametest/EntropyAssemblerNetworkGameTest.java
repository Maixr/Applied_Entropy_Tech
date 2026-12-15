package com.maixr.entropytech.gametest;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.entropy.EntropyAssemblerBlockEntity;
import com.maixr.entropytech.registry.EntropyBlocks;

import appeng.core.definitions.AEBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 逆熵装配反应室的<b>联网端到端</b>测试。
 *
 * <p>用 AE2 的创造能量元件供电，真的把「箱子」拆成 8 块木板，
 * 并断言熵落在了机器内部缓存里（网络没有恒熵元件，插不进去 → 进缓存）。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EntropyAssemblerNetworkGameTest {

    private EntropyAssemblerNetworkGameTest() {
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void uncraftsChestOnPoweredNetwork(GameTestHelper helper) {
        BlockPos energyPos = new BlockPos(1, 1, 1);
        BlockPos machinePos = new BlockPos(2, 1, 1);

        helper.setBlock(energyPos, AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.setBlock(machinePos, EntropyBlocks.ENTROPY_ASSEMBLER.block());

        helper.runAfterDelay(40, () -> {
            var be = helper.getBlockEntity(machinePos);
            if (!(be instanceof EntropyAssemblerBlockEntity assembler)) {
                helper.fail("方块实体不是 EntropyAssemblerBlockEntity");
                return;
            }
            if (assembler.getGridNode() == null) {
                helper.fail("机器没有网格节点");
                return;
            }
            if (!assembler.getMainNode().isActive()) {
                helper.fail("机器不在线（没电/没频道）——创造能量元件没接上？");
                return;
            }
            // 塞一个箱子进去
            assembler.getInput().setItemDirect(0, new ItemStack(Items.CHEST, 1));

            helper.runAfterDelay(200, () -> {
                // 输出里应该出现木板（箱子的 8 块）
                int planks = 0;
                for (int i = 0; i < assembler.getOutput().size(); i++) {
                    ItemStack stack = assembler.getOutput().getStackInSlot(i);
                    if (!stack.isEmpty() && stack.is(net.minecraft.tags.ItemTags.PLANKS)) {
                        planks += stack.getCount();
                    }
                }
                if (!assembler.getInput().getStackInSlot(0).isEmpty()) {
                    helper.fail("输入没有被消耗，操作没完成");
                    return;
                }
                if (planks != 8) {
                    helper.fail("输出应得到 8 块木板，实际 " + planks);
                    return;
                }
                // 注意：「缓存」和「网络存量」是同一份数据 —— EntropyStorage.getAvailableStacks()
                // 直接读 be.getEntropyBuffer()，而机器又把这个 storage 挂在了网格上。
                // 两者相加会算两遍（旧断言因此得到 400 而误报）。只认缓存这一个来源。
                long buffered = assembler.getEntropyBuffer();
                if (buffered != 200) {
                    helper.fail("一次拆解应产出 200 熵，缓存实际 " + buffered);
                    return;
                }
                helper.succeed();
            });
        });
    }
}