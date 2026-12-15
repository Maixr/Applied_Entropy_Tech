package com.maixr.entropytech.content.entropy.client;

import com.maixr.entropytech.EntropyTech;

import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

/**
 * 客户端调试命令：{@code /entropy uidump}。
 *
 * <p>把当前逆熵装配反应室界面的**几何数据**（窗口尺寸、GUI 原点、每个槽位相对/屏幕坐标）
 * 写成 {@code <.minecraft>/entropy-ui.json}，方便外部直接读取校验。
 *
 * <p>思路来自 minecraft-mod-dev 的 {@code mcdev_ui}：让工具侧读到界面结构，
 * 而不是靠截图目测。1.20.1 Forge 的探针不能直接用在 1.21.1 NeoForge 上，
 * 所以在模组里补了这条最小可用的命令。
 */
@EventBusSubscriber(modid = EntropyTech.MOD_ID, value = Dist.CLIENT)
public final class EntropyUiDumpCommand {

    private EntropyUiDumpCommand() {
    }

    @SubscribeEvent
    public static void register(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("entropy")
                .then(Commands.literal("uidump").executes(ctx -> {
                    var mc = Minecraft.getInstance();
                    if (!(mc.screen instanceof EntropyAssemblerScreen screen)) {
                        if (mc.player != null) {
                            mc.player.displayClientMessage(Component.literal("请先打开逆熵装配反应室界面"), false);
                        }
                        return 0;
                    }
                    try {
                        var path = mc.gameDirectory.toPath().resolve("entropy-ui.json");
                        java.nio.file.Files.writeString(path, screen.exportLayout());
                        if (mc.player != null) {
                            mc.player.displayClientMessage(
                                    Component.literal("已导出界面布局: " + path), false);
                        }
                        EntropyTech.LOGGER.info("[entropy-assembler-gui] 导出布局到 {}", path);
                    } catch (Exception e) {
                        EntropyTech.LOGGER.error("导出界面布局失败", e);
                    }
                    return 1;
                })));
    }
}
