import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** 内芯：仿 AE2 机器「深色玻璃面板」质感——不是纯黑，带对角高光与边缘压暗。 */
public class GenCoreGlass {
    public static void main(String[] a) throws Exception {
        int T = 16;
        BufferedImage img = new BufferedImage(T, T, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < T; y++) {
            for (int x = 0; x < T; x++) {
                // 基础深蓝灰
                int r = 0x2C, g = 0x2C, b = 0x3E;
                // 对角高光（(x+y) 越大越亮一点点）
                int d = (x + y);
                if (d > 14 && d < 26) { r += 10; g += 10; b += 14; }
                if (d >= 26) { r += 4; g += 4; b += 6; }
                // 边缘压暗（模拟玻璃面板的内凹）
                int edge = Math.min(Math.min(x, y), Math.min(T - 1 - x, T - 1 - y));
                if (edge == 0) { r -= 10; g -= 10; b -= 12; }
                else if (edge == 1) { r += 6; g += 6; b += 8; }
                r = Math.max(0, Math.min(255, r));
                g = Math.max(0, Math.min(255, g));
                b = Math.max(0, Math.min(255, b));
                img.setRGB(x, y, 0xFF000000 | (r << 16) | (g << 8) | b);
            }
        }
        ImageIO.write(img, "png", new File(a[0]));
        int minA = 255;
        for (int y = 0; y < T; y++) for (int x = 0; x < T; x++) minA = Math.min(minA, (img.getRGB(x,y) >>> 24) & 0xFF);
        System.out.println("glass core written, minAlpha=" + minA);
    }
}
