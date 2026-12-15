import java.awt.image.BufferedImage;
import java.io.File;
import java.io.PrintWriter;
import javax.imageio.ImageIO;

/** 32 帧外圈闪光（16x16 每帧，仅第二圈不透明）。 */
public class Glow32 {
    public static void main(String[] a) throws Exception {
        int T = 16, F = 32;
        int[] ring = {0xFF101014, 0xFF2A2A32, 0xFF4A4A56, 0xFF7A7A88,
                      0xFF8E3A3A, 0xFF5A1E22, 0xFF2A2A32, 0xFF1A1A20};
        BufferedImage img = new BufferedImage(T, T * F, BufferedImage.TYPE_INT_ARGB);
        for (int f = 0; f < F; f++) {
            int col = ring[(f * ring.length / F) % ring.length];
            for (int y = 0; y < T; y++)
                for (int x = 0; x < T; x++) {
                    boolean second = (x == 1 || y == 1 || x == T - 2 || y == T - 2);
                    img.setRGB(x, y + f * T, second ? col : 0x00000000);
                }
        }
        ImageIO.write(img, "png", new File(a[0]));
        try (PrintWriter pw = new PrintWriter(a[1])) {
            pw.println("{\n  \"animation\": {\n    \"frametime\": 2,\n    \"frames\": ["
                + java.util.stream.IntStream.range(0, F).mapToObj(Integer::toString).collect(java.util.stream.Collectors.joining(", "))
                + "]\n  }\n}");
        }
        System.out.println("glow 32 frames written");
    }
}
