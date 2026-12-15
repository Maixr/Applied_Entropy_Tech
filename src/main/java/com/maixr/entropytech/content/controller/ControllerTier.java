package com.maixr.entropytech.content.controller;

import org.jetbrains.annotations.Nullable;

/**
 * 控制器的档次 —— 决定<b>每面频道数</b>、<b>可存电量</b>与配色。
 *
 * <p>四个控制器共用<b>同一个方块实体类</b>（AE2 的 {@code ControllerBlockEntity}，
 * 这是硬性要求：{@code Grid} 以 {@code owner.getClass()} 作 multimap key 做精确类名查找，
 * 换子类会导致 0 频道）与<b>同一个方块类</b>（{@link PrimitiveControllerBlock}）。
 * 档次差异全部在构造期从方块推导，再由两个 mixin 按方块身份织入。
 *
 * <p>数值设计（用户指定）：
 * <table border="1">
 *   <caption>档次参数</caption>
 *   <tr><th>档次</th><th>每面频道</th><th>可存电量 (AE)</th><th>配色</th></tr>
 *   <tr><td>原始</td><td>2</td><td>150</td><td>青铜（既有）</td></tr>
 *   <tr><td>粗糙</td><td>4</td><td>500</td><td>黄绿 + 古铜</td></tr>
 *   <tr><td>缺陷</td><td>8</td><td>2000</td><td>深绿 + 古铜</td></tr>
 *   <tr><td>简易</td><td>16</td><td>4000</td><td>靛蓝 + 古铜</td></tr>
 * </table>
 */
public enum ControllerTier {

    /** 原始控制器：2 频道/面、可存 150 AE。 */
    PRIMITIVE("primitive_controller", 2, 150.0D, "primitive_controller"),

    /** 粗糙控制器：4 频道/面、可存 500 AE。 */
    ROUGH("rough_controller", 4, 500.0D, "rough_controller"),

    /** 缺陷控制器：8 频道/面、可存 2000 AE。 */
    FLAWED("flawed_controller", 8, 2000.0D, "flawed_controller"),

    /** 简易控制器：16 频道/面、可存 4000 AE。 */
    SIMPLE("simple_controller", 16, 4000.0D, "simple_controller");

    private final String id;
    private final int channelsPerFace;
    private final double internalMaxPower;
    private final String textureDir;

    ControllerTier(String id, int channelsPerFace, double internalMaxPower, String textureDir) {
        this.id = id;
        this.channelsPerFace = channelsPerFace;
        this.internalMaxPower = internalMaxPower;
        this.textureDir = textureDir;
    }

    /** 方块 / 方块实体注册 id。 */
    public String id() {
        return this.id;
    }

    /** 每个面（每条连接）可承载的频道数。 */
    public int channelsPerFace() {
        return this.channelsPerFace;
    }

    /**
     * 控制器内部可储存的最大电量（AE）。
     *
     * <p>四档依次为 150 / 500 / 2000 / 4000 AE（原始档由用户指定改为 150）。
     * 注意这只是<b>控制器自身的缓冲</b>：AE2 的 {@code ControllerBlockEntity} 默认
     * {@code setInternalMaxPower(8000)}，本模组按档位覆写。
     */
    public double internalMaxPower() {
        return this.internalMaxPower;
    }

    /** 贴图目录名。 */
    public String textureDir() {
        return this.textureDir;
    }

    /**
     * 是否对外表现为公共电力缓存。
     *
     * <p>判据是「能不能存电」（{@code internalMaxPower > 0}）而不是「是不是原始档」。
     * 原始档原先是 0（不存电、不作为公共电池），用户改为 150 AE 后本条自动生效，
     * 无需另行改动 —— 这正是把规则写成「按数值推导」而不是「按档次硬编码」的好处。
     */
    public boolean publicPowerStorage() {
        return this.internalMaxPower > 0.0D;
    }

    /** 按注册 id 反查档次；找不到返回 {@code null}。 */
    @Nullable
    public static ControllerTier byId(String id) {
        for (ControllerTier t : values()) {
            if (t.id.equals(id)) {
                return t;
            }
        }
        return null;
    }
}
