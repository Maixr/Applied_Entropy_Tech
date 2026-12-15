package com.maixr.entropytech.content.machine.client;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.machine.PrimitiveDriveMenu;
import com.maixr.entropytech.content.machine.PrimitiveTerminalMenu;

import appeng.init.client.InitScreens;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/**
 * ④⑤ 的客户端界面注册（{@code value = Dist.CLIENT} —— 只在物理客户端加载，
 * 类里出现的客户端类型不会污染服务端）。
 *
 * <p>类上不写 {@code bus = Bus.MOD}：该属性在 1.21.1 已标记 forRemoval；
 * NeoForge 的自动订阅器会按 {@code @SubscribeEvent} 方法的参数类型分流，
 * {@code RegisterMenuScreensEvent} 实现 {@code IModBusEvent}，自然进 mod 总线。
 *
 * <p>样式文件直接复用 AE2 自带的 {@code /screens/drive.json} 与
 * {@code /screens/terminals/terminal.json}。之所以不自己写样式 JSON：AE2 的
 * {@code StyleManager} 会用 {@code AppEng.makeId()} 把样式资源（含 include）强制解析到
 * {@code ae2} 命名空间，附属模组的样式必须挤进 {@code assets/ae2/screens/} 才生效 ——
 * 那是 AE2 的命名空间，且不在本任务范围内。复用官方样式零污染，且布局/配色天然一致：
 * <ul>
 *   <li>驱动器：{@code STORAGE_CELL} 的槽位网格是 {@code BREAK_AFTER_2COLS}，
 *       我们只有 2 个槽，正好排成一列，与原版驱动器第一列视觉一致；</li>
 *   <li>终端：通用 ME 终端样式（搜索框、滚动条、排序按钮、升级面板位置齐全）。</li>
 * </ul>
 */
@EventBusSubscriber(modid = EntropyTech.MOD_ID, value = Dist.CLIENT)
public final class EntropyMachinesClient {

    private EntropyMachinesClient() {
    }

    @SubscribeEvent
    public static void onRegisterMenuScreens(RegisterMenuScreensEvent event) {
        InitScreens.register(event, com.maixr.entropytech.content.meteor.CatalystRoomMenu.TYPE_POOR,
                com.maixr.entropytech.content.meteor.client.CatalystRoomScreen::new,
                "/screens/catalyst_room_poor.json");
        InitScreens.register(event, com.maixr.entropytech.content.meteor.CatalystRoomMenu.TYPE_RICH,
                com.maixr.entropytech.content.meteor.client.CatalystRoomScreen::new,
                "/screens/catalyst_room_rich.json");
        InitScreens.register(event, com.maixr.entropytech.content.meteor.MeteorBreedingChamberMenu.TYPE,
                com.maixr.entropytech.content.meteor.client.MeteorBreedingChamberScreen::new,
                "/screens/meteor_breeding_chamber.json");
        InitScreens.register(event, PrimitiveDriveMenu.TYPE_2, PrimitiveDriveScreen::new, "/screens/entropy_drive_2.json");
        InitScreens.register(event, PrimitiveDriveMenu.TYPE_4, PrimitiveDriveScreen::new, "/screens/entropy_drive_4.json");
        InitScreens.register(event, PrimitiveDriveMenu.TYPE_6, PrimitiveDriveScreen::new, "/screens/entropy_drive_6.json");
        InitScreens.register(event, PrimitiveDriveMenu.TYPE_8, PrimitiveDriveScreen::new, "/screens/entropy_drive_8.json");
        InitScreens.register(event, PrimitiveTerminalMenu.TYPE, PrimitiveTerminalScreen::new,
                "/screens/terminals/terminal.json");
        InitScreens.register(event, com.maixr.entropytech.content.entropy.EntropyAssemblerMenu.TYPE,
                com.maixr.entropytech.content.entropy.client.EntropyAssemblerScreen::new,
                "/screens/entropy_assembler.json");
        InitScreens.register(event, com.maixr.entropytech.content.meteor.CentrifugalDegradationRoomMenu.TYPE,
                com.maixr.entropytech.content.meteor.client.CentrifugalDegradationRoomScreen::new,
                "/screens/centrifugal_degradation_room.json");
        // 两个新终端【不注册自己的 Screen】。
        //
        // ★ 它们直接复用 AE2 的 MenuType（PatternEncodingTermMenu.TYPE /
        //   CraftingTermMenu.TYPE），而 AE2 的 InitScreens 已经为这两个类型
        //   注册了官方界面。我们再注册一次属于重复注册，会冲突。
        //
        //   复用 AE2 类型的收益不只是省事：整合包里的 ae2jeiintegration 按
        //   MenuType 注册 JEI 转移处理器，只有用官方类型才能让
        //   「从 JEI 拖配方进终端 / 编写样板」正常工作。
    }

    /**
     * 注册元件槽渲染器。
     *
     * <p>四个档次共用同一个方块实体类型，所以这里也只需注册一次 ——
     * 渲染器按 {@code getCellCount()} 决定画几个格子，与档次无关。
     *
     * <p>之所以必须有 BER：8 格 → 2⁸ 种占用组合 × 6 朝向 × 4 spin =
     * <b>6144 个 blockstate 变体</b>，用静态模型不现实。详见
     * {@link DriveSlotsRenderer} 的类文档。
     */
    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(
                com.maixr.entropytech.registry.EntropyBlockEntities.PRIMITIVE_DRIVE.get(),
                DriveSlotsRenderer::new);
    }
}