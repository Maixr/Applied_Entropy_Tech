import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.PrintWriter;
import javax.imageio.ImageIO;

/** 生成「S」呼吸光贴图（32 帧）并渲染一张效果图（等轴方块预览）。 */
public class GenS {
    static int[] PALETTE = { 0x3A6EA5, 0x4E9BD8, 0x7FD4FF, 0x4E9BD8 };  // ME 控制器式蓝调呼吸

    public static void main(String[] a) throws Exception {
        int T = 16, F = 32;
        BufferedImage anim = new BufferedImage(T, T * F, BufferedImage.TYPE_INT_ARGB);
        BufferedImage glyph = sGlyph(T);

        for (int f = 0; f < F; f++) {
            double t = (double) f / F;
            int c = breathe(t);
            for (int y = 0; y < T; y++)
                for (int x = 0; x < T; x++) {
                    int m = (glyph.getRGB(x, y) >>> 24) & 0xFF;
                    int alpha = (int) Math.round(m * 0.25);          // 25% 透明度
                    anim.setRGB(x, y + f * T, (alpha << 24) | c);
                }
        }
        ImageIO.write(anim, "png", new File(a[0]));
        try (PrintWriter pw = new PrintWriter(a[1])) {
            pw.println("{\n  \"animation\": {\n    \"frametime\": 2,\n    \"interpolate\": true,\n    \"frames\": ["
                + java.util.stream.IntStream.range(0, F).mapToObj(Integer::toString)
                    .collect(java.util.stream.Collectors.joining(", ")) + "]\n  }\n}");
        }

        // ---- 效果图：等轴方块 + 正面/侧面 S 光 ----
        BufferedImage face = ImageIO.read(new File(a[2]));
        int W = 640, H = 520;
        BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setColor(new Color(0x1B1B22));
        g.fillRect(0, 0, W, H);

        int size = 220;
        BufferedImage big = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gb = big.createGraphics();
        gb.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        gb.drawImage(face, 0, 0, size, size, null);
        gb.dispose();

        // 简单等轴：正面上移 + 顶面压缩
        int ox = 180, oy = 150;
        // 正面
        g.drawImage(big, ox, oy + 40, null);
        // 顶面（压扁）
        BufferedImage top = new BufferedImage(size, size / 3, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gt = top.createGraphics();
        gt.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        gt.drawImage(big, 0, 0, size, size / 3, null);
        gt.dispose();
        g.drawImage(top, ox, oy - 33, null);
        // 右侧面（斜切）
        g.drawImage(big, ox + size, oy + 20, size / 2, size, null);

        // S 光（正面 + 顶面）
        for (int f = 0; f < 3; f++) {
            int c = breathe(f / 3.0 + 0.15);
            int alpha = 64;   // ≈25%
            BufferedImage sImg = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            Graphics2D gs = sImg.createGraphics();
            gs.setColor(new Color((c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF, alpha));
            gs.setFont(new Font("Serif", Font.BOLD, (int) (size * 0.62)));
            FontMetrics fm = gs.getFontMetrics();
            String s = "S";
            gs.drawString(s, (size - fm.stringWidth(s)) / 2, (size + fm.getAscent() - fm.getDescent()) / 2);
            gs.dispose();
            g.drawImage(sImg, ox, oy + 40, null);
        }
        g.setColor(new Color(0xE8E8F0));
        g.setFont(new Font("SansSerif", Font.BOLD, 20));
        g.drawString("逆熵装配反应室 — 六面中心「S」呼吸光（示意）", 24, 34);
        g.setFont(new Font("SansSerif", Font.PLAIN, 14));
        g.setColor(new Color(0xAAAACC));
        g.drawString("透明度 25% · 32 帧 · 呼吸周期与 ME 控制器一致", 24, 58);
        g.dispose();
        ImageIO.write(out, "png", new File(a[3]));
        System.out.println("done");
    }

    static int breathe(double t) {
        // 三角波在两个色标间插值
        double pos = (t % 1.0) * (PALETTE.length - 1);
        int i = (int) pos, j = Math.min(i + 1, PALETTE.length - 1);
        double f = pos - i;
        return lerp(PALETTE[i], PALETTE[j], f);
    }

    static int lerp(int a, int b, double t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return (((int) (ar + (br - ar) * t)) << 16) | (((int) (ag + (bg - ag) * t)) << 8)
                | ((int) (ab + (bb - ab) * t));
    }

    static BufferedImage sGlyph(int T) {
        BufferedImage img = new BufferedImage(T, T, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(Color.WHITE);
        g.setFont(new Font("Serif", Font.BOLD, 14));
        FontMetrics fm = g.getFontMetrics();
        g.drawString("S", (T - fm.stringWidth("S")) / 2, (T + fm.getAscent() - fm.getDescent()) / 2);
        g.dispose();
        return img;
    }
}
