import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** 在 JEI 底图上把水槽画成有水：裁剪区里水槽位置 (14,15) 18x56。 */
public class DrawJeiWater {
    public static void main(String[] a) throws Exception {
        BufferedImage img = ImageIO.read(new File(a[0]));
        int x = 14, y = 15, w = 18, h = 56;
        for (int j = 0; j < h; j++)
            for (int i = 0; i < w; i++) {
                int px = x + i, py = y + j;
                if (px >= img.getWidth() || py >= img.getHeight()) continue;
                int argb = img.getRGB(px, py);
                int alpha = (argb >>> 24) & 0xFF;
                // 只在水槽内部（有内容但不透明）叠加蓝色，保留边框
                if (alpha > 0 && i > 2 && i < w - 3 && j > 2 && j < h - 3) {
                    int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
                    r = (r * 30) / 100 + 40;
                    g = (g * 30) / 100 + 90;
                    b = (b * 30) / 100 + 200;
                    img.setRGB(px, py, (alpha << 24) | (Math.min(255, r) << 16) | (Math.min(255, g) << 8) | Math.min(255, b));
                }
            }
        ImageIO.write(img, "png", new File(a[1]));
        System.out.println("water drawn");
    }
}
