package com.maixr.entropytech.gametest;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.meteor.CatalystRoomBlockEntity;
import com.maixr.entropytech.registry.EntropyBlockEntities;
import com.maixr.entropytech.registry.EntropyBlocks;

import appeng.core.definitions.AEItems;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 2026-11-25 回归：
 * <ol>
 *   <li>升级卡（加速/容量/能量）必须随存档持久化 —— 以前重进存档会掉；</li>
 *   <li>加速卡到顶时，超出部分转成并行（ticks 有下限），不再把单 tick 能耗推到不可满足；</li>
 *   <li>陨石繁育仓的界面样式 JSON 必须 include common/toolbox.json（缺了开 UI 会崩）。</li>
 * </ol>
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MachineUpgradePersistenceGameTest {

    private static final String EMPTY = "empty";

    private MachineUpgradePersistenceGameTest() {
    }

    @GameTest(template = EMPTY)
    public static void catalystRoomKeepsUpgradeCardsAcrossSave(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, EntropyBlocks.RICH_METEOR_CATALYST_ROOM.block());
        var be = helper.getBlockEntity(pos);
        if (!(be instanceof CatalystRoomBlockEntity room)) {
            helper.fail("方块实体类型不对：" + be);
            return;
        }

        room.getUpgrades().insertItem(0, new ItemStack(AEItems.SPEED_CARD), false);
        room.getUpgrades().insertItem(1, new ItemStack(AEItems.SPEED_CARD), false);
        room.getUpgrades().insertItem(2, new ItemStack(AEItems.ENERGY_CARD), false);

        int speedBefore = room.getUpgrades().getInstalledUpgrades(AEItems.SPEED_CARD);
        int energyBefore = room.getUpgrades().getInstalledUpgrades(AEItems.ENERGY_CARD);
        if (speedBefore != 2 || energyBefore != 1) {
            helper.fail("测试准备失败：插卡后 speed=" + speedBefore + " energy=" + energyBefore);
            return;
        }

        CompoundTag tag = new CompoundTag();
        room.saveAdditional(tag, helper.getLevel().registryAccess());
        if (!tag.contains("upgrades")) {
            helper.fail("saveAdditional 里没有 upgrades 键 —— 升级卡没有持久化");
            return;
        }

        var reloaded = new CatalystRoomBlockEntity(
                EntropyBlockEntities.RICH_METEOR_CATALYST_ROOM.get(), pos,
                helper.getBlockState(pos));
        reloaded.loadTag(tag, helper.getLevel().registryAccess());
        int speedAfter = reloaded.getUpgrades().getInstalledUpgrades(AEItems.SPEED_CARD);
        int energyAfter = reloaded.getUpgrades().getInstalledUpgrades(AEItems.ENERGY_CARD);
        if (speedAfter != 2 || energyAfter != 1) {
            helper.fail("读档后升级卡丢失：speed=" + speedAfter + "（应为 2） energy=" + energyAfter + "（应为 1）");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void richCatalystTurnsExcessSpeedIntoParallel(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, EntropyBlocks.RICH_METEOR_CATALYST_ROOM.block());
        var be = helper.getBlockEntity(pos);
        if (!(be instanceof CatalystRoomBlockEntity room)) {
            helper.fail("方块实体类型不对：" + be);
            return;
        }
        // 富陨 6 个升级槽，全塞加速卡
        for (int i = 0; i < 6; i++) {
            room.getUpgrades().insertItem(i, new ItemStack(AEItems.SPEED_CARD), false);
        }
        if (room.speedCards() != 6) {
            helper.fail("加速卡数量不对：" + room.speedCards());
            return;
        }
        if (room.ticksPerOperation() != CatalystRoomBlockEntity.MIN_TICKS) {
            helper.fail("6 张加速卡时 ticks 应被夹到下限 " + CatalystRoomBlockEntity.MIN_TICKS
                    + "，实际 " + room.ticksPerOperation());
            return;
        }
        if (room.parallelPerCycle() <= 1) {
            helper.fail("6 张加速卡时应有并行（>1），实际 " + room.parallelPerCycle());
            return;
        }
        // 吞吐与「理论速度」一致：parallel / ticks ≈ 2^n / BASE_TICKS
        double throughput = (double) room.parallelPerCycle() / room.ticksPerOperation();
        double expected = (double) room.speedMultiplier() / CatalystRoomBlockEntity.BASE_TICKS;
        if (throughput + 0.05 < expected) {
            helper.fail("并行换算后吞吐偏低：parallel/ticks=" + throughput + "，理论=" + expected);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void breedingChamberScreenIncludesToolbox(GameTestHelper helper) {
        String path = "/assets/ae2/screens/meteor_breeding_chamber.json";
        try (var in = MachineUpgradePersistenceGameTest.class.getResourceAsStream(path)) {
            if (in == null) {
                helper.fail("找不到界面样式文件 " + path);
                return;
            }
            String json = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            if (!json.contains("common/toolbox.json")) {
                helper.fail("陨石繁育仓界面样式缺少 common/toolbox.json include —— 开 UI 会崩");
                return;
            }
        } catch (java.io.IOException e) {
            helper.fail("读取界面样式失败：" + e);
            return;
        }
        helper.succeed();
    }
}