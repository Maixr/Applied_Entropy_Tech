package com.maixr.entropytech.content.machine.client;

import com.maixr.entropytech.content.machine.DriveTier;
import com.maixr.entropytech.content.machine.PrimitiveDriveBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import com.maixr.entropytech.content.machine.DriveGeometry;

import appeng.api.orientation.BlockOrientation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;

/**
 * 磁盘驱动器的<b>元件槽渲染器</b>（BlockEntityRenderer）。
 *
 * <h2>为什么必须用 BER，而不是 blockstate 模型</h2>
 * 元素占用状态原本用 blockstate 布尔属性表示（2 格时 2²=4 种变体）。但：
 * <ul>
 *   <li>8 格 → 2⁸ = <b>256</b> 种占用组合；</li>
 *   <li>再乘 6 朝向 × 4 spin = <b>6144 个 blockstate 变体</b>。</li>
 * </ul>
 * 这个数量无论加载还是维护都不现实。改成 BER 之后，<b>槽位数与朝向都不再影响
 * blockstate</b>：blockstate 只需按 facing/spin 旋转一个静态模型，
 * 槽位里画什么完全由方块实体的运行时数据决定。
 *
 * <h2>绘制位置怎么来的 —— ★ 必须与静态模型同源</h2>
 * 位置取自 {@link com.maixr.entropytech.content.machine.DriveGeometry}，
 * <b>不能</b>直接用 AE2 的 {@code DriveBakedModel.getSlotOrigin}：
 * 后者是 AE2 原版 5 行布局的<b>未居中</b>坐标，
 * 而本模组为了让 1~4 行都垂直居中，在模型侧叠加了整体位移
 * （{@code DriveGeometry.shift(rows)}）。两处若不同源，
 * 元件方块就会与模型里的凹槽错位 —— 而且只在运行时可见。
 *
 * <p>（这正是本类曾经的真实缺陷：模型侧做了居中位移，渲染器侧却仍用 AE2 原始坐标。
 * 现在两边都走 {@code DriveGeometry}，单一真相源。）
 *
 * <h2>渲染什么</h2>
 * 只在<b>已插入元件</b>的格子画一个 6×2×2（1/16 单位）的方块，
 * 贴图取本档次的 {@code drive_cell_filled.png}；
 * 空格子什么都不画 —— 空槽的凹陷由静态模型里的几何提供，这与 AE2 的行为一致
 * （AE2 的 {@code drive_cell_empty.json} 就是空模型）。
 */
@OnlyIn(Dist.CLIENT)
public class DriveSlotsRenderer implements BlockEntityRenderer<PrimitiveDriveBlockEntity> {

    /** 元件的实际尺寸（模型单位，1/16 格）：宽 6、高 2、深 2。 */
    private static final float W = 6.0F / 16.0F;
    private static final float H = 2.0F / 16.0F;
    private static final float D = 2.0F / 16.0F;

    /** 贴图缓存：按档次存，避免每帧查图集。 */
    private final java.util.Map<DriveTier, TextureAtlasSprite> spriteCache =
            new java.util.EnumMap<>(DriveTier.class);

    public DriveSlotsRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(PrimitiveDriveBlockEntity drive, float partialTick, PoseStack poseStack,
            MultiBufferSource buffers, int packedLight, int packedOverlay) {
        int slots = drive.getCellCount();
        if (slots <= 0) {
            return;
        }
        TextureAtlasSprite sprite = this.sprite(drive.getTier());

        poseStack.pushPose();
        // 与 AE2 的 DriveLedBlockEntityRenderer 同一套做法：
        // 先把原点移到方块中心，套用方块朝向的四元数，再移回来。
        poseStack.translate(0.5, 0.5, 0.5);
        poseStack.mulPose(BlockOrientation.get(drive).getQuaternion());
        poseStack.translate(-0.5, -0.5, -0.5);

        int rows = drive.getTier().rows();
        int columns = DriveTier.COLUMNS;
        for (int slot = 0; slot < slots; slot++) {
            if (drive.getCellItem(slot) == null) {
                continue; // 空格子：交给静态模型里的凹槽
            }
            int row = slot / columns;
            int col = slot % columns;
            // ★ 与模型生成器完全相同的坐标系（含居中位移）
            int[] origin = DriveGeometry.slotOrigin(row, col, rows);
            poseStack.pushPose();
            poseStack.translate(origin[0] / 16.0F, origin[1] / 16.0F, origin[2] / 16.0F);
            this.box(poseStack, buffers, sprite, packedLight);
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    /**
     * 取本档次的元件贴图（缺图时退回原始终极的，避免整块消失）。
     *
     * <p>注意 1.21.1 的 {@code Minecraft#getTextureAtlas} 返回的是
     * {@code Function<ResourceLocation, TextureAtlasSprite>}，<b>不是</b> {@code TextureAtlas}
     * 对象（AE2 的 {@code SkyStoneTankBlockEntityRenderer} 也是这么用的）。
     * 图集本身用 {@link InventoryMenu#BLOCK_ATLAS} 定位。
     *
     * <p>若某档次目录下漏了 {@code drive_cell_filled.png}，图集会返回 missing sprite
     * （紫黑格）—— 这是可见的失败，比"整个槽位不画"更容易排查，所以不做 null 兜底。
     */
    private TextureAtlasSprite sprite(DriveTier tier) {
        TextureAtlasSprite cached = this.spriteCache.get(tier);
        if (cached != null) {
            return cached;
        }
        java.util.function.Function<ResourceLocation, TextureAtlasSprite> atlas =
                Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        TextureAtlasSprite sprite = atlas.apply(texId(tier.textureDir()));
        this.spriteCache.put(tier, sprite);
        return sprite;
    }

    private static ResourceLocation texId(String dir) {
        return ResourceLocation.fromNamespaceAndPath("entropy_tech", "block/" + dir + "/drive_cell_filled");
    }

    /** 在槽位局部坐标 (0,0,0)-(W,H,D) 画一个带贴图的立方体。 */
    private void box(PoseStack poseStack, MultiBufferSource buffers, TextureAtlasSprite s, int light) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS));
        Matrix4f m = poseStack.last().pose();
        float u0 = s.getU0(), u1 = s.getU1(), v0 = s.getV0(), v1 = s.getV1();

        // 前面（-Z 侧）
        quad(vc, m, light, u0, v0, u1, v1,
                0, 0, 0,  W, 0, 0,  W, H, 0,  0, H, 0);
        // 后面（+Z 侧）
        quad(vc, m, light, u0, v0, u1, v1,
                W, 0, D,  0, 0, D,  0, H, D,  W, H, D);
        // 左面（-X 侧）
        quad(vc, m, light, u0, v0, u1, v1,
                0, 0, D,  0, 0, 0,  0, H, 0,  0, H, D);
        // 右面（+X 侧）
        quad(vc, m, light, u0, v0, u1, v1,
                W, 0, 0,  W, 0, D,  W, H, D,  W, H, 0);
        // 上面（+Y 侧）
        quad(vc, m, light, u0, v0, u1, v1,
                0, H, 0,  W, H, 0,  W, H, D,  0, H, D);
        // 下面（-Y 侧）
        quad(vc, m, light, u0, v0, u1, v1,
                0, 0, D,  W, 0, D,  W, 0, 0,  0, 0, 0);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, int light,
            float u0, float v0, float u1, float v1,
            float x1, float y1, float z1, float x2, float y2, float z2,
            float x3, float y3, float z3, float x4, float y4, float z4) {
        vertex(vc, m, light, x1, y1, z1, u0, v0);
        vertex(vc, m, light, x2, y2, z2, u1, v0);
        vertex(vc, m, light, x3, y3, z3, u1, v1);
        vertex(vc, m, light, x4, y4, z4, u0, v1);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, int light,
            float x, float y, float z, float u, float v) {
        vc.addVertex(m, x, y, z)
                .setColor(255, 255, 255, 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(0.0F, 1.0F, 0.0F);
    }
}
