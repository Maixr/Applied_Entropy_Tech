package com.maixr.entropytech.content.machine;

import org.jetbrains.annotations.Nullable;

/**
 * 终端的种类 —— 决定打开哪种界面。
 *
 * <p>三种终端共用<b>同一个方块实体类</b>（{@link PrimitiveTerminalBlockEntity}）与
 * <b>同一个菜单基类体系</b>，唯一差异是「开哪个 Menu」与「是否带样板编码逻辑」。
 * 这与 {@link DriveTier} 的做法一致：把差异集中成枚举，避免复制三份几乎相同的类。
 *
 * <table border="1">
 *   <caption>三种终端</caption>
 *   <tr><th>种类</th><th>界面</th><th>对应 AE2 原版</th></tr>
 *   <tr><td>{@link #DEBUG}</td><td>MEStorageMenu（纯存储浏览）</td><td>ME 终端</td></tr>
 *   <tr><td>{@link #PATTERN}</td><td>PatternEncodingTermMenu</td><td>ME 样板编码终端</td></tr>
 *   <tr><td>{@link #CRAFTING}</td><td>CraftingTermMenu</td><td>ME 合成终端</td></tr>
 * </table>
 *
 * <p><b>三者的共同点</b>（由 {@link PrimitiveTerminalBlockEntity} 统一提供）：
 * 关闭界面时有 10% 概率爆炸、爆炸时掉出自己、需要频道与电力、贴图正面一致。
 */
public enum TerminalKind {

    /** 原始人调试终端：纯 ME 存储浏览。 */
    DEBUG("primitive_terminal", "primitive_terminal"),

    /** 缺陷·样板尝试终端：样板编码，对应 AE2 的 ME 样板编码终端。 */
    PATTERN("flawed_pattern_terminal", "flawed_pattern_terminal"),

    /** 粗糙·合成模拟终端：合成网格，对应 AE2 的 ME 合成终端。 */
    CRAFTING("rough_crafting_terminal", "rough_crafting_terminal");

    private final String id;
    private final String textureDir;

    TerminalKind(String id, String textureDir) {
        this.id = id;
        this.textureDir = textureDir;
    }

    /** 方块 / 方块实体注册 id（不带命名空间）。 */
    public String id() {
        return this.id;
    }

    /** 贴图目录名。 */
    public String textureDir() {
        return this.textureDir;
    }

    /** 是否需要 {@code PatternEncodingLogic}（只有样板终端要）。 */
    public boolean needsEncodingLogic() {
        return this == PATTERN;
    }

    /** 按注册 id 反查种类；找不到返回 {@code null}。 */
    @Nullable
    public static TerminalKind byId(String id) {
        for (TerminalKind k : values()) {
            if (k.id.equals(id)) {
                return k;
            }
        }
        return null;
    }
}
