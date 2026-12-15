import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** 扫描参考 UI 的槽内芯色块，推导网格坐标。 */
public class ScanGrid {
    static boolean isInner(int rgb) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        return Math.abs(r - 0xAD) <= 6 && Math.abs(g - 0xB0) <= 6 && Math.abs(b - 0xC4) <= 6;
    }

    public static void main(String[] a) throws Exception {
        BufferedImage img = ImageIO.read(new File(a[0]));
        int w = img.getWidth(), h = img.getHeight();
        StringBuilder sb = new StringBuilder();
        sb.append("size=").append(w).append('x').append(h).append('\n');

        // 每一行有多少内芯色像素，找出行区间
        sb.append("行分布(内芯色像素数>20 的 y):\n");
        int prev = -2;
        for (int y = 0; y < h; y++) {
            int c = 0;
            for (int x = 0; x < w; x++) if (isInner(img.getRGB(x, y))) c++;
            if (c > 20) {
                if (y != prev + 1) sb.append("  --- \n");
                sb.append("  y=").append(y).append(" count=").append(c).append('\n');
                prev = y;
            }
        }
        // 取某个内芯行，输出水平连续段
        int probeY = -1;
        for (int y = 0; y < h; y++) {
            int c = 0;
            for (int x = 0; x < w; x++) if (isInner(img.getRGB(x, y))) c++;
            if (c > 20) { probeY = y; break; }
        }
        sb.append("probe row y=").append(probeY).append("\n");
        if (probeY >= 0) {
            int start = -1;
            for (int x = 0; x <= w; x++) {
                boolean in = x < w && isInner(img.getRGB(x, probeY));
                if (in && start < 0) start = x;
                if (!in && start >= 0) {
                    sb.append("  run x=").append(start).append("..").append(x - 1)
                      .append(" len=").append(x - start).append('\n');
                    start = -1;
                }
            }
        }
        System.out.print(sb);
    }
}
