package com.maixr.entropytech.content;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import com.maixr.entropytech.EntropyTech;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 「把材料丢进祭坛方块」类配方 —— 末地传送门出终焉陨、染梦裂隙出染梦陨。
 *
 * <h2>为什么不用合成台配方</h2>
 * 需求是「向方块丢出材料，方块吐出成品」，这不是任何配方类型能表达的，
 * 所以在实体层面做：盯着材料物品实体，落进目标方块就被吞掉，凑齐两种就吐成品。
 *
 * <h2>为什么物品被吞而不是留在原地</h2>
 * 末地传送门会把物品实体传到末地（原版行为），留着它既有传送副作用、又要跟传送事件抢时序。
 * 直接吞掉更干净：物品「掉进」传送门/裂隙本来就是消耗掉的意思。
 *
 * <h2>配对规则</h2>
 * 同维度、4 格以内、30 秒内、两种材料各一。半套会挂在待配对表里等另一半（超时自动作废）。
 */
@EventBusSubscriber(modid = EntropyTech.MOD_ID)
public final class AltarCrafting {

    /** 物品在方块上停留多久算「丢进去了」——直接判定，不需要时间。 */
    private static final int PAIR_RADIUS = 6;
    /** 半套材料的有效期（游戏刻）：30 秒。 */
    private static final long PAIR_TIMEOUT_TICKS = 600L;

    /** 一种「祭坛」配方。kind 用 0/1 区分两种材料。 */
    private record Ritual(String blockId, String impurityId, String pureId, String resultId,
                          SoundEvent sound, float volume) {
    }

    private static final Ritual END_PORTAL = new Ritual(
            "minecraft:end_portal",
            "entropy_tech:compressed_yunkuang_7x",
            "entropy_tech:pure_yunkuang_7x",
            "entropy_tech:finale_yunkuang",
            SoundEvents.END_PORTAL_SPAWN, 1.0F);

    private static final Ritual DYEDREAM_FISSURE = new Ritual(
            "pasterdream:dyedream_crack",
            "entropy_tech:compressed_yunkuang_5x",
            "entropy_tech:pure_yunkuang_5x",
            "entropy_tech:dyedream_yunkuang",
            SoundEvents.AMETHYST_BLOCK_CHIME, 1.4F);

    private static final List<Ritual> RITUALS = List.of(END_PORTAL, DYEDREAM_FISSURE);

    /** 正在被盯的材料物品（弱引用，别拖住实体）。 */
    private static final Set<ItemEntity> WATCHED =
            Collections.newSetFromMap(new WeakHashMap<ItemEntity, Boolean>());

    /** 已经为它打过「停在非祭坛方块上」日志的实体，避免每 tick 刷屏。 */
    private static final Set<ItemEntity> LOGGED =
            Collections.newSetFromMap(new WeakHashMap<ItemEntity, Boolean>());

    /** 已经吞掉、等另一半的材料。 */
    private static final List<Offering> PENDING = new ArrayList<>();

    /** 一条待配对记录。 */
    public record Offering(ResourceKey<Level> dimension, BlockPos pos, int kind, long time) {
    }

    private AltarCrafting() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        // 语库只在服务端启动时读一次；改 config 后重启生效
        LivingQuotes.load();
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ItemEntity item)) {
            return;
        }
        if (ritualOf(item.getItem()) == null) {
            return;
        }
        // 物品可能一出生就已经在传送门方块里（玩家贴脸扔进去的就是这样）。
        // 末地传送门对非玩家实体几乎是立刻传送的，等到 tick 里再看就已经被送走了 ——
        // 所以这里先判一次，命中就地吞掉。
        if (item.level() instanceof ServerLevel level && ritualAt(level, item.blockPosition()) != null) {
            handle(level, item);
            return;
        }
        WATCHED.add(item);
    }

    /**
     * 材料要跨维度时拦下来。
     *
     * <p>末地传送门对非玩家实体的传送延迟极短，不拦的话物品一进传送门就被送到末地，
     * 我们的 tick 逻辑根本来不及看见它 —— 这正是「配方不生效」的直接原因。
     * 拦住之后物品留在原地，下一次 tick 就会按「停在祭坛方块上」被正常处理。
     */
    @SubscribeEvent
    public static void onTravel(EntityTravelToDimensionEvent event) {
        if (!(event.getEntity() instanceof ItemEntity item)) {
            return;
        }
        if (!(item.level() instanceof ServerLevel level)) {
            return;
        }
        if (ritualOf(item.getItem()) == null) {
            return;
        }
        // 材料**一律**不跨维度：否则一旦方块 id 认错，物品会被原版传送机制带走，
        // 玩家看到的就是"材料被吃了、什么都没发生"，而且我们这边一条日志都没有。
        EntropyTech.LOGGER.info("[altar] 材料 {} 试图跨维度去 {}（所在方块 {} / 脚下 {} / 头顶 {}）→ 拦下",
                item.getItem().getItem(), event.getDimension().location(),
                blockId(level, item.blockPosition()),
                blockId(level, item.blockPosition().below()),
                blockId(level, item.blockPosition().above()));
        event.setCanceled(true);
        handle(level, item);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (WATCHED.isEmpty()) {
            return;
        }
        // 复制一份再遍历：处理过程中会 discard 实体、改动 WATCHED
        for (ItemEntity item : new ArrayList<>(WATCHED)) {
            if (item.isRemoved() || !item.isAlive()) {
                WATCHED.remove(item);
                continue;
            }
            if (!(item.level() instanceof ServerLevel level)) {
                continue;
            }
            if (altarPos(level, item.blockPosition()) == null) {
                // 只在第一次看到这个实体时记一条，避免刷屏
                if (LOGGED.add(item)) {
                    EntropyTech.LOGGER.info("[altar] 材料 {} 停在非祭坛方块上：本体 {} / 脚下 {} / 头顶 {}",
                            item.getItem().getItem(),
                            blockId(level, item.blockPosition()),
                            blockId(level, item.blockPosition().below()),
                            blockId(level, item.blockPosition().above()));
                }
                continue;
            }
            handle(level, item);
        }
        long now = event.getServer().overworld().getGameTime();
        PENDING.removeIf(o -> now - o.time() > PAIR_TIMEOUT_TICKS);
    }

    private static void handle(ServerLevel level, ItemEntity item) {
        BlockPos itemPos = item.blockPosition();
        BlockPos altar = altarPos(level, itemPos);
        if (altar == null) {
            return; // 还没落到祭坛方块上，继续盯着
        }
        Ritual ritual = ritualAt(level, altar);
        if (ritual == null) {
            return;
        }
        int kind = kindOf(item.getItem(), ritual);
        if (kind < 0) {
            return; // 这是别的仪式的东西，不管它
        }
        BlockPos pos = altar;
        // 吞掉材料
        EntropyTech.LOGGER.info("[altar] 吞入材料 {} @ {}（{}）", item.getItem().getItem(), pos, ritual.blockId());
        item.discard();
        WATCHED.remove(item);

        long now = level.getGameTime();
        int partner = findPartner(PENDING, level.dimension(), pos, 1 - kind, now);
        if (partner >= 0) {
            PENDING.remove(partner);
            EntropyTech.LOGGER.info("[altar] 配对成功 @ {}，产出 {}", pos, ritual.resultId());
            give(level, pos, ritual);
        } else {
            EntropyTech.LOGGER.info("[altar] 已记录半套材料 kind={} @ {}（待配对 {} 条）",
                    kind, pos, PENDING.size());
            PENDING.add(new Offering(level.dimension(), pos.immutable(), kind, now));
        }
    }

    /** 找出可配对的那一半，返回下标，找不到返回 -1。抽成纯函数便于测试。 */
    public static int findPartner(List<Offering> pending, ResourceKey<Level> dimension, BlockPos pos,
                                  int wantKind, long now) {
        for (int i = 0; i < pending.size(); i++) {
            Offering o = pending.get(i);
            if (!o.dimension().equals(dimension)) {
                continue;
            }
            if (o.kind() != wantKind) {
                continue;
            }
            if (now - o.time() > PAIR_TIMEOUT_TICKS) {
                continue;
            }
            if (o.pos().distManhattan(pos) > PAIR_RADIUS) {
                continue;
            }
            return i;
        }
        return -1;
    }

    private static void give(ServerLevel level, BlockPos pos, Ritual ritual) {
        // 注意：这里必须查 **物品** 注册表。之前写成 BuiltInRegistries.BLOCK，
        // 而 finale_yunkuang / dyedream_yunkuang 是物品不是方块 → 查到 AIR → 空 ItemStack
        // → 生成了一个空物品实体（立刻被清掉），于是"有音效、没产物"。
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(ritual.resultId()));
        if (item == Items.AIR) {
            EntropyTech.LOGGER.error("[altar] 产物 {} 不在物品注册表里，无法生成", ritual.resultId());
            return;
        }
        ItemStack stack = new ItemStack(item);
        ItemEntity out = new ItemEntity(level, pos.getX() + 0.5D, pos.getY() + 1.2D, pos.getZ() + 0.5D, stack);
        out.setNoGravity(true);   // 悬在空中
        out.setDeltaMovement(0.0D, 0.0D, 0.0D);
        out.setUnlimitedLifetime();
        out.setGlowingTag(true);
        level.addFreshEntity(out);
        level.playSound(null, pos, ritual.sound(), SoundSource.BLOCKS, ritual.volume(), 1.0F);
    }

    /**
     * 这个位置算不算某个祭坛方块：本体所在格、脚下、以及头顶各看一遍。
     *
     * <p>三种情况都真实存在：传送门方块没有碰撞箱，物品会**沉进**它的方块位置；
     * 裂隙是有碰撞的方块，物品停在它**上面**（所以看脚下）；
     * 物品很小、刚好卡在格子边界时可能落在上一格（所以看头顶）。
     */
    /** 返回该位置（本体/脚下/头顶）对应的祭坛方块坐标，没有则 null。 */
    private static BlockPos altarPos(ServerLevel level, BlockPos pos) {
        if (ritualAt(level, pos) != null) {
            return pos;
        }
        if (ritualAt(level, pos.below()) != null) {
            return pos.below();
        }
        if (ritualAt(level, pos.above()) != null) {
            return pos.above();
        }
        return null;
    }

    /** 某个位置的方块 id，日志用。 */
    private static String blockId(ServerLevel level, BlockPos pos) {
        return BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString();
    }

    /** 这个位置算不算某个祭坛方块：本体所在格、脚下、以及头顶各看一遍。 */
    private static Ritual ritualAt(ServerLevel level, BlockPos pos) {
        for (Ritual r : RITUALS) {
            if (matches(level, pos, r) || matches(level, pos.below(), r) || matches(level, pos.above(), r)) {
                return r;
            }
        }
        return null;
    }

    private static boolean matches(ServerLevel level, BlockPos pos, Ritual ritual) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock());
        return ritual.blockId().equals(id.toString());
    }

    /** 这件物品属于哪个仪式的哪种材料：0 = 杂质，1 = 纯质，-1 = 都不是。 */
    private static int kindOf(ItemStack stack, Ritual ritual) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (ritual.impurityId().equals(id.toString())) {
            return 0;
        }
        if (ritual.pureId().equals(id.toString())) {
            return 1;
        }
        return -1;
    }

    /** 这件物品是不是任一仪式的材料（决定要不要盯它）。 */
    private static Ritual ritualOf(ItemStack stack) {
        for (Ritual r : RITUALS) {
            if (kindOf(stack, r) >= 0) {
                return r;
            }
        }
        return null;
    }

    /** 每个祭坛的产物 id（测试用）。 */
    public static java.util.List<String> ritualResultIds() {
        return RITUALS.stream().map(Ritual::resultId).toList();
    }

    /** 每个祭坛的目标方块 id（测试用）。 */
    public static java.util.List<String> ritualBlockIds() {
        return RITUALS.stream().map(Ritual::blockId).toList();
    }

    /** 测试用：清空状态。 */
    public static void resetForTest() {
        PENDING.clear();
        WATCHED.clear();
        LOGGED.clear();
    }
}