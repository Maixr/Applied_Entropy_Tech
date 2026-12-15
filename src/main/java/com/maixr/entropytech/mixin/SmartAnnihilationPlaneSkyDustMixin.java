package com.maixr.entropytech.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.maixr.entropytech.content.rules.SkyDustRules;

import appeng.api.networking.IGridNode;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.core.definitions.AEItems;
import appeng.parts.AEBasePart;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * 破坏面板「从天空收集陨石粉」。
 *
 * <p>不再直接往网络里 {@code insertIntoGrid}，而是<b>生成掉落物，让面板自己吸</b>。
 * AE2 的破坏面板每次 tick 会调 {@code tryPickup} 去吸「面前那一格」的掉落物：
 * 吸到 → URGENT、存不下 → IDLE、没有 → SLEEP。所以把陨石粉做成 {@code ItemEntity}
 * 落在面板朝上的那一格，面板的既有拾取逻辑会把它带进网络 —— 满仓、断电等边界情况
 * 全部交给 AE2 自己处理，我们不再复刻那套插入逻辑。
 */
@Mixin(targets = "com.glodblock.github.extendedae.common.parts.PartSmartAnnihilationPlane", remap = false)
public abstract class SmartAnnihilationPlaneSkyDustMixin {

    @Unique
    private SkyDustRules.Tracker entropy$skyDust;

    @Unique

    @Inject(method = "tickingRequest", at = @At("HEAD"), remap = false)
    private void entropy$generateSkyDust(IGridNode node, int ticks, CallbackInfoReturnable<TickRateModulation> cir) {
        if (entropy$skyDust == null) {
            entropy$skyDust = new SkyDustRules.Tracker();
        }
        AEBasePart self = (AEBasePart) (Object) this;
        Level level = self.getLevel();
        if (!(level instanceof ServerLevel slevel)) {
            return;
        }
        BlockPos pos = self.getBlockEntity().getBlockPos();
        Direction side = self.getSide();
        boolean active = self.isActive();


        int want = entropy$skyDust.advance(level, pos, side, active, true, ticks);
        if (want <= 0) {
            return;
        }

        // 掉落物生成在面板"面前那一格"贴近方块顶面的位置（朝上 = 宿主方块顶面上方一点点），
        // 然后靠重力自然落到面板的碰撞板上 —— 破坏面板是靠 onEntityCollision 吸东西的，
        // 只有真正碰到那块板（y+0.875~0.969 那一层）才会被拾取。
        // 上一版图省事设了 noGravity，结果物体会一直悬在半空，永远碰不到板，既不掉也不吸。
        BlockPos front = pos.relative(side);
        // 守卫范围：面前那一格 + 宿主方块顶部那一层（掉落物贴板时会跨在这两层之间）
        AABB guard = new AABB(
                front.getX(), pos.getY() + 0.8D, front.getZ(),
                front.getX() + 1.0D, front.getY() + 1.0D, front.getZ() + 1.0D);
        boolean occupied = !slevel.getEntitiesOfClass(ItemEntity.class, guard,
                e -> !e.isRemoved() && e.getItem().is(AEItems.SKY_DUST.asItem())).isEmpty();
        if (occupied) {
            // 板上已经躺着陨石粉 = 面板吸不进去（网络存不下），停手等它被吸走
            entropy$skyDust.freeze();
            return;
        }
        double spawnY = front.getY() + 0.35D; // 略高于方块顶面，留出自然下坠的余量
        for (int i = 0; i < want; i++) {
            ItemEntity drop = new ItemEntity(slevel,
                    front.getX() + 0.5D, spawnY, front.getZ() + 0.5D,
                    new ItemStack(AEItems.SKY_DUST));
            // 不给 noGravity：让它自然落到面板上；给一点向下的初速度，落地更快更稳
            drop.setDeltaMovement(0.0D, -0.08D, 0.0D);
            drop.setPickUpDelay(0);       // 立即可被拾取
            drop.setUnlimitedLifetime();  // 网络满时不至于 5 分钟消失
            slevel.addFreshEntity(drop);
        }
        entropy$skyDust.produced(want);

    }

    /**
     * 在线 + 朝上就不许睡：
     *   · 条件满足（上方通透）→ FASTER，按较快节奏累积，产出平滑；
     *   · 条件不满足（被挡）→ SAME，保持低频唤醒，玩家挖开方块时它能自己发现。
     */
    @Inject(method = "tickingRequest", at = @At("RETURN"), cancellable = true, remap = false)
    private void entropy$keepAwake(IGridNode node, int ticks, CallbackInfoReturnable<TickRateModulation> cir) {
        if (cir.getReturnValue() != TickRateModulation.SLEEP || entropy$skyDust == null) {
            return;
        }
        AEBasePart self = (AEBasePart) (Object) this;
        boolean onlineUp = self.isActive() && self.getSide() == Direction.UP;
        if (!onlineUp) {
            return;
        }
        cir.setReturnValue(entropy$skyDust.conditionsMet()
                ? TickRateModulation.FASTER
                : TickRateModulation.SAME);
    }
}