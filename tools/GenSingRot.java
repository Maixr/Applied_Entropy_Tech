import java.awt.image.BufferedImage;
import java.io.File;
import java.io.PrintWriter;
import javax.imageio.ImageIO;

/** 逆奇点：保留源图 18 帧自转，同时叠加与其它物品同节奏(32 帧/frametime2)的颜色脉冲。 */
public class GenSingRot {
    public static void main(String[] a) throws Exception {
        BufferedImage src = ImageIO.read(new File(a[0]));
        int T = 16, F = 32;
        int srcFrames = Math.max(1, src.getHeight() / T);
        BufferedImage out = new BufferedImage(T, T * F, BufferedImage.TYPE_INT_ARGB);
        int half = F / 2;
        for (int f = 0; f < F; f++) {
            int sf = f % srcFrames;                       // 自转
            double t = f <= half ? (double) f / half : (double) (F - f) / half;  // 颜色脉冲
            for (int y = 0; y < T; y++)
                for (int x = 0; x < T; x++) {
                    int argb = src.getRGB(x, Math.min(src.getHeight() - 1, sf * T + y));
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
        System.out.println("rot+pulse written, srcFrames=" + srcFrames);
    }
}
