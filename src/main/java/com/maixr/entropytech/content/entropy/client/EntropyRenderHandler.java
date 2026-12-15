package com.maixr.entropytech.content.entropy.client;

import com.mojang.blaze3d.vertex.PoseStack;

import appeng.api.client.AEKeyRenderHandler;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import com.maixr.entropytech.content.entropy.EntropyKey;

/**
 * 熵的图标渲染器（终端、槽位、单元 tooltip 里都用它）。
 *
 * <p>图标直接复用熵槽里的那张流体贴图 {@code entropy_tech:textures/gui/entropy_fluid.png}，
 * 所以"终端里的熵"和"机器熵槽里的熵"是同一张图 —— 深紫底 + 黑/深红噪点。
 * 之前这里画的是白色字母 S，和熵槽完全对不上。
 */
public class EntropyRenderHandler implements AEKeyRenderHandler<EntropyKey> {

    private static final ResourceLocation ICON =
            ResourceLocation.fromNamespaceAndPath("entropy_tech", "textures/gui/entropy_fluid.png");

    @Override
    public void drawInGui(Minecraft minecraft, GuiGraphics guiGraphics, int x, int y, EntropyKey stack) {
        long time = minecraft.level == null ? 0 : minecraft.level.getGameTime();
        int frame = (int) ((time / 5) % 4);
        guiGraphics.blit(ICON, x, y, 0, frame * 16, 16, 16, 16, 64);
    }

    @Override
    public void drawOnBlockFace(PoseStack poseStack, MultiBufferSource buffers, EntropyKey what,
            float scale, int light, Level level) {
        // 熵没有对应方块，留空
    }

    @Override
    public Component getDisplayName(EntropyKey stack) {
        return stack.getDisplayName();
    }
}