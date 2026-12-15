package com.maixr.entropytech.content;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.maixr.entropytech.EntropyTech;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLPaths;

/**
 * 活性陨的「悄悄话」系统 —— 语库 + 紫色渐变 + 每人独立的 60 秒节流。
 *
 * <h2>语库放在哪</h2>
 * config/entropy_tech-living-quotes.json：
 * <pre>
 * {
 *   "interval_seconds": 60,
 *   "quotes": ["千载独步，惟公一人", "..."]
 * }
 * </pre>
 * 文件不存在时自动写一份默认的；<b>改完重启游戏生效</b>（不在运行时热读，避免读到写了一半的文件）。
 * 放 config 而不是 data/资源包，是因为 config 用户能直接编辑，不用拆 jar、也不用重载数据包。
 *
 * <h2>渐变怎么做</h2>
 * Minecraft 的聊天文本没有原生渐变，只能<b>逐字</b>给颜色：
 * 把整句拆成单个字符、每个字符按位置在两色之间插值，再拼成一个 Component。
 */
public final class LivingQuotes {

    /** 默认语库。用户可以在 config 里整份替换。 */
    private static final List<String> DEFAULT_QUOTES = List.of(
            "千载独步，惟公一人",
            "孤影照寒潭，此心自澄明",
            "万古长空，一朝风月",
            "你且慢慢走，我一直在",
            "天下谁人不识君",
            "我本楚狂人，凤歌笑孔丘",
            "且将新火试新茶，诗酒趁年华",
            "星垂平野阔，月涌大江流",
            "此去经年，应是良辰好景虚设",
            "没什么大不了的，有我陪着你",
            "石中藏火，静待千年",
            "天不生我，万古如长夜");

    /** 渐变的两个端点（浅紫 → 深紫）。 */
    private static final int GRADIENT_FROM = 0xE6D5FF;
    private static final int GRADIENT_TO = 0x8B5CF6;
    /** 前缀「活性陨：」的颜色。 */
    private static final int PREFIX_COLOR = 0xC9A8FF;

    /** 拿到手之后第一句话（固定这句），以及等多久说它。 */
    private static final String DEFAULT_GREETING = "千载独步，惟公一人";
    private static final int DEFAULT_GREETING_DELAY_SECONDS = 10;

    private static volatile List<String> quotes = DEFAULT_QUOTES;
    private static volatile int intervalSeconds = 60;
    private static volatile String greeting = DEFAULT_GREETING;
    private static volatile int greetingDelaySeconds = DEFAULT_GREETING_DELAY_SECONDS;
    private static volatile boolean loaded;

    /** 每个玩家上次说话的游戏刻 / 下一条语录的游标。 */
    private static final Map<UUID, Long> FIRST_SEEN = new HashMap<>();
    private static final Map<UUID, Long> LAST_SPOKEN = new HashMap<>();
    private static final Map<UUID, Integer> CURSOR = new HashMap<>();
    /** 已经说过开场白的人。 */
    private static final java.util.Set<UUID> GREETED = new java.util.HashSet<>();

    private LivingQuotes() {
    }

    /** config 文件路径。 */
    public static Path configPath() {
        return FMLPaths.CONFIGDIR.get().resolve("entropy_tech-living-quotes.json");
    }

    /** 服务端启动时调一次：读 config，不存在就写一份默认的。 */
    public static synchronized void load() {
        Path path = configPath();
        try {
            if (!Files.exists(path)) {
                writeDefault(path);
            }
            String json = Files.readString(path, StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            if (root.has("interval_seconds")) {
                int v = root.get("interval_seconds").getAsInt();
                intervalSeconds = Math.max(5, v); // 太短会刷屏，兜到 5 秒以上
            }
            if (root.has("greeting")) {
                String g = root.get("greeting").getAsString();
                if (g != null && !g.isBlank()) {
                    greeting = g;
                }
            }
            if (root.has("greeting_delay_seconds")) {
                greetingDelaySeconds = Math.max(0, root.get("greeting_delay_seconds").getAsInt());
            }
            if (root.has("quotes")) {
                JsonArray arr = root.getAsJsonArray("quotes");
                List<String> list = new ArrayList<>();
                for (JsonElement e : arr) {
                    String s = e.getAsString();
                    if (s != null && !s.isBlank()) {
                        list.add(s);
                    }
                }
                if (!list.isEmpty()) {
                    quotes = List.copyOf(list);
                }
            }
            loaded = true;
            EntropyTech.LOGGER.info("[entropy_tech] 活性陨语库已载入：{} 条，间隔 {} 秒", quotes.size(), intervalSeconds);
        } catch (Exception e) {
            // 读失败不能影响启动：退回默认语库，并把原因打出来
            EntropyTech.LOGGER.warn("[entropy_tech] 活性陨语库读取失败，使用内置默认语库：{}", e.toString());
            quotes = DEFAULT_QUOTES;
            intervalSeconds = 60;
            loaded = true;
        }
    }

    private static void writeDefault(Path path) throws IOException {
        Files.createDirectories(path.getParent());
        JsonObject root = new JsonObject();
        root.addProperty("greeting", DEFAULT_GREETING);
        root.addProperty("greeting_delay_seconds", DEFAULT_GREETING_DELAY_SECONDS);
        root.addProperty("interval_seconds", 60);
        JsonArray arr = new JsonArray();
        for (String s : DEFAULT_QUOTES) {
            arr.add(s);
        }
        root.add("quotes", arr);
        Files.writeString(path, root.toString(), StandardCharsets.UTF_8);
    }

    /** 当前实际生效的间隔（秒），测试用。 */
    public static int intervalSeconds() {
        return intervalSeconds;
    }

    /** 当前实际生效的语库（只读），测试用。 */
    public static List<String> quotes() {
        return quotes;
    }

    /** 测试用：清掉玩家状态，避免用例之间互相影响。 */
    public static void resetForTest() {
        FIRST_SEEN.clear();
        LAST_SPOKEN.clear();
        CURSOR.clear();
        GREETED.clear();
    }

    /** 当前生效的开场白，测试用。 */
    public static String greeting() {
        return greeting;
    }

    /** 开场白延迟（秒），测试用。 */
    public static int greetingDelaySeconds() {
        return greetingDelaySeconds;
    }

    /**
     * 纯函数版的状态机：决定这一刻该做什么。抽出来是为了能测 ——
     * 「开场白要等 10 秒」这种时序，靠肉眼看游戏根本验不出来。
     *
     * @return 0 = 什么都不做，1 = 说开场白，2 = 从语库里说一句
     */
    public static int decide(long now, Long firstSeen, boolean greeted, Long lastSpoken,
                             int greetingDelay, int interval) {
        if (firstSeen == null) {
            return 0; // 刚拿到：只记时
        }
        if (!greeted) {
            return now - firstSeen >= greetingDelay * 20L ? 1 : 0;
        }
        if (lastSpoken == null) {
            return 2;
        }
        return now - lastSpoken >= interval * 20L ? 2 : 0;
    }

    /**
     * 每 tick 被物品调用一次（物品侧已经按 20 tick 节流）。
     * 到时间就往聊天栏发一句，并推进该玩家的语录游标。
     */
    public static void pulse(ServerPlayer player) {
        if (!loaded) {
            load();
        }
        long now = player.serverLevel().getGameTime();
        UUID id = player.getUUID();
        Long firstSeen = FIRST_SEEN.get(id);
        if (firstSeen == null) {
            FIRST_SEEN.put(id, now);
            firstSeen = now;
        }
        boolean greeted = GREETED.contains(id);
        int action = decide(now, firstSeen, greeted, LAST_SPOKEN.get(id),
                greetingDelaySeconds, intervalSeconds);
        if (action == 1) {
            // 开场白固定一句；语库游标跳到 1，避免下一句立刻重复同一行
            GREETED.add(id);
            LAST_SPOKEN.put(id, now);
            CURSOR.put(id, 1);
            player.displayClientMessage(message(greeting), false);
        } else if (action == 2) {
            LAST_SPOKEN.put(id, now);
            int idx = CURSOR.getOrDefault(id, 1) % quotes.size();
            CURSOR.put(id, idx + 1);
            player.displayClientMessage(message(quotes.get(idx)), false);
        }
    }

    /** 组装一条消息：前缀 + 引号内的紫色渐变。 */
    public static Component message(String quote) {
        MutableComponent text = Component.literal("活性陨：")
                .withStyle(Style.EMPTY.withColor(TextColor.fromRgb(PREFIX_COLOR)));
        text.append(gradient("“" + quote + "”", GRADIENT_FROM, GRADIENT_TO));
        return text;
    }

    /** 逐字插值出渐变 —— 聊天文本没有原生渐变。 */
    public static MutableComponent gradient(String text, int fromRgb, int toRgb) {
        MutableComponent out = Component.empty();
        int n = text.length();
        if (n == 0) {
            return out;
        }
        int span = Math.max(1, n - 1);
        int r0 = (fromRgb >> 16) & 0xFF, g0 = (fromRgb >> 8) & 0xFF, b0 = fromRgb & 0xFF;
        int r1 = (toRgb >> 16) & 0xFF, g1 = (toRgb >> 8) & 0xFF, b1 = toRgb & 0xFF;
        for (int i = 0; i < n; i++) {
            float t = i / (float) span;
            int r = Math.round(r0 + (r1 - r0) * t);
            int g = Math.round(g0 + (g1 - g0) * t);
            int b = Math.round(b0 + (b1 - b0) * t);
            out.append(Component.literal(String.valueOf(text.charAt(i)))
                    .withStyle(Style.EMPTY.withColor(TextColor.fromRgb((r << 16) | (g << 8) | b))));
        }
        return out;
    }
}