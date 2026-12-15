package com.maixr.entropytech.content.meteor.client;

import com.maixr.entropytech.content.meteor.CentrifugalDegradationRoomMenu;

import appeng.client.gui.implementations.UpgradeableScreen;
import appeng.client.gui.style.ScreenStyle;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/**
 * 离心降解室界面。
 *
 * <h2>几何（全部逐像素量自 {@code centrifugal_degradation_room.png}，256×256 画布）</h2>
 * <ul>
 *   <li>左进度条：GUI (54,33) 起 24×29，精灵 (193,0)，<b>从右往左</b>覆盖</li>
 *   <li>右进度条：GUI (98,33) 起 24×29，精灵 (224,0)，<b>从左往右</b>覆盖</li>
 *   <li>PH 指针：精灵 (208,80) 4×5，根部沿 y=91 在 x=108..166 之间平移（ph 0..14）</li>
 * </ul>
 */
public class CentrifugalDegradationRoomScreen extends UpgradeableScreen<CentrifugalDegradationRoomMenu> {

    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "entropy_tech", "textures/gui/centrifugal_degradation_room.png");

    private static final int BAR_Y = 33;
    private static final int BAR_H = 29;
    /** 精灵实际是 24px 宽（193–216 / 224–247）；按 23 画会让左条右边缘少 1px，看起来像整体左偏。 */
    private static final int BAR_W = 24;
    /** 用户实测：右边缘对齐后整体仍差 1px，左条再往右 1（右条不动）。 */
    private static final int LEFT_BAR_X = 55;
    private static final int RIGHT_BAR_X = 98;
    private static final int LEFT_SPRITE_U = 193;
    private static final int RIGHT_SPRITE_U = 224;

    private static final int PH_LINE_Y = 91;
    private static final int PH_X0 = 108;
    private static final int PH_X1 = 166;
    private static final int PH_SPRITE_U = 208;
    private static final int PH_SPRITE_V = 80;
    private static final int PH_SPRITE_W = 4;
    private static final int PH_SPRITE_H = 5;

    public CentrifugalDegradationRoomScreen(CentrifugalDegradationRoomMenu menu, Inventory playerInventory,
            Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);
        this.addToLeftToolbar(new net.pedroksl.ae2addonlib.client.widgets.ToolbarActionButton(
                net.pedroksl.ae2addonlib.client.widgets.AddonActionItems.DIRECTIONAL_OUTPUT,
                menu::requestOutputSides));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);

        float ratio = progressRatio();
        int leftPixels = Math.round(BAR_W * ratio);
        // 左条：从右往左覆盖（精灵右侧对齐到条的右边缘）
        if (leftPixels > 0) {
            int u = LEFT_SPRITE_U + (BAR_W - leftPixels);
            g.blit(TEXTURE, leftPos + LEFT_BAR_X + (BAR_W - leftPixels), topPos + BAR_Y,
                    u, 0, leftPixels, BAR_H, 256, 256);
        }
        // 右条：从左往右覆盖
        if (leftPixels > 0) {
            g.blit(TEXTURE, leftPos + RIGHT_BAR_X, topPos + BAR_Y,
                    RIGHT_SPRITE_U, 0, leftPixels, BAR_H, 256, 256);
        }

        // PH 指针：底部根部贴 y=91
        int phPixels = Math.round((PH_X1 - PH_X0) * Math.max(0f, Math.min(1f, (float) (menu.getPh() / 14.0))));
        g.blit(TEXTURE, leftPos + PH_X0 + phPixels, topPos + PH_LINE_Y - PH_SPRITE_H + 1,
                PH_SPRITE_U, PH_SPRITE_V, PH_SPRITE_W, PH_SPRITE_H, 256, 256);

        // 悬浮提示
        if (inside(mouseX, mouseY, LEFT_BAR_X, BAR_Y, BAR_W, BAR_H)
                || inside(mouseX, mouseY, RIGHT_BAR_X, BAR_Y, BAR_W, BAR_H)) {
            this.setTooltipForNextRenderPass(Component.literal(
                    "进度 " + Math.round(ratio * 100) + "%（" + menu.progress + "/" + menu.getMaxProgress() + " tick）"));
        } else if (inside(mouseX, mouseY, PH_X0, PH_LINE_Y - PH_SPRITE_H, PH_X1 - PH_X0, PH_SPRITE_H + 8)) {
            this.setTooltipForNextRenderPass(Component.literal(String.format(
                    "当前PH=%.2f%n金属处理倍率：%.2fx%n非金属处理倍率：%.2fx",
                    menu.getPh(), metalMultiplier(), nonMetalMultiplier())));
        }
    }

    private float progressRatio() {
        int max = Math.max(1, menu.getMaxProgress());
        return Math.max(0f, Math.min(1f, menu.progress / (float) max));
    }

    /** 与方块实体同一公式：1.5^(ph-7)。 */
    public double metalMultiplier() {
        return Math.pow(1.5, menu.getPh() - 7.0);
    }

    public double nonMetalMultiplier() {
        return Math.pow(1.5, 7.0 - menu.getPh());
    }

    private boolean inside(int mouseX, int mouseY, int x, int y, int w, int h) {
        int relX = mouseX - leftPos;
        int relY = mouseY - topPos;
        return relX >= x && relX < x + w && relY >= y && relY < y + h;
    }
}