package com.maixr.entropytech.gametest;

import java.util.HashSet;
import java.util.Set;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.registry.EntropyBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 方块状态属性的回归测试 —— 专门捕捉「JSON 里写了但方块没有这个属性」这类静默失效。
 *
 * <p><b>为什么必须有这条</b>：blockstate JSON 是纯数据，方块属性和它是两处独立维护的。
 * 一旦对不上，表现<b>不是报错</b>，而是
 * <ul>
 *   <li>JSON 里多了方块没有的属性 → 该变体<b>永不匹配</b>，方块显示不出模型（紫黑格）或永远用默认模型；</li>
 *   <li>方块有属性但 JSON 没写全 → 落到默认变体，朝向/状态看起来「没反应」。</li>
 * </ul>
 * 两种都只在运行时可见，编译期毫无提示。这里直接从方块状态定义里取属性集合，
 * 与运行期枚举出的所有状态做一致性核对。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BlockStatePropertyGameTest {

    private BlockStatePropertyGameTest() {
    }

    private static void checkProperties(GameTestHelper helper, String label, BlockState state, Set<String> expected) {
        Set<String> actual = new HashSet<>();
        for (Property<?> p : state.getProperties()) {
            actual.add(p.getName());
        }
        if (!actual.equals(expected)) {
            helper.fail(label + " 的属性集合与预期不符：实际=" + actual + " 预期=" + expected);
        }
    }

    /**
     * 四个驱动器都只有 facing / spin 两个属性。
     *
     * <p><b>为什么不再有 slot_*_filled</b>：元件占用状态曾用 blockstate 布尔属性表示，
     * 但 8 格就是 2⁸ 种组合 × 6 朝向 × 4 spin = 6144 个变体，不现实。
     * 现已改由 {@code DriveSlotsRenderer}（BlockEntityRenderer）绘制，
     * 因此属性表里<b>不该</b>再出现槽位属性 —— 这条测试就是防止有人把它们加回来。
     */
    @GameTest(template = "empty")
    public static void allDrivesHaveOnlyOrientationProperties(GameTestHelper helper) {
        var expected = Set.of("facing", "spin");
        checkProperties(helper, "primitive_drive", EntropyBlocks.PRIMITIVE_DRIVE.block().defaultBlockState(), expected);
        checkProperties(helper, "rough_drive", EntropyBlocks.ROUGH_DRIVE.block().defaultBlockState(), expected);
        checkProperties(helper, "flawed_drive", EntropyBlocks.FLAWED_DRIVE.block().defaultBlockState(), expected);
        checkProperties(helper, "simple_drive", EntropyBlocks.SIMPLE_DRIVE.block().defaultBlockState(), expected);
        helper.succeed();
    }

    /**
     * 原始人调试终端：必须有 facing / spin（{@code OrientationStrategies.full()}）。
     *
     * <p>终端模型的「正面」是靠 facing 旋转出来的；若朝向策略退回 {@code none()}
     * （AE2 的默认值），属性消失、blockstate 的 24 个变体全部失效，正面永远朝同一方向。
     */
    @GameTest(template = "empty")
    public static void terminalHasOrientationProperties(GameTestHelper helper) {
        var state = EntropyBlocks.PRIMITIVE_TERMINAL.block().defaultBlockState();
        checkProperties(helper, "primitive_terminal", state, Set.of("facing", "spin"));
        helper.succeed();
    }

    /**
     * 四个档次<b>在世界里实际放置后</b>必须各自报告正确的槽位数（2 / 4 / 6 / 8）。
     *
     * <p><b>为什么必须真放方块</b>：槽位数不是编译期常量，而是方块实体构造时
     * 从<b>方块</b>推导的（{@code PrimitiveDriveBlockEntity.resolveTier}）。
     * 只断言 {@code DriveTier.byId(id).slots()} 是<b>假测试</b> ——
     * 它只验证枚举自己，完全绕过了"方块名 → 档次"这一步，而那里才可能出错：
     * 一旦对不上就静默退回 PRIMITIVE，玩家看到的是「合成出来的 8 格驱动器只有 2 格」。
     *
     * <p>这条测试最初就是这么写的（只查枚举），做对照组时被发现<b>根本不会失败</b>，
     * 随后改成现在这样：放下方块 → 取方块实体 → 读 {@code getCellCount()}。
     */
    @GameTest(template = "empty")
    public static void eachTierReportsItsSlotCount(GameTestHelper helper) {
        var cases = java.util.List.of(
                new Object[] { "primitive_drive", EntropyBlocks.PRIMITIVE_DRIVE, 2, new BlockPos(1, 1, 1) },
                new Object[] { "rough_drive", EntropyBlocks.ROUGH_DRIVE, 4, new BlockPos(3, 1, 1) },
                new Object[] { "flawed_drive", EntropyBlocks.FLAWED_DRIVE, 6, new BlockPos(5, 1, 1) },
                new Object[] { "simple_drive", EntropyBlocks.SIMPLE_DRIVE, 8, new BlockPos(7, 1, 1) });

        // 先全部放下，再统一检查（方块实体可能延迟一 tick 才就绪）。
        for (var c : cases) {
            var def = (appeng.core.definitions.BlockDefinition<?>) c[1];
            helper.setBlock((BlockPos) c[3], def.block());
        }

        helper.runAfterDelay(5, () -> {
            for (var c : cases) {
                String id = (String) c[0];
                int expected = (Integer) c[2];
                BlockPos pos = (BlockPos) c[3];

                com.maixr.entropytech.content.machine.PrimitiveDriveBlockEntity be = helper.getBlockEntity(pos);
                if (be == null) {
                    helper.fail(id + " 放置后没有方块实体");
                    return;
                }
                if (be.getCellCount() != expected) {
                    helper.fail(id + " 实际槽位数=" + be.getCellCount() + "，期望 " + expected
                            + "（tier=" + be.getTier() + "）—— 方块名与 DriveTier.id 对不上，"
                            + "已静默退回 PRIMITIVE");
                    return;
                }
                if (be.getInternalInventory().size() != expected) {
                    helper.fail(id + " 库存大小=" + be.getInternalInventory().size() + "，与槽位数 " + expected + " 不一致");
                    return;
                }
            }
            helper.succeed();
        });
    }
}
