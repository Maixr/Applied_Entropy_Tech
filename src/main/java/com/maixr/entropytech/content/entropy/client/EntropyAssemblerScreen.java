package com.maixr.entropytech.content.entropy.client;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.entropy.EntropyAssemblerMenu;

import appeng.client.gui.implementations.UpgradeableScreen;
import appeng.client.gui.style.ScreenStyle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** 逆熵装配反应室界面（AE 风格）。 */
/**
 * 继承 {@link UpgradeableScreen}（AE2 自己的可升级机器界面基类），
 * 它会按样式里的 {@code widgets.upgrades} 自动创建 UpgradesPanel 并把升级槽摆到正确位置。
 * 之前继承 AEBaseScreen，面板根本没被创建，所以卡槽一直堆在 (0,0) 或同一坐标。
 */
public class EntropyAssemblerScreen extends UpgradeableScreen<EntropyAssemblerMenu> {
    /** 底图缩放百分比（100 = 原始大小）。 */
    private static final int BG_SCALE = 100;



    public EntropyAssemblerScreen(EntropyAssemblerMenu menu, Inventory playerInventory, Component title,
            ScreenStyle style) {
        super(menu, playerInventory, title, style);
        this.addToLeftToolbar(new net.pedroksl.ae2addonlib.client.widgets.ToolbarActionButton(
                net.pedroksl.ae2addonlib.client.widgets.AddonActionItems.DIRECTIONAL_OUTPUT,
                menu::requestOutputSides));
    }

    /**
     * 打开界面时把 AE2 真实算出来的布局打进日志。
     */
    @Override
    protected void init() {
        super.init();
        EntropyTech.LOGGER.info(
                "[entropy-assembler-gui] imageWidth={} imageHeight={} leftPos={} topPos={} guiScale={}",
                this.imageWidth, this.imageHeight, this.leftPos, this.topPos,
                Minecraft.getInstance().getWindow().getGuiScale());

        for (int i = 0; i < this.menu.slots.size(); i++) {
            var slot = this.menu.slots.get(i);
            EntropyTech.LOGGER.info("[entropy-assembler-gui] slot#{} x={} y={} stack={}",
                    i, slot.x, slot.y, slot.getItem().isEmpty() ? "-" : slot.getItem().getHoverName().getString());
        }
    }

    /**
     * 导出当前界面的布局数据（供 /entropy uidump 使用）。
     *
     * <p>思路来自 minecraft-mod-dev 的 mcdev_ui：让工具侧读到界面几何，而不是靠截图目测。
     * 输出用纯文本键值对，避免 JSON 转义出错。
     */
    public String exportLayout() {
        StringBuilder sb = new StringBuilder();
        sb.append("imageWidth=").append(this.imageWidth)
          .append(" imageHeight=").append(this.imageHeight)
          .append(" guiLeft=").append(this.leftPos)
          .append(" guiTop=").append(this.topPos)
          .append(" guiScale=").append(Minecraft.getInstance().getWindow().getGuiScale())
          .append('\n');
        for (int i = 0; i < this.menu.slots.size(); i++) {
            var slot = this.menu.slots.get(i);
            sb.append("slot ").append(i)
              .append(" x=").append(slot.x)
              .append(" y=").append(slot.y)
              .append(" sx=").append(this.leftPos + slot.x)
              .append(" sy=").append(this.topPos + slot.y)
              .append(" item=").append(slot.getItem().isEmpty() ? "-" : slot.getItem().getHoverName().getString())
              .append('\n');
        }
        return sb.toString();
    }

    /** 自绘：熵槽液面（进度条与升级卡由 AE2 原生控件负责）。 */
    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        // 槽位框全部由代码按 menu.slots 的**逻辑坐标**绘制：
        // 底图会被渲染层缩放，唯有逻辑坐标与槽位严格一致。
        int border = 0xFFF2F2F2;
        int slotInner = 0xFFADB0C4;
        for (var slot : this.menu.slots) {
            // 卡槽在 x=175（探针实测），背包/热键栏 y>=80 已烘进底图
            if (slot.x >= 170 || slot.y >= 80) {
                continue;
            }
            int sx = this.leftPos + slot.x - 1;
            int sy = this.topPos + slot.y - 1;
            guiGraphics.fill(sx, sy, sx + 18, sy + 1, border);
            guiGraphics.fill(sx, sy + 17, sx + 18, sy + 18, border);
            guiGraphics.fill(sx, sy, sx + 1, sy + 18, border);
            guiGraphics.fill(sx + 17, sy, sx + 18, sy + 18, border);
            guiGraphics.fill(sx + 1, sy + 1, sx + 17, sy + 17, slotInner);
        }

        AssemblerGaugeWidget.drawArrow(guiGraphics, this.leftPos, this.topPos);
        AssemblerGaugeWidget.drawProgress(guiGraphics, this.menu, this.leftPos, this.topPos);
        AssemblerGaugeWidget.draw(guiGraphics, this.menu, this.leftPos, this.topPos);


        if (AssemblerGaugeWidget.isMouseOver(this.leftPos, this.topPos, mouseX, mouseY)) {
            guiGraphics.renderTooltip(Minecraft.getInstance().font,
                    AssemblerGaugeWidget.tooltip(this.menu), mouseX, mouseY);
        }
    }
}