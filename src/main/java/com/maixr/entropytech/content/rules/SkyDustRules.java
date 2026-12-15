package com.maixr.entropytech.content.rules;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 「破坏面板从天空收集陨石粉」的全部判定与节奏 —— 纯逻辑，方便测试。
 *
 * <h2>需求（逐条对齐）</h2>
 * <ul>
 *   <li>不再要求在世界顶层：只要<b>在线</b>（有频道 + 有电）、<b>朝上</b>、<b>上方 10 格无阻挡</b>；</li>
 *   <li>产出直接进 ME 网络；</li>
 *   <li>速率随高度递增（分段线性，见 {@link #intervalTicks}）；</li>
 *   <li>坍缩维度例外：不看高度，固定 10 tick 一个；</li>
 *   <li>ExtendedAE 的智能破坏面板产出翻倍（间隔减半）；</li>
 *   <li>条件不满足（离线 / 被挡）时进度<b>清零</b>；网络存不下时<b>停在原地不累积</b>，有空间再继续。</li>
 * </ul>
 *
 * <h2>「阻挡」怎么算</h2>
 * 用 {@code BlockState#isSolidRender} 判断：不透明满方块才算挡。
 * 这样水、树叶、玻璃、雪层都不挡（和需求一致），而石头/泥土/原木这类会挡。
 * 超出世界高度（y >= maxBuildHeight）视为通畅。
 */
public final class SkyDustRules {

    /** 坍缩维度：无视高度，固定节奏。 */
    public static final ResourceLocation COLLAPSE_DIMENSION = ResourceLocation.parse("entropy_tech:collapse_flat");
    /** 坍缩维度固定间隔（tick）。 */
    public static final int COLLAPSE_INTERVAL = 10;
    /** 往上检查的格数。 */
    public static final int CLEAR_HEIGHT = 10;
    /** 最低/最高节奏（tick）。 */
    public static final int SLOWEST = 400;  // 20 秒
    public static final int FASTEST = 20;   // 1 秒
    /** 分段点。 */
    public static final int LOW_Y = 60;
    public static final int MID_Y = 80;
    public static final int HIGH_Y = 320;
    /** 60 格处的间隔（20 秒）。 */
    public static final int LOW_INTERVAL = 400;
    /** 80 格处的间隔（17 秒）。 */
    public static final int MID_INTERVAL = 340;

    private SkyDustRules() {
    }

    /**
     * 某个 y 高度生产一个陨石粉需要多少 tick。
     *
     * <p>分段线性（A 方案）：
     * <ul>
     *   <li>y ≤ 60 → 400 tick（20 秒）</li>
     *   <li>60 &lt; y ≤ 80 → 400 线性降到 340（17 秒）</li>
     *   <li>80 &lt; y &lt; 320 → 340 线性降到 20（1 秒）</li>
     *   <li>y ≥ 320 → 20 tick</li>
     * </ul>
     *
     * @param dimension 维度 id；坍缩维度不看 y
     * @param doubled   智能破坏面板=true（间隔减半 = 产出翻倍）
     */
    public static int intervalTicks(int y, ResourceLocation dimension, boolean doubled) {
        int ticks;
        if (COLLAPSE_DIMENSION.equals(dimension)) {
            // 坍缩维度固定 10 tick；智能面板翻倍后是 5 tick
            ticks = COLLAPSE_INTERVAL;
        } else if (y <= LOW_Y) {
            ticks = LOW_INTERVAL;
        } else if (y <= MID_Y) {
            // 60 → 400，80 → 340：每格 -3
            ticks = LOW_INTERVAL + (y - LOW_Y) * (MID_INTERVAL - LOW_INTERVAL) / (MID_Y - LOW_Y);
        } else if (y < HIGH_Y) {
            // 80 → 340，320 → 20：240 格降 320，用分数避免整数截断
            ticks = MID_INTERVAL + (int) Math.round((double) (y - MID_Y) * (FASTEST - MID_INTERVAL) / (HIGH_Y - MID_Y));
        } else {
            ticks = FASTEST;
        }
        if (doubled) {
            ticks = Math.max(1, ticks / 2);
        }
        return Math.max(1, ticks);
    }

    /** 一个不透明满方块才算挡。 */
    public static boolean blocksSky(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isSolidRender(level, pos);
    }

    /** 面板正上方 10 格是否通畅（超出世界高度算通畅）。 */
    public static boolean skyClear(Level level, BlockPos pos) {
        int maxY = level.getMaxBuildHeight();
        int baseY = pos.getY();
        for (int i = 1; i <= CLEAR_HEIGHT; i++) {
            int y = baseY + i;
            if (y >= maxY) {
                return true; // 天花板之外，算通畅
            }
            if (blocksSky(level, new BlockPos(pos.getX(), y, pos.getZ()))) {
                return false;
            }
        }
        return true;
    }

    /** 条件扫描间隔：每 20 tick 才真的去扫上方 10 格（省性能）。 */
    public static final int SCAN_INTERVAL = 20;
    /** 一次最多补多少个（tick 被拉长时的补偿上限）。 */
    public static final int MAX_BURST = 64;
    /**
     * 单次调用最多认多少 tick。
     *
     * <p>AE2 的 tick 管理器传的是「距上次被 tick 的经过 tick 数」（
     * {@code ticks = currentTick - tickTracker.getLastTick()}），而<b>节点睡着期间 lastTick 不更新</b>，
     * 所以睡醒那一次会拿到整段睡眠的时长（几分钟 = 上万 tick）。
     * 老版本把这它全当真实经过时间，直接补出几百上千个陨石粉 —— 就是「先静默一分钟、然后瞬间爆量」。
     * 面板的最大 tick 间隔是 120（TickRates.AnnihilationPlane），超过它只能说明中间睡过，不该算产量。
     */
    public static final int MAX_ELAPSED_TICKS = 120;

    /**
     * 每个面板一份的进度器。
     *
     * <h2>为什么按 elapsedTicks 累加</h2>
     * AE2 的 {@code tickingRequest(node, ticks)} 里那个 {@code ticks} 是<b>距上次调用经过的 tick 数</b>
     * （空闲时可能一次给你 120）。如果按「调用次数」加，实际速率 = 间隔 × tick 间隔，
     * 和设计的「20 秒 / 17 秒 / 1 秒」毫无关系 —— 这正是上一版表现得诡异的原因。
     *
     * <h2>三种状态</h2>
     * <ul>
     *   <li>条件不满足（离线 / 没朝上 / 被挡）→ 进度清零；</li>
     *   <li>网络存不下 → {@link #freeze()} 把进度压回满格，等有空间只补 1 个（不爆量）；</li>
     *   <li>正常 → 按经过 tick 数累积，够一个就返回 1，够多个（tick 被拉长）就返回多个。</li>
     * </ul>
     */
    public static final class Tracker {
        private int progress;
        private int scanCooldown;
        private boolean met;
        private int interval = 1;
        private boolean clamped;

        public int progress() {
            return progress;
        }

        public int interval() {
            return interval;
        }

        /** 上一次 advance 是否发生了「睡醒补算」的夹取（诊断用）。 */
        public boolean wasClamped() {
            return clamped;
        }

        /** 当前条件是否满足（供「保持清醒」注入判断）。 */
        public boolean conditionsMet() {
            return met;
        }

        /**
         * 推进一次，返回<b>本次应该插入的数量</b>（0 表示还没到点）。
         *
         * @param elapsedTicks AE2 传进来的「距上次调用经过的 tick 数」
         */
        public int advance(Level level, BlockPos pos, Direction side, boolean active, boolean doubled,
                           int elapsedTicks) {
            // 在线 / 朝向是便宜检查，每次都做
            if (level == null || !active || side != Direction.UP) {
                met = false;
                progress = 0;
                return 0;
            }
            // 上方 10 格的扫描贵，但方向相反：
            //   · 现在是「被挡」→ 每次都重扫（否则玩家挖开方块后要等 20 次调用才恢复，体验很怪）
            //   · 现在是「通畅」→ 每 SCAN_INTERVAL 次扫一次（这是常见情况，省性能）
            if (!met) {
                met = skyClear(level, pos);
                scanCooldown = SCAN_INTERVAL;
                if (!met) {
                    progress = 0;
                    return 0;
                }
            } else if (scanCooldown-- <= 0) {
                met = skyClear(level, pos);
                scanCooldown = SCAN_INTERVAL;
                if (!met) {
                    progress = 0;
                    return 0;
                }
            }
            interval = intervalTicks(pos.getY(), level.dimension().location(), doubled);
            // 夹取：睡醒后的巨大 elapsed 不算产量（原因见 MAX_ELAPSED_TICKS 注释）
            int elapsed = Math.max(1, Math.min(elapsedTicks, MAX_ELAPSED_TICKS));
            clamped = elapsedTicks > MAX_ELAPSED_TICKS;
            progress += elapsed;
            return Math.min(progress / interval, MAX_BURST);
        }

        /** 成功插入 count 个后扣掉对应进度。 */
        public void produced(int count) {
            progress -= count * interval;
            if (progress < 0) {
                progress = 0;
            }
        }

        /** 网络存不下：压回满格，停止继续累积（有空间时只补 1 个）。 */
        public void freeze() {
            progress = Math.min(progress, interval);
        }

        /** 测试用：直接改条件缓存，免得依赖真实世界。 */
        public void forceMetForTest(boolean value) {
            met = value;
        }

        /** 测试用。 */
        public void setProgressForTest(int value) {
            progress = value;
        }
    }
}