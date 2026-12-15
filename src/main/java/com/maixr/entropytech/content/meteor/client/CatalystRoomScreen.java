package com.maixr.entropytech.content.meteor.client;

import com.maixr.entropytech.content.meteor.CatalystRoomBlockEntity;
import com.maixr.entropytech.content.meteor.CatalystRoomMenu;

import appeng.client.gui.implementations.UpgradeableScreen;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.ProgressBar;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** 贫陨 / 富陨催化室界面。 */
public class CatalystRoomScreen extends UpgradeableScreen<CatalystRoomMenu>
        implements net.pedroksl.ae2addonlib.api.IFluidTankScreen {

    /** 主图右侧的水槽精灵（x=196..214, y=8..64）。 */
    private static final ResourceLocation TANK = ResourceLocation.fromNamespaceAndPath(
            "entropy_tech", "textures/gui/entropy_poor_delivery_room.png");
    private static final int TANK_U = 196;
    private static final int TANK_V = 8;
    private static final int TANK_W = 18;
    private static final int TANK_H = 56;
    /** 水在界面里的位置。 */
    private net.pedroksl.ae2addonlib.client.widgets.FluidTankSlot tankSlot;

    private static final int GUI_TANK_X = 22;   // 液体填充
    private static final int GUI_TANK_Y = 23;
    private static final int TANK_SPRITE_X = 25; // 水槽精灵（比填充右下各 3px）
    private static final int TANK_SPRITE_Y = 26;

    private final ProgressBar progressBar;

    public CatalystRoomScreen(CatalystRoomMenu menu, Inventory playerInventory, Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);
        this.progressBar = new ProgressBar(menu, style.getImage("progressBar"), ProgressBar.Direction.VERTICAL);
        this.widgets.add("progressBar", this.progressBar);
        this.tankSlot = new net.pedroksl.ae2addonlib.client.widgets.FluidTankSlot(
                this, 0, 0, 0, TANK_W - 2, TANK_H - 2, Math.max(1, menu.getFluidCapacityForType() / 1000));
        this.widgets.add("fluidTank", this.tankSlot);
        this.addToLeftToolbar(new net.pedroksl.ae2addonlib.client.widgets.ToolbarActionButton(
                net.pedroksl.ae2addonlib.client.widgets.AddonActionItems.DIRECTIONAL_OUTPUT,
                menu::requestOutputSides));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);

        // 水槽内容：照 AdvancedAE 反应仓的 FluidTankSlot 渲染方式（逐瓦片贴流体精灵）
        if (this.tankSlot != null) {
            this.tankSlot.setWidth(TANK_W - 2);
            this.tankSlot.setHeight(TANK_H - 2);
            this.tankSlot.setX(leftPos + GUI_TANK_X + 1);
            this.tankSlot.setY(topPos + GUI_TANK_Y + 1);
        }

        // 水槽边框精灵画在最上层
        g.blit(TANK, leftPos + TANK_SPRITE_X, topPos + TANK_SPRITE_Y, TANK_U, TANK_V, TANK_W, TANK_H, 256, 256);

    }
    @Override
    public void updateFluidTankContents(int index, net.neoforged.neoforge.fluids.FluidStack stack) {
        if (this.tankSlot != null) {
            this.tankSlot.setFluidStack(stack);
        }
    }
}
