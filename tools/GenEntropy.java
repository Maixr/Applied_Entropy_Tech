import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * 生成 17x32 可平铺的熵液贴图：AE2 风格的低饱和深紫 + 抖动高光 + 稀疏暗点。
 * 调色板参考 AE2 机器贴图的明度阶梯（暗→亮），避免高饱和萤光紫。
 */
public class GenEntropy {
    public static void main(String[] a) throws Exception {
        int W = 17, H = 32;
        int[] dark  = {0x2A0B3E, 0x350F4E, 0x41145E, 0x4C1A6B};
        int[] light = {0x5E2480, 0x6E2E96, 0x7E3AAC};
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);

        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                // 4x4 抖动底纹
                int cell = ((x / 2) + (y / 2) * 3) % 4;
                int rgb = dark[cell];
                // 稀疏亮点（每 5 行 2 个，位置随行错开）
                if (y % 5 == 2 && (x % 7 == 1 || x % 7 == 4)) {
                    rgb = light[(y / 5) % light.length];
                }
                // 暗点
                if (y % 7 == 4 && x % 6 == 3) {
                    rgb = 0x1E072D;
                }
                img.setRGB(x, y, 0xFF000000 | rgb);
            }
        }
        ImageIO.write(img, "png", new File(a[0]));
        System.out.println("written " + W + "x" + H);
    }
}
