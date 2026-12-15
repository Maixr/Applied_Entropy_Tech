import java.awt.image.BufferedImage;
import java.io.File;
import java.io.PrintWriter;
import javax.imageio.ImageIO;

/**
 * 保留奇点原生的 18 帧旋转动画，并在其上叠加「原色 ↔ 对比色」的慢速脉冲。
 * 输出 36 帧 = 2 个原生循环；第 1 个循环 t:0→1，第 2 个循环 t:1→0。
 */
public class GenSing2 {
    public static void main(String[] a) throws Exception {
        BufferedImage src = ImageIO.read(new File(a[0]));
        int T = 16;
        int srcFrames = src.getHeight() / T;      // 18
        int outFrames = srcFrames * 2;            // 36

        BufferedImage out = new BufferedImage(T, T * outFrames, BufferedImage.TYPE_INT_ARGB);
        for (int f = 0; f < outFrames; f++) {
            int sf = f % srcFrames;
            double t = f < srcFrames
                    ? (double) f / (srcFrames - 1)
                    : (double) (outFrames - 1 - f) / (srcFrames - 1);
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
            pw.println("{\n  \"animation\": {\n    \"frametime\": 3,\n    \"frames\": ["
                + java.util.stream.IntStream.range(0, outFrames).mapToObj(Integer::toString)
                    .collect(java.util.stream.Collectors.joining(", ")) + "]\n  }\n}");
        }
        System.out.println("srcFrames=" + srcFrames + " outFrames=" + outFrames);
    }
}
