import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

public class Rows {
    public static void main(String[] a) throws Exception {
        BufferedImage img = ImageIO.read(new File(a[0]));
        int w = img.getWidth(), h = img.getHeight();
        // 在 x=250..760 范围内找白色(>=235)像素数较多的行
        StringBuilder sb = new StringBuilder();
        for (int y = 0; y < h; y++) {
            int c = 0;
            for (int x = 250; x < 760; x++) {
                int rgb = img.getRGB(x, y);
                int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
                if (r >= 235 && g >= 235 && b >= 235) c++;
            }
            if (c > 200) sb.append(y).append(' ');
        }
        System.out.println("白色横线行: " + sb);
    }
}
