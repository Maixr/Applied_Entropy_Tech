import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** 让 JEI 底图的水槽看起来是满水：填充水槽内部 (18,19)-(34,73)。 */
public class DrawJeiWater2 {
    public static void main(String[] a) throws Exception {
        BufferedImage img = ImageIO.read(new File(a[0]));
        // 裁剪原点(8,8)，水槽在图里 (25,26) 18x56 → 裁剪图内 (17,18)
        int x = 17, y = 18, w = 18, h = 56;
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
        System.out.println("water filled");
    }
}
