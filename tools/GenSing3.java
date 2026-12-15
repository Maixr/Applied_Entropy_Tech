import java.awt.image.BufferedImage;
import java.io.File;
import java.io.PrintWriter;
import javax.imageio.ImageIO;

/** 奇点：保留原生 18 帧旋转；颜色脉冲在 18 帧内完成 2 个来回（更快、不突兀）。 */
public class GenSing3 {
    public static void main(String[] a) throws Exception {
        BufferedImage src = ImageIO.read(new File(a[0]));
        int T = 16;
        int srcFrames = src.getHeight() / T;
        int outFrames = srcFrames * 2;          // 36
        int pulseLen = 9;                        // 每 9 帧一个来回 → 36 帧内 4 个来回

        BufferedImage out = new BufferedImage(T, T * outFrames, BufferedImage.TYPE_INT_ARGB);
        for (int f = 0; f < outFrames; f++) {
            int sf = f % srcFrames;
            int pos = f % (pulseLen * 2);
            double t = pos <= pulseLen ? (double) pos / pulseLen
                                       : (double) (pulseLen * 2 - pos) / pulseLen;
            for (int y = 0; y < T; y++) {
                for (int x = 0; x < T; x++) {
                    int argb = src.getRGB(x, sf * T + y);
                    int al = (argb >>> 24) & 0xFF;
                    int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
                    int nr = (int) Math.round(r + ((255 - r) - r) * t);
                    int ng = (int) Math.round(g + ((255 - g) - g) * t);
                    int nb = (int) Math.round(b + ((255 - b) - b) * t);
                    out.setRGB(x, y + f * T, (al << 24) | (nr << 16) | (ng << 8) | nb);
                }
            }
        }
        ImageIO.write(out, "png", new File(a[1]));
        try (PrintWriter pw = new PrintWriter(a[2])) {
            pw.println("{\n  \"animation\": {\n    \"frametime\": 2,\n    \"interpolate\": true,\n    \"frames\": ["
                + java.util.stream.IntStream.range(0, outFrames).mapToObj(Integer::toString)
                    .collect(java.util.stream.Collectors.joining(", ")) + "]\n  }\n}");
        }
        System.out.println("written " + outFrames + " frames, pulse every " + (pulseLen * 2) + " frames");
    }
}
