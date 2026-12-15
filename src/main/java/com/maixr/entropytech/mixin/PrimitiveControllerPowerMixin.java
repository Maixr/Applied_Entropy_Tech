package com.maixr.entropytech.mixin;

import com.maixr.entropytech.content.controller.ControllerTier;
import com.maixr.entropytech.content.controller.PrimitiveControllerChannelSupport;

import appeng.blockentity.networking.ControllerBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 控制器的电力档案：按档次设置<b>闲置耗电</b>与<b>内部可存电量</b>。
 *
 * <p>AE2 的 {@code ControllerBlockEntity} 构造里写死了三件事（已用 javap -c 确认字节码）：
 * {@code setInternalMaxPower(8000.0)}、{@code setInternalPublicPowerStorage(true)}、
 * {@code getMainNode().setIdlePowerUsage(3.0)}。这些调用发生在 AE2 自己的构造里、
 * 类也不归本模组所有，因此只能在构造末尾按方块归属覆写。
 *
 * <table border="1">
 *   <caption>各档次电力参数</caption>
 *   <tr><th>档次</th><th>可存电量</th><th>是否公共缓存</th></tr>
 *   <tr><td>原始</td><td>150</td><td>是</td></tr>
 *   <tr><td>粗糙</td><td>500</td><td>是</td></tr>
 *   <tr><td>缺陷</td><td>2000</td><td>是</td></tr>
 *   <tr><td>简易</td><td>4000</td><td>是</td></tr>
 * </table>
 *
 * <p><b>闲置耗电统一为 2.0</b>：AE2 判定「网络是否有电」要求每 tick 能<b>全额抽出</b>
 * {@code drainPerTick}（所有节点闲置耗电之和）。本模组的电源只有「俺寻思能发电机」的
 * 10.0 AE/tick，控制器 2.0 + 驱动器 1.0 + 终端 1.0 = 4.0，留有余量。
 *
 * <p><b>为何要按档位覆写而不是留 AE2 的 8000</b>：那会让每个控制器都变成
 * 8000 AE 的大电池，四档的储电量差异就完全失效了，也会掩盖网络供电不足的问题
 * （大缓存能让网络长时间「看起来有电」，玩家难以察觉发电跟不上）。
 *
 * <p>对本模组以外的控制器（含 AE2 原版）不做任何改动 —— 判定一律走
 * {@link PrimitiveControllerChannelSupport#tierOf(BlockState)}（方块实例身份比对）。
 */
@Mixin(ControllerBlockEntity.class)
public abstract class PrimitiveControllerPowerMixin {

    @Inject(method = "<init>", at = @At("TAIL"))
    private void entropytech$applyControllerPowerProfile(BlockEntityType<?> type, BlockPos pos, BlockState state,
            CallbackInfo ci) {
        // 直接用构造参数 state 判定，不读实例字段 —— 避免依赖父类字段的初始化顺序。
        ControllerTier tier = PrimitiveControllerChannelSupport.tierOf(state);
        if (tier == null) {
            return;
        }
        ControllerBlockEntity self = (ControllerBlockEntity) (Object) this;
        // 按档位设置内部缓存上限与是否作为公共电池。
        self.setInternalMaxPower(tier.internalMaxPower());
        self.setInternalPublicPowerStorage(tier.publicPowerStorage());
        // 闲置耗电：个位数，给发电机留余量。
        self.getMainNode().setIdlePowerUsage(2.0D);
    }
}
