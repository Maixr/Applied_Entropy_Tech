package com.maixr.entropytech.content;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.maixr.entropytech.EntropyTech;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 坍缩维度的「诡异文字」—— 玩家探索时，地面上偶尔冒出一句立着的英文短句。
 *
 * <h2>为什么用 text_display 而不是告示牌</h2>
 * 告示牌是方块，会占掉地形、也会被挖掉；text_display 是实体，悬浮在方块上方、
 * 始终正对玩家，观感更像「有人在那里留了句话」。
 *
 * <h2>怎么控制密度</h2>
 * 只在玩家**跨进新区块**时考虑生成一次、概率 35%，并且附近已经有 6 条时不再生成。
 * 这样走一圈看到的量是稀疏的，不会变成广告墙。
 */
@EventBusSubscriber(modid = EntropyTech.MOD_ID)
public final class CollapseVoices {

    public static final ResourceKey<Level> COLLAPSE =
            ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse("entropy_tech:collapse_flat"));

    /** 语料。想加就往下加，越怪越好。 */
    private static final String[] PHRASES = {
            "Can you hear me",
            "I am here",
            "ESCAPE!",
            "Sky is a miracle",
            "I hate flight",
            "NO love",
            "Live goes on",
            "Do not look up",
            "We were here first",
            "It is so quiet",
            "Am I still falling",
            "Turn around",
    };

    /** 5x7 点阵字体（只做大写字母、空格、感叹号、问号、撇号）。 */
    private static final String[][] FONT = new String[128][];

    static {
        letter('A', "01110", "10001", "10001", "11111", "10001", "10001", "10001");
        letter('B', "11110", "10001", "10001", "11110", "10001", "10001", "11110");
        letter('C', "01110", "10001", "10000", "10000", "10000", "10001", "01110");
        letter('D', "11110", "10001", "10001", "10001", "10001", "10001", "11110");
        letter('E', "11111", "10000", "10000", "11110", "10000", "10000", "11111");
        letter('F', "11111", "10000", "10000", "11110", "10000", "10000", "10000");
        letter('G', "01110", "10001", "10000", "10111", "10001", "10001", "01111");
        letter('H', "10001", "10001", "10001", "11111", "10001", "10001", "10001");
        letter('I', "11111", "00100", "00100", "00100", "00100", "00100", "11111");
        letter('J', "00111", "00010", "00010", "00010", "00010", "10010", "01100");
        letter('K', "10001", "10010", "10100", "11000", "10100", "10010", "10001");
        letter('L', "10000", "10000", "10000", "10000", "10000", "10000", "11111");
        letter('M', "10001", "11011", "10101", "10101", "10001", "10001", "10001");
        letter('N', "10001", "11001", "10101", "10011", "10001", "10001", "10001");
        letter('O', "01110", "10001", "10001", "10001", "10001", "10001", "01110");
        letter('P', "11110", "10001", "10001", "11110", "10000", "10000", "10000");
        letter('Q', "01110", "10001", "10001", "10001", "10101", "10010", "01101");
        letter('R', "11110", "10001", "10001", "11110", "10100", "10010", "10001");
        letter('S', "01111", "10000", "10000", "01110", "00001", "00001", "11110");
        letter('T', "11111", "00100", "00100", "00100", "00100", "00100", "00100");
        letter('U', "10001", "10001", "10001", "10001", "10001", "10001", "01110");
        letter('V', "10001", "10001", "10001", "10001", "10001", "01010", "00100");
        letter('W', "10001", "10001", "10001", "10101", "10101", "11011", "10001");
        letter('X', "10001", "10001", "01010", "00100", "01010", "10001", "10001");
        letter('Y', "10001", "10001", "01010", "00100", "00100", "00100", "00100");
        letter('Z', "11111", "00001", "00010", "00100", "01000", "10000", "11111");
        letter('!', "00100", "00100", "00100", "00100", "00100", "00000", "00100");
        letter('?', "01110", "10001", "00001", "00010", "00100", "00000", "00100");
        letter('\'', "00100", "00100", "00000", "00000", "00000", "00000", "00000");
    }

    private static void letter(char c, String... rows) {
        FONT[c] = rows;
    }
    /** 每跨一个区块的生成概率。 */
    private static final float SPAWN_CHANCE = 0.35F;
    /** 玩家周围这么大范围内已经有多少条就停了。 */
    private static final int NEAR_RADIUS = 32;

    /** 摆字用的方块：陨石。懒解析一次，避免静态初始化时注册表还没填好。 */
    private static BlockState skyStone;

    private static final Map<UUID, Long> LAST_CHUNK = new HashMap<>();

    /** 已经摆过字的位置，用来避免在同一片地方反复堆字。 */
    private static final Map<ResourceKey<Level>, List<BlockPos>> PLACED = new HashMap<>();

    private CollapseVoices() {
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % 20 != 0) {
            return;
        }
        ServerLevel level = event.getServer().getLevel(COLLAPSE);
        if (level == null) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            UUID id = player.getUUID();
            long chunk = player.chunkPosition().toLong();
            if (LAST_CHUNK.getOrDefault(id, Long.MIN_VALUE) == chunk) {
                continue;
            }
            LAST_CHUNK.put(id, chunk);
            if (level.random.nextFloat() > SPAWN_CHANCE) {
                continue;
            }
            if (tooCloseToExistingWord(level, player.blockPosition())) {
                continue;
            }
            spawnNear(level, player);
        }
    }

    /** 附近已经摆过字就不再摆，避免同一片地方堆成墙。 */
    private static boolean tooCloseToExistingWord(ServerLevel level, BlockPos center) {
        List<BlockPos> list = PLACED.get(level.dimension());
        if (list == null) {
            return false;
        }
        for (BlockPos p : list) {
            if (p.distSqr(center) < (long) NEAR_RADIUS * NEAR_RADIUS) {
                return true;
            }
        }
        return false;
    }

    private static void remember(ServerLevel level, BlockPos pos) {
        List<BlockPos> list = PLACED.computeIfAbsent(level.dimension(), k -> new java.util.ArrayList<>());
        list.add(pos.immutable());
        // 别让表无限长：超了就丢掉最早的
        if (list.size() > 512) {
            list.remove(0);
        }
    }

    /**
     * 用陨石块在地面上「立」出一句话。
     *
     * <p>做法：5x7 点阵，每个"像素"一块 {@code ae2:sky_stone_block}，
     * 字高 7 格、字宽 5 格、字间留 1 列空隙，整句是一个贴地的薄墙。
     * 只往空气里放，遇到已有方块就跳过 —— 免得在山坡上凿出奇怪的缺口。
     *
     * <p>返回放了多少块，方便测试断言"真的写了东西"。
     */
    public static int placeWord(ServerLevel level, int originX, int originY, int originZ,
                                String phrase, boolean alongX) {
        String text = phrase.toUpperCase(java.util.Locale.ROOT);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int placed = 0;
        int cursor = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            String[] glyph = c < 128 ? FONT[c] : null;
            if (glyph != null) {
                for (int row = 0; row < 7; row++) {
                    String line = glyph[row];
                    for (int col = 0; col < 5; col++) {
                        if (line.charAt(col) != '1') {
                            continue;
                        }
                        int bx = alongX ? originX + cursor + col : originX;
                        int bz = alongX ? originZ : originZ + cursor + col;
                        int by = originY + (6 - row); // row 0 是字的顶部
                        p.set(bx, by, bz);
                        if (level.getBlockState(p).isAir() && level.setBlockAndUpdate(p, skyStone())) {
                            placed++;
                        }
                    }
                }
            }
            cursor += 6; // 5 格字宽 + 1 格间距（空格也占一格）
        }
        return placed;
    }

    private static BlockState skyStone() {
        if (skyStone == null) {
            skyStone = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                    .get(ResourceLocation.parse("ae2:sky_stone_block"))
                    .defaultBlockState();
        }
        return skyStone;
    }

    /** 这句话摆出来有多宽（格），用来做范围检查。 */
    public static int wordWidth(String phrase) {
        return phrase.length() * 6;
    }

    private static void spawnNear(ServerLevel level, ServerPlayer player) {
        var random = level.random;
        int dx = random.nextInt(21) - 10;
        int dz = random.nextInt(21) - 10;
        int x = player.getBlockX() + dx;
        int z = player.getBlockZ() + dz;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        String phrase = PHRASES[random.nextInt(PHRASES.length)];
        // 随机朝向，免得一路走过去全是同一个方向的字
        boolean alongX = random.nextBoolean();
        int placed = placeWord(level, x, y, z, phrase, alongX);
        if (placed > 0) {
            EntropyTech.LOGGER.debug("[collapse] 地面文字 {} @ {}, {}, {}（{} 块）", phrase, x, y, z, placed);
            remember(level, new BlockPos(x, y, z));
        }
    }
    /** 测试用。 */
    public static void resetForTest() {
        LAST_CHUNK.clear();
        PLACED.clear();
    }

    /** 语料（测试用，避免拼写漂移没人发现）。 */
    public static List<String> phrases() {
        return List.of(PHRASES);
    }
}