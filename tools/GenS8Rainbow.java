import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.PrintWriter;
import javax.imageio.ImageIO;

/** 8×8「S」七彩呼吸光：32 帧走完一圈色相，alpha 18%。 */
public class GenS8Rainbow {
    public static void main(String[] a) throws Exception {
        int T = 8, F = 32;
        boolean[][] mask = mask();
        BufferedImage anim = new BufferedImage(T, T * F, BufferedImage.TYPE_INT_ARGB);
        for (int f = 0; f < F; f++) {
            float hue = (float) f / F;
            int c = Color.HSBtoRGB(hue, 1.0f, 1.0f);
            for (int y = 0; y < T; y++)
                for (int x = 0; x < T; x++)
                    if (mask[y][x])
                        anim.setRGB(x, y + f * T, (0xB4 << 24) | (c & 0xFFFFFF));
        }
        ImageIO.write(anim, "png", new File(a[0]));
        try (PrintWriter pw = new PrintWriter(a[1])) {
            pw.println("{\n  \"animation\": {\n    \"frametime\": 2,\n    \"frames\": ["
                + java.util.stream.IntStream.range(0, F).mapToObj(Integer::toString)
                    .collect(java.util.stream.Collectors.joining(", ")) + "]\n  }\n}");
        }

        // 效果图：8×8 S 放大，展示 4 个色相阶段
        BufferedImage face = ImageIO.read(new File(a[2]));
        int W = 700, H = 420;
        BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setColor(new Color(0x1B1B22));
        g.fillRect(0, 0, W, H);

        int size = 150, y0 = 150, gap = 20;
        int totalW = 4 * size + 3 * gap;
        int x0 = (W - totalW) / 2;
        for (int i = 0; i < 4; i++) {
            int x = x0 + i * (size + gap);
            g.drawImage(face, x, y0, size, size, null);
            float hue = i / 4.0f;
            int c = Color.HSBtoRGB(hue, 1.0f, 1.0f);
            int s = 8;
            int cell = (int) (size * 0.5 / s);      // 8×8 → 占方块一半
            int off = (size - cell * s) / 2;
            for (int yy = 0; yy < s; yy++)
                for (int xx = 0; xx < s; xx++)
                    if (mask[yy][xx]) {
                        g.setColor(new Color((c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF, 0xB4));
                        g.fillRect(x + off + xx * cell, y0 + off + yy * cell, cell, cell);
                    }
        }
        g.setColor(new Color(0xE8E8F0));
        g.setFont(new Font("SansSerif", Font.BOLD, 19));
        g.drawString("逆熵装配反应室 — 七彩「S」呼吸光（色相循环 4 个阶段示意）", 24, 44);
        g.setFont(new Font("SansSerif", Font.PLAIN, 13));
        g.setColor(new Color(0xAAAACC));
        g.drawString("8×8 量化 · alpha 18% · 32 帧走完一圈色相 · 与 ME 控制器同节奏", 24, 66);
        g.dispose();
        ImageIO.write(out, "png", new File(a[3]));
        System.out.println("rainbow done");
    }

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
}
