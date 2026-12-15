import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** 生成单张陨孕矿贴图：陨石粉底 + 主色调制 + 边框叠加。 */
public class GenOneMeteor {
    public static void main(String[] a) throws Exception {
        BufferedImage dust = ImageIO.read(new File(a[0]));
        BufferedImage border = ImageIO.read(new File(a[1]));
        int color = Integer.parseInt(a[3], 16);
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++)
            for (int x = 0; x < 16; x++) {
                int argb = dust.getRGB(x % dust.getWidth(), y % dust.getHeight());
                int al = (argb >>> 24) & 0xFF;
                if (al < 24) { img.setRGB(x, y, 0); continue; }
                int gray = (((argb >> 16) & 0xFF) + ((argb >> 8) & 0xFF) + (argb & 0xFF)) / 3;
                int cr = (color >> 16) & 0xFF, cg = (color >> 8) & 0xFF, cb = color & 0xFF;
                int r = Math.max(0, Math.min(255, cr * gray / 200 + (gray - 128) / 4));
                int g = Math.max(0, Math.min(255, cg * gray / 200 + (gray - 128) / 4));
                int b = Math.max(0, Math.min(255, cb * gray / 200 + (gray - 128) / 4));
                img.setRGB(x, y, (al << 24) | (r << 16) | (g << 8) | b);
            }
        for (int y = 0; y < 16; y++)
            for (int x = 0; x < 16; x++) {
                int bb = border.getRGB(x, y);
                int ba = (bb >>> 24) & 0xFF;
                if (ba == 0) continue;
                if (ba == 255) { img.setRGB(x, y, bb); continue; }
                int base = img.getRGB(x, y);
                double t = ba / 255.0;
                int r = (int) Math.round(((bb >> 16) & 0xFF) * t + ((base >> 16) & 0xFF) * (1 - t));
                int g = (int) Math.round(((bb >> 8) & 0xFF) * t + ((base >> 8) & 0xFF) * (1 - t));
                int b2 = (int) Math.round((bb & 0xFF) * t + (base & 0xFF) * (1 - t));
                int al = Math.max((base >>> 24) & 0xFF, ba);
                img.setRGB(x, y, (al << 24) | (r << 16) | (g << 8) | b2);
            }
        ImageIO.write(img, "png", new File(a[2]));
        System.out.println("written " + a[2]);
    }
}
