package com.maixr.entropytech.content.machine;

import appeng.api.inventories.InternalInventory;
import appeng.menu.AEBaseMenu;
import appeng.menu.SlotSemantics;
import appeng.menu.implementations.MenuTypeBuilder;
import appeng.menu.slot.RestrictedInputSlot;

import com.maixr.entropytech.EntropyTech;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;

/**
 * 磁盘驱动器的容器菜单 —— <b>槽位数由方块实体决定</b>（2/4/6/8）。
 *
 * <p>为了让「元件槽水平居中」，四个档次各自拥有独立的 {@link MenuType}
 * （界面样式按 MenuType 查找，槽位坐标在样式里写死；而 Slot.x/y 是 final
 * 字段、运行期改不了，所以只能按槽数拆类型、各配一份样式）。
 */
public class PrimitiveDriveMenu extends AEBaseMenu {

    public static final MenuType<PrimitiveDriveMenu> TYPE_2 = build(2);
    public static final MenuType<PrimitiveDriveMenu> TYPE_4 = build(4);
    public static final MenuType<PrimitiveDriveMenu> TYPE_6 = build(6);
    public static final MenuType<PrimitiveDriveMenu> TYPE_8 = build(8);

    /** 兼容旧引用（2 格）。 */
    public static final MenuType<PrimitiveDriveMenu> TYPE = TYPE_2;

    private static MenuType<PrimitiveDriveMenu> build(int cells) {
        MenuType<PrimitiveDriveMenu>[] holder = new MenuType[1];
        MenuType<PrimitiveDriveMenu> type = MenuTypeBuilder
                .<PrimitiveDriveMenu, PrimitiveDriveBlockEntity>create(
                        (id, inv, drive) -> new PrimitiveDriveMenu(holder[0], id, inv, drive),
                        PrimitiveDriveBlockEntity.class)
                .buildUnregistered(EntropyTech.id("primitive_drive_" + cells));
        holder[0] = type;
        return type;
    }

    /** 按元件槽数量取菜单类型。 */
    public static MenuType<PrimitiveDriveMenu> typeFor(int cells) {
        return switch (Math.max(2, Math.min(8, cells))) {
            case 4 -> TYPE_4;
            case 6 -> TYPE_6;
            case 8 -> TYPE_8;
            default -> TYPE_2;
        };
    }

    public PrimitiveDriveMenu(MenuType<PrimitiveDriveMenu> type, int id, Inventory playerInventory,
            PrimitiveDriveBlockEntity drive) {
        super(type, id, playerInventory, drive);

        InternalInventory cells = drive.getInternalInventory();
        int count = drive.getCellCount();
        for (int i = 0; i < count; i++) {
            this.addSlot(new RestrictedInputSlot(RestrictedInputSlot.PlacableItemType.STORAGE_CELLS, cells, i),
                    SlotSemantics.STORAGE_CELL);
        }

        this.createPlayerInventorySlots(playerInventory);
    }
}
