import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

public class AnalyzeRef {
    public static void main(String[] a) throws Exception {
        BufferedImage img = ImageIO.read(new File(a[0]));
        int w = img.getWidth(), h = img.getHeight();
        System.out.println("size=" + w + "x" + h);
        // 找「亮色边框」像素的列/行分布（AE 槽边框 ~242）
        boolean[] colHas = new boolean[w];
        boolean[] rowHas = new boolean[h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int rgb = img.getRGB(x, y);
                int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
                if (r > 230 && g > 230 && b > 230) { colHas[x] = true; rowHas[y] = true; }
            }
        }
        StringBuilder cols = new StringBuilder(), rows = new StringBuilder();
        for (int x = 0; x < w; x++) if (colHas[x]) cols.append(x).append(' ');
        for (int y = 0; y < h; y++) if (rowHas[y]) rows.append(y).append(' ');
        System.out.println("白色边框列: " + cols);
        System.out.println("白色边框行: " + rows);
    }
}
