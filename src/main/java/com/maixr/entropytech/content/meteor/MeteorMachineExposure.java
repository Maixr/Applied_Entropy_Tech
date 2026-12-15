package com.maixr.entropytech.content.meteor;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

import appeng.api.inventories.InternalInventory;
import appeng.util.inv.CombinedInternalInventory;
import appeng.util.inv.FilteredInternalInventory;
import appeng.util.inv.filter.IAEItemFilter;

import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;

/**
 * 三台陨石机器的「对外物品能力」——把内部库存按 {@code 输入前缀 / 输出后缀} 重新拼装成
 * <b>标准 {@code IItemHandler}</b>，并按面决定输出槽能否被抽。
 *
 * <h2>为什么要这一层（0.18.0 重构）</h2>
 * 0.17.x 的做法是自写一个 {@code MachineItemHandler} 只包住输入槽，
 * 结果管道 / SFM 能「看到」机器却<b>看不到任何输出槽</b>：
 * 用户报的「无法被管道抽入抽出」「SFM 无法输入输出」就是它。
 *
 * <p>现在的做法完全照 <b>AdvancedAE 反应仓</b>（{@code ReactionChamberEntity}）：
 * 不自己手写 {@code IItemHandler}，而是用 AE2 自己的库存组合件拼出来
 * <pre>
 *   CombinedInternalInventory(
 *       FilteredInternalInventory(输入子库存, 只进不出 + 配方过滤),
 *       FilteredInternalInventory(输出子库存, 只出不进 + 按面判定))
 * </pre>
 * 再通过 {@code InternalInventory#toItemHandler()} 交给 NeoForge 能力层。
 * 这样上限 / 堆叠 / 比较语义全部由 AE2 的 {@code AppEngInternalInventory} 负责，
 * 我们只描述「哪一段是输入、哪一段是输出」。
 *
 * <h2>与 ME 网络路径的关系</h2>
 * 这一层<b>只</b>服务 {@code Capabilities.ItemHandler.BLOCK}（管道 / SFM / 漏斗 / ME 接口的
 * 外部探测）。AE2 网络内部仍走各自的 {@code MachineItemStorage}（{@code IStorageProvider}），
 * 两条路径互不影响 —— 0.15.1 定下的「反应物槽只进不出」语义也没有被破坏，
 * 因为这里对输入子库存同样返回 {@code allowExtract = false}。
 *
 * <h2>为什么按面缓存</h2>
 * {@code getExposedItemHandler(side)} 会被管道每 tick 反复查询，缓存 6+1 份组合视图避免
 * 每次分配；视图内部是<b>引用</b>包装，读取的永远是实时数据，因此缓存不会读到旧物品。
 * 注意「能否抽取」是在 {@code allowExtract} 回调里<b>实时</b>判定的，不是构造时快照 ——
 * 玩家在「输出方向」面板里改完，下一次抽取立刻生效。
 */
public final class MeteorMachineExposure {

    /** 输入槽的逐格规则：{@code localSlot} 是相对输入段的下标（0 起）。 */
    @FunctionalInterface
    public interface SlotRule {
        /**
         * @param localSlot 相对输入段的下标
         * @param stack     待插入的物品（永不为 null，可能为空栈）
         * @return 该格是否接受这个物品
         */
        boolean test(int localSlot, ItemStack stack);
    }

    /** 内部库存（机器的完整槽位数组，输入在前、输出在后）。 */
    private final InternalInventory machineInv;
    /** 输出段在完整槽位数组里的起点。 */
    private final int outputFirst;
    /** 输出槽数量。 */
    private final int outputCount;
    /** 输入段逐格规则。 */
    private final SlotRule inputRule;
    /** 该面是否允许抽取输出槽；{@code null} 面（不带方向查询）走 {@link #forSide} 里单独处理。 */
    private final Predicate<Direction> extractAllowed;

    private final Map<Direction, InternalInventory> bySide = new EnumMap<>(Direction.class);
    private InternalInventory noSideView;

    /**
     * @param machineInv     机器完整库存（{@code AppEngInternalInventory}）
     * @param outputFirst    输出段起点 = 输入槽数量
     * @param outputCount    输出槽数量
     * @param inputRule      输入段逐格规则（配方驱动的过滤在这里）
     * @param extractAllowed 给定面是否允许从输出槽抽（机器自己的 {@code OutputSides}）
     */
    public MeteorMachineExposure(InternalInventory machineInv, int outputFirst, int outputCount,
            SlotRule inputRule, Predicate<Direction> extractAllowed) {
        this.machineInv = Objects.requireNonNull(machineInv, "machineInv");
        this.outputFirst = Math.max(0, outputFirst);
        this.outputCount = Math.max(0, outputCount);
        this.inputRule = Objects.requireNonNull(inputRule, "inputRule");
        this.extractAllowed = Objects.requireNonNull(extractAllowed, "extractAllowed");
    }

    /** 对外暴露的槽位总数（= 输入 + 输出；升级槽<b>永不</b>出现在这里）。 */
    public int slotCount() {
        return this.outputFirst + this.outputCount;
    }

    public int inputCount() {
        return this.outputFirst;
    }

    public int outputCount() {
        return this.outputCount;
    }

    /**
     * 取某个面的对外库存视图。
     *
     * <p>{@code side == null} 表示「不带方向的能力查询」（部分管道 / SFM 的探测会这样问）。
     * 那种场景没有面可比，语义取<b>并集</b>：输入仍可写，输出<b>可抽</b>
     * （三台机器的 {@code updateOutputSides} 把空集收敛成全开，所以「有任意输出面」恒成立）。
     */
    public InternalInventory forSide(Direction side) {
        if (side == null) {
            if (this.noSideView == null) {
                this.noSideView = build(null);
            }
            return this.noSideView;
        }
        return this.bySide.computeIfAbsent(side, this::build);
    }

    private InternalInventory build(Direction side) {
        InternalInventory inputPart = new Slice(this.machineInv, 0, this.outputFirst);
        InternalInventory outputPart = new Slice(this.machineInv, this.outputFirst,
                this.outputFirst + this.outputCount);

        // 输入段：一律不许抽（反应物保护，0.15.1 的既有语义）；插入走配方驱动的逐格规则。
        IAEItemFilter inputFilter = new IAEItemFilter() {
            @Override
            public boolean allowExtract(InternalInventory inv, int slot, int amount) {
                return false;
            }

            @Override
            public boolean allowInsert(InternalInventory inv, int slot, ItemStack stack) {
                if (stack == null || stack.isEmpty()) {
                    return false;
                }
                try {
                    return MeteorMachineExposure.this.inputRule.test(slot, stack);
                } catch (RuntimeException e) {
                    // 过滤规则绝不允许把异常抛给管道线程（管道吞不掉的异常会炸服务端 tick）
                    com.maixr.entropytech.EntropyTech.LOGGER.warn("输入槽过滤抛异常，按拒绝处理", e);
                    return false;
                }
            }
        };

        // 输出段：一律不许插；抽取按「该面是否在输出方向里」实时判定。
        IAEItemFilter outputFilter = new IAEItemFilter() {
            @Override
            public boolean allowExtract(InternalInventory inv, int slot, int amount) {
                if (side == null) {
                    return true;
                }
                try {
                    return MeteorMachineExposure.this.extractAllowed.test(side);
                } catch (RuntimeException e) {
                    com.maixr.entropytech.EntropyTech.LOGGER.warn("输出面判定抛异常，按禁止抽取处理", e);
                    return false;
                }
            }

            @Override
            public boolean allowInsert(InternalInventory inv, int slot, ItemStack stack) {
                return false;
            }
        };

        return new CombinedInternalInventory(
                new FilteredInternalInventory(inputPart, inputFilter),
                new FilteredInternalInventory(outputPart, outputFilter));
    }

    /**
     * 机器库存的一个连续切片（带下标平移）。
     *
     * <p><b>为什么不直接用 {@code InternalInventory#getSubInventory(from, to)}</b>：
     * AE2 的 {@code SubInventoryProxy} 没有覆写 {@code getSlotLimit}，
     * 于是会落到接口默认值 <b>99</b> —— 对外能力上的「单槽上限」会从 1024（催化室）/
     * 64（繁育仓、离心室）悄悄变成 99，管道按能力报的上限灌到 99 就停。
     * 这里把 {@code getSlotLimit} / {@code isItemValid} 也一起平移转发，语义零变化。
     */
    private static final class Slice extends appeng.api.inventories.BaseInternalInventory {

        private final InternalInventory delegate;
        private final int from;
        private final int size;

        Slice(InternalInventory delegate, int from, int toExclusive) {
            this.delegate = delegate;
            this.from = Math.max(0, from);
            this.size = Math.max(0, toExclusive - this.from);
        }

        @Override
        public int size() {
            return this.size;
        }

        /**
         * 越界一律视为「无效槽」，<b>绝不夹回合法下标</b> ——
         * 夹下标会让一个畸形请求静默读写到别的槽（例如把输出槽当输入槽）。
         */
        private boolean valid(int slot) {
            return slot >= 0 && slot < this.size;
        }

        private int map(int slot) {
            return this.from + slot;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return valid(slot) ? this.delegate.getStackInSlot(map(slot)) : ItemStack.EMPTY;
        }

        @Override
        public void setItemDirect(int slot, ItemStack stack) {
            if (valid(slot)) {
                this.delegate.setItemDirect(map(slot), stack);
            }
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return valid(slot) ? this.delegate.insertItem(map(slot), stack, simulate) : stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return valid(slot) ? this.delegate.extractItem(map(slot), amount, simulate) : ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return valid(slot) ? this.delegate.getSlotLimit(map(slot)) : 0;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return valid(slot) && this.delegate.isItemValid(map(slot), stack);
        }

        @Override
        public void sendChangeNotification(int slot) {
            if (valid(slot)) {
                this.delegate.sendChangeNotification(map(slot));
            }
        }
    }
}
