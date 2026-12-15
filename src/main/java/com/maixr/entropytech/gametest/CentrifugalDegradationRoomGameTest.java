package com.maixr.entropytech.gametest;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.meteor.CentrifugalDegradationRoomBlockEntity;
import com.maixr.entropytech.content.meteor.CentrifugalOreData;
import com.maixr.entropytech.registry.EntropyBlocks;

import appeng.core.definitions.AEBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 离心降解室回归：转化、PH 方向、非法输入不动。
 *
 * <p>三条断言分别钉住：
 * 1) 金属陨孕矿被消耗 1 个、输出槽出现对应的 {@code raw_*}；
 * 2) 金属处理让 k 除以 10（PH 下降），非金属让它乘以 10（PH 上升）；
 * 3) 输入不是陨孕矿时机器<b>不动</b>（不消耗、不推进 PH）。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CentrifugalDegradationRoomGameTest {

    private static final String EMPTY = "empty";

    private CentrifugalDegradationRoomGameTest() {
    }

    private static CentrifugalDegradationRoomBlockEntity machine(GameTestHelper helper, BlockPos pos) {
        var be = helper.getBlockEntity(pos);
        if (!(be instanceof CentrifugalDegradationRoomBlockEntity room)) {
            throw new IllegalStateException("不是离心降解室方块实体：" + be);
        }
        return room;
    }

    private static int countOutputs(CentrifugalDegradationRoomBlockEntity room, net.minecraft.world.item.Item item) {
        int n = 0;
        for (int i = 0; i < CentrifugalDegradationRoomBlockEntity.OUTPUT_COUNT; i++) {
            ItemStack stack = room.getInventory().getStackInSlot(CentrifugalDegradationRoomBlockEntity.OUTPUT_FIRST + i);
            if (!stack.isEmpty() && stack.is(item)) {
                n += stack.getCount();
            }
        }
        return n;
    }

    @GameTest(template = EMPTY, timeoutTicks = 600)
    public static void convertsMeteorIronToRawIron(GameTestHelper helper) {
        BlockPos energyPos = new BlockPos(1, 1, 1);
        BlockPos machinePos = new BlockPos(2, 1, 1);
        helper.setBlock(energyPos, AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.setBlock(machinePos, EntropyBlocks.CENTRIFUGAL_DEGRADATION_ROOM.block());

        helper.runAfterDelay(40, () -> {
            CentrifugalDegradationRoomBlockEntity room = machine(helper, machinePos);
            // 只放 1 个：360 tick 内最多跑完这一次，产出区间才可断言
            room.getInventory().setItemDirect(CentrifugalDegradationRoomBlockEntity.INPUT_SLOT,
                    new ItemStack(BuiltInRegistries.ITEM.get(EntropyTech.id("meteor_iron")), 1));
            double phBefore = room.getPhExact();

            helper.runAfterDelay(360, () -> {
                int raw = countOutputs(room, Items.RAW_IRON);
                if (raw < 3 || raw > 17) {
                    helper.fail("一次操作应产出 3..17 个粗铁，实际 " + raw);
                    return;
                }
                int left = room.getInventory().getStackInSlot(CentrifugalDegradationRoomBlockEntity.INPUT_SLOT)
                        .getCount();
                if (left != 0) {
                    helper.fail("1 个陨铁应被消耗完，剩余 " + left);
                    return;
                }
                // 金属：k 除以 10 → PH 下降
                if (!(room.getPhExact() < phBefore)) {
                    helper.fail("处理金属后 PH 应下降：" + phBefore + " -> " + room.getPhExact());
                    return;
                }
                helper.succeed();
            });
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 600)
    public static void nonMetalRaisesPh(GameTestHelper helper) {
        BlockPos energyPos = new BlockPos(1, 1, 1);
        BlockPos machinePos = new BlockPos(2, 1, 1);
        helper.setBlock(energyPos, AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.setBlock(machinePos, EntropyBlocks.CENTRIFUGAL_DEGRADATION_ROOM.block());

        if (CentrifugalOreData.isMetal("coal")) {
            helper.fail("测试前提不成立：coal 被判成了金属");
            return;
        }
        if (!CentrifugalOreData.isConvertible("coal")) {
            helper.fail("测试前提不成立：coal 没有可解析的粗矿/块");
            return;
        }

        helper.runAfterDelay(40, () -> {
            CentrifugalDegradationRoomBlockEntity room = machine(helper, machinePos);
            room.getInventory().setItemDirect(CentrifugalDegradationRoomBlockEntity.INPUT_SLOT,
                    new ItemStack(BuiltInRegistries.ITEM.get(EntropyTech.id("meteor_coal")), 3));
            double phBefore = room.getPhExact();

            helper.runAfterDelay(360, () -> {
                if (!(room.getPhExact() > phBefore)) {
                    helper.fail("处理非金属后 PH 应上升：" + phBefore + " -> " + room.getPhExact());
                    return;
                }
                helper.succeed();
            });
        });
    }

    /** 特殊映射：陨荧石 → 9 个荧石粉（组合里其它模组的条目在精简测试包里会被跳过）。 */
    /** AE 网络供电必须能点亮机器（0.15.3 的回归：只在线、没电）。 */
    @GameTest(template = EMPTY, timeoutTicks = 400)
    public static void powersFromAeNetwork(GameTestHelper helper) {
        BlockPos energyPos = new BlockPos(1, 1, 1);
        BlockPos machinePos = new BlockPos(2, 1, 1);
        helper.setBlock(energyPos, AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.setBlock(machinePos, EntropyBlocks.CENTRIFUGAL_DEGRADATION_ROOM.block());

        helper.runAfterDelay(120, () -> {
            CentrifugalDegradationRoomBlockEntity room = machine(helper, machinePos);
            if (!room.isPoweredNow()) {
                helper.fail("接在有电 AE 网络上 isPoweredNow() 仍为 false（内部缓存 "
                        + room.getAECurrentPower() + "）—— fillInternalFromGrid 没跑？");
                return;
            }
            var state = helper.getBlockState(machinePos);
            if (!state.hasProperty(com.maixr.entropytech.content.meteor.CentrifugalDegradationRoomBlock.POWERED)
                    || !state.getValue(com.maixr.entropytech.content.meteor.CentrifugalDegradationRoomBlock.POWERED)) {
                helper.fail("有电但方块状态 powered 仍是 false");
                return;
            }
            helper.succeed();
        });
    }

    /** 加速卡必须同时缩短实际耗时与界面显示的上限。 */
    @GameTest(template = EMPTY)
    public static void speedCardHalvesDisplayedMaxProgress(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, EntropyBlocks.CENTRIFUGAL_DEGRADATION_ROOM.block());
        CentrifugalDegradationRoomBlockEntity room = machine(helper, pos);
        room.getInventory().setItemDirect(CentrifugalDegradationRoomBlockEntity.INPUT_SLOT,
                new ItemStack(BuiltInRegistries.ITEM.get(EntropyTech.id("meteor_iron")), 1));

        int before = room.getMaxProgress();
        room.getUpgrades().insertItem(0, new ItemStack(appeng.core.definitions.AEItems.SPEED_CARD), false);
        int after = room.getMaxProgress();
        if (after != Math.max(1, before / 2)) {
            helper.fail("插 1 张加速卡后显示耗时应对半：" + before + " -> " + after);
            return;
        }
        helper.succeed();
    }
    @GameTest(template = EMPTY, timeoutTicks = 600)
    public static void glowstoneUsesSpecialMapping(GameTestHelper helper) {
        BlockPos energyPos = new BlockPos(1, 1, 1);
        BlockPos machinePos = new BlockPos(2, 1, 1);
        helper.setBlock(energyPos, AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.setBlock(machinePos, EntropyBlocks.CENTRIFUGAL_DEGRADATION_ROOM.block());

        helper.runAfterDelay(40, () -> {
            CentrifugalDegradationRoomBlockEntity room = machine(helper, machinePos);
            room.getInventory().setItemDirect(CentrifugalDegradationRoomBlockEntity.INPUT_SLOT,
                    new ItemStack(BuiltInRegistries.ITEM.get(EntropyTech.id("meteor_glowstone")), 3));

            helper.runAfterDelay(360, () -> {
                int dust = countOutputs(room, Items.GLOWSTONE_DUST);
                if (dust < 9) {
                    helper.fail("特殊映射应至少给 9 个荧石粉，实际 " + dust);
                    return;
                }
                if (countOutputs(room, Items.GLOWSTONE) != 0) {
                    helper.fail("荧石不该回退成荧石块");
                    return;
                }
                helper.succeed();
            });
        });
    }
    @GameTest(template = EMPTY, timeoutTicks = 400)
    public static void ignoresNonMeteorInput(GameTestHelper helper) {
        BlockPos energyPos = new BlockPos(1, 1, 1);
        BlockPos machinePos = new BlockPos(2, 1, 1);
        helper.setBlock(energyPos, AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.setBlock(machinePos, EntropyBlocks.CENTRIFUGAL_DEGRADATION_ROOM.block());

        helper.runAfterDelay(40, () -> {
            CentrifugalDegradationRoomBlockEntity room = machine(helper, machinePos);
            room.getInventory().setItemDirect(CentrifugalDegradationRoomBlockEntity.INPUT_SLOT,
                    new ItemStack(Items.STONE, 8));
            double phBefore = room.getPhExact();

            helper.runAfterDelay(200, () -> {
                if (room.getInventory().getStackInSlot(CentrifugalDegradationRoomBlockEntity.INPUT_SLOT)
                        .getCount() != 8) {
                    helper.fail("非法输入被消耗了");
                    return;
                }
                if (room.getPhExact() != phBefore) {
                    helper.fail("非法输入改变了 PH");
                    return;
                }
                if (countOutputs(room, Items.RAW_IRON) != 0) {
                    helper.fail("非法输入产出了东西");
                    return;
                }
                helper.succeed();
            });
        });
    }
}