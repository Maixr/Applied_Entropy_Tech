import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** 外圈闪光示意：8 帧，颜色沿 黑→灰→暗红→灰→黑 循环。 */
public class ShimmerPreview {
    public static void main(String[] a) throws Exception {
        int N = 8, TILE = 16, SCALE = 6;
        int[] ring = {0xFF101014, 0xFF2A2A32, 0xFF4A4A56, 0xFF7A7A88, 0xFF8E3A3A, 0xFF5A1E22, 0xFF2A2A32, 0xFF1A1A20};
        BufferedImage out = new BufferedImage((TILE * N + (N - 1) * 4) * SCALE, TILE * SCALE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setColor(new Color(0xFF303038, true));
        g.fillRect(0, 0, out.getWidth(), out.getHeight());

        for (int f = 0; f < N; f++) {
            BufferedImage tile = new BufferedImage(TILE, TILE, BufferedImage.TYPE_INT_ARGB);
            int base = 0xFF2E2E38;
            for (int y = 0; y < TILE; y++) {
                for (int x = 0; x < TILE; x++) {
                    boolean second = (x == 1 || y == 1 || x == TILE - 2 || y == TILE - 2);
                    tile.setRGB(x, y, second ? ring[f] : base);
                }
            }
            int dx = f * (TILE + 4) * SCALE;
            g.drawImage(tile, dx, 0, TILE * SCALE, TILE * SCALE, null);
        }
        g.dispose();
        ImageIO.write(out, "png", new File(a[0]));
        System.out.println("shimmer preview written");
    }
}
