package com.maixr.entropytech.content.machine;

import com.maixr.entropytech.EntropyTech;

import appeng.menu.implementations.MenuTypeBuilder;
import appeng.menu.me.common.MEStorageMenu;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;

/**
 * 原始人调试终端的容器菜单 —— 复用 AE2 的 MEStorageMenu（它自己不占槽位），
 * 只多一件事：把「关闭」事件转成一次<b>本 tick 末尾的延迟判定</b>。
 *
 * <p>removed(Player) 被三种完全不同的原因触发（ESC 真关闭 / 子界面导航 / 走远），
 * 且调用它的 ServerPlayer.doCloseContainer() 顺序是
 * containerMenu.removed(player) → transferState → post(PlayerContainerEvent.Close)
 * → containerMenu = inventoryMenu —— 判定时刻 player.containerMenu 还没被替换，
 * 在 removed() 里读 containerMenu 读到的必然是旧菜单，分不出是哪一种。
 *
 * <p>所以这里【绝不掷概率】，只把待判定交给
 * {@link PrimitiveTerminalCloseWatcher}：它订阅 ServerTickEvent.Post，
 * 等本 tick 的所有数据包都处理完之后再比对 player.containerMenu，
 * 从而把「子界面导航」与「真正关闭」彻底分开。
 *
 * <p><b>曾经在这里踩过的坑</b>：早先版本把每次 {@code stillValid()} 的结论缓存进
 * {@code wasStillValid} 字段并据此放行。那是个脆弱旁路信号 —— 初值 false，
 * 只要关闭前没人调用过 stillValid() 就永久哑火（实测 1/500）。
 * 该字段与 stillValid() 覆盖已一并删除，判定改为 Post 时刻实时进行。
 */
public class PrimitiveTerminalMenu extends MEStorageMenu {

    public static final MenuType<PrimitiveTerminalMenu> TYPE = MenuTypeBuilder
            .create(PrimitiveTerminalMenu::new, PrimitiveTerminalBlockEntity.class)
            .buildUnregistered(EntropyTech.id("primitive_terminal"));

    public PrimitiveTerminalMenu(int id, Inventory playerInventory, PrimitiveTerminalBlockEntity host) {
        super(TYPE, id, playerInventory, host);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        // 关闭检测的唯一入口：菜单被移除（服务端一定被调用）。
        // 这里【不掷概率】——只登记待判定，真正的判定在本 tick 末尾（ServerTickEvent.Post）。
        if (!this.isServerSide() || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        if (!(this.getTarget() instanceof PrimitiveTerminalBlockEntity terminal)) {
            return;
        }
        PrimitiveTerminalCloseWatcher.enqueue(serverPlayer, terminal);
    }
}
