package com.maixr.entropytech.content.meteor.client;

import com.maixr.entropytech.content.meteor.MeteorBreedingChamberMenu;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * 陨石繁育仓进度条：直接按数值从精灵图裁切绘制。
 *
 * <p>精灵图为 6×72：实条 {@code v=0..18}、空条 {@code v=54..72}
 * （与逆熵装配反应室同一张图）。
 */
public final class ChamberProgressBar {

    private static final ResourceLocation SPRITE = ResourceLocation.fromNamespaceAndPath(
            "entropy_tech", "textures/gui/entropy_assembler_progress.png");

    private static final int W = 6;
    private static final int H = 18;
    private static final int FULL_V = 0;
    private static final int EMPTY_V = 54;

    private ChamberProgressBar() {
    }

    public static void draw(GuiGraphics g, MeteorBreedingChamberMenu menu, int x, int y) {
        // 空条
        g.blit(SPRITE, x, y, 0, EMPTY_V, W, H, 6, 72);

        int max = Math.max(1, menu.getMaxProgress());
        int done = Math.max(0, Math.min(max, menu.getCurrentProgress()));
        if (done <= 0) {
            return;
        }
        int fill = Math.max(1, (int) Math.round((double) done / max * H));
        // 实条从下往上长：只画最下面 fill 像素
        g.blit(SPRITE, x, y + H - fill, 0, FULL_V + (H - fill), W, fill, 6, 72);
    }
}
