package com.maixr.entropytech.registry;

import appeng.api.config.AccessRestriction;
import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.config.PowerUnit;
import appeng.api.networking.IGrid;
import appeng.api.networking.energy.IAEPowerStorage;
import appeng.blockentity.powersink.IExternalPowerSink;
import appeng.helpers.ForgeEnergyAdapter;
import appeng.me.helpers.IGridConnectedBlockEntity;

import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * 把外部 <b>Forge Energy（FE）</b>直接注入 ME 网络 —— 相当于给任意机器装了「能量接受器」。
 *
 * <h2>为什么不复用 {@code AEBasePoweredBlockEntity.getEnergyStorage()}</h2>
 * 那是 AE2 给「<b>自己有内部储能</b>」的机器用的：FE 先进方块自己的缓冲，
 * 再由 AE2 的 energy 服务把它当电池取用。而本模组这些机器要的是「电直接进网络」
 * （见 {@code PrimitiveControllerPowerMixin}：内部缓存上限被压成 0），
 * 走那条路会「充不进去也放不出来」。这里改成<b>透传</b>：
 * FE 直接进 {@code EnergyService}，与 AE2 原版 {@code EnergyAcceptorBlockEntity} 同语义。
 *
 * <h2>FE 语义交给 AE2 自己实现</h2>
 * {@code receiveEnergy / getEnergyStored / canExtract ...} 全部委托给 AE2 的
 * {@link ForgeEnergyAdapter}（它需要的就是一个 {@link IExternalPowerSink}）。
 * 这样模拟/实际两态、单位换算、返回值语义都与 AE2 完全一致，不必手写。
 */
public final class FEEnergySink implements IExternalPowerSink {

    private final IGridConnectedBlockEntity host;

    /**
     * AE2 的 FE 适配器 —— 所有 {@code IEnergyStorage} 方法都委托给它。
     *
     * <p>注意：必须在构造器里赋值（不能用字段初始化引用 {@code this}，
     * 否则 {@code this} 尚未构造完就被传出，属于不安全发布）。
     */
    private final IEnergyStorage feAdapter;

    public FEEnergySink(IGridConnectedBlockEntity host) {
        this.host = host;
        this.feAdapter = new ForgeEnergyAdapter(this);
    }

    /** 供能力 provider 返回的、Mekanism 等模组看到的那一面。 */
    public IEnergyStorage asEnergyStorage() {
        return this.feAdapter;
    }

    private IGrid grid() {
        // getGrid() 在没有网络时返回 null；调用方必须处理。
        return this.host.getMainNode().getGrid();
    }

    /**
     * 网络当前还缺多少电。
     *
     * <p>没有网络（还没连上任何线缆/机器）时返回 0 —— 否则外部发电机
     * 会一直以为「这里要电」，白白把能量丢进虚空。
     */
    @Override
    public double getExternalPowerDemand(PowerUnit externalUnit, double maxPowerRequired) {
        IGrid grid = this.grid();
        if (grid == null) {
            return 0.0D;
        }
        double demandInAe = grid.getEnergyService()
                .getEnergyDemand(externalUnit.convertTo(PowerUnit.AE, maxPowerRequired));
        return PowerUnit.AE.convertTo(externalUnit, demandInAe);
    }

    @Override
    public double injectExternalPower(PowerUnit input, double amount, Actionable mode) {
        double inAe = input.convertTo(PowerUnit.AE, amount);
        return PowerUnit.AE.convertTo(input, this.funnelPowerIntoStorage(inAe, mode));
    }

    /** 把 AE 单位的电注入网络；返回<b>没被接受</b>的那部分（AE 约定）。 */
    private double funnelPowerIntoStorage(double power, Actionable mode) {
        IGrid grid = this.grid();
        if (grid == null) {
            return power;
        }
        return grid.getEnergyService().injectPower(power, mode);
    }

    // ---- IAEPowerStorage 其余部分：本适配器不是储能设备 ----

    @Override
    public double injectAEPower(double amt, Actionable mode) {
        return this.funnelPowerIntoStorage(amt, mode);
    }

    /** 不接受从网络反向取电（本适配器只进气、不出气）。 */
    @Override
    public double extractAEPower(double amt, Actionable mode, PowerMultiplier multiplier) {
        return 0.0D;
    }

    @Override
    public double getAEMaxPower() {
        IGrid grid = this.grid();
        return grid == null ? 0.0D : grid.getEnergyService().getMaxStoredPower();
    }

    @Override
    public double getAECurrentPower() {
        IGrid grid = this.grid();
        return grid == null ? 0.0D : grid.getEnergyService().getStoredPower();
    }

    /** 不把本适配器当作网络的公共电池（它只是入口）。 */
    @Override
    public boolean isAEPublicPowerStorage() {
        return false;
    }

    @Override
    public AccessRestriction getPowerFlow() {
        return AccessRestriction.READ_WRITE;
    }
}
