import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** 外圈闪光：8 帧，每帧 16x16，仅第二圈像素不透明。 */
public class GenGlow {
    public static void main(String[] a) throws Exception {
        int T = 16, F = 8;
        int[] ring = {0xFF101014, 0xFF2A2A32, 0xFF4A4A56, 0xFF7A7A88,
                      0xFF8E3A3A, 0xFF5A1E22, 0xFF2A2A32, 0xFF1A1A20};
        BufferedImage img = new BufferedImage(T, T * F, BufferedImage.TYPE_INT_ARGB);
        for (int f = 0; f < F; f++) {
            for (int y = 0; y < T; y++) {
                for (int x = 0; x < T; x++) {
                    boolean second = (x == 1 || y == 1 || x == T - 2 || y == T - 2);
                    img.setRGB(x, y + f * T, second ? ring[f] : 0x00000000);
                }
            }
        }
        ImageIO.write(img, "png", new File(a[0]));
        System.out.println("glow written 16x128");
    }
}
