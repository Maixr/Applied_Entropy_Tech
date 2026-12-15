import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** JEI 底图水槽：位置 (15,16)，18x56（比上版左上各 2px）。 */
public class DrawJeiWater3 {
    public static void main(String[] a) throws Exception {
        BufferedImage img = ImageIO.read(new File(a[0]));
        int x = 15, y = 16, w = 18, h = 56;
        for (int j = 1; j < h - 1; j++)
            for (int i = 1; i < w - 1; i++) {
                int px = x + i, py = y + j;
                if (px >= img.getWidth() || py >= img.getHeight()) continue;
                int argb = img.getRGB(px, py);
                int alpha = (argb >>> 24) & 0xFF;
                if (alpha == 0) alpha = 255;
                img.setRGB(px, py, (alpha << 24) | (0x35 << 16) | (0x8C << 8) | 0xFF);
            }
        ImageIO.write(img, "png", new File(a[1]));
        System.out.println("ok");
    }
}
