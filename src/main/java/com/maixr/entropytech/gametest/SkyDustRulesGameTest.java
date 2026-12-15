package com.maixr.entropytech.gametest;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.rules.SkyDustRules;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 破坏面板「从天空收集陨石粉」的规则测试。
 *
 * <p>这些数值（20s/17s/1s、判阻挡、清零、满仓停工）在游戏里只能靠挂机看，
 * 所以节奏和状态机全部抽成纯函数，在这里逐点断言。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SkyDustRulesGameTest {

    /** 一般维度 id（测试里不需要真的存在）。 */
    private static final ResourceLocation OVERWORLD = ResourceLocation.parse("minecraft:overworld");

    private SkyDustRulesGameTest() {
    }

    /** 取一个「XZ 来自测试结构、Y 自己指定」的位置，这样间隔可控。 */
    private static BlockPos at(GameTestHelper helper, int y) {
        BlockPos base = helper.absolutePos(new BlockPos(6, 0, 6));
        return new BlockPos(base.getX(), y, base.getZ());
    }

    /** 分段线性的所有锚点。 */
    @GameTest(template = "empty")
    public static void intervalAnchors(GameTestHelper helper) {
        String bad = null;
        // y ≤ 60 → 400
        if (SkyDustRules.intervalTicks(0, OVERWORLD, false) != 400) bad = "y=0 应为 400";
        else if (SkyDustRules.intervalTicks(60, OVERWORLD, false) != 400) bad = "y=60 应为 400";
        // 60→80 每格 -3
        else if (SkyDustRules.intervalTicks(70, OVERWORLD, false) != 370) bad = "y=70 应为 370";
        else if (SkyDustRules.intervalTicks(80, OVERWORLD, false) != 340) bad = "y=80 应为 340";
        // 80→320 线性
        else if (SkyDustRules.intervalTicks(200, OVERWORLD, false) != 180) bad = "y=200 应为 180";
        else if (SkyDustRules.intervalTicks(320, OVERWORLD, false) != 20) bad = "y=320 应为 20";
        else if (SkyDustRules.intervalTicks(400, OVERWORLD, false) != 20) bad = "y=400 应为 20";
        // 坍缩维度：无视高度固定 10
        else if (SkyDustRules.intervalTicks(0, SkyDustRules.COLLAPSE_DIMENSION, false) != 10) bad = "坍缩维度应为 10";
        else if (SkyDustRules.intervalTicks(300, SkyDustRules.COLLAPSE_DIMENSION, false) != 10) bad = "坍缩维度 y=300 应为 10";
        // 智能面板翻倍
        else if (SkyDustRules.intervalTicks(0, OVERWORLD, true) != 200) bad = "y=0 翻倍应为 200";
        else if (SkyDustRules.intervalTicks(320, OVERWORLD, true) != 10) bad = "y=320 翻倍应为 10";
        else if (SkyDustRules.intervalTicks(0, SkyDustRules.COLLAPSE_DIMENSION, true) != 5) bad = "坍缩维度翻倍应为 5";
        if (bad != null) {
            helper.fail(bad);
            return;
        }
        // 单调性：高度上升，间隔绝不上升
        int prev = Integer.MAX_VALUE;
        for (int y = -64; y <= 400; y++) {
            int v = SkyDustRules.intervalTicks(y, OVERWORLD, false);
            if (v > prev) {
                helper.fail("间隔在 y=" + y + " 反而变长了：" + prev + " -> " + v);
                return;
            }
            prev = v;
        }
        helper.succeed();
    }

    /** 判阻挡：不透明满方块挡；玻璃/水/树叶/雪层不挡；超出世界高度算通畅。 */
    @GameTest(template = "empty")
    public static void skyClearRules(GameTestHelper helper) {
        var level = (ServerLevel) helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(2, 200, 2));
        // 先把上方 12 格清空，保证初始就是通透的
        for (int i = 1; i <= 12; i++) {
            level.setBlockAndUpdate(base.above(i), Blocks.AIR.defaultBlockState());
        }
        if (!SkyDustRules.skyClear(level, base)) {
            helper.fail("上方全空气却判定为阻挡");
            return;
        }
        level.setBlockAndUpdate(base.above(5), Blocks.STONE.defaultBlockState());
        if (SkyDustRules.skyClear(level, base)) {
            helper.fail("第 5 格放了石头却判定为通畅");
            return;
        }
        level.setBlockAndUpdate(base.above(5), Blocks.GLASS.defaultBlockState());
        if (!SkyDustRules.skyClear(level, base)) {
            helper.fail("玻璃不该算阻挡");
            return;
        }
        level.setBlockAndUpdate(base.above(5), Blocks.WATER.defaultBlockState());
        if (!SkyDustRules.skyClear(level, base)) {
            helper.fail("水不该算阻挡");
            return;
        }
        level.setBlockAndUpdate(base.above(5), Blocks.OAK_LEAVES.defaultBlockState());
        if (!SkyDustRules.skyClear(level, base)) {
            helper.fail("树叶不该算阻挡");
            return;
        }
        // 第 11 格有方块也不算（只看 10 格）
        level.setBlockAndUpdate(base.above(5), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(base.above(11), Blocks.STONE.defaultBlockState());
        if (!SkyDustRules.skyClear(level, base)) {
            helper.fail("第 11 格不该参与判定");
            return;
        }
        level.setBlockAndUpdate(base.above(11), Blocks.AIR.defaultBlockState());
        helper.succeed();
    }

    /** 状态机：清零 / 按 elapsedTicks 累积 / 满仓冻结。 */
    @GameTest(template = "empty")
    public static void trackerSemantics(GameTestHelper helper) {
        var level = (ServerLevel) helper.getLevel();
        // y=260 → interval = 340 + round((260-80)*(20-340)/240) = 100，小于夹取上限 120，
        // 所以「累积」和「一次给足」两种调用都能测到。
        BlockPos pos = at(helper, 260);
        for (int i = 1; i <= 12; i++) {
            level.setBlockAndUpdate(pos.above(i), Blocks.AIR.defaultBlockState());
        }
        SkyDustRules.Tracker tracker = new SkyDustRules.Tracker();

        // 离线 / 没朝上 / 被挡 → 清零且不产出
        tracker.setProgressForTest(50);
        if (tracker.advance(level, pos, Direction.UP, false, false, 1) != 0 || tracker.progress() != 0) {
            helper.fail("离线时应清零且不产出");
            return;
        }
        tracker.setProgressForTest(50);
        if (tracker.advance(level, pos, Direction.NORTH, true, false, 1) != 0 || tracker.progress() != 0) {
            helper.fail("不朝上时应清零且不产出");
            return;
        }
        tracker.setProgressForTest(50);
        level.setBlockAndUpdate(pos.above(4), Blocks.STONE.defaultBlockState());
        if (tracker.advance(level, pos, Direction.UP, true, false, 1) != 0 || tracker.progress() != 0) {
            helper.fail("被挡时应清零且不产出");
            return;
        }
        level.setBlockAndUpdate(pos.above(4), Blocks.AIR.defaultBlockState());

        int interval = SkyDustRules.intervalTicks(pos.getY(), level.dimension().location(), false);
        // 1) 每次 1 tick：攒满 interval 才产出 1 个
        tracker.setProgressForTest(0);
        int producedTotal = 0;
        for (int i = 0; i < interval - 1; i++) {
            producedTotal += tracker.advance(level, pos, Direction.UP, true, false, 1);
        }
        if (producedTotal != 0) {
            helper.fail("还没到间隔就产出了");
            return;
        }
        int last = tracker.advance(level, pos, Direction.UP, true, false, 1);
        if (last != 1) {
            helper.fail("满 " + interval + " tick 应该产出 1 个，实际 " + last);
            return;
        }

        // 2) 一次给满一个间隔的 tick：必须补 1 个（这是上一版的 bug：按次数累加只会得到错值）
        tracker.setProgressForTest(0);
        int burst = tracker.advance(level, pos, Direction.UP, true, false, interval);
        if (burst != 1) {
            helper.fail("一次经过 1 个间隔应补 1 个，实际 " + burst + "（说明仍在按调用次数累加）");
            return;
        }
        // 2b) 高位（y=300，interval=47）一次给 120 tick 应补 2 个
        BlockPos high = at(helper, 300);
        for (int i = 1; i <= 12; i++) {
            level.setBlockAndUpdate(high.above(i), Blocks.AIR.defaultBlockState());
        }
        SkyDustRules.Tracker burstTracker = new SkyDustRules.Tracker();
        int n = burstTracker.advance(level, high, Direction.UP, true, false, SkyDustRules.MAX_ELAPSED_TICKS);
        if (n != 2) {
            helper.fail("y=300 一次 120 tick 应补 2 个，实际 " + n);
            return;
        }
        tracker.produced(burst);
        if (tracker.progress() != 0) {
            helper.fail("产 3 个后进度应归零，实际 " + tracker.progress());
            return;
        }

        // 3) 满仓冻结：压回满格后每次只补 1 个
        tracker.setProgressForTest(0);
        tracker.advance(level, pos, Direction.UP, true, false, interval * 5);
        tracker.freeze();
        if (tracker.progress() != interval) {
            helper.fail("冻结后进度应等于间隔，实际 " + tracker.progress());
            return;
        }
        if (tracker.advance(level, pos, Direction.UP, true, false, 1) != 1) {
            helper.fail("冻结后一旦有空间应立刻补 1 个");
            return;
        }
        helper.succeed();
    }

    /**
     * 速率与「调用频率」无关：20 次 1 tick 与 1 次 20 tick 结果必须一样。
     * 这条就是给「按调用次数累加」那个 bug 准备的回归测试。
     */
    @GameTest(template = "empty")
    public static void rateIndependentOfCallFrequency(GameTestHelper helper) {
        var level = (ServerLevel) helper.getLevel();
        BlockPos pos = at(helper, 260);
        for (int i = 1; i <= 12; i++) {
            level.setBlockAndUpdate(pos.above(i), Blocks.AIR.defaultBlockState());
        }
        int interval = SkyDustRules.intervalTicks(pos.getY(), level.dimension().location(), false);
        if (interval > SkyDustRules.MAX_ELAPSED_TICKS) {
            helper.fail("测试点间隔 " + interval + " 超过夹取上限，会干扰本用例");
            return;
        }
        // 场景 A：每 tick 调一次，跑满一个间隔
        SkyDustRules.Tracker a = new SkyDustRules.Tracker();
        int totalA = 0;
        for (int i = 0; i < interval; i++) {
            totalA += a.advance(level, pos, Direction.UP, true, false, 1);
        }
        // 场景 B：一次调用直接给 interval 个 tick
        SkyDustRules.Tracker b = new SkyDustRules.Tracker();
        int totalB = b.advance(level, pos, Direction.UP, true, false, interval);
        if (totalA != 1 || totalB != 1) {
            helper.fail("两种调用频率都该正好产 1 个，实际 A=" + totalA + " B=" + totalB);
            return;
        }
        helper.succeed();
    }

    /**
     * 睡醒后的巨大 elapsed 不许补产量。
     *
     * <p>真实 bug：AE2 的节点睡觉时 {@code lastTick} 不更新，睡醒那一次传进来的 ticks
     * 是整段睡眠时长。照单全收的话，y=49（interval 400）睡 1 小时 = 72000 tick → 180 个，
     * 4 块面板一次补 720 个 —— 就是「静默一分钟后突然爆量」。
     */
    @GameTest(template = "empty")
    public static void sleepingDoesNotAwardBacklog(GameTestHelper helper) {
        var level = (ServerLevel) helper.getLevel();
        BlockPos pos = at(helper, 100);
        for (int i = 1; i <= 12; i++) {
            level.setBlockAndUpdate(pos.above(i), Blocks.AIR.defaultBlockState());
        }
        int interval = SkyDustRules.intervalTicks(pos.getY(), level.dimension().location(), false);
        if (interval <= SkyDustRules.MAX_ELAPSED_TICKS) {
            helper.fail("测试点间隔太小（" + interval + "），换高点");
            return;
        }
        SkyDustRules.Tracker tracker = new SkyDustRules.Tracker();
        int n = tracker.advance(level, pos, Direction.UP, true, false, 100_000);
        if (n != 0) {
            helper.fail("睡醒一次给了 10 万 tick，竟然产出 " + n + " 个（应夹到 120 tick 内）");
            return;
        }
        if (tracker.progress() > SkyDustRules.MAX_ELAPSED_TICKS) {
            helper.fail("进度吃进了 " + tracker.progress() + " tick，超过夹取上限 "
                    + SkyDustRules.MAX_ELAPSED_TICKS);
            return;
        }
        if (!tracker.wasClamped()) {
            helper.fail("没有标记为「已夹取」，说明测试没走到夹取分支");
            return;
        }
        helper.succeed();
    }

    /** 翻倍面板必须严格快于普通面板（同一位置）。 */
    @GameTest(template = "empty")
    public static void smartPlaneIsFaster(GameTestHelper helper) {
        for (int y : new int[] { 0, 60, 100, 240, 320 }) {
            int normal = SkyDustRules.intervalTicks(y, OVERWORLD, false);
            int smart = SkyDustRules.intervalTicks(y, OVERWORLD, true);
            // 整数除法会截断（313 / 2 = 156），所以不能写 smart * 2 == normal；
            // 正确的不变式是「智能面板间隔 == max(1, 普通/2)」
            int expected = Math.max(1, normal / 2);
            if (smart != expected) {
                helper.fail("y=" + y + " 处智能面板间隔应为 " + expected + "（普通 " + normal + " 的一半），实际 " + smart);
                return;
            }
        }
        helper.succeed();
    }
}