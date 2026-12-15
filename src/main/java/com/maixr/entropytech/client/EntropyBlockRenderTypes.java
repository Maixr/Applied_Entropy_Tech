package com.maixr.entropytech.client;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.registry.EntropyBlocks;

import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * 十字交叉方块必须显式声明 {@code cutout} 渲染层。
 *
 * <p>默认的 solid 层会把透明像素当成不透明来画 —— 结果是「一个方块那么大的一坨背景色」
 * 而不是「一片立着的晶体」。方块 model 用的是 {@code minecraft:block/cross}，
 * 不设这一行在游戏里看着就像坏掉了。
 */
@EventBusSubscriber(modid = EntropyTech.MOD_ID, value = Dist.CLIENT)
public final class EntropyBlockRenderTypes {

    private EntropyBlockRenderTypes() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemBlockRenderTypes.setRenderLayer(
                EntropyBlocks.PURE_YUNKUANG_6X.block(), RenderType.cutout()));
    }
}
