import java.awt.image.BufferedImage;
import java.io.File;
import java.io.PrintWriter;
import javax.imageio.ImageIO;

/** 给档位贴图加「左侧+底部黑框」，并生成 32 帧对比色脉冲动画。 */
public class MakeTier {
    public static void main(String[] a) throws Exception {
        String src = a[0], base = a[1], dst = a[2], mcmeta = a[3];
        int frames = 32, frametime = 2;

        BufferedImage img = ImageIO.read(new File(src));
        int w = img.getWidth(), h = img.getHeight();

        // 不透明包围盒
        int minX = w, minY = h, maxX = -1, maxY = -1;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                if (((img.getRGB(x, y) >>> 24) & 0xFF) > 8) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
        if (maxX < 0) { System.out.println("empty: " + src); return; }

        // 左缘 + 底缘画黑框（只在不透明像素上画，避免外扩）
        for (int y = minY; y <= maxY; y++) {
            int rgb = img.getRGB(minX, y);
            if (((rgb >>> 24) & 0xFF) > 8) img.setRGB(minX, y, 0xFF000000);
        }
        for (int x = minX; x <= maxX; x++) {
            int rgb = img.getRGB(x, maxY);
            if (((rgb >>> 24) & 0xFF) > 8) img.setRGB(x, maxY, 0xFF000000);
        }
        ImageIO.write(img, "png", new File(base));

        // 32 帧脉冲
        BufferedImage out = new BufferedImage(w, h * frames, BufferedImage.TYPE_INT_ARGB);
        int half = frames / 2;
        for (int f = 0; f < frames; f++) {
            double t = f <= half ? (double) f / half : (double) (frames - f) / half;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int argb = img.getRGB(x, y);
                    int alpha = (argb >>> 24) & 0xFF;
                    int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
                    int nr = (int) Math.round(r + ((255 - r) - r) * t);
                    int ng = (int) Math.round(g + ((255 - g) - g) * t);
                    int nb = (int) Math.round(b + ((255 - b) - b) * t);
                    out.setRGB(x, y + f * h, (alpha << 24) | (nr << 16) | (ng << 8) | nb);
                }
            }
        }
        ImageIO.write(out, "png", new File(dst));
        try (PrintWriter pw = new PrintWriter(mcmeta)) {
            pw.println("{");
            pw.println("  \"animation\": {");
            pw.println("    \"frametime\": " + frametime + ",");
            pw.print("    \"frames\": [");
            for (int i = 0; i < frames; i++) { if (i > 0) pw.print(", "); pw.print(i); }
            pw.println("]");
            pw.println("  }");
            pw.println("}");
        }
        System.out.println("ok " + dst);
    }
}
