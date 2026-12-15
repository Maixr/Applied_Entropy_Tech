import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** 把大图缩到 16x16 后再做 32 帧脉冲。 */
public class GenPulse16 {
    public static void main(String[] a) throws Exception {
        BufferedImage src = ImageIO.read(new File(a[0]));
        int T = 16, F = 32;
        BufferedImage small = new BufferedImage(T, T, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g2 = small.createGraphics();
        g2.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2.drawImage(src, 0, 0, T, T, null);
        g2.dispose();

        BufferedImage out = new BufferedImage(T, T * F, BufferedImage.TYPE_INT_ARGB);
        int half = F / 2;
        for (int f = 0; f < F; f++) {
            double t = f <= half ? (double) f / half : (double) (F - f) / half;
            for (int y = 0; y < T; y++)
                for (int x = 0; x < T; x++) {
                    int argb = small.getRGB(x, y);
                    int al = (argb >>> 24) & 0xFF;
                    int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
                    int nr = (int) Math.round(r + ((255 - r) - r) * t);
                    int ng = (int) Math.round(g + ((255 - g) - g) * t);
                    int nb = (int) Math.round(b + ((255 - b) - b) * t);
                    out.setRGB(x, y + f * T, (al << 24) | (nr << 16) | (ng << 8) | nb);
                }
        }
        ImageIO.write(out, "png", new File(a[1]));
        try (java.io.PrintWriter pw = new java.io.PrintWriter(a[2])) {
            pw.println("{\n  \"animation\": {\n    \"frametime\": 2,\n    \"frames\": ["
                + java.util.stream.IntStream.range(0, F).mapToObj(Integer::toString)
                    .collect(java.util.stream.Collectors.joining(", ")) + "]\n  }\n}");
        }
        System.out.println("16x" + (T * F) + " written");
    }
}
