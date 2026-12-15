package com.maixr.entropytech.content.meteor;

import java.util.List;

/** 按挖掘等级划分的陨孕矿池（贫陨=铁镐级，富陨=钻石镐级）。 */
public final class CatalystOrePool {

    /** 铁镐能挖的等级。 */
    public static final List<String> IRON_TIER = List.of(
            "iron", "copper", "tin", "lead", "silver", "nickel", "zinc", "aluminum",
            "coal", "redstone", "lapis_lazuli", "certus_quartz", "amethyst", "quartz", "glowstone");

    /** 钻石镐才能挖的等级。 */
    public static final List<String> DIAMOND_TIER = List.of(
            "gold", "osmium", "titanium", "tungsten", "uranium", "naquadah", "draconium",
            "diamond", "emerald", "ruby", "fluorite", "dyedreamquartz", "netherite", "windrunner_crystal");

    private CatalystOrePool() {
    }

    public static List<String> forTier(boolean rich) {
        return rich ? DIAMOND_TIER : IRON_TIER;
    }
}
