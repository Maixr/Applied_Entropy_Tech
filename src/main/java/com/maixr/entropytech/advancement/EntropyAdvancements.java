package com.maixr.entropytech.advancement;

import javax.annotation.Nullable;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.registry.EntropyBlocks;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * 本模组的成就发放。
 *
 * <h2>两个成就</h2>
 * <ul>
 *   <li>{@code entropy_tech:primitive_controller}「原始人，启动！」
 *       —— 造出第一个原始人控制器（{@link PlayerEvent.ItemCraftedEvent} 判定）；</li>
 *   <li>{@code entropy_tech:terminal_explosion}「原始人也能轻而易举」
 *       —— 被原始人调试终端的关闭爆炸炸到（由
 *       {@code PrimitiveTerminalUnstable.detonate} 主动调用）。</li>
 * </ul>
 *
 * <h2>为什么成就 JSON 的 criteria 用 {@code minecraft:impossible}</h2>
 * 成就既要有图标/标题/吐司，又不想让原版触发器抢先发放。
 * 用 {@code minecraft:impossible}（永不自动满足）+ 服务端 {@code PlayerAdvancements.award}
 * 手动发放，是 1.21.1 里最干净的「纯代码触发」写法：JSON 只负责展示，
 * 触发时机完全由我们控制。criteria 名固定为 {@link #CRITERION}。
 *
 * <h2>🔴 曾经的真实缺陷：{@code award()} 第二个参数不是「原因」，而是 <b>criteria 名</b></h2>
 * {@code PlayerAdvancements.award(holder, name)} 内部是：
 * <pre>
 *   AdvancementProgress progress = this.getOrStartProgress(holder);
 *   progress.grantProgress(name);        // ← 用 name 去 criteria 里查
 * </pre>
 * 而 {@code AdvancementProgress.grantProgress(String)}：
 * <pre>
 *   CriterionProgress c = this.criteria.get(name);
 *   if (c != null &amp;&amp; !c.isDone()) { c.grant(); return true; }
 *   return false;                        // ← 查不到就静默返回 false
 * </pre>
 * 也就是说传进去的字符串必须<b>精确等于 JSON 里 criteria 的键名</b>
 * （本模组是 {@code impossible}）。查不到不抛异常、不报错，只返回 false ——
 * <b>成就永远发不出去，而游戏日志干干净净</b>。
 *
 * <p>早先这里传的是 {@code "controller_crafted"} / {@code "terminal_exploded"}
 * 这种「原因描述」，完全对不上 criteria 键 → 两个成就 100% 静默失效
 * （玩家达成时没有任何提示）。当时的 javadoc 还把该参数写成
 * 「只用于进度记录，可任意」—— 这个错误的注释正是 bug 的来源。
 *
 * <p><b>为什么测试也没抓到</b>：最初的测试只断言
 * {@code ServerAdvancementManager.get(id) != null}（JSON 加载成功），
 * 根本没有调用 {@code award()}。改成「真调 award、再回读 isDone()」后立刻变红。
 */
@EventBusSubscriber(modid = EntropyTech.MOD_ID)
public final class EntropyAdvancements {

    /** 造出第一个原始人控制器。 */
    public static final ResourceLocation PRIMITIVE_CONTROLLER = EntropyTech.id("primitive_controller");

    /** 被终端关闭爆炸炸到。 */
    public static final ResourceLocation TERMINAL_EXPLOSION = EntropyTech.id("terminal_explosion");

    /**
     * 成就 JSON 里定义的唯一 criteria 名。
     *
     * <p>两个成就的 JSON 都写的是 {@code "criteria": {"impossible": {...}}}，
     * 所以 {@code award()} 必须传这个字符串。<b>改 JSON 的键名时必须同步改这里。</b>
     */
    public static final String CRITERION_NAME = "impossible";

    /** 内部别名，语义同 {@link #CRITERION_NAME}。 */
    private static final String CRITERION = CRITERION_NAME;

    private EntropyAdvancements() {
    }

    /**
     * 造出第一个原始人控制器 → 发「原始人，启动！」。
     *
     * <p>用 {@code ItemCraftedEvent} 而不是 {@code inventory_changed} 触发器：
     * 后者在创造模式取物品、/give、从箱子里拖出来时也会满足，
     * 这里要的是「真的合成出来」。
     */
    @SubscribeEvent
    public static void onItemCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (EntropyBlocks.PRIMITIVE_CONTROLLER.is(event.getCrafting())) {
            award(event.getEntity(), PRIMITIVE_CONTROLLER);
        }
    }

    /**
     * 给玩家发放一个本模组的成就。
     *
     * <p>只在服务端生效；客户端调用、玩家已离线、成就 JSON 缺失时都是安全的空操作
     * （缺失时打一条 warn，方便排查数据包没打进去）。
     *
     * @param player 目标玩家（不是 {@link ServerPlayer} 时直接返回）
     * @param id     成就 id（见 {@link #PRIMITIVE_CONTROLLER} / {@link #TERMINAL_EXPLOSION}）
     */
    public static void award(@Nullable Player player, ResourceLocation id) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        var server = serverPlayer.getServer();
        if (server == null) {
            return;
        }
        AdvancementHolder holder = server.getAdvancements().get(id);
        if (holder == null) {
            EntropyTech.LOGGER.warn("[entropy_tech] 成就 {} 不存在（数据包没打进去？）", id);
            return;
        }
        if (serverPlayer.getAdvancements().getOrStartProgress(holder).isDone()) {
            return;
        }
        // ★ 第二个参数是 criteria 名，必须与 JSON 的键一致（见类文档）。
        boolean granted = serverPlayer.getAdvancements().award(holder, CRITERION);
        if (!granted) {
            // 正常不会走到这里；一旦走到就说明 criteria 名与 JSON 不匹配
            // （原版对此不报错、只返回 false，所以必须自己喊出来）。
            EntropyTech.LOGGER.warn("[entropy_tech] 成就 {} 授予失败：criteria '{}' 不存在于 JSON 中",
                    id, CRITERION);
        }
    }

    /** 便捷重载：{@link #TERMINAL_EXPLOSION} 用。 */
    public static void awardTerminalExplosion(Player player) {
        award(player, TERMINAL_EXPLOSION);
    }
}
