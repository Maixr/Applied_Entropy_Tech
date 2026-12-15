import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

public class CheckIconRects {
    public static void main(String[] a) throws Exception {
        BufferedImage s = ImageIO.read(new File(a[0]));
        int[][] rects = {{0,0},{8,0},{0,4},{8,4},{0,8}};
        for (int[] r : rects) {
            int opaque = 0, total = 0;
            int minA = 255;
            for (int y = 0; y < 4; y++)
                for (int x = 0; x < 5; x++) {
                    int argb = s.getRGB(r[0] + x, r[1] + y);
                    int al = (argb >>> 24) & 0xFF;
                    minA = Math.min(minA, al);
                    if (al > 8) opaque++;
                    total++;
                }
            System.out.println("rect(" + r[0] + "," + r[1] + ") opaque=" + opaque + "/" + total + " minAlpha=" + minA);
        }
    }
}
