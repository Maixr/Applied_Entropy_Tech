package com.maixr.entropytech.content.items;

import net.minecraft.world.item.Item;

/**
 * 原始人列处理器 / Primitive Processor（内容 ②）。
 *
 * <p><b>唯一获取途径</b>：用 Create 砂纸打磨 {@link EntropyCalcTablet}，
 * 1:1 产出。加工完全由 Create 原生砂纸机制驱动，配方为
 * {@code create:sandpaper_polishing}（见
 * {@code data/entropy_tech/recipe/sandpaper_polishing/entropy_processor.json}）：
 * <pre>
 *   SandPaperItem#use()            —— 按【物品】查 create:sandpaper_polishing 配方，
 *                                     能打磨就把输入取 1 个放进砂纸组件、开始蓄力；
 *   SandPaperItem#finishUsingItem()—— applyPolish(...) 产出处理器，
 *                                     再 hurtAndBreak(1) 消耗砂纸 1 点耐久。
 * </pre>
 *
 * <p>因此天然获得：1:1 消耗计算版、消耗砂纸耐久、与 Create 原版一致的手感，
 * 以及 JEI 中的「Create 砂纸打磨」配方展示。
 * 本模组不写任何自写打磨逻辑（历史实现见 t2，已于 t12 删除）。
 */
public class EntropyProcessor extends Item {

    public EntropyProcessor(Properties properties) {
        super(properties);
    }
}
