import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** 预览：底图(玩家贴图) + 机器槽框 + 箭头 + 进度条 + 熵槽。 */
public class Preview2 {
    static final int S = 4;
    static Graphics2D g;

    static void fill(int x, int y, int w, int h, int argb) {
        g.setColor(new Color(argb, true));
        g.fillRect(x * S, y * S, w * S, h * S);
    }

    static void slot(int x, int y) {
        fill(x, y, 18, 18, 0xFF878FA5);
        fill(x + 1, y + 1, 16, 16, 0xFFF2F2F2);
        fill(x + 2, y + 2, 14, 14, 0xFFADB0C4);
    }

    public static void main(String[] a) throws Exception {
        BufferedImage bg = ImageIO.read(new File(a[0]));
        BufferedImage parts = ImageIO.read(new File(a[1]));
        BufferedImage prog = ImageIO.read(new File(a[2]));
        BufferedImage liq = ImageIO.read(new File(a[3]));

        BufferedImage out = new BufferedImage(176 * S, 180 * S, BufferedImage.TYPE_INT_ARGB);
        g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        // 底图（玩家自己画的，含背包/热键栏）
        g.drawImage(bg, 0, 0, 176 * S, 180 * S, null);

        // 机器区槽位框
        slot(40, 43);
        for (int r = 0; r < 3; r++) for (int c = 0; c < 3; c++) slot(80 + c * 18, 24 + r * 18);

        // 箭头
        g.drawImage(parts, 60 * S, 46 * S, 72 * S, 56 * S, 4, 71, 16, 81, null);

        // 进度条：空条 + 覆盖
        g.drawImage(prog, 140 * S, 42 * S, 146 * S, 60 * S, 0, 54, 6, 72, null);
        int hh = 11;
        g.drawImage(prog, 140 * S, (42 + 18 - hh) * S, 146 * S, 60 * S, 0, 18 - hh, 6, 18, null);

        // 熵槽：液面 + 槽精灵
        int fillH = 30;
        int top = 20 + 59 - fillH;
        for (int d = 0; d < fillH; d += 32) {
            int seg = Math.min(32, fillH - d);
            int yy = top + fillH - d - seg;
            g.drawImage(liq, 152 * S, yy * S, (152 + 17) * S, (yy + seg) * S, 0, 32 - seg, 17, 32, null);
        }
        fill(152, top, 17, 1, 0xFFB77BE8);
        g.drawImage(parts, 150 * S, 17 * S, 171 * S, 80 * S, 0, 0, 21, 63, null);

        // 右侧 5 个升级卡槽不画（按用户要求）

        g.dispose();
        ImageIO.write(out, "png", new File(a[4]));
        System.out.println("written");
    }
}