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
 * 陨石繁育仓菜单。
 *
 * <p>继承 {@link UpgradeableMenu}，构造顺序由 AE2 基类负责：
 * {@code setupInventorySlots → setupUpgrades → setupConfig → createPlayerInventorySlots}。
 * 我们只覆写 {@link #setupInventorySlots()} 摆放 4 个机器槽 —— 和逆熵装配反应室完全同一套写法。
 */
public class MeteorBreedingChamberMenu extends UpgradeableMenu<MeteorBreedingChamberBlockEntity>
        implements IProgressProvider {

    /** 当前反应进度（tick），自动同步到客户端。 */
    @GuiSync(110)
    public int progress;

    /** 一次反应所需 tick 数。 */
    @GuiSync(111)
    public int progressMax = 1;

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
                MeteorBreedingChamberBlockEntity be = getBe();
                progress = be.getProgress();
                progressMax = Math.max(1, be.getMaxProgress());
            } catch (Exception e) {
                com.maixr.entropytech.EntropyTech.LOGGER.warn("繁育仓界面数据同步失败（已忽略本 tick）", e);
            }
        }
        super.broadcastChanges();
    }

    public static final MenuType<MeteorBreedingChamberMenu> TYPE = MenuTypeBuilder
            .create(MeteorBreedingChamberMenu::new, MeteorBreedingChamberBlockEntity.class)
            .buildUnregistered(EntropyTech.id("meteor_breeding_chamber"));

    /** 客户端动作：打开「输出方向」配置面板。 */
    public static final String ACTION_OUTPUT_SIDES = "output_sides";

    public MeteorBreedingChamberMenu(int id, Inventory playerInventory, MeteorBreedingChamberBlockEntity host) {
        super(TYPE, id, playerInventory, host);
        registerClientAction(ACTION_OUTPUT_SIDES, () -> {
            if (getPlayer() instanceof net.minecraft.server.level.ServerPlayer sp) {
                net.pedroksl.ae2addonlib.gui.OutputDirectionMenu.open(sp, getLocator(),
                        getBe().getAllowedOutputs());
            }
        });
    }

    /** 由界面按钮调用。 */
    public void requestOutputSides() {
        sendClientAction(ACTION_OUTPUT_SIDES);
    }

    public MeteorBreedingChamberBlockEntity getBe() {
        return (MeteorBreedingChamberBlockEntity) getHost();
    }

    @Override
    protected void setupInventorySlots() {
        MeteorBreedingChamberBlockEntity host = getBe();
        var inv = host.getInventory().toContainer();
        this.addSlot(new Slot(inv, 0, 40, 32));    // 活性陨 #1
        this.addSlot(new Slot(inv, 1, 40, 58));    // 活性陨 #2
        this.addSlot(new Slot(inv, 2, 79, 23));    // 陨石粉
        this.addSlot(new Slot(inv, 3, 105, 45));   // 产物
    }
}
