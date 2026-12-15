package com.maixr.entropytech.content.meteor;

import com.maixr.entropytech.EntropyTech;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;

/**
 * 三台陨石机器的「右键开界面」防御层（0.18.0）。
 *
 * <h2>为什么需要</h2>
 * 用户 2026-12-10 报告：与本模组机器交互时<b>偶发被踢出服务器</b>，且没有崩溃报告。
 * 静默掉线的典型形态就是「某个包处理 / 菜单构造 / 交互回调抛了异常」——
 * 异常在 netty 通道或菜单构造里被吞成一次 disconnect，既不会写 crash-report，
 * 也不一定在 latest.log 里留 stacktrace。
 *
 * <p>{@code MenuOpener.open(...)} 的整条链路（{@code MenuTypeBuilder.open} →
 * {@code player.openMenu} → 菜单构造器 → {@code initMenu}）都在<b>服务端线程同步执行</b>，
 * 任何一步抛异常都会顺着方块交互直接冒到服务器 tick。这里把它整段包住：
 * 记日志 + 返回 {@link InteractionResult#PASS}（把手交回给后续处理器），
 * 玩家留在世界里，机器下一 tick 照常工作。
 *
 * <p>注意<b>不能</b>在客户端跑开界面逻辑：{@code MenuOpener} 里有
 * {@code Preconditions.checkArgument(!player.level().isClientSide())}，
 * 客户端调它会直接抛 {@code IllegalArgumentException}。
 */
public final class MachineInteraction {

    private MachineInteraction() {
    }

    /**
     * 在服务端安全地打开界面。
     *
     * @param machine    机器名（只用于日志）
     * @param level      交互发生的 Level
     * @param openAction 真正的开界面动作（必须只在服务端执行）
     * @return 客户端恒为 {@link InteractionResult#SUCCESS}；服务端成功为
     *         {@link InteractionResult#CONSUME}，抛异常被拦下则为 {@link InteractionResult#PASS}
     */
    public static InteractionResult openMenuSafely(String machine, Level level, Runnable openAction) {
        if (level == null) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            // 客户端这一支只是为了让手臂挥动 / 音效正常；真正的菜单由服务端下发
            return InteractionResult.SUCCESS;
        }
        try {
            openAction.run();
        } catch (Exception e) {
            // Exception 而不是 Throwable：Error（OOM / 栈溢出）应当照旧冒出去，不能被我们吞掉
            EntropyTech.LOGGER.error("打开 " + machine + " 界面时抛异常（已拦截，玩家不会被踢出）", e);
            return InteractionResult.PASS;
        }
        return InteractionResult.CONSUME;
    }

    /**
     * 同一套防御，用于「交互前先做点什么」的动作（例如流体桶交互）。
     *
     * @return 动作是否正常完成（false = 抛过异常，已记日志）
     */
    public static boolean guard(String what, Runnable action) {
        try {
            action.run();
            return true;
        } catch (Exception e) {
            EntropyTech.LOGGER.error(what + " 时抛异常（已拦截）", e);
            return false;
        }
    }
}
