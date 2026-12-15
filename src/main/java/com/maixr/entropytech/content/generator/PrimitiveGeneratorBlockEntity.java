package com.maixr.entropytech.content.generator;

import java.util.EnumSet;
import java.util.Set;

import appeng.api.networking.energy.IPassiveEnergyGenerator;
import appeng.api.orientation.BlockOrientation;
import appeng.api.util.AECableType;
import appeng.blockentity.grid.AENetworkedBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 俺寻思能发电机 —— 被动能源（AE/tick）。
 *
 * <p><b>它在解决什么问题</b>：AE2 的 {@code GridNode.isPowered()} 直接等于
 * {@code grid.getEnergyService().isNetworkPowered()}，也就是「<b>整个网络有没有电</b>」。
 * {@code EnergyService.onServerEndTick} 的判定是：网络若 {@code drainPerTick <= 1e-4}，
 * 则要求 {@code extractAEPower(0.1, SIMULATE) > 0}。没有电源时抽不到任何电 →
 * {@code isPowered()=false} → 终端报「设备供能不足」（{@code ILinkStatus.ofManagedNode}），
 * 磁盘驱动器的 {@code mountInventories}（只在 {@code getMainNode().isOnline()} 时挂载）也会跳过。
 * 一台纯原始人网络里放上本发电机，两个症状同时消失。
 *
 * <p><b>实现方式照抄 AE2 的 {@code ae2:crystal_resonance_generator}</b>
 * （{@code appeng.blockentity.networking.CrystalResonanceGeneratorBlockEntity}）：
 * <ol>
 *   <li>继承 {@link AENetworkedBlockEntity}，{@code setIdlePowerUsage(0)}——发电机自身不耗电；</li>
 *   <li>把 {@link IPassiveEnergyGenerator} 作为 <b>grid node service</b> 挂到主节点上
 *       （{@code addService}）。AE2 的 {@code EnergyService.addNode} 会在节点入网时
 *       {@code node.getService(IPassiveEnergyGenerator.class)} 把本服务收进
 *       {@code passiveGenerators} 集合，随后每 tick 由
 *       {@code onServerEndTick → injectPower(getRate(), MODULATE)} 真正把电注入网络。
 *       <b>注意</b>：不能把 IPassiveEnergyGenerator 交给方块实体自己 implements ——
 *       {@code addService} 必须拿到服务的<b>独立实例</b>（照抄原版用匿名类）。</li>
 *   <li>速率 5.0 AE/tick（用户指定；AE2 原版晶体谐振发生器是 20）。</li>
 * </ol>
 *
 * <p><b>关于 suppressed（被压制）</b>：{@code EnergyService.onServerStartTick} 会在同一网络的多台
 * 被动发电机中<b>只保留速率最高的一台</b>输出，其余调用 {@code setSuppressed(true)}。
 * 我们 5 AE/tick 低于原版 20，与 AE2 原版发电机混用时会被原版压制——这是 AE2 既定行为，
 * 也符合「削弱版原始人」的设定，故不对抗。suppressed 需要同步到客户端（用于改外观），
 * 这里按原版做法走 {@code readFromStream/writeToStream}（更新包）与
 * {@code saveVisualState/loadVisualState}（视觉状态落盘）。
 */
public class PrimitiveGeneratorBlockEntity extends AENetworkedBlockEntity {

    /**
     * 发电速率，单位 AE/tick。
     *
     * <p>最初按需求定为 5.0（AE2 原版晶体谐振发生器是 20）。但实机反馈「现存能源 0 AE」、
     * 供电余量太小，用户要求「稍微提升」。现为 10.0：
     * 三件套耗电 控制器 2.0 + 驱动器 1.0 + 终端 1.0 = 4.0，余量从 1.0 提升到 6.0，
     * 可以再挂几台需要频道的设备而不至于亏电。
     */
    public static final double RATE = 10.0D;

    /** 自身闲置耗电：0（它是电源，不该反过来吃电）。 */
    public static final double IDLE_POWER_USAGE = 0.0D;

    /**
     * 可连接面：<b>六个面全开</b>（验收契约允许，任务书里也点名要说明选择）。
     *
     * <p>选择理由：AE2 原版晶体谐振发生器只留 {@code BACK}（单一朝向），是因为它有
     * Facing 朝向、造型上只有背面接线。我们这台是「原始人」造型、没有朝向状态，
     * 而且用户的实际玩法是把它随手贴在控制器/驱动器/终端旁边——六面全开才不会因为
     * 摆错方向而静默连不上网（原始人不懂什么叫「背面」）。
     */
    public static final boolean CONNECTABLE_ON_ALL_SIDES = true;

    /** 是否被同网络的更高速率发电机压制（仅影响外观/状态显示）。 */
    private boolean suppressed;

    public PrimitiveGeneratorBlockEntity(BlockEntityType<?> blockEntityType, BlockPos pos, BlockState blockState) {
        super(blockEntityType, pos, blockState);

        // 1) 自身不耗电。
        this.getMainNode().setIdlePowerUsage(IDLE_POWER_USAGE);

        // 2) 把被动发电服务挂到主节点上（AE2 会从 node 上把它取走）。
        this.getMainNode().addService(IPassiveEnergyGenerator.class, new IPassiveEnergyGenerator() {
            @Override
            public double getRate() {
                return RATE;
            }

            @Override
            public boolean isSuppressed() {
                return PrimitiveGeneratorBlockEntity.this.suppressed;
            }

            @Override
            public void setSuppressed(boolean newValue) {
                if (newValue != PrimitiveGeneratorBlockEntity.this.suppressed) {
                    PrimitiveGeneratorBlockEntity.this.suppressed = newValue;
                    PrimitiveGeneratorBlockEntity.this.markForUpdate();
                }
            }
        });
    }

    /** 供外部（调试/网络状态工具）查询当前是否被压制。 */
    public boolean isSuppressed() {
        return this.suppressed;
    }

    // ------------------------------------------------------------------ 连接

    /** 六面可连（见 {@link #CONNECTABLE_ON_ALL_SIDES}）。 */
    @Override
    public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        return EnumSet.allOf(Direction.class);
    }

    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return AECableType.SMART;
    }

    // ------------------------------------------------------------------ suppressed 同步

    @Override
    protected boolean readFromStream(RegistryFriendlyByteBuf data) {
        super.readFromStream(data);
        this.suppressed = data.readBoolean();
        return false;
    }

    @Override
    protected void writeToStream(RegistryFriendlyByteBuf data) {
        super.writeToStream(data);
        data.writeBoolean(this.suppressed);
    }

    @Override
    protected void saveVisualState(CompoundTag data) {
        super.saveVisualState(data);
        data.putBoolean("suppressed", this.suppressed);
    }

    @Override
    protected void loadVisualState(CompoundTag data) {
        super.loadVisualState(data);
        this.suppressed = data.getBoolean("suppressed");
    }
}
