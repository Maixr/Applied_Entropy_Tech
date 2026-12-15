package com.maixr.entropytech.content.meteor.client;

import com.maixr.entropytech.content.meteor.MeteorBreedingChamberBlockEntity;
import com.maixr.entropytech.content.meteor.MeteorBreedingChamberMenu;

import appeng.client.gui.implementations.UpgradeableScreen;
import appeng.client.gui.widgets.ProgressBar;
import appeng.client.gui.style.ScreenStyle;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * 陨石繁育仓界面。
 *
 * <p>进度条用 AE2 原生 {@code ProgressBar} 控件（样式里 {@code widgets.progressBar} +
 * {@code images.progressBar}，底图为 6×72：实条在 y=0、空条在 y=54），
 * 与逆熵装配反应室完全同一套做法。
 */
public class MeteorBreedingChamberScreen extends UpgradeableScreen<MeteorBreedingChamberMenu> {

    private final ProgressBar progressBar;

    public MeteorBreedingChamberScreen(MeteorBreedingChamberMenu menu, Inventory playerInventory,
            Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);
        // 照 AE2 的 InscriberScreen：控件在构造器里创建并注册到 widgets
        this.progressBar = new ProgressBar(menu, style.getImage("progressBar"), ProgressBar.Direction.VERTICAL);
        this.widgets.add("progressBar", this.progressBar);

        // 与逆熵装配反应室完全同款：AE2AddonLib 的「输出方向」工具栏按钮
        this.addToLeftToolbar(new net.pedroksl.ae2addonlib.client.widgets.ToolbarActionButton(
                net.pedroksl.ae2addonlib.client.widgets.AddonActionItems.DIRECTIONAL_OUTPUT,
                menu::requestOutputSides));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);

        // 箭头区域悬停提示：概率 / 并行 / 活性陨数量
        if (mouseX >= leftPos + 52 && mouseX <= leftPos + 80
                && mouseY >= topPos + 34 && mouseY <= topPos + 54) {
            MeteorBreedingChamberBlockEntity be = this.menu.getBe();
            int pct = (int) Math.round(be.chance() * 100);
            g.renderTooltip(this.font, java.util.List.of(
                    Component.translatable("gui.entropy_tech.chance", pct),
                    Component.translatable("gui.entropy_tech.parallel", be.parallel()),
                    Component.translatable("gui.entropy_tech.living", be.getLivingCount())),
                    java.util.Optional.empty(), mouseX, mouseY);
        }
    }
}
