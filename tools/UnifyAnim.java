import java.awt.image.BufferedImage;
import java.io.File;
import java.io.PrintWriter;
import javax.imageio.ImageIO;

/** 统一动画：从源图取第一帧(16x16)，生成 32 帧「原色→完全对比色→原色」。
 *  frametime 2 → 周期 64 tick，所有物品完全同步。 */
public class UnifyAnim {
    public static void main(String[] a) throws Exception {
        BufferedImage src = ImageIO.read(new File(a[0]));
        int T = 16, F = 32;
        BufferedImage base = new BufferedImage(T, T, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < T && y < src.getHeight(); y++)
            for (int x = 0; x < T && x < src.getWidth(); x++)
                base.setRGB(x, y, src.getRGB(x, y));

        BufferedImage out = new BufferedImage(T, T * F, BufferedImage.TYPE_INT_ARGB);
        int half = F / 2;
        for (int f = 0; f < F; f++) {
            double t = f <= half ? (double) f / half : (double) (F - f) / half;
            for (int y = 0; y < T; y++)
                for (int x = 0; x < T; x++) {
                    int argb = base.getRGB(x, y);
                    int al = (argb >>> 24) & 0xFF;
                    int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
                    int nr = (int) Math.round(r + ((255 - r) - r) * t);
                    int ng = (int) Math.round(g + ((255 - g) - g) * t);
                    int nb = (int) Math.round(b + ((255 - b) - b) * t);
                    out.setRGB(x, y + f * T, (al << 24) | (nr << 16) | (ng << 8) | nb);
                }
        }
        ImageIO.write(out, "png", new File(a[1]));
        try (PrintWriter pw = new PrintWriter(a[2])) {
            pw.println("{\n  \"animation\": {\n    \"frametime\": 2,\n    \"interpolate\": true,\n    \"frames\": ["
                + java.util.stream.IntStream.range(0, F).mapToObj(Integer::toString)
                    .collect(java.util.stream.Collectors.joining(", ")) + "]\n  }\n}");
        }
        System.out.println("unified " + a[1]);
    }
}
