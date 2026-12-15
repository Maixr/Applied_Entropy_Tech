package com.maixr.entropytech.content.crafting.client;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.registry.EntropyBlockEntities;
import com.maixr.entropytech.registry.EntropyBlocks;

import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * 烈焰人自习室的客户端：直接复用 Create 的烈焰人渲染器（小火人、火焰等级全照抄），
 * 并把方块设成 cutout（外框贴图带透明）。
 */
@EventBusSubscriber(modid = EntropyTech.MOD_ID, value = Dist.CLIENT)
public final class BlazeStudyRoomClient {

    private BlazeStudyRoomClient() {
    }

    @SubscribeEvent
    @SuppressWarnings({ "unchecked", "rawtypes" })
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(
                (BlockEntityType) EntropyBlockEntities.BLAZE_STUDY_ROOM.get(),
                (BlockEntityRendererProvider) ctx ->
                        new com.simibubi.create.content.processing.burner.BlazeBurnerRenderer(ctx));
    }

    @SubscribeEvent
    @SuppressWarnings("deprecation")
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(
                EntropyBlocks.BLAZE_STUDY_ROOM.block(), RenderType.cutout()));
    }
}