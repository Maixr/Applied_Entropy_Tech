import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

public class Rows2 {
    public static void main(String[] a) throws Exception {
        BufferedImage img = ImageIO.read(new File(a[0]));
        int h = img.getHeight();
        StringBuilder sb = new StringBuilder();
        for (int y = 300; y < 1200; y++) {
            int c = 0;
            for (int x = 940; x < 1620; x++) {
                int rgb = img.getRGB(x, y);
                int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
                if (r >= 235 && g >= 235 && b >= 235) c++;
            }
            if (c > 300) sb.append(y).append(' ');
        }
        System.out.println("窗口内白色横线行(y): " + sb);
        System.out.println("预期(scale4, guiTop=388): 背包 772/844/916 热键栏 1004");
    }
}
