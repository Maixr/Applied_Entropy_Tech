package com.maixr.entropytech.gametest;

import java.util.List;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.compat.jade.BlazeStudyRoomJadePlugin;
import com.maixr.entropytech.content.crafting.BlazeStudyRoomBlockEntity;
import com.maixr.entropytech.registry.EntropyBlocks;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;

import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.impl.BlockAccessorImpl;
import snownee.jade.impl.WailaCommonRegistration;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Jade 两行「燃烧状态 / 剩余燃烧时间」的数据层验收。
 *
 * <p>客户端渲染只能在物理客户端上看；这里锁死两件可断言的事：
 * <ol>
 *   <li>服务端数据提供者确实登记到了自习室方块实体上；</li>
 *   <li>{@code appendServerData} 写出的 {@code heat} 与方块状态一致、{@code burn} 非负。
 *       改档位后 {@code heat} 跟着变（这正是用户反馈「看不到变化」的可断言版本）。</li>
 * </ol>
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BlazeStudyRoomJadeGameTest {

    private static final String EMPTY = "empty";
    private static final int SETTLE_TICKS = 20;

    private BlazeStudyRoomJadeGameTest() {
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public static void jadeReportsBurningState(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, EntropyBlocks.BLAZE_STUDY_ROOM.block());

        helper.runAfterDelay(SETTLE_TICKS, () -> {
            BlazeStudyRoomBlockEntity be = helper.getBlockEntity(pos);
            if (be == null) {
                helper.fail("自习室方块实体缺失");
                return;
            }
            // 初始档位以方块状态为准（Create 放下的燃烧室默认是 smouldering），
            // 这里验的是「Jade 写出的 heat == 方块当前档位」，不是某个固定枚举。
            String problem = checkState(helper, pos, be, be.getHeatLevelFromBlock());
            if (problem != null) {
                helper.fail(problem);
                return;
            }

            setHeat(helper, pos, BlazeBurnerBlock.HeatLevel.KINDLED);
            problem = checkState(helper, pos, be, BlazeBurnerBlock.HeatLevel.KINDLED);
            if (problem != null) {
                helper.fail("切到加热后：" + problem);
                return;
            }

            setHeat(helper, pos, BlazeBurnerBlock.HeatLevel.SEETHING);
            problem = checkState(helper, pos, be, BlazeBurnerBlock.HeatLevel.SEETHING);
            if (problem != null) {
                helper.fail("切到超级加热后：" + problem);
                return;
            }
            helper.succeed();
        });
    }

    /** @return 失败原因；null 表示这一档位的数据全部符合预期。 */
    private static String checkState(GameTestHelper helper, BlockPos pos, BlazeStudyRoomBlockEntity be,
            BlazeBurnerBlock.HeatLevel expected) {
        var state = helper.getBlockState(pos);
        IServerDataProvider<BlockAccessor> provider = null;
        for (IServerDataProvider<BlockAccessor> candidate : WailaCommonRegistration.instance()
                .getBlockNBTProviders(state.getBlock(), be)) {
            if (candidate == BlazeStudyRoomJadePlugin.ServerData.INSTANCE) {
                provider = candidate;
                break;
            }
        }
        if (provider == null) {
            return "Jade 的服务端数据提供者没有登记到自习室上（getBlockNBTProviders 里找不到）";
        }

        BlockAccessor accessor = new BlockAccessorImpl.Builder()
                .level(helper.getLevel())
                .blockEntity(() -> be)
                .blockState(state)
                .hit(new BlockHitResult(Vec3.atCenterOf(helper.absolutePos(pos)),
                        net.minecraft.core.Direction.UP, helper.absolutePos(pos), false))
                .serverData(new CompoundTag())
                .build();

        CompoundTag tag = new CompoundTag();
        provider.appendServerData(tag, accessor);
        String heat = tag.getString(BlazeStudyRoomJadePlugin.KEY_HEAT);
        if (!heat.equals(expected.getSerializedName())) {
            return "档位应为 " + expected.getSerializedName() + "，Jade 写出的却是 " + heat;
        }
        if (tag.getInt(BlazeStudyRoomJadePlugin.KEY_BURN) < 0) {
            return "剩余燃烧时间不该是负数：" + tag.getInt(BlazeStudyRoomJadePlugin.KEY_BURN);
        }
        return null;
    }

    private static void setHeat(GameTestHelper helper, BlockPos pos, BlazeBurnerBlock.HeatLevel heat) {
        var state = helper.getBlockState(pos);
        if (state.hasProperty(BlazeBurnerBlock.HEAT_LEVEL)
                && state.getValue(BlazeBurnerBlock.HEAT_LEVEL) != heat) {
            helper.getLevel().setBlock(helper.absolutePos(pos),
                    state.setValue(BlazeBurnerBlock.HEAT_LEVEL, heat), 3);
        }
    }
}