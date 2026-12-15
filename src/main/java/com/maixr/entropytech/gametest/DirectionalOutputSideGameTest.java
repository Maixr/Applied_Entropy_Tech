package com.maixr.entropytech.gametest;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.meteor.CatalystRoomBlockEntity;
import com.maixr.entropytech.registry.EntropyBlocks;

import java.util.EnumSet;

import appeng.api.orientation.RelativeSide;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A4 回归：输出方向面板（{@code IDirectionalOutputHost}）的读写与存档往返。
 *
 * <p>面板本身是 GUI，这里测数据层：设进去的面必须读得回来，而且必须活过一次存档/读档 ——
 * 否则玩家在面板里关掉某面，重进世界后又全开了。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DirectionalOutputSideGameTest {

    private static final String EMPTY = "empty";

    private DirectionalOutputSideGameTest() {
    }

    @GameTest(template = EMPTY)
    public static void sidesRoundTripThroughSaveLoad(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, EntropyBlocks.RICH_METEOR_CATALYST_ROOM.block());

        var be = helper.getBlockEntity(pos);
        if (!(be instanceof CatalystRoomBlockEntity room)) {
            helper.fail("方块实体类型不对：" + be);
            return;
        }

        EnumSet<RelativeSide> onlyTop = EnumSet.of(RelativeSide.TOP);
        room.updateOutputSides(onlyTop);
        if (!room.getAllowedOutputs().equals(onlyTop)) {
            helper.fail("设进 TOP 后读回的是 " + room.getAllowedOutputs());
            return;
        }

        CompoundTag tag = new CompoundTag();
        room.saveAdditional(tag, helper.getLevel().registryAccess());

        // 改回全开，再从刚才的存档里恢复：只有真的写进了 NBT 才能恢复
        room.updateOutputSides(EnumSet.allOf(RelativeSide.class));
        room.loadTag(tag, helper.getLevel().registryAccess());

        if (!room.getAllowedOutputs().equals(onlyTop)) {
            helper.fail("存档往返后输出方向变成 " + room.getAllowedOutputs()
                    + "，期望 " + onlyTop + " —— 方向配置没有写进 NBT");
            return;
        }
        helper.succeed();
    }
}