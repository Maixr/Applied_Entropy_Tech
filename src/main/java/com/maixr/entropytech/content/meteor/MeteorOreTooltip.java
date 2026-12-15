package com.maixr.entropytech.content.meteor;

import com.maixr.entropytech.EntropyTech;

import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * 给每个可转化的陨孕矿物品加一行「陨生酸/碱性」。
 *
 * <p>判定与离心降解室的 PH 机制同源：有锭 = 金属 = <b>酸性</b>（加工让 PH 下降），
 * 其余 = <b>碱性</b>（加工让 PH 上升）。不可转化的种类不加，免得误导。
 */
@EventBusSubscriber(modid = EntropyTech.MOD_ID)
public final class MeteorOreTooltip {

    private MeteorOreTooltip() {
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        String key = CentrifugalOreData.keyOf(event.getItemStack());
        if (key == null || !CentrifugalOreData.isConvertible(key)) {
            return;
        }
        boolean metal = CentrifugalOreData.isMetal(key);
        event.getToolTip().add(Component.translatable(metal
                ? "tooltip.entropy_tech.meteor_acid"
                : "tooltip.entropy_tech.meteor_base"));
    }
}