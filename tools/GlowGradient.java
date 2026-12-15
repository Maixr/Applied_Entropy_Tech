import java.awt.image.BufferedImage;
import java.io.File;
import java.io.PrintWriter;
import javax.imageio.ImageIO;

/** 32 帧外圈发光：颜色在调色板之间做线性渐变（不硬切），仅第二圈不透明。 */
public class GlowGradient {
    static int[] P = {0x101014, 0x2A2A32, 0x4A4A56, 0x7A7A88,
                      0x8E3A3A, 0x5A1E22, 0x2A2A32, 0x1A1A20};

    static int lerp(int a, int b, double t) {
        int ar=(a>>16)&0xFF, ag=(a>>8)&0xFF, ab=a&0xFF;
        int br=(b>>16)&0xFF, bg=(b>>8)&0xFF, bb=b&0xFF;
        int r=(int)Math.round(ar+(br-ar)*t), g=(int)Math.round(ag+(bg-ag)*t), bl=(int)Math.round(ab+(bb-ab)*t);
        return (r<<16)|(g<<8)|bl;
    }

    public static void main(String[] a) throws Exception {
        int T = 16, F = 32;
        BufferedImage img = new BufferedImage(T, T * F, BufferedImage.TYPE_INT_ARGB);
        for (int f = 0; f < F; f++) {
            double pos = (double) f / F * P.length;
            int i0 = (int) Math.floor(pos) % P.length;
            int i1 = (i0 + 1) % P.length;
            double t = pos - Math.floor(pos);
            int rgb = 0xFF000000 | lerp(P[i0], P[i1], t);
            for (int y = 0; y < T; y++)
                for (int x = 0; x < T; x++) {
                    boolean second = (x == 1 || y == 1 || x == T - 2 || y == T - 2);
                    img.setRGB(x, y + f * T, second ? rgb : 0x00000000);
                }
        }
        ImageIO.write(img, "png", new File(a[0]));
        try (PrintWriter pw = new PrintWriter(a[1])) {
            pw.println("{\n  \"animation\": {\n    \"frametime\": 1,\n    \"interpolate\": true,\n    \"frames\": ["
                + java.util.stream.IntStream.range(0, F).mapToObj(Integer::toString)
                    .collect(java.util.stream.Collectors.joining(", ")) + "]\n  }\n}");
        }
        System.out.println("glow gradient written");
    }
}
