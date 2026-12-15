import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

public class AlphaBounds {
    public static void main(String[] a) throws Exception {
        BufferedImage img = ImageIO.read(new File(a[0]));
        int w = img.getWidth(), h = img.getHeight();
        // 找出所有不透明像素的行分布，输出连续区间
        boolean[] rowHas = new boolean[h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if ((img.getRGB(x, y) >>> 24) > 8) { rowHas[y] = true; break; }
            }
        }
        int start = -1;
        for (int y = 0; y < h; y++) {
            if (rowHas[y] && start < 0) start = y;
            if ((!rowHas[y] || y == h - 1) && start >= 0) {
                int end = rowHas[y] ? y : y - 1;
                int minx = w, maxx = -1;
                for (int yy = start; yy <= end; yy++) {
                    for (int x = 0; x < w; x++) {
                        if ((img.getRGB(x, yy) >>> 24) > 8) { minx = Math.min(minx, x); maxx = Math.max(maxx, x); }
                    }
                }
                System.out.println("block y=" + start + ".." + end + " h=" + (end - start + 1)
                        + "  x=" + minx + ".." + maxx + " w=" + (maxx - minx + 1));
                start = -1;
            }
        }
        System.out.println("size=" + w + "x" + h);
    }
}
