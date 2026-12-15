package com.maixr.entropytech.client.widgets;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * 本模组的 16×16 图标按钮：图标取自 {@code textures/guis/buttons.png}（256×256 网格表）。
 *
 * <p>用法：{@code new EntropyIconButton(b -> doSomething(), tooltip, u, v)}，
 * 其中 u/v 是图标左上角在表里的像素坐标。
 */
public class EntropyIconButton extends Button {

    public static final ResourceLocation SHEET =
            ResourceLocation.fromNamespaceAndPath("entropy_tech", "textures/guis/buttons.png");

    private static final int SIZE = 16;

    private final int u;
    private final int v;

    public EntropyIconButton(OnPress onPress, Component tooltip, int u, int v) {
        super(0, 0, SIZE, SIZE, tooltip, onPress, DEFAULT_NARRATION);
        this.u = u;
        this.v = v;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.blit(SHEET, getX(), getY(), u, v, SIZE, SIZE, 256, 256);
        if (isHoveredOrFocused()) {
            g.fill(getX(), getY(), getX() + SIZE, getY() + SIZE, 0x30FFFFFF);
        }
    }
}
