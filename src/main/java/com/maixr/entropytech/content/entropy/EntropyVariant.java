package com.maixr.entropytech.content.entropy;

import com.maixr.entropytech.EntropyTech;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * 「熵」的 5 个变体。
 *
 * <p>熵是 ME 网络里与「物品 / 流体」并列的第三种存储类型（{@link EntropyKeyType}），
 * 不是方块、不是物品、也不是流体 —— 它只存在于 ME 存储与恒熵元件里。
 *
 * <p><b>注册名有语义，不要随便改</b>：注册名会写进存档、网络包和单元内容，
 * 改名等于让旧存档里的熵全部消失。中文名只影响显示。
 */
public enum EntropyVariant {
    /** 熵 */
    ENTROPY("entropy", "Entropy", "熵"),
    /** 逆熵 */
    NEGENTROPY("negentropy", "Negentropy", "逆熵"),
    /** 混沌熵 */
    CHAOS("chaos", "Chaos Entropy", "混沌熵"),
    /** 纠缠熵 */
    ENTANGLED("entangled", "Entangled Entropy", "纠缠熵"),
    /** 弱相互作用力稳态湮灭熵 */
    ANNIHILATION("annihilation", "Weak-Interaction Steady-State Annihilation Entropy", "弱相互作用力稳态湮灭熵");

    /** 注册名（拼在 {@code entropy_tech:} 后面）。 */
    public final String id;
    public final String englishName;
    public final String chineseName;

    EntropyVariant(String id, String englishName, String chineseName) {
        this.id = id;
        this.englishName = englishName;
        this.chineseName = chineseName;
    }

    /** 这个变体在注册表里的完整 id，例如 {@code entropy_tech:negentropy}。 */
    public ResourceLocation keyId() {
        return EntropyTech.id(id);
    }

    /** 显示名：走语言文件 {@code entropy_tech.entropy_variant.<id>}，缺失时回退到英文名。 */
    public Component displayName() {
        return Component.translatableWithFallback(
                "entropy_tech.entropy_variant." + id, englishName);
    }
}
