package com.maixr.entropytech.content.machine.client;

import com.maixr.entropytech.content.machine.PrimitiveTerminalMenu;

import appeng.client.gui.me.common.MEStorageScreen;
import appeng.client.gui.style.ScreenStyle;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * 原始人调试终端的界面：就是 AE2 的标准 ME 终端界面（搜索 / 排序 / 滚动 / 自动合成状态）。
 *
 * <p>它需要样式里带 terminalStyle 段，因此用 AE2 的 /screens/terminals/terminal.json
 * （见 {@link EntropyMachinesClient}）。
 */
public class PrimitiveTerminalScreen extends MEStorageScreen<PrimitiveTerminalMenu> {

    public PrimitiveTerminalScreen(PrimitiveTerminalMenu menu, Inventory playerInventory, Component title,
            ScreenStyle style) {
        super(menu, playerInventory, title, style);
    }
}
