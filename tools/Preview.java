import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

public class Preview {
    static int S = 4;
    static Graphics2D g;

    static void fillRect(int x, int y, int w, int h, int argb) {
        g.setColor(new Color(argb, true));
        g.fillRect(x * S, y * S, w * S, h * S);
    }

    static void slot(int x, int y) {
        fillRect(x, y, 18, 18, 0xFF878FA5);
        fillRect(x + 1, y + 1, 16, 16, 0xFFF2F2F2);
        fillRect(x + 2, y + 2, 14, 14, 0xFFADB0C4);
    }

    public static void main(String[] a) throws Exception {
        BufferedImage parts = ImageIO.read(new File(a[0]));
        BufferedImage prog = ImageIO.read(new File(a[1]));
        BufferedImage out = new BufferedImage((176 + 26) * S, 180 * S, BufferedImage.TYPE_INT_ARGB);
        g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        fillRect(0, 0, (176 + 26), 180, 0xFF303038);
        fillRect(0, 0, 176, 180, 0xFFCBCCD4);
        fillRect(0, 0, 176, 1, 0xFF373737);
        fillRect(0, 179, 176, 1, 0xFF373737);
        fillRect(0, 0, 1, 180, 0xFF373737);
        fillRect(175, 0, 1, 180, 0xFF373737);

        slot(40, 43);
        for (int r = 0; r < 3; r++) for (int c = 0; c < 3; c++) slot(80 + c * 18, 24 + r * 18);
        
        
        for (int i = 0; i < 5; i++) slot(176, 8 + i * 20);

        // 箭头（玩家精灵）
        g.drawImage(parts, 60 * S, 46 * S, 72 * S, 56 * S, 4, 71, 16, 81, null);

        // 空条常驻
        g.drawImage(prog, 140 * S, 42 * S, 146 * S, 60 * S, 0, 54, 6, 72, null);
        // 进度覆盖
        int hh = 9;
        g.drawImage(prog, 140 * S, (42 + 18 - hh) * S, 146 * S, 60 * S, 0, 18 - hh, 6, 18, null);
        // 旧凹槽占位（此处不再绘制）
        for (int row = 0; row < 18; row++) {
            int cy = 42 + row;
            if (row % 2 == 1) {
                fillRect(140, cy, 6, 1, 0xFF696D88);
            } else {
                fillRect(140, cy, 1, 1, 0xFF413F54);
                fillRect(141, cy, 4, 1, 0xFF4D4D67);
                fillRect(145, cy, 1, 1, 0xFF413F54);
            }
        }
        fillRect(140, 51, 6, 9, 0xFF7B4FB5);

        // 熵液：平铺贴图
        BufferedImage liq = ImageIO.read(new File(a[3]));
        for (int d = 0; d < 26; d += 32) {
            int seg = Math.min(32, 26 - d);
            int yy = 52 + 26 - d - seg;
            g.drawImage(liq, 152 * S, yy * S, (152 + 17) * S, (yy + seg) * S, 0, 32 - seg, 17, 32, null);
        }
        fillRect(152, 52, 17, 1, 0xFFB77BE8);

        // 槽精灵盖在最上层（内部透明）
        g.drawImage(parts, 150 * S, 17 * S, (150 + 21) * S, (17 + 63) * S, 0, 0, 21, 63, null);

        g.dispose();
        ImageIO.write(out, "png", new File(a[2]));
        System.out.println("written");
    }
}