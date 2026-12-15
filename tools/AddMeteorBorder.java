import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** 给陨孕矿贴图叠加一层边框（取自 metero_side.png 的非透明像素）。 */
public class AddMeteorBorder {
    public static void main(String[] a) throws Exception {
        BufferedImage border = ImageIO.read(new File(a[0]));
        File dir = new File(a[1]);
        File[] files = dir.listFiles((d, n) -> n.startsWith("meteor_") && n.endsWith(".png"));
        if (files == null) { System.out.println("no files"); return; }
        int count = 0;
        for (File f : files) {
            BufferedImage img = ImageIO.read(f);
            int w = Math.min(img.getWidth(), border.getWidth());
            int h = Math.min(img.getHeight(), border.getHeight());
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++) {
                    int b = border.getRGB(x, y);
                    int ba = (b >>> 24) & 0xFF;
                    if (ba == 0) continue;
                    if (ba == 255) { img.setRGB(x, y, b); continue; }
                    int base = img.getRGB(x, y);
                    int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
                    int sr = (base >> 16) & 0xFF, sg = (base >> 8) & 0xFF, sb = base & 0xFF;
                    int sa = (base >>> 24) & 0xFF;
                    double t = ba / 255.0;
                    int r = (int) Math.round(br * t + sr * (1 - t));
                    int g = (int) Math.round(bg * t + sg * (1 - t));
                    int bl = (int) Math.round(bb * t + sb * (1 - t));
                    int al = Math.max(sa, ba);
                    img.setRGB(x, y, (al << 24) | (r << 16) | (g << 8) | bl);
                }
            ImageIO.write(img, "png", f);
            count++;
        }
        System.out.println("bordered " + count + " textures");
    }
}
