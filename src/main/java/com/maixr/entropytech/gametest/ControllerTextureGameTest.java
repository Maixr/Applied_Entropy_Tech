package com.maixr.entropytech.gametest;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import com.maixr.entropytech.EntropyTech;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 控制器贴图的<b>语义</b>回归 —— 保证「信号层」不被染色。
 *
 * <h2>🔴 这条测试要挡住的真实缺陷</h2>
 * 早期生成四个控制器的配色时，脚本对<b>整个贴图目录</b>做了统一色相偏移，
 * 于是把两类<b>不该带配色</b>的贴图也一起染了：
 * <ul>
 *   <li>{@code controller_lights.png} —— 通电时叠加的<b>发光层</b>（含 16×192 动画帧）；</li>
 *   <li>{@code controller_conflict.png} —— 控制器冲突时的<b>警告色</b>（原版固定红）。</li>
 * </ul>
 * 后果正如用户所见：「带电时发光是带滤镜的颜色，而不是原版那种正常的变色」。
 * 发光层应该永远是原版那套黄绿跳动光效，与控制器档次无关。
 *
 * <h2>为什么必须用「跟原版比」而不是「跟预期色值比」</h2>
 * 发光层是 192 像素高的动画图，逐帧色值是 AE2 的实现细节、随时可能微调。
 * 真正要保证的只有一件事：<b>我们交付的这一张与 AE2 原版那一张完全相同</b>。
 * 因此这里直接读 {@code ae2:} 的同一路径做逐字节比较 ——
 * 一旦有人再对它做色相偏移，测试立刻变红。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ControllerTextureGameTest {

    private ControllerTextureGameTest() {
    }

    /** 本模组的四个控制器目录名。 */
    private static List<String> tiers() {
        return List.of("primitive_controller", "rough_controller", "flawed_controller", "simple_controller");
    }

    /**
     * 「信号层」贴图必须与 AE2 原版逐字节相同。
     *
     * <p>用字节比较而非像素比较：贴图是 PNG，同像素可以有不同压缩结果，
     * 但我们本来就是直接复制原版文件，所以字节相同是正确且最强的断言。
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void signalLayersMatchAe2Original(GameTestHelper helper) {
        // 这些贴图表达「状态/信号」，不表达「档次配色」。
        List<String> signalLayers = List.of(
                "controller_lights.png",
                "controller_column_lights.png",
                "controller_conflict.png",
                "controller_column_conflict.png");

        var rm = helper.getLevel().getServer().getResourceManager();
        StringBuilder bad = new StringBuilder();

        for (String tier : tiers()) {
            for (String file : signalLayers) {
                ResourceLocation ours = ResourceLocation.fromNamespaceAndPath(
                        EntropyTech.MOD_ID, "textures/block/" + tier + "/" + file);
                ResourceLocation original = ResourceLocation.fromNamespaceAndPath(
                        "ae2", "textures/block/" + file);
                byte[] a = readAll(rm, ours);
                byte[] b = readAll(rm, original);
                if (a == null) {
                    bad.append("\n  - ").append(ours).append("：读不到（文件缺失？）");
                } else if (b == null) {
                    bad.append("\n  - ").append(original).append("：读不到（AE2 资源缺失？）");
                } else if (!java.util.Arrays.equals(a, b)) {
                    bad.append("\n  - ").append(ours).append("：与原版不一致（")
                            .append(a.length).append(" vs ").append(b.length)
                            .append(" 字节）—— 信号层被染色了！");
                }
            }
        }
        if (bad.length() > 0) {
            helper.fail("以下「状态/信号」贴图被改动过：" + bad
                    + "\n（发光层 controller_lights 与冲突层 controller_conflict 必须与 AE2 原版完全一致，"
                    + "它们表示状态而不是档次配色。着色后游戏内会表现为「带滤镜的光」。）");
            return;
        }
        helper.succeed();
    }

    /**
     * 四档的<b>结构层</b>必须互不相同 —— 否则玩家无法通过外观区分档次。
     *
     * <p>用例：驱动器的顶面曾经是四档唯一的区分点（其余贴图四档共用），
     * 若把它也统一成中性灰，四个驱动器就长得一模一样了。
     * 控制器同理：结构层要承载档次色相。
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void structuralLayersDifferPerTier(GameTestHelper helper) {
        var rm = helper.getLevel().getServer().getResourceManager();
        List<byte[]> bodies = new ArrayList<>();
        for (String tier : tiers()) {
            byte[] d = readAll(rm, ResourceLocation.fromNamespaceAndPath(
                    EntropyTech.MOD_ID, "textures/block/" + tier + "/controller.png"));
            if (d == null) {
                helper.fail("读不到 " + tier + "/controller.png");
                return;
            }
            bodies.add(d);
        }
        for (int i = 0; i < bodies.size(); i++) {
            for (int j = i + 1; j < bodies.size(); j++) {
                if (java.util.Arrays.equals(bodies.get(i), bodies.get(j))) {
                    helper.fail(tiers().get(i) + " 与 " + tiers().get(j)
                            + " 的控制器主贴图完全相同 —— 玩家无法区分档次");
                    return;
                }
            }
        }
        helper.succeed();
    }

    /**
     * 从<b>类路径</b>读模组资源。
     *
     * <p><b>用 {@code ClassLoader} 而不是 {@code server.getResourceManager()}</b>：
     * 模组类与自身 {@code assets/} 同在 jar/classes 里，
     * 走类路径最直接，也不依赖服务端资源栈在专用服务端上是否已加载完。
     *
     * <p>（实测过的坑：类路径中完整路径是 {@code assets/<ns>/<path>}，
     * {@code ResourceLocation.getPath()} 不含 {@code assets/}，漏掉就会一直读到 null。）
     */
    private static byte[] readClasspath(String path) {
        try (InputStream in = EntropyTech.class.getClassLoader().getResourceAsStream(path)) {
            return in == null ? null : in.readAllBytes();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 按 {@code ResourceLocation} 读资源。
     *
     * <p>★ 坑：类路径里资源的完整路径是 {@code assets/<namespace>/<path>}，
     * 而 {@code ResourceLocation.getPath()} <b>不含</b> {@code assets/} 前缀。
     * 早先漏了这个前缀，于是每次都返回 null —— 测试报「读不到」，
     * 看起来像「文件缺失」，实际是路径拼错。
     */
    private static byte[] readAll(net.minecraft.server.packs.resources.ResourceManager rm,
            ResourceLocation id) {
        return readClasspath("assets/" + id.getNamespace() + "/" + id.getPath());
    }
}
