import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** 扫描 GUI 底图里 18x18 槽位的左上角坐标（槽内芯色接近 #ADB0C4）。 */
public class ScanSlots {
    public static void main(String[] a) throws Exception {
        BufferedImage img = ImageIO.read(new File(a[0]));
        int W = img.getWidth(), H = Math.min(img.getHeight(), 96);
        boolean[][] seen = new boolean[W][H];
        for (int y = 0; y < H; y++)
            for (int x = 0; x < W; x++) {
                if (seen[x][y]) continue;
                if (!isSlot(img.getRGB(x, y))) continue;
                int minX = x, maxX = x, minY = y, maxY = y;
                java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
                q.add(new int[]{x, y});
                seen[x][y] = true;
                while (!q.isEmpty()) {
                    int[] p = q.poll();
                    minX = Math.min(minX, p[0]); maxX = Math.max(maxX, p[0]);
                    minY = Math.min(minY, p[1]); maxY = Math.max(maxY, p[1]);
                    int[][] d = {{1,0},{-1,0},{0,1},{0,-1}};
                    for (int[] dd : d) {
                        int nx = p[0] + dd[0], ny = p[1] + dd[1];
                        if (nx < 0 || ny < 0 || nx >= W || ny >= H || seen[nx][ny]) continue;
                        if (!isSlot(img.getRGB(nx, ny))) continue;
                        seen[nx][ny] = true;
                        q.add(new int[]{nx, ny});
                    }
                }
                int w = maxX - minX + 1, h = maxY - minY + 1;
                if (w >= 13 && h >= 13 && w <= 20 && h <= 20) {
                    System.out.println("slot at (" + minX + "," + minY + ") size " + w + "x" + h);
                }
            }
    }

    static boolean isSlot(int argb) {
        int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
        return Math.abs(r - 0xAD) < 14 && Math.abs(g - 0xB0) < 14 && Math.abs(b - 0xC4) < 14;
    }
}
