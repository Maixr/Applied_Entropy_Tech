import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

public class Transparent {
    public static void main(String[] a) throws Exception {
        BufferedImage img = new BufferedImage(176, 180, BufferedImage.TYPE_INT_ARGB);
        ImageIO.write(img, "png", new File(a[0]));
        System.out.println("transparent background written");
    }
}
