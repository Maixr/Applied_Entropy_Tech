import java.awt.image.BufferedImage;
import java.io.File;
import java.io.PrintWriter;
import javax.imageio.ImageIO;

/** 32 帧对比色脉冲（最大混合 0.6，避免出现"纯反相单色块"帧）。 */
public class GenPulseSoft {
    public static void main(String[] a) throws Exception {
        BufferedImage src = ImageIO.read(new File(a[0]));
        int w = src.getWidth(), h = src.getHeight();
        int F = 32;
        double MAX = 0.6;
        BufferedImage out = new BufferedImage(w, h * F, BufferedImage.TYPE_INT_ARGB);
        int half = F / 2;
        for (int f = 0; f < F; f++) {
            double t = (f <= half ? (double) f / half : (double) (F - f) / half) * MAX;
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++) {
                    int argb = src.getRGB(x, y);
                    int al = (argb >>> 24) & 0xFF;
                    int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
                    int nr = (int) Math.round(r + ((255 - r) - r) * t);
                    int ng = (int) Math.round(g + ((255 - g) - g) * t);
                    int nb = (int) Math.round(b + ((255 - b) - b) * t);
                    out.setRGB(x, y + f * h, (al << 24) | (nr << 16) | (ng << 8) | nb);
                }
        }
        ImageIO.write(out, "png", new File(a[1]));
        try (PrintWriter pw = new PrintWriter(a[2])) {
            pw.println("{\n  \"animation\": {\n    \"frametime\": 2,\n    \"interpolate\": true,\n    \"frames\": ["
                + java.util.stream.IntStream.range(0, F).mapToObj(Integer::toString)
                    .collect(java.util.stream.Collectors.joining(", ")) + "]\n  }\n}");
        }
        System.out.println("soft pulse " + w + "x" + (h * F));
    }
}
