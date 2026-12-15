package com.maixr.entropytech.content.meteor.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * 流体槽显示控件。
 *
 * <p>渲染算法逐行照抄 AE2AddonLib 的 {@code FluidTankSlot}（AdvancedAE 反应仓用它）：
 * 取流体静态贴图 → 按 tint 染色 → 自底向上铺整块 / 半块瓦片。
 */
public class WaterTankWidget extends AbstractWidget {

    private final int maxLevel;
    private int amount;
    private TextureAtlasSprite fluidTexture;

    public WaterTankWidget(int x, int y, int width, int height, int maxLevel) {
        super(x, y, width, height, Component.empty());
        this.maxLevel = maxLevel;
        IClientFluidTypeExtensions props = IClientFluidTypeExtensions.of(Fluids.WATER);
        FluidStack proto = new FluidStack(Fluids.WATER, 1);
        this.fluidTexture = Minecraft.getInstance()
                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(props.getStillTexture(proto));
    }

    public void setAmount(int amount) {
        this.amount = Math.max(0, Math.min(amount, maxLevel));
    }

    @Override
    protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTicks) {
        if (this.amount <= 0 || this.fluidTexture == null) {
            return;
        }
        FluidStack proto = new FluidStack(Fluids.WATER, 1);
        int tint = IClientFluidTypeExtensions.of(Fluids.WATER).getTintColor(proto);
        guiGraphics.setColor(((tint >> 16) & 0xFF) / 255f, ((tint >> 8) & 0xFF) / 255f,
                (tint & 0xFF) / 255f, ((tint >>> 24) & 0xFF) / 255f);

        float levels = (float) this.amount / (float) this.maxLevel;
        int usedY = (int) Math.ceil(levels * this.height);
        float tiles = (float) usedY / (float) this.width;
        int currentY = this.getY() + this.height;

        for (int x = 0; (float) x < tiles; x++) {
            if (tiles - (float) x > 1.0F) {
                int size = this.width;
                guiGraphics.blit(this.getX(), currentY - size, 0, size, size, this.fluidTexture);
                currentY -= size;
            } else {
                int size = (int) Math.ceil((tiles - (float) x) * this.width);
                guiGraphics.blit(this.getX(), currentY - size, 0, this.width, size, this.fluidTexture);
            }
        }

        guiGraphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput narration) {
    }
}
