package com.maixr.entropytech.content.machine;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.registry.EntropyBlockEntities;
import com.maixr.entropytech.registry.EntropyBlocks;

import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * 内容模块④⑤（machines-dev）的自注册入口。
 *
 * <p><b>为什么不改 EntropyTech.registerContents</b>：那是四个内容模块共用的接线点，
 * 多方同时改它必然冲突。这里改用 NeoForge 的自动事件订阅：
 * 本类带 {@code @EventBusSubscriber(modid = ...)}，NeoForge 会按
 * {@code @SubscribeEvent} 方法的<b>参数类型</b>自动分流 ——
 * 带 {@code IModBusEvent} 的进 mod 总线，其余进游戏总线。
 * 所以类上不需要（也不该）写已被标记 forRemoval 的 {@code bus = Bus.MOD}。
 *
 * <p>方块与方块实体的注册对象（EntropyBlocks.PRIMITIVE_DRIVE 等）是
 * EntropyBlocks / EntropyBlockEntities 的静态字段，
 * 由 EntropyTech 构造时对这两个类做类初始化即完成，本类只需触碰一次做自检。
 *
 * <p>菜单类型：AE2 的 {@code MenuTypeBuilder.buildUnregistered(id)} 会建好 MenuType
 * 并把 opener 装进 {@code MenuOpener}，但<b>不会</b>塞进 AE2 自己的 InitMenuTypes 注册队列
 * （那只服务 AE2 自家菜单），所以这里借 {@link RegisterEvent} 把两者登记进
 * {@code minecraft:menu} 注册表（两端都会跑）。
 *
 * <p>客户端界面由 {@code content.machine.client.EntropyMachinesClient} 自己订阅
 * {@code RegisterMenuScreensEvent} 完成（只在物理客户端加载），本类不碰客户端类型。
 *
 * <p>配方是纯数据驱动的 JSON（{@code data/entropy_tech/recipe/}），不需要注册任何类型。
 */
@EventBusSubscriber(modid = EntropyTech.MOD_ID)
public final class EntropyMachinesContent {

    private EntropyMachinesContent() {
    }

    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        if (!event.getRegistryKey().equals(Registries.MENU)) {
            return;
        }

        // 自检：确认方块 / 方块实体已经完成静态初始化。
        java.util.Objects.requireNonNull(EntropyBlocks.PRIMITIVE_DRIVE, "primitive_drive block");
        java.util.Objects.requireNonNull(EntropyBlocks.ROUGH_DRIVE, "rough_drive block");
        java.util.Objects.requireNonNull(EntropyBlocks.FLAWED_DRIVE, "flawed_drive block");
        java.util.Objects.requireNonNull(EntropyBlocks.SIMPLE_DRIVE, "simple_drive block");
        java.util.Objects.requireNonNull(EntropyBlocks.PRIMITIVE_TERMINAL, "primitive_terminal block");
        java.util.Objects.requireNonNull(EntropyBlockEntities.PRIMITIVE_DRIVE, "primitive_drive block entity");
        java.util.Objects.requireNonNull(EntropyBlockEntities.PRIMITIVE_TERMINAL, "primitive_terminal block entity");

        event.register(Registries.MENU, EntropyTech.id("catalyst_room_poor"),
                () -> com.maixr.entropytech.content.meteor.CatalystRoomMenu.TYPE_POOR);
        event.register(Registries.MENU, EntropyTech.id("catalyst_room_rich"),
                () -> com.maixr.entropytech.content.meteor.CatalystRoomMenu.TYPE_RICH);
        event.register(Registries.MENU, EntropyTech.id("meteor_breeding_chamber"),
                () -> com.maixr.entropytech.content.meteor.MeteorBreedingChamberMenu.TYPE);
        event.register(Registries.MENU, EntropyTech.id("primitive_drive"), () -> PrimitiveDriveMenu.TYPE_2);
        event.register(Registries.MENU, EntropyTech.id("primitive_drive_4"), () -> PrimitiveDriveMenu.TYPE_4);
        event.register(Registries.MENU, EntropyTech.id("primitive_drive_6"), () -> PrimitiveDriveMenu.TYPE_6);
        event.register(Registries.MENU, EntropyTech.id("primitive_drive_8"), () -> PrimitiveDriveMenu.TYPE_8);
        event.register(Registries.MENU, EntropyTech.id("primitive_terminal"), () -> PrimitiveTerminalMenu.TYPE);
        event.register(Registries.MENU, EntropyTech.id("entropy_assembler"),
                () -> com.maixr.entropytech.content.entropy.EntropyAssemblerMenu.TYPE);
        event.register(Registries.MENU, EntropyTech.id("centrifugal_degradation_room"),
                () -> com.maixr.entropytech.content.meteor.CentrifugalDegradationRoomMenu.TYPE);

    }
}