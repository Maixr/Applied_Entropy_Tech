package com.maixr.entropytech.content.recipe;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;

/**
 * 机器 / JEI 读取「数据驱动配方」的统一入口。
 *
 * <h2>为什么要有这一层</h2>
 * <ol>
 *   <li><b>缓存</b>：{@code RecipeManager.getRecipes()} 每次调用都要遍历/复制，
 *       机器每 tick 调用会白白制造垃圾。这里按 {@code (Level, gameTime)} 缓存一个 tick，
 *       {@code /reload} 之后下一 tick 自然失效（见 {@link #invalidateCache()}）。</li>
 *   <li><b>排序</b>：催化室的抽取顺序必须稳定（{@code order} → 配方 id），
 *       不能依赖 {@code RecipeManager} 的容器迭代顺序。</li>
 *   <li><b>共用</b>：机器与 JEI 走同一份查询，保证「JEI 显示什么 = 机器实际能做什么」。</li>
 *   <li><b>线程</b>：单人游戏里机器在服务端线程 tick、JEI 在客户端线程查，两边都会进这里。
 *       所以缓存是一份<b>不可变快照</b>（整体替换，写一次 volatile），读者永远看不到「半更新」的列表。</li>
 * </ol>
 *
 * <p>所有方法在 {@code level == null} 或该配方类型一条都没有时返回空集合 ——
 * 调用方据此回退 0.16.9 的硬编码表。
 */
public final class EntropyRecipeLookup {

    /** 一次查询的完整快照：要么全是同一个 Level / 同一个 tick 的数据，要么整体作废。 */
    private record Snapshot(Level level, long tick,
            List<RecipeHolder<CatalystRoomRecipe>> catalystAll,
            List<RecipeHolder<CatalystRoomRecipe>> catalystPoor,
            List<RecipeHolder<CatalystRoomRecipe>> catalystRich,
            List<RecipeHolder<CentrifugalDegradationRecipe>> centrifugalAll,
            List<RecipeHolder<MeteorBreedingRecipe>> breedingAll) {
    }

    private static final Snapshot EMPTY = new Snapshot(null, Long.MIN_VALUE,
            List.of(), List.of(), List.of(), List.of(), List.of());

    private static volatile Snapshot snapshot = EMPTY;

    private EntropyRecipeLookup() {
    }

    /**
     * 强制下一次查询重新读 {@code RecipeManager}。
     *
     * <p>正常玩法不需要调用：缓存只在当前 game tick 内有效，{@code /reload} 之后下一 tick 自动刷新。
     * GameTest 里用 {@code RecipeManager.replaceRecipes(...)} 改完配方后要手动调一次，
     * 否则同一 tick 内会读到旧快照。
     */
    public static void invalidateCache() {
        snapshot = EMPTY;
    }

    private static Snapshot current(Level level) {
        if (level == null) {
            return EMPTY;
        }
        Snapshot cached = snapshot;
        if (cached.level() == level && cached.tick() == level.getGameTime()) {
            return cached;
        }
        Snapshot built = build(level);
        snapshot = built;
        return built;
    }

    private static Snapshot build(Level level) {
        RecipeManager manager = level.getRecipeManager();
        List<RecipeHolder<CatalystRoomRecipe>> catalyst = new ArrayList<>();
        List<RecipeHolder<CentrifugalDegradationRecipe>> centrifugal = new ArrayList<>();
        List<RecipeHolder<MeteorBreedingRecipe>> breeding = new ArrayList<>();
        for (RecipeHolder<?> holder : manager.getRecipes()) {
            if (holder.value() instanceof CatalystRoomRecipe) {
                @SuppressWarnings("unchecked")
                RecipeHolder<CatalystRoomRecipe> typed = (RecipeHolder<CatalystRoomRecipe>) holder;
                catalyst.add(typed);
            } else if (holder.value() instanceof CentrifugalDegradationRecipe) {
                @SuppressWarnings("unchecked")
                RecipeHolder<CentrifugalDegradationRecipe> typed =
                        (RecipeHolder<CentrifugalDegradationRecipe>) holder;
                centrifugal.add(typed);
            } else if (holder.value() instanceof MeteorBreedingRecipe) {
                @SuppressWarnings("unchecked")
                RecipeHolder<MeteorBreedingRecipe> typed = (RecipeHolder<MeteorBreedingRecipe>) holder;
                breeding.add(typed);
            }
        }
        // 催化室：抽取顺序 = order → 配方 id（顺序变了概率分布就变，见 CatalystRoomRecipe 类注释）
        catalyst.sort(Comparator
                .comparingInt((RecipeHolder<CatalystRoomRecipe> h) -> h.value().order())
                .thenComparing(h -> h.id().toString()));
        centrifugal.sort(Comparator.comparing(h -> h.id().toString()));
        breeding.sort(Comparator.comparing(h -> h.id().toString()));

        List<RecipeHolder<CatalystRoomRecipe>> poor = new ArrayList<>();
        List<RecipeHolder<CatalystRoomRecipe>> rich = new ArrayList<>();
        for (RecipeHolder<CatalystRoomRecipe> holder : catalyst) {
            (holder.value().tier().rich ? rich : poor).add(holder);
        }
        return new Snapshot(level, level.getGameTime(),
                List.copyOf(catalyst), List.copyOf(poor), List.copyOf(rich),
                List.copyOf(centrifugal), List.copyOf(breeding));
    }

    // ------------------------------------------------------------ 催化室

    /** 某档位的全部催化室配方（按 order → id 升序；抽取顺序就是这个顺序）。 */
    public static List<RecipeHolder<CatalystRoomRecipe>> catalystForTier(Level level, boolean rich) {
        Snapshot current = current(level);
        return rich ? current.catalystRich() : current.catalystPoor();
    }

    /** 某档位里产出指定陨孕矿 key 的配方（期望槽用）。 */
    public static Optional<RecipeHolder<CatalystRoomRecipe>> catalystForOreKey(Level level, boolean rich, String key) {
        if (key == null || key.isEmpty()) {
            return Optional.empty();
        }
        for (RecipeHolder<CatalystRoomRecipe> holder : catalystForTier(level, rich)) {
            if (key.equals(holder.value().oreKey())) {
                return Optional.of(holder);
            }
        }
        return Optional.empty();
    }

    // ------------------------------------------------------------ 离心降解室

    public static List<RecipeHolder<CentrifugalDegradationRecipe>> centrifugalAll(Level level) {
        return current(level).centrifugalAll();
    }

    /** 按输入物品找离心配方（配方 id 升序取第一条，保证多配方时行为稳定）。 */
    public static Optional<RecipeHolder<CentrifugalDegradationRecipe>> centrifugalFor(Level level, ItemStack input) {
        if (input == null || input.isEmpty()) {
            return Optional.empty();
        }
        for (RecipeHolder<CentrifugalDegradationRecipe> holder : centrifugalAll(level)) {
            if (holder.value().input().test(input)) {
                return Optional.of(holder);
            }
        }
        return Optional.empty();
    }

    /**
     * 同材质族的其它配方（用于「同色系 +3」奖励）。
     *
     * <p>与 0.16.9 的 {@code CentrifugalOreData.familyOf(key)} 等价：同族、不含自己、且能解析出物品。
     * 顺序按配方 id 升序（旧的 FAMILIES 是声明顺序；奖励是等概率随机取，分布不受顺序影响）。
     */
    public static List<CentrifugalDegradationRecipe> familyMembers(Level level,
            CentrifugalDegradationRecipe self) {
        if (self == null || self.family() == null || self.family().isEmpty()) {
            return List.of();
        }
        List<CentrifugalDegradationRecipe> members = new ArrayList<>();
        for (RecipeHolder<CentrifugalDegradationRecipe> holder : centrifugalAll(level)) {
            CentrifugalDegradationRecipe other = holder.value();
            if (other == self || !self.family().equals(other.family())) {
                continue;
            }
            if (!other.resolveMain().isEmpty()) {
                members.add(other);
            }
        }
        return members;
    }

    /** 同族里随机挑一个可解析的主产物原型；没有就返回 {@link ItemStack#EMPTY}。 */
    public static ItemStack randomFamilyPrototype(Level level, CentrifugalDegradationRecipe self,
            RandomSource random) {
        List<CentrifugalDegradationRecipe> members = familyMembers(level, self);
        if (members.isEmpty()) {
            return ItemStack.EMPTY;
        }
        return members.get(random.nextInt(members.size())).resolveMain();
    }

    // ------------------------------------------------------------ 陨石繁育仓

    public static List<RecipeHolder<MeteorBreedingRecipe>> breedingAll(Level level) {
        return current(level).breedingAll();
    }

    public static Optional<RecipeHolder<MeteorBreedingRecipe>> breedingFor(Level level, ItemStack input) {
        if (input == null || input.isEmpty()) {
            return Optional.empty();
        }
        for (RecipeHolder<MeteorBreedingRecipe> holder : breedingAll(level)) {
            if (holder.value().input().test(input)) {
                return Optional.of(holder);
            }
        }
        return Optional.empty();
    }
}
