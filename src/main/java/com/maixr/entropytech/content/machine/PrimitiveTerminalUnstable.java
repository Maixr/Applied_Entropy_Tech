package com.maixr.entropytech.content.machine;

import appeng.core.localization.PlayerMessages;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import java.util.List;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 原始人调试终端「不稳定爆炸」的<b>纯特效</b>实现。
 *
 * <p><b>刻意不使用真的 Explosion</b>：真爆炸会破坏地形、伤害实体、还会波及其它方块。
 * 这里只要「炸掉自己 + 掉出自己」。
 * 这里逐项手工实现「看起来像 TNT、实际什么都不伤」的效果：
 * <ol>
 *   <li><b>粒子</b>：EXPLOSION_EMITTER（TNT 那种大爆）+ EXPLOSION（烟雾团）；</li>
 *   <li><b>音效</b>：SoundEvents.GENERIC_EXPLODE，TNT 同款；</li>
 *   <li><b>摧毁自身并掉出自己</b>：先按方块战利品表算出掉落物（{@code Block.getDrops}），
 *       再 {@code removeBlock}，最后把掉落物丢到世界里 ——
 *       三种终端（调试 / 样板尝试 / 合成模拟）都是这个行为；
 *       注意用 {@code getDrops} 而不是 {@code playerDestroy}：
 *       后者会去查玩家的工具附魔，而爆炸不是「玩家挖的」；</li>
 *   <li><b>击退</b>：按「终端 → 玩家」的方向给一个带向上分量的推力，
 *       并置 hurtMarked 让客户端接受这次速度同步；</li>
 *   <li><b>提示</b>：快捷栏上方（displayClientMessage(msg, true) 即 actionBar）
 *       显示 message.entropy_tech.terminal_unstable。</li>
 * </ol>
 * 全过程不调用任何伤害接口，也没有 Explosion 参与。
 */
public final class PrimitiveTerminalUnstable {

    /** 击退的水平强度。 */
    private static final double KNOCKBACK_HORIZONTAL = 1.15D;

    /** 击退的垂直强度（带向上分量，避免被推进地里）。 */
    private static final double KNOCKBACK_VERTICAL = 0.55D;

    private PrimitiveTerminalUnstable() {
    }

    public static void detonate(ServerLevel level, BlockPos pos, ServerPlayer player) {
        double x = pos.getX() + 0.5D;
        double y = pos.getY() + 0.5D;
        double z = pos.getZ() + 0.5D;

        // 1) TNT 同款粒子与音效
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, x, y, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        level.sendParticles(ParticleTypes.EXPLOSION, x, y, z, 12, 0.7D, 0.7D, 0.7D, 0.0D);
        level.playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 4.0F,
                (1.0F + (level.getRandom().nextFloat() - level.getRandom().nextFloat()) * 0.2F) * 0.7F);

        // 2) 摧毁终端自身，并掉出它自己。
        //    顺序很重要：必须先取掉落物（取的时候方块还在），再 removeBlock。
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof PrimitiveTerminalBlock) {
            // 用普通掉落（含方块实体保存的数据，例如样板终端里正在编码的样板）。
            List<ItemStack> drops = Block.getDrops(state, level, pos,
                    level.getBlockEntity(pos), player, player.getMainHandItem());
            level.removeBlock(pos, false);
            for (ItemStack drop : drops) {
                if (!drop.isEmpty()) {
                    Block.popResource(level, pos, drop);
                }
            }
        }

        // 3) 把玩家弹开（纯速度向量，不造成任何伤害）
        Vec3 away = player.position().subtract(Vec3.atCenterOf(pos));
        Vec3 direction = away.lengthSqr() < 1.0E-4D ? new Vec3(0.0D, 1.0D, 0.0D) : away.normalize();
        player.push(direction.x * KNOCKBACK_HORIZONTAL, KNOCKBACK_VERTICAL, direction.z * KNOCKBACK_HORIZONTAL);
        player.hurtMarked = true;

        // 4) 快捷栏上方的提示
        player.displayClientMessage(Component.translatable("message.entropy_tech.terminal_unstable"), true);

        // 5) 成就「原始人也能轻而易举」——被自己的终端炸到才算，所以放在爆炸效果的最后。
        com.maixr.entropytech.advancement.EntropyAdvancements.awardTerminalExplosion(player);
    }

    /** 没接上网络时的提示（与 PrimitiveTerminalBlock 共用）。 */
    static Component notOnlineMessage() {
        return PlayerMessages.MachineNotPowered.text();
    }
}
