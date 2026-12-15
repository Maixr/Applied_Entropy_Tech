import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** 生成纯面板底图：无任何美术，避免与槽位错位。 */
public class FlatPanel {
    public static void main(String[] a) throws Exception {
        int w = 176, h = 180;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int panel = 0xFFCBCCD4;
        int edge = 0xFF373737;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                img.setRGB(x, y, (x == 0 || y == 0 || x == w - 1 || y == h - 1) ? edge : panel);
            }
        }
        ImageIO.write(img, "png", new File(a[0]));
        System.out.println("flat panel written");
    }
}
