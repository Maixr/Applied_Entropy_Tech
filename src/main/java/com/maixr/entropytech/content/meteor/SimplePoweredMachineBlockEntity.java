package com.maixr.entropytech.content.meteor;

import appeng.api.networking.GridFlags;
import appeng.api.networking.IGridNode;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.blockentity.grid.AENetworkedPoweredBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 只有电力缓存 + 通电贴图切换的机器（熵能催化室 / 离心降解室）。
 *
 * <p>机制后续再补，目前只负责：占频道、按缓存电量切 on/off 贴图。
 */
public class SimplePoweredMachineBlockEntity extends AENetworkedPoweredBlockEntity implements IGridTickable {

    private final long bufferSize;

    /** 仅用于满足 AEBaseInvBlockEntity 的抽象要求（这两台机器暂无物品槽）。 */
    private final appeng.util.inv.AppEngInternalInventory inv =
            new appeng.util.inv.AppEngInternalInventory(this, 1, 64);

    @Override
    public appeng.api.inventories.InternalInventory getInternalInventory() {
        return inv;
    }

    @Override
    public void saveChangedInventory(appeng.util.inv.AppEngInternalInventory inventory) {
        saveChanges();
    }

    @Override
    public boolean isClientSide() {
        return level != null && level.isClientSide();
    }

    public SimplePoweredMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        // 按方块身份决定缓存大小：离心降解室 200k FE，其余（熵能催化室）1000k FE
        this.bufferSize = state.getBlock() == com.maixr.entropytech.registry.EntropyBlocks.CENTRIFUGAL_DEGRADATION_ROOM.block()
                ? 200_000L : 1_000_000L;
        this.getMainNode()
                .setFlags(GridFlags.REQUIRE_CHANNEL)
                .setIdlePowerUsage(1.0D)
                .addService(IGridTickable.class, this);
        this.setInternalMaxPower(bufferSize);
        this.setPowerSides(java.util.EnumSet.allOf(net.minecraft.core.Direction.class));
        this.setInternalPublicPowerStorage(false);
    }

    public long getBufferSize() {
        return bufferSize;
    }

    public boolean isPoweredNow() {
        // 只要缓存电量 > 1 就视为带电
        return getAECurrentPower() > 1;
    }

    /** FE → 内部缓存。 */
    private final net.neoforged.neoforge.energy.IEnergyStorage feHandler =
            new net.neoforged.neoforge.energy.IEnergyStorage() {
                @Override
                public int receiveEnergy(int maxReceive, boolean simulate) {
                    if (maxReceive <= 0) {
                        return 0;
                    }
                    double space = getAEMaxPower() - getAECurrentPower();
                    int accepted = (int) Math.min(maxReceive, Math.max(0, space));
                    if (accepted > 0 && !simulate) {
                        setInternalCurrentPower(getAECurrentPower() + accepted);
                        setChanged();
                    }
                    return accepted;
                }

                @Override
                public int extractEnergy(int maxExtract, boolean simulate) {
                    return 0;
                }

                @Override
                public int getEnergyStored() {
                    return (int) Math.round(getAECurrentPower());
                }

                @Override
                public int getMaxEnergyStored() {
                    return (int) Math.min(Integer.MAX_VALUE, Math.round(getAEMaxPower()));
                }

                @Override
                public boolean canExtract() {
                    return false;
                }

                @Override
                public boolean canReceive() {
                    return true;
                }
            };

    public net.neoforged.neoforge.energy.IEnergyStorage getFeHandler() {
        return feHandler;
    }

    /** 通电状态收敛：以方块状态为准（缓存初值 true 会导致初次通电永不刷新）。
     *  这里不直接 setBlock —— 状态由 {@code SimplePoweredMachineBlock#updateBlockStateFromBlockEntity}
     *  在 markForUpdate 时落盘，保持既有机制不变。 */
    public void updatePoweredState() {
        if (level == null || level.isClientSide) {
            return;
        }
        var state = getBlockState();
        if (!state.hasProperty(SimplePoweredMachineBlock.POWERED)) {
            return;
        }
        if (state.getValue(SimplePoweredMachineBlock.POWERED) == isPoweredNow()) {
            return;
        }
        markForUpdate();
    }

    @Override
    public void onReady() {
        super.onReady();
        markForUpdate();
    }

    @Override
    public TickingRequest getTickingRequest(IGridNode node) {
        return new TickingRequest(5, 40, false);
    }

    @Override
    public TickRateModulation tickingRequest(IGridNode node, int ticks) {
        updatePoweredState();
        return TickRateModulation.SLOWER;
    }
}
