import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** 把 176x180 的美术放进 256x256 画布：AE2 的 GUI 贴图按 256 画布取样，直接给 176x180 会被放大 ~1.45 倍。 */
public class PadTo256 {
    public static void main(String[] a) throws Exception {
        BufferedImage src = ImageIO.read(new File(a[0]));
        BufferedImage out = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = out.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.dispose();
        ImageIO.write(out, "png", new File(a[1]));
        System.out.println("padded " + src.getWidth() + "x" + src.getHeight() + " -> 256x256");
    }
}
