package com.maixr.entropytech.content.items;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 陨石碎片（维度钥匙）—— 手持某种陨石右键 {@code ae2:sky_stone_block} 把玩家送到对应维度。
 *
 * <table>
 *   <tr><th>物品</th><th>目标</th></tr>
 *   <tr><td>染梦陨</td><td>{@code pasterdream:dyedream_world}</td></tr>
 *   <tr><td>鸿蒙陨</td><td>{@code data_energistics:meteorite_cluster}</td></tr>
 *   <tr><td>终焉陨</td><td>{@code minecraft:the_end}</td></tr>
 *   <tr><td>坍缩陨</td><td>{@code entropy_tech:collapse_flat}（本模组数据包生成的「3 层陨石 + 永昼」超平坦）</td></tr>
 *   <tr><td>春秋陨</td><td>主世界出生点</td></tr>
 * </table>
 *
 * <h2>几个刻意的选择</h2>
 * <ul>
 *   <li><b>方块按注册名比较</b>，不直接引用 {@code AEBlocks.SKY_STONE_BLOCK}：少一处编译期耦合，
 *       而且日志里能直接报出实际点到的方块。</li>
 *   <li><b>目标维度不存在时不是静默失败</b>：给玩家一条 actionbar 提示，并把维度 id 打出来 ——
 *       否则玩家只会看到「右键没反应」，而这是一类最难自查的故障。</li>
 *   <li><b>落点用 target 自己的 {@code getHeight} 算</b>，而不是硬编码 y：坍缩维度是 3 层超平坦、
 *       末地是黑曜石平台、别的维度地形未知，硬编码 y 会把玩家卡进方块或扔进虚空。</li>
 *   <li><b>秋天陨（春秋陨）额外支持空手右键</b>（{@link #use}）：需求里只有它没写「右键陨石」，
 *       所以对着空气也能用；对着陨石当然也能用。</li>
 * </ul>
 */
public class MeteorShardItem extends Item {

    /** 触发方块：AE2 的陨石方块。 */
    private static final ResourceLocation SKY_STONE = ResourceLocation.parse("ae2:sky_stone_block");

    /** 目的地。 */
    public enum Destination {
        /** 染梦维度（帕斯特之梦）。 */
        DYEDREAM("pasterdream:dyedream_world", "pasterdream"),
        /** 陨石群系维度（数据能源）。 */
        METEORITE_CLUSTER("data_energistics:meteorite_cluster", "data_energistics"),
        /** 末地。 */
        END("minecraft:the_end", null),
        /** 本模组的坍缩维度：3 层陨石 + 永昼。 */
        COLLAPSE_FLAT("entropy_tech:collapse_flat", null),
        /** 主世界出生点。 */
        HOME(null, null);

        private final String dimensionId;
        private final String requiredMod;

        Destination(String dimensionId, String requiredMod) {
            this.dimensionId = dimensionId;
            this.requiredMod = requiredMod;
        }

        public ResourceKey<Level> key() {
            return dimensionId == null
                    ? Level.OVERWORLD
                    : ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(dimensionId));
        }

        /** 这个目的地依赖的模组（没有依赖返回 null）。 */
        public String requiredMod() {
            return requiredMod;
        }
    }

    private final Destination destination;

    public MeteorShardItem(Properties properties, Destination destination) {
        super(properties);
        this.destination = destination;
    }

    public Destination destination() {
        return destination;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        BlockState blockState = context.getLevel().getBlockState(context.getClickedPos());
        ResourceLocation clicked = BuiltInRegistries.BLOCK.getKey(blockState.getBlock());
        if (!SKY_STONE.equals(clicked)) {
            // 不是陨石：交回给别的物品/方块处理，不要吞掉这次右键
            return InteractionResult.PASS;
        }
        if (context.getLevel().isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        return teleport(context.getPlayer());
    }

    /** 春秋陨（回主世界）额外允许对着空气右键。 */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (destination != Destination.HOME) {
            return InteractionResultHolder.pass(player.getItemInHand(hand));
        }
        if (level.isClientSide()) {
            return InteractionResultHolder.success(player.getItemInHand(hand));
        }
        return new InteractionResultHolder<>(teleport(player), player.getItemInHand(hand));
    }

    /**
     * 从 {@code startY} 开始**逐格向上**找第一个能站的位置：
     * 脚下是实心方块、脚和头两格都不会挡人。
     *
     * <p>为什么是向上而不是向下：地形只会挡在我们上头（山洞、树、建筑），
     * 向下找会把人塞进基岩/岩浆。找不到（整列都是虚空）返回 {@code -1}，由调用方铺垫脚石。
     *
     * <p>抽成纯函数是为了可测：用两组合成出来的「实心 / 挡人」谓词就能覆盖平坦、被埋、虚空三种情况，
     * 不需要真的建一个维度。
     */
    public static int scanForSpawnY(int startY, int maxY,
            java.util.function.IntPredicate solidBelow,
            java.util.function.IntPredicate blocked) {
        // 注意：**不能**把 startY 夹到 1 —— 主世界/末地都在负 Y，
        // 一开始写 Math.max(startY, 1) 会让 y=-61 的平坦世界永远返回 -1（测试抓出来的）
        for (int y = startY; y <= maxY; y++) {
            if (solidBelow.test(y) && !blocked.test(y) && !blocked.test(y + 1)) {
                return y;
            }
        }
        return -1;
    }

    private InteractionResult teleport(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        MinecraftServer server = serverPlayer.getServer();
        if (server == null) {
            return InteractionResult.PASS;
        }

        String missingMod = destination.requiredMod();
        if (missingMod != null && !net.neoforged.fml.ModList.get().isLoaded(missingMod)) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.entropy_tech.dimension_mod_missing", missingMod), true);
            return InteractionResult.FAIL;
        }

        ServerLevel target = server.getLevel(destination.key());
        if (target == null) {
            // 维度没有加载：明确告诉玩家是哪个维度，而不是「右键没反应」
            serverPlayer.displayClientMessage(
                    Component.translatable("message.entropy_tech.dimension_missing",
                            destination.key().location().toString()),
                    true);
            return InteractionResult.FAIL;
        }

        // ---- 落点：各维度自己的默认出生点，然后在该列上找能站着的地方 ----
        // 末地真正的出生点是黑曜石平台 (100,50,0)；(0,0) 是主岛中心，落点不可控。
        // 其余维度用 levelData 里记录的世界出生点（mod 维度通常由模组自己设定，例如染梦的浮空岛）。
        BlockPos anchor = destination == Destination.END
                ? ServerLevel.END_SPAWN_POINT
                : target.getLevelData().getSpawnPos();
        int x = anchor.getX();
        int z = anchor.getZ();

        // 关键一步：**先把这一列所在区块真正生成出来**。
        // 否则高度图/方块查询在未生成的列上全是「空」，玩家会被扔到世界底部（实测掉虚空）。
        target.getChunk(x >> 4, z >> 4);

        int surface = target.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        int y = scanForSpawnY(surface, target.getMaxBuildHeight() - 2,
                yy -> target.getBlockState(new BlockPos(x, yy - 1, z)).isSolid(),
                yy -> target.getBlockState(new BlockPos(x, yy, z)).blocksMotion());

        if (y < 0) {
            // 整列都没有地面（纯虚空维度）：**不允许直接跳过检测**，否则玩家会掉下去。
            // 退回到默认出生点的高度，铺一层 3x3 陨石当垫脚。
            y = Math.max(target.getMinBuildHeight() + 2, anchor.getY());
            Block skyStone = BuiltInRegistries.BLOCK.get(SKY_STONE);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    target.setBlockAndUpdate(new BlockPos(x + dx, y - 1, z + dz), skyStone.defaultBlockState());
                }
            }
        }
        float yaw = target.getLevelData().getSpawnAngle();

        serverPlayer.teleportTo(target, x + 0.5D, y, z + 0.5D, yaw, 0.0F);
        serverPlayer.resetFallDistance();
        target.playSound(null, serverPlayer.blockPosition(), SoundEvents.ENDERMAN_TELEPORT,
                SoundSource.PLAYERS, 0.7F, 1.2F);
        return InteractionResult.SUCCESS;
    }
}