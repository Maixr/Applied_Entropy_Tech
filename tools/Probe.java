import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

public class Probe {
    public static void main(String[] a) throws Exception {
        BufferedImage img = ImageIO.read(new File(a[0]));
        System.out.println("size=" + img.getWidth() + "x" + img.getHeight() + " type=" + img.getType());
        int[][] pts = {{0,0},{1,1},{10,0},{10,30},{20,30},{10,62},{6,75},{10,75}};
        for (int[] p : pts) {
            int rgb = img.getRGB(p[0], p[1]);
            System.out.printf("(%d,%d) argb=%08X%n", p[0], p[1], rgb);
        }
        int opaque = 0;
        for (int y = 0; y < 63; y++) for (int x = 0; x < 21; x++) if ((img.getRGB(x,y) >>> 24) > 8) opaque++;
        System.out.println("tank region opaque px = " + opaque + " / " + (21*63));
    }
}
