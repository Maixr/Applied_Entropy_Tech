import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** 不透明内芯贴图：16x16 全 alpha=255，深灰带纹理与更深边框。 */
public class GenCoreOpaque {
    public static void main(String[] a) throws Exception {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++)
            for (int x = 0; x < 16; x++) {
                int c = 0xFF2E2E38;
                if ((x + y) % 7 == 0) c = 0xFF3A3A46;
                if (x == 0 || y == 0 || x == 15 || y == 15) c = 0xFF1C1C24;
                img.setRGB(x, y, c);
            }
        ImageIO.write(img, "png", new File(a[0]));
        int minA = 255;
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) minA = Math.min(minA, (img.getRGB(x,y) >>> 24) & 0xFF);
        System.out.println("core written, minAlpha=" + minA);
    }
}
