package com.maixr.entropytech.content.meteor;

import appeng.menu.guisync.GuiSync;
import appeng.menu.implementations.MenuTypeBuilder;
import appeng.menu.implementations.UpgradeableMenu;
import appeng.menu.interfaces.IProgressProvider;

import com.maixr.entropytech.EntropyTech;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;

/**
 * 离心降解室菜单：1 个输入槽 + 14 个环形输出槽 + 5 个升级卡槽。
 *
 * <p>槽位坐标是<b>按 GUI 图逐像素量出来的</b>（输入格填充区 (80,41)，环形 14 格见下），
 * 与 {@code assets/entropy_tech/textures/gui/centrifugal_degradation_room.png} 一一对应。
 */
public class CentrifugalDegradationRoomMenu extends UpgradeableMenu<CentrifugalDegradationRoomBlockEntity>
        implements IProgressProvider {

    public static final String ACTION_OUTPUT_SIDES = "output_sides";

    public static final MenuType<CentrifugalDegradationRoomMenu> TYPE = build("centrifugal_degradation_room");

    private static MenuType<CentrifugalDegradationRoomMenu> build(String id) {
        MenuType<CentrifugalDegradationRoomMenu>[] holder = new MenuType[1];
        MenuType<CentrifugalDegradationRoomMenu> type = MenuTypeBuilder
                .<CentrifugalDegradationRoomMenu, CentrifugalDegradationRoomBlockEntity>create(
                        (menuId, inv, host) -> new CentrifugalDegradationRoomMenu(holder[0], menuId, inv, host),
                        CentrifugalDegradationRoomBlockEntity.class)
                .buildUnregistered(EntropyTech.id(id));
        holder[0] = type;
        return type;
    }

    @GuiSync(150)
    public int progress;
    @GuiSync(151)
    public int progressMax = 1;
    /** PH × 100（避免同步浮点）。 */
    @GuiSync(152)
    public int phCent;

    public CentrifugalDegradationRoomMenu(MenuType<CentrifugalDegradationRoomMenu> type, int id,
            Inventory playerInventory, CentrifugalDegradationRoomBlockEntity host) {
        super(type, id, playerInventory, host);
        registerClientAction(ACTION_OUTPUT_SIDES, () -> {
            if (getPlayer() instanceof net.minecraft.server.level.ServerPlayer sp) {
                net.pedroksl.ae2addonlib.gui.OutputDirectionMenu.open(sp, getLocator(),
                        getBe().getAllowedOutputs());
            }
        });
    }

    public void requestOutputSides() {
        sendClientAction(ACTION_OUTPUT_SIDES);
    }

    public CentrifugalDegradationRoomBlockEntity getBe() {
        return (CentrifugalDegradationRoomBlockEntity) getHost();
    }

    public double getPh() {
        return phCent / 100.0;
    }

    @Override
    public int getCurrentProgress() {
        return progress;
    }

    @Override
    public int getMaxProgress() {
        return Math.max(1, progressMax);
    }

    @Override
    public void broadcastChanges() {
        if (isServerSide()) {
            // 0.18.0 防御：界面数据同步每 tick 一次，异常一律吞掉 ——
            // 让它冒到服务端线程的后果是「玩家被静默踢出、没有崩溃报告」。
            try {
                var be = getBe();
                progress = be.getProgress();
                progressMax = Math.max(1, be.getMaxProgress());
                phCent = (int) Math.round(be.getPhExact() * 100.0);
            } catch (Exception e) {
                com.maixr.entropytech.EntropyTech.LOGGER.warn("离心室界面数据同步失败（已忽略本 tick）", e);
            }
        }
        super.broadcastChanges();
    }

    @Override
    protected void setupInventorySlots() {
        var inv = getBe().getInventory().toContainer();
        // 输入格：图中填充区 (80,41)，槽位外框左上角比填充区小 1px
        this.addSlot(new Slot(inv, CentrifugalDegradationRoomBlockEntity.INPUT_SLOT, 79, 40));

        // 环形 14 格（逐像素量自 GUI 图）
        int[][] outputs = {
                { 67, 16 }, { 91, 16 },
                { 47, 20 }, { 111, 20 },
                { 27, 24 }, { 131, 24 },
                { 8, 40 }, { 150, 40 },
                { 27, 56 }, { 131, 56 },
                { 47, 60 }, { 111, 60 },
                { 67, 64 }, { 91, 64 },
        };
        for (int i = 0; i < outputs.length; i++) {
            this.addSlot(new Slot(inv, CentrifugalDegradationRoomBlockEntity.OUTPUT_FIRST + i,
                    outputs[i][0], outputs[i][1]));
        }
    }
}