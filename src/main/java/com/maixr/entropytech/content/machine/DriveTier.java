package com.maixr.entropytech.content.machine;

import org.jetbrains.annotations.Nullable;

/**
 * 磁盘驱动器的档次 —— 决定元件槽位数与外观配色。
 *
 * <p><b>为什么要有这个枚举</b>：四个驱动器（原始终极 2 格 + 本轮新增的 4/6/8 格）
 * 共用<b>同一个方块实体类</b>与<b>同一个菜单类</b>，唯一的结构差异就是槽位数。
 * 把「槽位数 / 贴图目录 / 标识名」集中在这里，避免在四处 if-else 里散落魔数。
 *
 * <p><b>槽位数只能取偶数</b>：AE2 驱动器的内部是「每行 2 格、行与行之间有搁板」的
 * 五层结构（见 {@code DriveBakedModel.getSlotOrigin}：
 * {@code xOffset = (9 - col * 8) / 16}、{@code yOffset = (13 - row * 3) / 16}，
 * col 只取 0/1）。行数 = 槽位数 / 2，本模组各档次都在 1~5 行之内。
 */
public enum DriveTier {

    /** 原版原始磁盘驱动器：2 格（1 行）。 */
    PRIMITIVE("primitive_drive", 2, "primitive_drive"),

    /** 粗糙磁盘驱动器：4 格（2 行）。 */
    ROUGH("rough_drive", 4, "rough_drive"),

    /** 缺陷磁盘驱动器：6 格（3 行）。 */
    FLAWED("flawed_drive", 6, "flawed_drive"),

    /** 简易磁盘驱动器：8 格（4 行）。 */
    SIMPLE("simple_drive", 8, "simple_drive");

    /** 每行固定 2 格 —— 与 AE2 驱动器一致，不可改。 */
    public static final int COLUMNS = 2;

    /** 一个档次最多能有多少格（4 行 × 2 = 8；再往上要改内部几何）。 */
    public static final int MAX_SLOTS = 10;

    private final String id;
    private final int slots;
    private final String textureDir;

    DriveTier(String id, int slots, String textureDir) {
        this.id = id;
        this.slots = slots;
        this.textureDir = textureDir;
    }

    /** 方块 / 方块实体 / 菜单的注册 id（不带命名空间）。 */
    public String id() {
        return this.id;
    }

    /** 元件槽位数，恒为偶数。 */
    public int slots() {
        return this.slots;
    }

    /** 行数 = 槽位数 / 2。 */
    public int rows() {
        return this.slots / COLUMNS;
    }

    /** 该档次的贴图目录名（{@code assets/entropy_tech/textures/block/<dir>/}）。 */
    public String textureDir() {
        return this.textureDir;
    }

    /**
     * 按注册 id 反查档次。
     *
     * @return 找不到时返回 {@code null}（例如方块被换成了别的机器）
     */
    @Nullable
    public static DriveTier byId(String id) {
        for (DriveTier t : values()) {
            if (t.id.equals(id)) {
                return t;
            }
        }
        return null;
    }
}
