package com.maixr.entropytech.content.entropy;

import appeng.menu.SlotSemantics;
import appeng.menu.guisync.GuiSync;
import appeng.menu.implementations.MenuTypeBuilder;
import appeng.menu.implementations.UpgradeableMenu;
import appeng.menu.interfaces.IProgressProvider;
import appeng.menu.slot.AppEngSlot;

import com.maixr.entropytech.EntropyTech;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;

/**
 * 逆熵装配反应室的界面：<b>1 格输入 + 3×3 只读输出 + 标准 AE 升级面板</b>。
 *
 * <p>继承 {@link UpgradeableMenu}：升级槽位、升级面板、玩家背包全部由 AE2 基类
 * 处理（构造顺序：{@code setupInventorySlots → setupUpgrades → setupConfig →
 * createPlayerInventorySlots}），我们只负责把输入/输出槽放进
 * {@link #setupInventorySlots()}。
 */
public class EntropyAssemblerMenu extends UpgradeableMenu<EntropyAssemblerBlockEntity> implements IProgressProvider {

    public static final MenuType<EntropyAssemblerMenu> TYPE = MenuTypeBuilder
            .create(EntropyAssemblerMenu::new, EntropyAssemblerBlockEntity.class)
            .buildUnregistered(EntropyTech.id("entropy_assembler"));

    /** 当前操作进度（tick），由 AE2 自动同步到客户端。 */
    @GuiSync(100)
    public int progress;

    /** 当前操作需要的总 tick 数。 */
    @GuiSync(101)
    public int progressMax = 1;

    /** 内部熵缓存。 */
    @GuiSync(102)
    public int entropy;

    /** 熵缓存上限（随容量卡翻倍）。 */
    @GuiSync(103)
    public int entropyMax = 3600;

    /** 客户端动作：打开「输出方向」配置页。 */
    public static final String ACTION_OUTPUT_SIDES = "output_sides";

    public EntropyAssemblerMenu(int id, Inventory playerInventory, EntropyAssemblerBlockEntity host) {
        super(TYPE, id, playerInventory, host);
        registerClientAction(ACTION_OUTPUT_SIDES, () -> {
            if (getPlayer() instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                net.pedroksl.ae2addonlib.gui.OutputDirectionMenu.open(serverPlayer, getLocator(),
                        host.getAllowedOutputs());
            }
        });
    }

    @Override
    protected void setupInventorySlots() {
        EntropyAssemblerBlockEntity host = (EntropyAssemblerBlockEntity) getHost();

        // 底图已重排：单槽在左 (20,37)，3×3 九格在右 (69,26)
        this.addSlot(new AppEngSlot(host.getInput(), 0), SlotSemantics.MACHINE_INPUT);
        for (int i = 0; i < 9; i++) {
            this.addSlot(new AppEngSlot(host.getOutput(), i) {
                @Override
                public boolean mayPlace(net.minecraft.world.item.ItemStack stack) {
                    return false;
                }
            }, SlotSemantics.MACHINE_OUTPUT);
        }
    }

    @Override
    public void broadcastChanges() {
        EntropyAssemblerBlockEntity host = (EntropyAssemblerBlockEntity) getHost();
        this.progress = host.getProgress();
        this.progressMax = Math.max(1, host.ticksPerOperation());
        this.entropy = (int) Math.min(Integer.MAX_VALUE, host.getEntropyBuffer());
        this.entropyMax = (int) Math.min(Integer.MAX_VALUE, host.getCapacityLimit());
        super.broadcastChanges();
    }

    /** 界面按钮调用（sendClientAction 是 protected，包外不能直接调）。 */
    public void requestOutputSides() {
        sendClientAction(ACTION_OUTPUT_SIDES);
    }

    @Override
    public int getCurrentProgress() {
        return progress;
    }

    @Override
    public int getMaxProgress() {
        return progressMax;
    }
}