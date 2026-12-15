import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** 4 帧可平铺熵液贴图（17x32 每帧，纵向排列 17x128），帧间图案缓慢流动。 */
public class GenEntropyAnim {
    public static void main(String[] a) throws Exception {
        int W = 17, H = 32, F = 4;
        int[] dark  = {0x2A0B3E, 0x350F4E, 0x41145E, 0x4C1A6B};
        int[] light = {0x5E2480, 0x6E2E96, 0x7E3AAC};
        BufferedImage img = new BufferedImage(W, H * F, BufferedImage.TYPE_INT_ARGB);

        for (int f = 0; f < F; f++) {
            for (int y = 0; y < H; y++) {
                for (int x = 0; x < W; x++) {
                    int yy = y + f * 2;                       // 每帧整体下移 2px → 缓慢流动
                    int cell = ((x / 2) + (yy / 2) * 3) % 4;
                    int rgb = dark[cell];
                    if ((yy % 5) == 2 && (x % 7 == 1 || x % 7 == 4)) {
                        rgb = light[(yy / 5) % light.length];
                    }
                    if ((yy % 7) == 4 && x % 6 == 3) {
                        rgb = 0x1E072D;
                    }
                    img.setRGB(x, y + f * H, 0xFF000000 | rgb);
                }
            }
        }
        ImageIO.write(img, "png", new File(a[0]));
        System.out.println("written " + W + "x" + (H * F));
    }
}
