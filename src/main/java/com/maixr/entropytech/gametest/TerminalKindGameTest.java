package com.maixr.entropytech.gametest;

import java.util.List;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.machine.PrimitiveTerminalBlockEntity;
import com.maixr.entropytech.content.machine.TerminalKind;
import com.maixr.entropytech.registry.EntropyBlocks;

import appeng.core.definitions.BlockDefinition;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 三种终端的种类识别与宿主接口回归。
 *
 * <h2>要挡住的缺陷</h2>
 * 三种终端共用<b>同一个方块实体类</b>，靠<b>方块注册名</b>反查种类
 * （{@code PrimitiveTerminalBlockEntity.resolveKind}）。
 * 一旦方块名与 {@link TerminalKind#id()} 对不上，反查会退化到
 * {@link TerminalKind#DEBUG} —— <b>不报错、不崩溃，只是开错界面</b>。
 * 玩家点「样板尝试终端」却开出普通 ME 终端，是那种「功能静默降级」的典型缺陷。
 *
 * <h2>为什么必须真放方块</h2>
 * 只断言 {@code TerminalKind.byId("x")} 是<b>假测试</b> —— 那验证的是枚举，
 * 完全没碰「方块名 → 种类」这条真实链路。必须真放方块、读方块实体。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TerminalKindGameTest {

    private TerminalKindGameTest() {
    }

    /** 方块定义 → 期望种类。 */
    private static List<Object[]> cases() {
        return List.of(
                new Object[] { "primitive_terminal", EntropyBlocks.PRIMITIVE_TERMINAL, TerminalKind.DEBUG },
                new Object[] { "flawed_pattern_terminal", EntropyBlocks.FLAWED_PATTERN_TERMINAL,
                        TerminalKind.PATTERN },
                new Object[] { "rough_crafting_terminal", EntropyBlocks.ROUGH_CRAFTING_TERMINAL,
                        TerminalKind.CRAFTING });
    }

    /**
     * <b>核心</b>：每种终端放下后，方块实体报出的种类必须与方块对应。
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void eachTerminalResolvesItsKind(GameTestHelper helper) {
        List<Object[]> cs = cases();
        for (int i = 0; i < cs.size(); i++) {
            helper.setBlock(new BlockPos(1 + i * 2, 1, 1), ((BlockDefinition<?>) cs.get(i)[1]).block());
        }

        helper.runAfterDelay(5, () -> {
            for (int i = 0; i < cs.size(); i++) {
                String id = (String) cs.get(i)[0];
                TerminalKind expected = (TerminalKind) cs.get(i)[2];
                BlockPos pos = new BlockPos(1 + i * 2, 1, 1);

                if (!(helper.getBlockEntity(pos) instanceof PrimitiveTerminalBlockEntity terminal)) {
                    helper.fail(id + " 没有方块实体");
                    return;
                }
                if (terminal.getKind() != expected) {
                    helper.fail(id + " 报出的种类是 " + terminal.getKind() + "，期望 " + expected
                            + "（方块名与 TerminalKind.id 不一致时会静默退化到 DEBUG，"
                            + "表现为「点样板终端却开出普通终端」）");
                    return;
                }
                // 每种终端都必须能给出自己的菜单类型，否则右键会 NPE。
                if (terminal.menuType() == null) {
                    helper.fail(id + " 的 menuType() 为 null —— 右键打不开界面");
                    return;
                }
            }
            helper.succeed();
        });
    }

    /**
     * <b>核心</b>：样板/合成终端必须使用 <b>AE2 自己的 MenuType</b>。
     *
     * <h2>要挡住的缺陷（用户实测）</h2>
     * 「在终端界面不能通用 JEI 转移物品和编写样板」。
     * 根因：本整合包的 {@code ae2jeiintegration} 按 <b>MenuType 常量</b>注册转移处理器
     * （{@code PatternEncodingTermMenu.TYPE} / {@code CraftingTermMenu.TYPE}）。
     * 一旦这两个终端自建 MenuType，JEI 就查不到处理器 ——
     * <b>界面能开、样板能编，但拖不进配方，且无任何报错</b>。
     *
     * <p>所以这里断言 menuType() 返回的<b>就是</b> AE2 那两个常量。
     * 只查「菜单非空」完全挡不住这个缺陷。
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void terminalsUseAe2MenuTypeForJei(GameTestHelper helper) {
        BlockPos patPos = new BlockPos(1, 1, 1);
        BlockPos craPos = new BlockPos(3, 1, 1);
        helper.setBlock(patPos, EntropyBlocks.FLAWED_PATTERN_TERMINAL.block());
        helper.setBlock(craPos, EntropyBlocks.ROUGH_CRAFTING_TERMINAL.block());

        helper.runAfterDelay(5, () -> {
            var pat = (PrimitiveTerminalBlockEntity) helper.getBlockEntity(patPos);
            var cra = (PrimitiveTerminalBlockEntity) helper.getBlockEntity(craPos);
            if (pat == null || cra == null) {
                helper.fail("方块实体缺失");
                return;
            }
            if (pat.menuType() != appeng.menu.me.items.PatternEncodingTermMenu.TYPE) {
                helper.fail("样板终端没有使用 AE2 的 PatternEncodingTermMenu.TYPE —— "
                        + "JEI 的样板编码转移会失效（界面能开但拖不进配方）");
                return;
            }
            if (cra.menuType() != appeng.menu.me.items.CraftingTermMenu.TYPE) {
                helper.fail("合成终端没有使用 AE2 的 CraftingTermMenu.TYPE —— "
                        + "JEI 的合成配方转移会失效");
                return;
            }
            helper.succeed();
        });
    }

    /**
     * 三种终端必须各自打开<b>不同</b>的菜单。
     *
     * <p>反向断言：防止「种类识别对了，但菜单分发写成同一个」——
     * 那样三种终端外观不同、功能却一样。
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void kindsOpenDistinctMenus(GameTestHelper helper) {
        List<Object[]> cs = cases();
        for (int i = 0; i < cs.size(); i++) {
            helper.setBlock(new BlockPos(1 + i * 2, 1, 1), ((BlockDefinition<?>) cs.get(i)[1]).block());
        }
        helper.runAfterDelay(5, () -> {
            var seen = new java.util.HashMap<Object, String>();
            for (int i = 0; i < cs.size(); i++) {
                String id = (String) cs.get(i)[0];
                var terminal = (PrimitiveTerminalBlockEntity) helper.getBlockEntity(new BlockPos(1 + i * 2, 1, 1));
                if (terminal == null) {
                    helper.fail(id + " 没有方块实体");
                    return;
                }
                String prev = seen.put(terminal.menuType(), id);
                if (prev != null) {
                    helper.fail(id + " 与 " + prev + " 打开了同一个菜单类型 —— 三种终端功能会完全相同");
                    return;
                }
            }
            helper.succeed();
        });
    }

    /**
     * 样板终端与合成终端必须提供 AE2 菜单所需的宿主能力。
     *
     * <p>这两条是「菜单能打开」的硬前提，且都属于<b>运行时才暴露</b>的问题：
     * <ul>
     *   <li>样板终端：{@code PatternEncodingTermMenu} 构造时调 {@code host.getLogic()}；</li>
     *   <li>合成终端：{@code CraftingTermMenu} 构造时强转 {@code ISegmentedInventory}
     *       并取 {@code INV_CRAFTING} 子库存，拿到 null 会立刻 NPE。</li>
     * </ul>
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void terminalsExposeRequiredHostContracts(GameTestHelper helper) {
        BlockPos patPos = new BlockPos(1, 1, 1);
        BlockPos craPos = new BlockPos(3, 1, 1);
        helper.setBlock(patPos, EntropyBlocks.FLAWED_PATTERN_TERMINAL.block());
        helper.setBlock(craPos, EntropyBlocks.ROUGH_CRAFTING_TERMINAL.block());

        helper.runAfterDelay(5, () -> {
            var pat = (PrimitiveTerminalBlockEntity) helper.getBlockEntity(patPos);
            var cra = (PrimitiveTerminalBlockEntity) helper.getBlockEntity(craPos);
            if (pat == null || cra == null) {
                helper.fail("方块实体缺失");
                return;
            }
            // 样板终端：必须有编码逻辑
            if (pat.getLogic() == null) {
                helper.fail("样板终端 getLogic() 返回 null —— AE2 的样板编码菜单构造会 NPE");
                return;
            }
            // 合成终端：必须提供 9 格合成网格
            var grid = cra.getSubInventory(appeng.parts.reporting.CraftingTerminalPart.INV_CRAFTING);
            if (grid == null) {
                helper.fail("合成终端没有 INV_CRAFTING 子库存 —— "
                        + "CraftingTermMenu 构造时强转 ISegmentedInventory 后会立刻 NPE");
                return;
            }
            if (grid.size() != 9) {
                helper.fail("合成网格应有 9 格，实际 " + grid.size());
                return;
            }
            helper.succeed();
        });
    }
}
