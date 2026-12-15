package com.maixr.entropytech.content.meteor;

import appeng.menu.SlotSemantics;
import appeng.menu.guisync.GuiSync;
import appeng.menu.implementations.MenuTypeBuilder;
import appeng.menu.implementations.UpgradeableMenu;
import appeng.menu.interfaces.IProgressProvider;

import com.maixr.entropytech.EntropyTech;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;

/** 贫陨 / 富陨催化室菜单（两档共用：升级卡槽数量由方块实体决定）。 */
public class CatalystRoomMenu extends UpgradeableMenu<CatalystRoomBlockEntity>
        implements net.pedroksl.ae2addonlib.api.IFluidTankHandler, IProgressProvider {

    @GuiSync(120)
    public int progress;
    @GuiSync(121)
    public int progressMax = 1;
    @GuiSync(122)
    public int water;
    @GuiSync(123)
    public int waterMax = 1;

    // ---- IFluidTankHandler（照 AdvancedAE 反应仓）----
    @Override
    public net.minecraft.server.level.ServerPlayer getServerPlayer() {
        return isClientSide() ? null : (net.minecraft.server.level.ServerPlayer) getPlayer();
    }

    @Override
    public net.minecraft.world.item.ItemStack getCarriedItem() {
        return getCarried();
    }

    @Override
    public void setCarriedItem(net.minecraft.world.item.ItemStack stack) {
        setCarried(stack);
    }

    /** 供界面在同步到达前就能算出流体槽容量（Q5=A）。 */
    public int getFluidCapacityForType() {
        return getType() == TYPE_RICH ? CatalystTier.RICH.fluidCapacity : CatalystTier.POOR.fluidCapacity;
    }

    @Override
    public appeng.helpers.externalstorage.GenericStackInv getTank() {
        return getBe().getTank();
    }

    @Override
    public boolean canExtractFromTank(int index) {
        return true;
    }

    @Override
    public boolean canInsertInto(int index) {
        return true;
    }

    @Override
    public void standardDetectAndSendChanges() {
        if (isServerSide()) {
            // 0.18.0 防御：这一段每 tick 跑一次，且要解析 BE 的流体槽并往客户端发包。
            // 任何一个 NPE（BE 刚被拆除、tank 还没就绪）都会顺着 broadcastChanges 冒到
            // ServerGamePacketListener，玩家直接掉线且没有崩溃报告。整段包住，坏一 tick 无所谓。
            try {
                var stack = getBe().getTank().getStack(0);
                net.neoforged.neoforge.fluids.FluidStack fluidStack =
                        net.neoforged.neoforge.fluids.FluidStack.EMPTY;
                if (stack != null && stack.what() instanceof appeng.api.stacks.AEFluidKey key) {
                    fluidStack = key.toStack((int) stack.amount());
                }
                sendPacketToClient(new net.pedroksl.ae2addonlib.network.clientPacket.FluidTankStackUpdatePacket(
                        0, fluidStack));
            } catch (Exception e) {
                com.maixr.entropytech.EntropyTech.LOGGER.warn("催化室流体同步失败（已忽略本 tick）", e);
            }
        }
        super.standardDetectAndSendChanges();
    }

    public static final MenuType<CatalystRoomMenu> TYPE_POOR = build("catalyst_room_poor");
    public static final MenuType<CatalystRoomMenu> TYPE_RICH = build("catalyst_room_rich");

    private static MenuType<CatalystRoomMenu> build(String id) {
        MenuType<CatalystRoomMenu>[] holder = new MenuType[1];
        MenuType<CatalystRoomMenu> type = MenuTypeBuilder
                .<CatalystRoomMenu, CatalystRoomBlockEntity>create(
                        (menuId, inv, host) -> new CatalystRoomMenu(holder[0], menuId, inv, host),
                        CatalystRoomBlockEntity.class)
                .buildUnregistered(EntropyTech.id(id));
        holder[0] = type;
        return type;
    }

    /** 兼容旧引用。 */
    public static final MenuType<CatalystRoomMenu> TYPE = TYPE_POOR;

    public static final String ACTION_OUTPUT_SIDES = "output_sides";

    public CatalystRoomMenu(MenuType<CatalystRoomMenu> type, int id, Inventory playerInventory,
            CatalystRoomBlockEntity host) {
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

    public CatalystRoomBlockEntity getBe() {
        return (CatalystRoomBlockEntity) getHost();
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
            // 0.18.0 防御：界面数据同步每 tick 一次，异常一律吞掉（详见 standardDetectAndSendChanges）
            try {
                var be = getBe();
                progress = be.getProgress();
                progressMax = Math.max(1, be.getMaxProgress());
                water = (int) be.getFluidAmount();
                waterMax = Math.max(1, be.getFluidCapacity());
            } catch (Exception e) {
                com.maixr.entropytech.EntropyTech.LOGGER.warn("催化室界面数据同步失败（已忽略本 tick）", e);
            }
        }
        super.broadcastChanges();
    }

    @Override
    protected void setupInventorySlots() {
        var inv = getBe().getInventory().toContainer();
        this.addSlot(new Slot(inv, 0, 47, 44));    // 活性陨
        this.addSlot(new Slot(inv, 1, 70, 66));    // 期望槽（下移 20px）
        int[] xs = { 97, 115, 133, 151 };
        int[] ys = { 18, 36, 54, 72 };
        int idx = 2;
        for (int y : ys) {
            for (int x : xs) {
                this.addSlot(new Slot(inv, idx++, x, y));   // 16 格输出
            }
        }
    }
}
