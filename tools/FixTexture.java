import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** 一次性贴图修整：整数像素操作，无绘图 API、无抗锯齿、无残影。 */
public class FixTexture {
    public static void main(String[] a) throws Exception {
        File f = new File(a[0]);
        BufferedImage img = ImageIO.read(f);
        int w = img.getWidth(), h = img.getHeight();
        int[] px = img.getRGB(0, 0, w, h, null, 0, w);
        int[] orig = px.clone();

        // 干净面板色：取 (100,80) 处（九格下方空白）
        int panel = px[80 * w + 100];

        // 1) 清掉左侧镜像残留（仪表 2..32, y 10..90）
        for (int y = 10; y < 90; y++) {
            for (int x = 2; x < 32; x++) {
                px[y * w + x] = panel;
            }
        }
        // 2) 清掉旧箭头区（56..84, y 36..62）
        for (int y = 36; y < 62; y++) {
            for (int x = 56; x < 84; x++) {
                px[y * w + x] = panel;
            }
        }
        // 3) 画箭头：杆 9x4 + 头三级，颜色 0xFF878FA5
        int c = 0xFF878FA5;
        int ax = 60, ay = 47;
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 9; x++) {
                px[(ay + y) * w + ax + x] = c;
            }
        }
        for (int i = 0; i < 3; i++) {
            int half = 3 - i;
            int cx = ax + 9 + i * 2;
            for (int y = -half; y <= half; y++) {
                for (int dx = 0; dx < 2; dx++) {
                    int yy = ay + 1 + y + 1;
                    if (yy >= 0 && yy < h) {
                        px[yy * w + cx + dx] = c;
                    }
                }
            }
        }

        int diff = 0;
        for (int i = 0; i < px.length; i++) {
            if (px[i] != orig[i]) diff++;
        }
        img.setRGB(0, 0, w, h, px, 0, w);
        ImageIO.write(img, "png", f);
        System.out.println("changed pixels = " + diff);
        System.out.println("panel color = " + Integer.toHexString(panel));
    }
}
