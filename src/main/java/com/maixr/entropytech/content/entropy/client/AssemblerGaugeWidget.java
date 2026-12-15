package com.maixr.entropytech.content.entropy.client;

import com.maixr.entropytech.content.entropy.EntropyAssemblerMenu;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * 熵流体槽 + AE2 原版进度条。
 *
 * <p>贴图 {@code ui_parts.png}（21x88）由玩家绘制：
 * <ul>
 *   <li>流体槽精灵 (0,0) 21x63——内部透明，因此可以盖在熵液之上；</li>
 *   <li>箭头精灵 (4,71) 12x10。</li>
 * </ul>
 * 绘制顺序：先填熵液 → 再盖槽精灵（内部透明，露出液体）→ 液面以下刻度由精灵自带。
 */
public final class AssemblerGaugeWidget {

    private static final ResourceLocation PARTS =
            ResourceLocation.fromNamespaceAndPath("entropy_tech", "textures/gui/ui_parts.png");
    private static final ResourceLocation LIQUID =
            ResourceLocation.fromNamespaceAndPath("entropy_tech", "textures/gui/entropy_liquid.png");
    private static final ResourceLocation PROGRESS =
            ResourceLocation.fromNamespaceAndPath("ae2", "textures/guis/entropy_assembler_progress.png");

    /** 流体槽精灵放置位置（21x63）。 */
    public static final int TANK_X = 150;
    public static final int TANK_Y = 17;
    private static final int TANK_W = 21;
    private static final int TANK_H = 63;

    /** 液体填充区（相对精灵左上角）。 */
    private static final int IN_X = 2;
    private static final int IN_Y = 2;
    private static final int IN_W = 17;
    private static final int IN_H = 59;

    /** 箭头精灵。 */
    private static final int ARROW_X = 60;
    private static final int ARROW_Y = 46;
    private static final int ARROW_U = 4;
    private static final int ARROW_V = 71;
    private static final int ARROW_W = 12;
    private static final int ARROW_H = 10;

    /** 进度条（6x18 一帧）。 */
    private static final int PBAR_X = 140;
    private static final int PBAR_Y = 42;

    private AssemblerGaugeWidget() {
    }

    /**
     * 进度条：玩家贴图 6x72 里有两块 18 高精灵
     *  - y=54..71：空条（进度为 0 时常驻显示）
     *  - y=0..17 ：进度条，按进度自下而上覆盖空条
     */
    public static void drawProgress(GuiGraphics g, EntropyAssemblerMenu menu, int guiLeft, int guiTop) {
        int x = guiLeft + PBAR_X;
        int y = guiTop + PBAR_Y;
        // 空条常驻
        g.blit(PROGRESS, x, y, 0, 54, 6, 18, 6, 72);

        int max = menu.progressMax;
        int cur = menu.progress;
        int hh = max <= 0 ? 0 : Math.min(18, cur * 18 / max);
        if (hh > 0) {
            // 从进度帧的底部取 hh 行，贴到控件底部 → 逐渐覆盖空条
            g.blit(PROGRESS, x, y + 18 - hh, 0, 18 - hh, 6, hh, 6, 72);
        }
    }

    /** 箭头（玩家绘制的精灵）。 */
    public static void drawArrow(GuiGraphics g, int guiLeft, int guiTop) {
        g.blit(PARTS, guiLeft + ARROW_X, guiTop + ARROW_Y,
                ARROW_U, ARROW_V, ARROW_W, ARROW_H, 21, 88);
    }

    /** 先熵液、再槽精灵（内部透明 → 液体可见）。 */
    public static void draw(GuiGraphics g, EntropyAssemblerMenu menu, int guiLeft, int guiTop) {
        int x = guiLeft + TANK_X;
        int y = guiTop + TANK_Y;
        int ix = x + IN_X;
        int iy = y + IN_Y;

        int fill = menu.entropyMax <= 0 ? 0
                : (int) Math.min(IN_H, (long) IN_H * menu.entropy / menu.entropyMax);
        if (fill > 0) {
            int top = iy + IN_H - fill;
            // 4 帧贴图（每帧 32 高），按游戏时间切换帧 → 缓慢流动
            long time = Minecraft.getInstance().level == null ? 0
                    : Minecraft.getInstance().level.getGameTime();
            int frame = (int) ((time / 5) % 4);
            int vBase = frame * 32;
            for (int d = 0; d < fill; d += 32) {
                int seg = Math.min(32, fill - d);
                int yy = iy + IN_H - d - seg;
                g.blit(LIQUID, ix, yy, 0, vBase + 32 - seg, IN_W, seg, 17, 128);
            }
            // 液面高光
            g.fill(ix, top, ix + IN_W, top + 1, 0xFFB77BE8);
        }

        // 槽精灵盖在液体之上（内部透明）
        g.blit(PARTS, x, y, 0, 0, TANK_W, TANK_H, 21, 88);
    }

    public static boolean isMouseOver(int guiLeft, int guiTop, double mouseX, double mouseY) {
        return mouseX >= guiLeft + TANK_X && mouseX < guiLeft + TANK_X + TANK_W
                && mouseY >= guiTop + TANK_Y && mouseY < guiTop + TANK_Y + TANK_H;
    }

    public static Component tooltip(EntropyAssemblerMenu menu) {
        return Component.literal("熵 " + menu.entropy + " / " + menu.entropyMax + "（现有 / 缓存）");
    }
}