package com.maixr.entropytech.client;

import com.maixr.entropytech.EntropyTech;

import guideme.Guide;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

/**
 * 本模组的 GuideME 指南（游戏内「长按 G」打开的那本书）。
 *
 * <h2>内容放在哪</h2>
 * <pre>
 *   src/main/resources/assets/entropy_tech/guides/entropy_tech/
 *     index.md                ← 起始页（总览）
 *     controllers.md          ← 控制器总览与对比表
 *     primitive-controller.md ← 原始控制器（2 频道 / 150 AE）
 *     rough-controller.md     ← 粗糙控制器（4 频道 / 500 AE）
 *     flawed-controller.md    ← 缺陷控制器（8 频道 / 2000 AE）
 *     simple-controller.md    ← 简易控制器（16 频道 / 4000 AE）
 * </pre>
 * 构建器的 {@code folder("guides/entropy_tech")} 指的就是这个目录
 * （相对 {@code assets/entropy_tech/}）。AE2 用 {@code .folder("ae2guide")}，
 * 本模组放在自己命名空间的 {@code guides/} 下更清晰。
 *
 * <h2>「长按 G」怎么来的 —— 不需要自己注册按键</h2>
 * 已用 javap 核对 {@code GuideBuilder} 的全部公开方法，与热键相关的只有
 * <b>{@code disableOpenHotkey()}</b> —— 也就是说<b>默认就允许被热键打开</b>。
 * GuideME 自带「打开指南」按键（默认 {@code G}）：场上只有一本可用指南时直接打开它，
 * 多本时弹出列表。本模组只注册一本，所以长按 G 直接进这本书。
 *
 * <p><b>踩过的坑</b>：最初想当然写了 {@code .availableToOpenHotkey()} ——
 * 那个方法不存在（我是凭印象猜的），会直接编译失败。查过 javap 才知道是
 * 「默认开启、要关才调用 disable」的相反设计。
 *
 * <h2>为什么注册在客户端</h2>
 * {@code Guide} 构造时会读资源包里的 markdown 并编译成文档模型 —— 纯客户端行为，
 * 服务端没有也读不到。因此整个类都在 {@code Dist.CLIENT} 下，
 * 并挂在 {@link RegisterClientReloadListenersEvent} 上：
 * 每次资源重载（含游戏内 F3+T）都会重新编译，改文案不必重启。
 */
@EventBusSubscriber(modid = EntropyTech.MOD_ID, value = Dist.CLIENT)
public final class EntropyGuide {

    /**
     * 指南 id。
     *
     * <p>必须与 {@code assets/entropy_tech/guides/entropy_tech/} 目录对应 ——
     * GuideME 按「指南 id 的 path」去找同名子目录。
     */
    public static final ResourceLocation GUIDE_ID = EntropyTech.id("entropy_tech");

    private static Guide guide;

    private EntropyGuide() {
    }

    /** 已构建的指南实例；尚未重载时可能为 null。 */
    public static Guide guide() {
        return guide;
    }

    @SubscribeEvent
    public static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
        guide = Guide.builder(GUIDE_ID)
                .folder("guides/entropy_tech")
                .startPage(EntropyTech.id("index"))
                .build();
    }
}
