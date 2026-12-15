package com.maixr.entropytech.compat.jade;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.crafting.BlazeStudyRoomBlock;
import com.maixr.entropytech.content.crafting.BlazeStudyRoomBlockEntity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

/**
 * 烈焰人自习室的 Jade 两行：<b>燃烧状态</b> + <b>剩余燃烧时间</b>。
 *
 * <p>用户 2026-11-16 明确：这里说的「运行状态」指<b>燃烧状态</b>（未点燃 / 余烬 / 熄灭中 /
 * 加热 / 超级加热），不是合成任务的状态；「剩余时间」指<b>这一份燃料还能烧多久</b>。
 * 数据直接来自 Create 的烈焰人方块实体（{@code getHeatLevelFromBlock()} /
 * {@code getRemainingBurnTime()}），与合成引擎无关。
 *
 * <h2>两半注册（Jade 15.10.6）</h2>
 * <ul>
 *   <li>服务端：{@link #register} 里 {@code registerBlockDataProvider}，按<b>方块实体类</b>注册
 *       （Jade 服务端是按 BlockEntity 类型查提供者的）。</li>
 *   <li>客户端：{@link #registerClient} 里 {@code registerBlockComponent}，把这段 NBT 画成两行。</li>
 * </ul>
 */
@WailaPlugin(EntropyTech.MOD_ID)
public final class BlazeStudyRoomJadePlugin implements IWailaPlugin {

    /** 组件/数据提供者共用的 id（两端必须一致，Jade 靠它配对）。 */
    public static final ResourceLocation UID =
            ResourceLocation.fromNamespaceAndPath(EntropyTech.MOD_ID, "blaze_study_room_status");

    /** 燃烧状态的序列化名（= Create 的HeatLevel serialized name）。 */
    public static final String KEY_HEAT = "heat";
    /** 剩余燃烧时间（tick）。 */
    public static final String KEY_BURN = "burn";
    /** 创造模式燃料（无限燃烧）。 */
    public static final String KEY_CREATIVE = "creative";

    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(ServerData.INSTANCE, BlazeStudyRoomBlockEntity.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(ClientTooltip.INSTANCE, BlazeStudyRoomBlock.class);
    }

    /** 服务端数据收集器：只取燃烧相关的三个字段。 */
    public static final class ServerData implements IServerDataProvider<BlockAccessor> {

        public static final ServerData INSTANCE = new ServerData();

        private ServerData() {
        }

        @Override
        public void appendServerData(CompoundTag tag, BlockAccessor accessor) {
            if (accessor.getBlockEntity() instanceof BlazeStudyRoomBlockEntity be) {
                tag.putString(KEY_HEAT, be.getHeatLevelFromBlock().getSerializedName());
                tag.putInt(KEY_BURN, Math.max(0, be.getRemainingBurnTime()));
                tag.putBoolean(KEY_CREATIVE, be.isCreative());
            }
        }

        @Override
        public ResourceLocation getUid() {
            return UID;
        }
    }

    /** 客户端两行渲染。 */
    public static final class ClientTooltip implements IBlockComponentProvider {

        public static final ClientTooltip INSTANCE = new ClientTooltip();

        private ClientTooltip() {
        }

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            String heat = null;
            int burn = -1;
            boolean creative = false;

            CompoundTag data = accessor.getServerData();
            if (data != null && data.contains(KEY_HEAT)) {
                heat = data.getString(KEY_HEAT);
                burn = data.getInt(KEY_BURN);
                creative = data.getBoolean(KEY_CREATIVE);
            } else if (accessor.getBlockEntity() instanceof BlazeStudyRoomBlockEntity be) {
                heat = be.getHeatLevelFromBlock().getSerializedName();
                burn = Math.max(0, be.getRemainingBurnTime());
                creative = be.isCreative();
            }
            if (heat == null) {
                return;
            }

            tooltip.add(Component.translatable("entropy_tech.jade.blaze_study_room.heat",
                    Component.translatable("entropy_tech.jade.blaze_study_room.heat." + heat)));

            String remainingText;
            if (creative) {
                remainingText = "\u221e";
            } else if (burn <= 0) {
                remainingText = "--";
            } else {
                remainingText = BlazeStudyRoomBlockEntity.formatMmSs(burn / 20L);
            }
            tooltip.add(Component.translatable("entropy_tech.jade.blaze_study_room.burn", remainingText));
        }

        @Override
        public ResourceLocation getUid() {
            return UID;
        }
    }
}