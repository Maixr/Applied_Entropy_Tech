import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** 以 AE2 陨石粉(sky_dust) 为底，按矿物主色生成 16x16「陨孕矿」贴图。 */
public class GenMeteorOres {
    record Ore(String key, int color) {}

    static Ore[] ORES = {
        new Ore("iron", 0xD8D8D8), new Ore("copper", 0xE07B39), new Ore("tin", 0xC8CDD6),
        new Ore("lead", 0x6E7B8B), new Ore("silver", 0xE8E8F0), new Ore("nickel", 0xC9CFA8),
        new Ore("zinc", 0xB9C4CC), new Ore("aluminum", 0xD5DBE0), new Ore("osmium", 0x7FA8C9),
        new Ore("titanium", 0x9CA8B4), new Ore("tungsten", 0x5B6470), new Ore("uranium", 0x6FBF4A),
        new Ore("naquadah", 0x6E4E9E), new Ore("draconium", 0x8B3FA8), new Ore("gold", 0xF2C744),
        new Ore("coal", 0x2B2B2F), new Ore("redstone", 0xC8203A), new Ore("lapis_lazuli", 0x2B58C4),
        new Ore("amethyst", 0x9B6FD4), new Ore("ruby", 0xD6264A), new Ore("fluorite", 0x54C8C0),
        new Ore("certus_quartz", 0xCBE4F0), new Ore("dyedreamquartz", 0xE6A8D8), new Ore("cryotheum", 0x7FD4FF),
        new Ore("diamond", 0x5CE0D8), new Ore("emerald", 0x3FBF6A), new Ore("quartz", 0xF0EDE4),
        new Ore("netherite", 0x4A3E42), new Ore("windrunner_crystal", 0x9FE8E0),
    };

    public static void main(String[] a) throws Exception {
        BufferedImage dust = ImageIO.read(new File(a[0]));   // 16x16 陨石粉纹理
        File outDir = new File(a[1]);
        outDir.mkdirs();
        for (Ore ore : ORES) {
            BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 16; y++)
                for (int x = 0; x < 16; x++) {
                    int argb = dust.getRGB(x % dust.getWidth(), y % dust.getHeight());
                    int al = (argb >>> 24) & 0xFF;
                    if (al < 24) { img.setRGB(x, y, 0); continue; }
                    int gray = ((argb >> 16) & 0xFF) + ((argb >> 8) & 0xFF) + (argb & 0xFF);
                    gray /= 3;
                    int cr = (ore.color >> 16) & 0xFF, cg = (ore.color >> 8) & 0xFF, cb = ore.color & 0xFF;
                    // 用底图明度调制矿物主色，保留颗粒感
                    int r = Math.min(255, cr * gray / 200 + (gray - 128) / 4);
                    int g = Math.min(255, cg * gray / 200 + (gray - 128) / 4);
                    int b = Math.min(255, cb * gray / 200 + (gray - 128) / 4);
                    img.setRGB(x, y, (al << 24) | (Math.max(0, r) << 16) | (Math.max(0, g) << 8) | Math.max(0, b));
                }
            ImageIO.write(img, "png", new File(outDir, "meteor_" + ore.key + ".png"));
        }
        System.out.println("generated " + ORES.length + " textures");
    }
}
