import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

public class ScanProg {
    public static void main(String[] a) throws Exception {
        BufferedImage img = ImageIO.read(new File(a[0]));
        int w = img.getWidth(), h = img.getHeight();
        System.out.println("size=" + w + "x" + h);
        int start = -1;
        for (int y = 0; y <= h; y++) {
            boolean opaque = false;
            if (y < h) {
                for (int x = 0; x < w; x++) if ((img.getRGB(x, y) >>> 24) > 8) { opaque = true; break; }
            }
            if (opaque && start < 0) start = y;
            if (!opaque && start >= 0) {
                System.out.println("block y=" + start + ".." + (y - 1) + " h=" + (y - start));
                start = -1;
            }
        }
    }
}
