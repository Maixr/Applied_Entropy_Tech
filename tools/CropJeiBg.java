import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** 从 UI 底图裁出陨石繁育仓的机器区域，作为 JEI 分类背景。 */
public class CropJeiBg {
    public static void main(String[] a) throws Exception {
        BufferedImage src = ImageIO.read(new File(a[0]));
        int x = Integer.parseInt(a[2]), y = Integer.parseInt(a[3]);
        int w = Integer.parseInt(a[4]), h = Integer.parseInt(a[5]);
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int j = 0; j < h; j++)
            for (int i = 0; i < w; i++) {
                int sx = x + i, sy = y + j;
                if (sx < src.getWidth() && sy < src.getHeight()) {
                    out.setRGB(i, j, src.getRGB(sx, sy));
                }
            }
        ImageIO.write(out, "png", new File(a[1]));
        System.out.println("cropped " + w + "x" + h);
    }
}
