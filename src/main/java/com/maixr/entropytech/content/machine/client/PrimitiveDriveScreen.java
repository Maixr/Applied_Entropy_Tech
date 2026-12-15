package com.maixr.entropytech.content.machine.client;

import com.maixr.entropytech.content.machine.PrimitiveDriveMenu;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.style.ScreenStyle;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * 本模组磁盘驱动器的界面（四个档次共用）。
 *
 * <p>三件事在这里做：
 * <ul>
 *   <li>标题：自己用 {@code this.title}（= 方块显示名）画，四个档次各自不同；</li>
 *   <li>槽位高亮：整块关闭，避免放入物品后底色变白；</li>
 *   <li>元件槽描边：只画 1px 深灰边，不填内芯，颜色用原版槽位的灰。</li>
 * </ul>
 */
public class PrimitiveDriveScreen extends AEBaseScreen<PrimitiveDriveMenu> {

    private static final int CELL_SLOT = 18;

    public PrimitiveDriveScreen(PrimitiveDriveMenu menu, Inventory playerInventory, Component title,
            ScreenStyle style) {
        super(menu, playerInventory, title, style);
        this.widgets.addOpenPriorityButton();
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        // 与 MC 容器一致：标题在 (8,6)、颜色 0x404040
        guiGraphics.drawString(this.font, this.title, this.leftPos + 8, this.topPos + 6, 0x404040, false);

        // 元件槽描边（只描边，不覆盖底色；物品图标不会被遮）
        int border = 0xFF373737;
        int playerSlots = 36;
        int cells = Math.max(0, this.menu.slots.size() - playerSlots);
        for (int i = 0; i < cells; i++) {
            var slot = this.menu.slots.get(i);
            int sx = this.leftPos + slot.x;
            int sy = this.topPos + slot.y;
            guiGraphics.fill(sx, sy, sx + CELL_SLOT, sy + 1, border);
            guiGraphics.fill(sx, sy + CELL_SLOT - 1, sx + CELL_SLOT, sy + CELL_SLOT, border);
            guiGraphics.fill(sx, sy, sx + 1, sy + CELL_SLOT, border);
            guiGraphics.fill(sx + CELL_SLOT - 1, sy, sx + CELL_SLOT, sy + CELL_SLOT, border);
        }
    }
}