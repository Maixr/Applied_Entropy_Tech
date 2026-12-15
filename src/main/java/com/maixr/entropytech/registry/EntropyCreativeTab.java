package com.maixr.entropytech.registry;

import java.util.HashSet;
import java.util.Set;

import com.maixr.entropytech.EntropyTech;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.pedroksl.ae2addonlib.registry.ItemRegistry;

/**
 * 创造模式标签页 —— <b>本模组自己接管排序</b>，不再用 AE2AddonLib 的自动填充。
 *
 * <h2>为什么不用自动填充</h2>
 * 自动填充的做法是「先塞 ItemRegistry 里的物品，再塞方块物品」，顺序由<b>注册先后</b>决定。
 * 而「压缩陨矿纯质 6x」为了能进熵变反应仓被做成了方块
 * （见 {@code EntropyBlocks.PURE_YUNKUANG_6X}），它的方块物品是在全部家族物品之后才注册的，
 * 于是自动填充会把它甩到标签页最后 —— 玩家看到的是 5x、7x、…、6x。
 *
 * <p>所以这里显式列一遍：家族物品按表顺序放，6x 手工插在 5x 之后；
 * 其余方块与杂项物品再按注册顺序补齐，用 Set 去重，避免同一件物品出现两次。
 *
 * <p>图标用逆熵陨。
 */
public final class EntropyCreativeTab {

    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, EntropyTech.MOD_ID);

    public static final EntropyCreativeTab INSTANCE = new EntropyCreativeTab();

    private EntropyCreativeTab() {
    }

    public void register(IEventBus modEventBus) {
        TABS.register("tab", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup." + EntropyTech.MOD_ID))
                .icon(() -> new ItemStack(EntropyItems.meteor("negentropy_yunkuang").get()))
                .displayItems((params, output) -> {
                    Set<Item> added = new HashSet<>();
                    Item pure5x = EntropyItems.meteor("pure_yunkuang_5x").get();
                    Item pure6x = EntropyBlocks.PURE_YUNKUANG_6X.item().get();

                    for (var def : EntropyItems.METEOR_ITEMS) {
                        output.accept(def.get());
                        added.add(def.get());
                        if (def.get() == pure5x && added.add(pure6x)) {
                            // 6x 的方块物品在家族之后注册，自动填充会排到末尾，这里插回原位
                            output.accept(pure6x);
                        }
                    }
                    for (var def : EntropyBlocks.getBlocks(EntropyTech.MOD_ID)) {
                        if (added.add(def.item().get())) {
                            output.accept(def.item().get());
                        }
                    }
                    for (var def : ItemRegistry.getItems(EntropyTech.MOD_ID)) {
                        if (added.add(def.get())) {
                            output.accept(def.get());
                        }
                    }
                })
                .build());
        TABS.register(modEventBus);
    }
}
