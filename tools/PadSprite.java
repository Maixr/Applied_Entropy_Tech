import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

public class PadSprite {
    public static void main(String[] a) throws Exception {
        BufferedImage src = ImageIO.read(new File(a[0]));
        BufferedImage out = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < Math.min(src.getHeight(), 256); y++)
            for (int x = 0; x < Math.min(src.getWidth(), 256); x++)
                out.setRGB(x, y, src.getRGB(x, y));
        ImageIO.write(out, "png", new File(a[1]));
        System.out.println("padded to 256");
    }
}
