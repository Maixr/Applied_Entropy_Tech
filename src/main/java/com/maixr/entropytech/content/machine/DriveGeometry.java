package com.maixr.entropytech.content.machine;

/**
 * 驱动器<b>元件槽几何</b>的唯一真相源 —— 模型生成与渲染器都必须用这里的结果。
 *
 * <h2>为什么要抽出来</h2>
 * 槽位位置在两处被用到：
 * <ol>
 *   <li><b>静态模型</b>（{@code models/block/*.json}）里的空槽底板与搁板；</li>
 *   <li><b>方块实体渲染器</b>（{@code DriveSlotsRenderer}）里画的元件方块。</li>
 * </ol>
 * 这两处必须<b>完全一致</b>，否则元件会与凹槽错位 —— 而且错位只在运行时看得见，
 * 编译期毫无提示。（本类就是为修这个错位而引入的：模型侧做了整体居中位移，
 * 渲染器侧却直接用了 AE2 的原始坐标。）
 *
 * <h2>坐标约定</h2>
 * 方块内部空间是 {@code y = 1..15}（上下各留 1 格厚的壳）。沿用 AE2 原版驱动器
 * 的五层布局：第 0 行在 {@code y=13}，向下每行 {@code -3}，格子本身高 2。
 * AE2 原版 5 行正好铺满 1..15：
 * <pre>
 *   行号  0   1   2   3   4
 *   y    13  10   7   4   1
 * </pre>
 * 本模组各档次行数都 ≤ 5，为了让内容<b>垂直居中</b>，整块行序列会有一个整体位移
 * {@link #shift(int)}（1 行时 0、2 行时 0、3 行时 -1、4 行时 -1）——
 * 模型与渲染器都叠加同一个位移，两者才不会错位。
 */
public final class DriveGeometry {

    /** AE2 原版第 0 行的 y（模型单位，1/16 格）。 */
    public static final int FIRST_ROW_Y = 13;

    /** 行距（AE2 原版：每行 -3）。 */
    public static final int ROW_SPACING = 3;

    /** 元件/底板的高度。 */
    public static final int CELL_HEIGHT = 2;

    /** 内部空间的上下边界（含）。 */
    public static final int INNER_MIN_Y = 1;
    public static final int INNER_MAX_Y = 15;

    /**
     * 在 AE2 原始行高之上、为了让整块内容垂直居中而叠加的位移。
     *
     * <p>算法：把「第 0 行顶」到「最后一行底」这段内容居中于内部空间，
     * 结果四舍五入到整格 —— 方块像素是 1/16 的整数倍，非整数位移会让贴图出现半像素接缝。
     *
     * @param rows 行数（1..5）
     */
    public static int shift(int rows) {
        if (rows <= 0) {
            return 0;
        }
        int contentTop = rowY(0) + CELL_HEIGHT;
        int contentBottom = rowY(rows - 1);
        int contentCenter = (contentTop + contentBottom) / 2;
        int innerCenter = (INNER_MIN_Y + INNER_MAX_Y) / 2;
        return innerCenter - contentCenter;
    }

    /** 某行在<b>未加位移</b>时的 y（AE2 原始行高）。 */
    public static int rowY(int row) {
        return FIRST_ROW_Y - row * ROW_SPACING;
    }

    /** 某行在加了居中位移之后的最终 y —— 模型与渲染器都用这个值。 */
    public static int shiftedRowY(int row, int rows) {
        return rowY(row) + shift(rows);
    }

    /**
     * 元件格在方块内部坐标里的原点（即最小角）。
     *
     * <p>与 AE2 的 {@code DriveBakedModel.getSlotOrigin(row, col, out)} 等价，
     * 但<b>叠加了居中位移</b>，因此必须用这个方法而不是直接调 AE2 的那个。
     *
     * @param col 列（0 = 靠右 x=9，1 = 靠左 x=1；与 AE2 的列序一致）
     * @return {@code [x, y, z]}，模型单位
     */
    public static int[] slotOrigin(int row, int col, int rows) {
        int x = (9 - col * 8);
        int y = shiftedRowY(row, rows);
        int z = 1;
        return new int[] { x, y, z };
    }

    /** 元件格的宽度（col 0 与 col 1 都是 6）。 */
    public static final int CELL_WIDTH = 6;

    /** 元件格的深度。 */
    public static final int CELL_DEPTH = 2;

    private DriveGeometry() {
    }
}
