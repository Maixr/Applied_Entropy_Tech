package com.maixr.entropytech.content.entropy.client;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.entropy.EntropyKey;
import com.maixr.entropytech.content.entropy.EntropyKeyType;

import appeng.api.client.AEKeyRendering;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** 熵通道的客户端接线：注册 key 渲染器（不注册会在画界面时崩）。 */
@EventBusSubscriber(modid = EntropyTech.MOD_ID, value = Dist.CLIENT)
public final class EntropyChannelClient {

    private EntropyChannelClient() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> AEKeyRendering.register(
                EntropyKeyType.INSTANCE, EntropyKey.class, new EntropyRenderHandler()));
    }
}
