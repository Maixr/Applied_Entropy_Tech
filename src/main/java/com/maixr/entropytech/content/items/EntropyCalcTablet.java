package com.maixr.entropytech.content.items;

import net.minecraft.world.item.Item;

/**
 * 原始人列计算版 / Primitive Calculation Tablet（内容 ①）。
 *
 * <p><b>一次性材料，没有耐久</b>：注册时【不】调用 {@code Item.Properties#durability(...)}，
 * 因此物品上没有 {@code DataComponents.MAX_DAMAGE} 组件，{@code ItemStack#isDamageableItem()}
 * 恒为 false、{@code getMaxDamage()} 恒为 0。语义与 Create 的玫瑰石英（rose quartz）一致。
 *
 * <p>唯一用途是拿 Create 砂纸打磨成 {@link EntropyProcessor}。加工走
 * {@code create:sandpaper_polishing} 配方（见
 * {@code data/entropy_tech/recipe/sandpaper_polishing/entropy_processor.json}），
 * 完全由 Create 原生的砂纸机制驱动：
 * <ul>
 *   <li>1:1 —— 消耗 1 个计算版，产出 1 个处理器；</li>
 *   <li>砂纸自身掉 1 点耐久（{@code SandPaperItem#finishUsingItem} 里的
 *       {@code hurtAndBreak(1, ...)}）；</li>
 *   <li>JEI 里以「Create 砂纸打磨」配方形式展示。</li>
 * </ul>
 *
 * <p>本模组【没有】任何自写的打磨逻辑，也【不该】再引入——那会与 Create 原生机制
 * 抢同一次右键（事件先执行并 cancel 的话，Create 永远走不到），破坏原版手感与 JEI 展示。
 */
public class EntropyCalcTablet extends Item {

    public EntropyCalcTablet(Properties properties) {
        super(properties);
    }
}
