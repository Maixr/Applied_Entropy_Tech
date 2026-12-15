package com.maixr.entropytech.content.generator;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.registry.EntropyBlockEntities;
import com.maixr.entropytech.registry.EntropyBlocks;

import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * 俺寻思能发电机（generator-dev）的自注册入口与自检点。
 *
 * <p><b>为什么不改 {@code EntropyTech.registerContents}</b>：那是多个内容模块共用的接线点，
 * 多方同时改它必然冲突（machines-dev 的 {@link com.maixr.entropytech.content.machine.EntropyMachinesContent}
 * 也是这么绕开的）。这里改用 NeoForge 的自动事件订阅：本类带
 * {@code @EventBusSubscriber(modid = ...)}，NeoForge 按 {@code @SubscribeEvent} 方法的
 * <b>参数类型</b>分流（带 {@code IModBusEvent} 的进 mod 总线），所以类上不写
 * 已被标记 forRemoval 的 {@code bus = Bus.MOD}。
 *
 * <p>方块与方块实体本身在 {@link EntropyBlocks} / {@link EntropyBlockEntities} 的 MACHINES 区
 * 静态注册（AE2AddonLib 的注册表按 modId 唯一，不能再建第二个实例），
 * 这两个类的类初始化由 {@link EntropyTech} 的构造方法保证，本类只做一次自检。
 */
@EventBusSubscriber(modid = EntropyTech.MOD_ID)
public final class PrimitiveGeneratorContent {

    private PrimitiveGeneratorContent() {
    }

    /** 备用接线点：若将来统一走 {@code EntropyTech.registerContents}，直接调这一个方法即可。 */
    public static void register(IEventBus modEventBus) {
        selfCheck();
    }

    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        // 只在方块实体注册表那一步做一次自检，触发两个注册类的类初始化。
        if (event.getRegistryKey().equals(Registries.BLOCK_ENTITY_TYPE)) {
            selfCheck();
        }
    }

    private static void selfCheck() {
        java.util.Objects.requireNonNull(EntropyBlocks.PRIMITIVE_GENERATOR, "primitive_generator block");
        java.util.Objects.requireNonNull(EntropyBlockEntities.PRIMITIVE_GENERATOR,
                "primitive_generator block entity");
    }
}
