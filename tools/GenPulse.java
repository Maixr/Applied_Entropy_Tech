import java.awt.image.BufferedImage;
import java.io.File;
import java.io.PrintWriter;
import javax.imageio.ImageIO;

/** 生成「每个像素缓慢过渡到对比色再回来」的动画贴图。 */
public class GenPulse {
    public static void main(String[] a) throws Exception {
        String src = a[0];
        String dst = a[1];
        String mcmeta = a[2];
        int frames = Integer.parseInt(a[3]);
        int frametime = Integer.parseInt(a[4]);

        BufferedImage img = ImageIO.read(new File(src));
        int w = img.getWidth(), h = img.getHeight();
        BufferedImage out = new BufferedImage(w, h * frames, BufferedImage.TYPE_INT_ARGB);

        for (int f = 0; f < frames; f++) {
            // 三角波：0 -> 1 -> 0
            double t;
            int half = frames / 2;
            if (f <= half) t = (double) f / half;
            else t = (double) (frames - f) / half;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int argb = img.getRGB(x, y);
                    int alpha = (argb >>> 24) & 0xFF;
                    int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
                    // 对比色 = RGB 反相
                    int cr = 255 - r, cg = 255 - g, cb = 255 - b;
                    int nr = (int) Math.round(r + (cr - r) * t);
                    int ng = (int) Math.round(g + (cg - g) * t);
                    int nb = (int) Math.round(b + (cb - b) * t);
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
            for (int i = 0; i < frames; i++) {
                if (i > 0) pw.print(", ");
                pw.print(i);
            }
            pw.println("]");
            pw.println("  }");
            pw.println("}");
        }
        System.out.println("wrote " + dst + " (" + w + "x" + (h * frames) + ", " + frames + " frames)");
    }
}
