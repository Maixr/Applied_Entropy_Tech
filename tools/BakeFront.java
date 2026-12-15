import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * 把机器标识图标烘焙进正面贴图。
 * 参数：baseOn iconSheet iconX iconY iconW iconH baseOff outOn outOff
 *  - baseOn ：16 宽的动画竖条（每帧 16 高）
 *  - 图标   ：覆盖到目标区域 (3,3) 5x4（含端点）
 *  - baseOff：断电版机体（静态）
 */
public class BakeFront {
    static final int TARGET_X = 3, TARGET_Y = 3;

    public static void main(String[] a) throws Exception {
        BufferedImage baseOn = ImageIO.read(new File(a[0]));
        BufferedImage sheet = ImageIO.read(new File(a[1]));
        int ix = Integer.parseInt(a[2]), iy = Integer.parseInt(a[3]);
        int iw = Integer.parseInt(a[4]), ih = Integer.parseInt(a[5]);
        BufferedImage baseOff = ImageIO.read(new File(a[6]));
        File outOn = new File(a[7]);
        File outOff = new File(a[8]);

        int frames = baseOn.getHeight() / 16;
        BufferedImage on = new BufferedImage(16, baseOn.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int f = 0; f < frames; f++) {
            for (int y = 0; y < 16; y++)
                for (int x = 0; x < 16; x++)
                    on.setRGB(x, f * 16 + y, baseOn.getRGB(x, f * 16 + y));
            paste(on, sheet, ix, iy, iw, ih, f * 16, false);
        }
        ImageIO.write(on, "png", outOn);

        BufferedImage off = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++)
            for (int x = 0; x < 16; x++)
                off.setRGB(x, y, baseOff.getRGB(x, y));
        paste(off, sheet, ix, iy, iw, ih, 0, true);
        ImageIO.write(off, "png", outOff);
        System.out.println("baked frames=" + frames + " -> " + outOn.getName() + ", " + outOff.getName());
    }

    /** 覆盖粘贴（alpha 0 也覆盖）；desaturate 时按亮度去饱和。 */
    static void paste(BufferedImage dst, BufferedImage sheet, int ix, int iy, int iw, int ih,
            int frameOffset, boolean desaturate) {
        for (int y = 0; y < ih; y++)
            for (int x = 0; x < iw; x++) {
                int dx = TARGET_X + x, dy = TARGET_Y + frameOffset + y;
                if (dx >= dst.getWidth() || dy >= dst.getHeight()) continue;
                int argb = sheet.getRGB(ix + x, iy + y);
                if (desaturate) {
                    int al = (argb >>> 24) & 0xFF;
                    int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
                    int lum = (int) Math.round(0.299 * r + 0.587 * g + 0.114 * b);
                    argb = (al << 24) | (lum << 16) | (lum << 8) | lum;
                }
                dst.setRGB(dx, dy, argb);
            }
    }
}
