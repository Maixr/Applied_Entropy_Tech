package com.maixr.entropytech.content.items;

import com.maixr.entropytech.content.LivingQuotes;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 活性陨 —— 待在物品栏里会时不时跟玩家说一句话。
 *
 * <p>节流分两层：
 * <ul>
 *   <li>这里每 20 tick（1 秒）才回调一次，避免每个物品每 tick 都进逻辑；</li>
 *   <li>真正的间隔在 {@link LivingQuotes#pulse} 里按玩家 UUID 记 ——
 *       背包里放一叠还是放十叠，都只会每 60 秒说一句。</li>
 * </ul>
 *
 * <p>只在服务端发：客户端也发的话会重复显示。
 */
public class LivingYunkuangItem extends Item {

    public LivingYunkuangItem(Properties properties) {
        super(properties);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide() || !(entity instanceof ServerPlayer player)) {
            return;
        }
        if (level.getGameTime() % 20L != 0L) {
            return;
        }
        LivingQuotes.pulse(player);
    }
}
