import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.PrintWriter;
import javax.imageio.ImageIO;

/** 8×8 像素量化的「S」呼吸光：alpha 18%，32 帧，interpolate 关闭。 */
public class GenS8 {
    static int[] PAL = { 0x3A6EA5, 0x4E9BD8, 0x7FD4FF, 0x4E9BD8 };

    public static void main(String[] a) throws Exception {
        int T = 8, F = 32;
        boolean[][] mask = mask();
        BufferedImage anim = new BufferedImage(T, T * F, BufferedImage.TYPE_INT_ARGB);
        for (int f = 0; f < F; f++) {
            int c = breathe((double) f / F);
            for (int y = 0; y < T; y++)
                for (int x = 0; x < T; x++)
                    if (mask[y][x]) {
                        int alpha = (int) Math.round(255 * 0.18);
                        anim.setRGB(x, y + f * T, (alpha << 24) | c);
                    }
        }
        ImageIO.write(anim, "png", new File(a[0]));
        try (PrintWriter pw = new PrintWriter(a[1])) {
            pw.println("{\n  \"animation\": {\n    \"frametime\": 2,\n    \"frames\": ["
                + java.util.stream.IntStream.range(0, F).mapToObj(Integer::toString)
                    .collect(java.util.stream.Collectors.joining(", ")) + "]\n  }\n}");
        }

        // 效果图：8×8 S 放大到方块上（最近邻，保持像素感）
        BufferedImage face = ImageIO.read(new File(a[2]));
        int S = 8, scale = 8;                       // 8px → 64px
        BufferedImage sBig = new BufferedImage(S * scale, S * scale, BufferedImage.TYPE_INT_ARGB);
        for (int f = 0; f < 1; f++) {
            int c = breathe(0.55);
            for (int y = 0; y < S; y++)
                for (int x = 0; x < S; x++)
                    if (mask[y][x])
                        for (int dy = 0; dy < scale; dy++)
                            for (int dx = 0; dx < scale; dx++)
                                sBig.setRGB(x * scale + dx, y * scale + dy,
                                        (0xB4 << 24) | c);
        }

        int W = 640, H = 480;
        BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setColor(new Color(0x1B1B22));
        g.fillRect(0, 0, W, H);
        Graphics2D gb = (Graphics2D) g.create();
        gb.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        int size = 200, ox = 220, oy = 170;
        gb.drawImage(face, ox, oy, size, size, null);
        // 比例：8px S 占方块 ~1/4 边长
        int drawSize = size / 2;
        gb.drawImage(sBig, ox + (size - drawSize) / 2, oy + (size - drawSize) / 2, drawSize, drawSize, null);
        gb.dispose();
        g.setColor(new Color(0xE8E8F0));
        g.setFont(new Font("SansSerif", Font.BOLD, 19));
        g.drawString("逆熵装配反应室 — 8×8 像素「S」呼吸光", 24, 34);
        g.setFont(new Font("SansSerif", Font.PLAIN, 13));
        g.setColor(new Color(0xAAAACC));
        g.drawString("8×8 量化 · alpha 18% · 32 帧 · 六面中心", 24, 56);
        g.dispose();
        ImageIO.write(out, "png", new File(a[3]));
        System.out.println("done 8x8");
    }

    /** 8×8 的 S 形状（手绘像素图）。 */
    static boolean[][] mask() {
        String[] rows = {
            " ###### ",
            "##    ##",
            "##      ",
            " ###### ",
            "      ##",
            "##    ##",
            " ###### ",
            "        ",
        };
        boolean[][] m = new boolean[8][8];
        for (int y = 0; y < 8; y++)
            for (int x = 0; x < 8 && x < rows[y].length(); x++)
                m[y][x] = rows[y].charAt(x) == '#';
        return m;
    }

    static int breathe(double t) {
        double pos = (t % 1.0) * (PAL.length - 1);
        int i = (int) pos, j = Math.min(i + 1, PAL.length - 1);
        return lerp(PAL[i], PAL[j], pos - i);
    }

    static int lerp(int a, int b, double t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return (((int) (ar + (br - ar) * t)) << 16) | (((int) (ag + (bg - ag) * t)) << 8)
                | ((int) (ab + (bb - ab) * t));
    }
}
