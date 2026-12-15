package com.maixr.entropytech.content.channel;

import com.maixr.entropytech.EntropyTech;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

/**
 * 本模组跨模块共享的标签键（channelpower-dev 维护）。
 *
 * <p><b>为什么不在 {@code com.maixr.entropytech.mixin} 包里</b>：Mixin 把 config 的 package
 * 及其<b>整棵子树</b>视为保留区，该区域内的类不能被包外直接引用（否则启动即
 * {@code IllegalClassLoadError}）。而本类是普通常量类、不是 mixin，一旦留在 mixin 包里就会踩这条。
 * 因此移到 {@code content/channel} 这个普通内容包，由 {@link PathingServiceMixin} 正常 import。
 *
 * <p>内容模块（controller-dev / machines-dev）只需要把自己的方块写进
 * {@code data/entropy_tech/tags/block/primitive_devices.json}，不需要 import 这个类。
 *
 * <p><b>不要把这里扩展成通用注册表</b>：只放被 mixin / 判定逻辑直接使用的标签键。
 */
public final class EntropyTags {

    /**
     * 「原始人系列方块」标签 —— 判定一个 ME 网络是否「纯原始人网络」的依据。
     *
     * <p>资源位置：{@code data/entropy_tech/tags/block/primitive_devices.json}。
     * 只要网络内所有<b>设备</b>（承载 {@code IGridNode} 的方块）都命中这个标签，
     * 该网络的频道耗电就被 {@link PathingServiceMixin} 强制为 0。
     */
    public static final TagKey<Block> PRIMITIVE_DEVICES = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(EntropyTech.MOD_ID, "primitive_devices"));

    private EntropyTags() {
    }
}
