import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

public class MeasureShot {
    static boolean isPanel(int rgb) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        return Math.abs(r - 203) <= 4 && Math.abs(g - 204) <= 4 && Math.abs(b - 212) <= 4;
    }
    public static void main(String[] a) throws Exception {
        BufferedImage img = ImageIO.read(new File(a[0]));
        int w = img.getWidth(), h = img.getHeight();
        int minX = w, minY = h, maxX = -1, maxY = -1;
        for (int y = 0; y < h; y += 2)
            for (int x = 0; x < w; x += 2)
                if (isPanel(img.getRGB(x, y))) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
        System.out.println("shot=" + w + "x" + h);
        System.out.println("panel bbox: x=" + minX + ".." + maxX + " (" + (maxX - minX + 1) + ") y=" + minY + ".." + maxY + " (" + (maxY - minY + 1) + ")");
        System.out.println("expected at scale4: x=928..1640 (704) y=388..1104 (720)  [guiLeft232,guiTop97]");
    }
}
