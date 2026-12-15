package com.maixr.entropytech.mixin;

import com.maixr.entropytech.content.machine.PrimitiveTerminalBlockEntity;
import com.maixr.entropytech.content.machine.PrimitiveTerminalCloseWatcher;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 给「样板尝试终端」与「合成模拟终端」挂上关闭时 10% 概率爆炸的判定。
 *
 * <h2>🔴 为什么注入 {@code AbstractContainerMenu.removed} 而不是具体菜单</h2>
 * 这两个终端<b>直接复用 AE2 的 {@code PatternEncodingTermMenu} / {@code CraftingTermMenu}</b>
 * 及其 MenuType —— 这是为了修用户实测的「终端里不能用 JEI 转移/编写样板」：
 * 整合包里的 {@code ae2jeiintegration} 按 <b>MenuType 常量</b>注册转移处理器，
 * 自建 MenuType 就认不出来。
 *
 * <p>代价是没法再靠继承覆写 {@code removed()}。第一版改为注入
 * {@code CraftingTermMenu.removed}，结果<b>启动即崩</b>：
 * <pre>
 *   InvalidInjectionException: @Inject ...
 *   could not find any targets matching 'removed' in CraftingTermMenu
 * </pre>
 * 因为 {@code CraftingTermMenu} <b>根本没有覆写</b> {@code removed}
 * —— 它继承自 {@code AbstractContainerMenu}。Mixin 只能注入<b>已声明</b>的方法。
 *
 * <p>所以改为注入真正声明它的 {@link AbstractContainerMenu#removed}，
 * 再用 {@code instanceof} 精确过滤：只处理本模组那两种菜单，
 * 其它任何菜单（包括 AE2 自己的终端）一律不受影响。
 *
 * <p>判定本身仍交给 {@link PrimitiveTerminalCloseWatcher}：
 * 这里只登记，真正的「是否主动关闭」在下一 tick 由 ServerTickEvent.Post 决定。
 */
@Mixin(AbstractContainerMenu.class)
public abstract class TerminalMenuCloseMixin {

    @Inject(method = "removed", at = @At("TAIL"))
    private void entropytech$watchOwnTerminals(Player player, CallbackInfo ci) {
        AbstractContainerMenu self = (AbstractContainerMenu) (Object) this;

        // 只关心本模组的两种「复用 AE2 菜单」的终端。
        // ★ 注意：getPlayer() / getTarget() 是 AE2 的 AEBaseMenu 才有的方法，
        //   AbstractContainerMenu 上没有 —— 所以必须强转成 AEBaseMenu 再调。
        if (!(self instanceof appeng.menu.AEBaseMenu aeMenu)) {
            return;
        }
        boolean ours = self instanceof appeng.menu.me.items.PatternEncodingTermMenu
                || self instanceof appeng.menu.me.items.CraftingTermMenu;
        if (!ours) {
            return;
        }
        if (aeMenu.getPlayer().level().isClientSide) {
            return;
        }
        Object target = aeMenu.getTarget();
        if (target instanceof PrimitiveTerminalBlockEntity) {
            PrimitiveTerminalCloseWatcher.onMenuRemoved(player, target);
        }
    }
}
