package com.maixr.entropytech.content.entropy.client;

import com.maixr.entropytech.EntropyTech;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * 客户端探针：把"AI 能读到游戏里发生了什么"这件事做进模组本体。
 *
 * <p>思路直接来自 minecraft-mod-dev 的 {@code mcdev_ui} / {@code mcdev_screenshot}：
 * 游戏内起一个本地 HTTP 服务，外部（agent）就能直接查询界面结构、槽位坐标、触发截图，
 * 不需要人肉截图转述。
 *
 * <p>与仓库的差别：仓库的探针是 MC 1.20.1 Forge 的 dev jar，无法加载进 1.21.1 NeoForge，
 * 所以这里用同样的协议在模组里复现最小子集：
 * <ul>
 *   <li>{@code GET /status} —— 当前界面、窗口尺寸、GUI 原点、每个槽位的相对/屏幕坐标</li>
 *   <li>{@code GET /shot}  —— 触发一次原版截图，返回最新截图文件路径</li>
 *   <li>{@code GET /log?lines=N} —— 返回 latest.log 末尾 N 行</li>
 * </ul>
 *
 * <p>只监听 127.0.0.1:39002，仅本机可访问。
 */
@EventBusSubscriber(modid = EntropyTech.MOD_ID, value = Dist.CLIENT)
public final class EntropyProbe {

    private static final int PORT = 39002;
    private static HttpServer server;

    private EntropyProbe() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(EntropyProbe::start);
    }

    private static synchronized void start() {
        if (server != null) {
            return;
        }
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", PORT), 0);
            server.createContext("/status", ex -> respond(ex, onRenderThread(EntropyProbe::statusText)));
            server.createContext("/shot", ex -> respond(ex, onRenderThread(EntropyProbe::triggerShot)));
            server.createContext("/log", ex -> respond(ex, tailLog(ex)));
            server.createContext("/shotfile", ex -> respond(ex, newestShotPath()));
            server.setExecutor(Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "entropy-probe");
                t.setDaemon(true);
                return t;
            }));
            server.start();
            EntropyTech.LOGGER.info("[entropy-probe] listening on http://127.0.0.1:{}", PORT);
        } catch (Exception e) {
            EntropyTech.LOGGER.error("[entropy-probe] 启动失败", e);
        }
    }

    private static String onRenderThread(java.util.function.Supplier<String> supplier) {
        CompletableFuture<String> future = new CompletableFuture<>();
        Minecraft.getInstance().execute(() -> {
            try {
                future.complete(supplier.get());
            } catch (Throwable t) {
                future.complete("error: " + t);
            }
        });
        try {
            return future.get(3, TimeUnit.SECONDS);
        } catch (Exception e) {
            return "error: " + e;
        }
    }

    private static String statusText() {
        Minecraft mc = Minecraft.getInstance();
        StringBuilder sb = new StringBuilder();
        Screen screen = mc.screen;
        sb.append("screen=").append(screen == null ? "null" : screen.getClass().getName()).append('\n');
        sb.append("guiScale=").append(mc.getWindow().getGuiScale()).append('\n');
        sb.append("window=").append(mc.getWindow().getWidth()).append('x')
          .append(mc.getWindow().getHeight()).append('\n');
        if (screen instanceof AbstractContainerScreen<?> cs) {
            sb.append("imageWidth=").append(cs.getXSize())
              .append(" imageHeight=").append(cs.getYSize()).append('\n');
            sb.append("guiLeft=").append(getLeft(cs)).append(" guiTop=").append(getTop(cs)).append('\n');
            var slots = cs.getMenu().slots;
            for (int i = 0; i < slots.size(); i++) {
                var slot = slots.get(i);
                sb.append("slot ").append(i)
                  .append(" x=").append(slot.x)
                  .append(" y=").append(slot.y)
                  .append(" sx=").append(getLeft(cs) + slot.x)
                  .append(" sy=").append(getTop(cs) + slot.y)
                  .append(" item=").append(slot.getItem().isEmpty() ? "-"
                          : slot.getItem().getHoverName().getString())
                  .append('\n');
            }
        }
        return sb.toString();
    }

    private static int getLeft(AbstractContainerScreen<?> cs) {
        try {
            var f = AbstractContainerScreen.class.getDeclaredField("leftPos");
            f.setAccessible(true);
            return f.getInt(cs);
        } catch (Exception e) {
            return -1;
        }
    }

    private static int getTop(AbstractContainerScreen<?> cs) {
        try {
            var f = AbstractContainerScreen.class.getDeclaredField("topPos");
            f.setAccessible(true);
            return f.getInt(cs);
        } catch (Exception e) {
            return -1;
        }
    }

    private static String triggerShot() {
        Minecraft mc = Minecraft.getInstance();
        Path dir = mc.gameDirectory.toPath().resolve("screenshots");
        long before = newestStamp(dir);
        // 原版 F2 是"按下并抬起的点击事件"：只 setDown(true) 不会被 consumeClick 消费，
        // 所以这里先按下，下一 tick 再抬起，形成一次完整的按键点击。
        var key = mc.options.keyScreenshot;
        key.setDown(true);
        CompletableFuture.delayedExecutor(120, TimeUnit.MILLISECONDS).execute(() -> {
            mc.execute(() -> {
                key.setDown(false);
                key.consumeClick();
            });
        });
        return "screenshot requested, before=" + before;
    }

    /** 返回 screenshots 目录里最新的文件路径。 */
    private static String newestShotPath() {
        Path dir = Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots");
        try (var stream = Files.list(dir)) {
            return stream.filter(p -> p.toString().endsWith(".png"))
                    .max(java.util.Comparator.comparingLong(p -> p.toFile().lastModified()))
                    .map(Path::toString).orElse("none");
        } catch (Exception e) {
            return "error: " + e;
        }
    }

    private static long newestStamp(Path dir) {
        try {
            if (!Files.isDirectory(dir)) {
                return 0;
            }
            try (var stream = Files.list(dir)) {
                return stream.mapToLong(p -> p.toFile().lastModified()).max().orElse(0);
            }
        } catch (IOException e) {
            return 0;
        }
    }

    private static String tailLog(HttpExchange ex) {
        try {
            String q = ex.getRequestURI().getQuery();
            int n = 80;
            if (q != null && q.startsWith("lines=")) {
                n = Integer.parseInt(q.substring(6));
            }
            Path log = Minecraft.getInstance().gameDirectory.toPath().resolve("logs").resolve("latest.log");
            var lines = Files.readAllLines(log, StandardCharsets.UTF_8);
            int from = Math.max(0, lines.size() - n);
            return String.join("\n", lines.subList(from, lines.size()));
        } catch (Exception e) {
            return "error: " + e;
        }
    }

    private static void respond(HttpExchange ex, String body) {
        try {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "text/plain; charset=utf-8");
            ex.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(bytes);
            }
        } catch (IOException ignored) {
            // 客户端关闭连接时忽略
        }
    }
}