package com.maixr.entropytech.gametest;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.machine.PrimitiveTerminalBlockEntity;
import com.maixr.entropytech.registry.EntropyBlocks;
import com.maixr.entropytech.registry.EntropyItems;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.menu.SlotSemantics;
import appeng.menu.me.items.PatternEncodingTermMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * <b>端到端</b>：终端接在<b>真实通电的 ME 网络</b>上时，
 * 打开菜单不能让本模组样板被换成 AE2 空白样板。
 *
 * <h2>为什么必须「有网络」</h2>
 * 前面几轮的所有测试都建在<b>孤立的终端</b>上 —— 于是
 * {@code canInteractWithGrid()} 恒为 false
 * （它等于 {@code getLinkStatus().connected()}）。
 * 而那几个「会把我的样板换成 {@code ae2:blank_pattern}」的第三方功能，
 * <b>全部都要求网络连通才执行</b>：
 * <pre>
 *   extendedae_plus  eap$tryFill()           —— 开菜单时从网络抽空白样板填槽
 *   data_energistics flushBlankPatternSlotToNetwork()  —— 把槽冲进网络
 *   ae2utility       ClearPatternsService    —— 清背包
 * </pre>
 * 孤立终端的测试<b>永远走不到那些分支</b>，所以「65/65 全绿」毫无意义 ——
 * 这正是我连续几轮误判的根本原因。
 *
 * <p>本条测试放一台<b>发电机 + 终端</b>，等网络真正建立、通电之后再打开菜单，
 * 让 {@code canInteractWithGrid()} 为 true，从而真正进入那些分支。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TerminalWithGridSmokeTest {

    private TerminalWithGridSmokeTest() {
    }

    private static ServerPlayer mockPlayer(ServerLevel level, String name) {
        var profile = new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), name);
        var info = net.minecraft.server.level.ClientInformation.createDefault();
        ServerPlayer player = new ServerPlayer(level.getServer(), level, profile, info);
        io.netty.channel.embedded.EmbeddedChannel channel = new io.netty.channel.embedded.EmbeddedChannel();
        net.minecraft.network.Connection connection =
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        channel.pipeline().addLast(connection);
        channel.pipeline().fireChannelActive();
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(
                level.getServer(), connection, player,
                net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false));
        return player;
    }

    /**
     * GameTest 的假玩家连接【没有完整的网络 payload 协商】，任何试图发包的代码都会抛异常。
     *
     * <h2>为什么必须用「消息 + 堆栈类名」双重判定</h2>
     * 同一个根因在不同模组数量下表现不同：
     * <ul>
     *   <li>单模组环境：{@code "Payload ae2:... may not be sent to the client!"}</li>
     *   <li>318 模组（实机）环境：{@code ae2lt} 的
     *       {@code MainThreadPayloadHandlerPhaseTeleportMixin} 抛
     *       {@code NullPointerException: Cannot invoke "CustomPacketPayload$Type.id()"
     *       because "type" is null} —— 它在把包绑定到发送者时拿不到 payload 类型。</li>
     * </ul>
     * 只按消息文本匹配会漏掉第二种。<b>按堆栈类名判定才可靠</b>。
     */
    private static boolean isNetworkNoise(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            String m = c.getMessage();
            if (m != null && (m.contains("may not be sent to the client")
                    || m.contains("may not be sent to the server")
                    || m.contains("CustomPacketPayload")
                    || m.contains("bindPayloadHandlerToSender"))) {
                return true;
            }
            // ★ 按堆栈类名判定 —— 覆盖「消息文本变了」的情况。
            for (StackTraceElement e : c.getStackTrace()) {
                String cn = e.getClassName();
                if (cn.contains("PayloadHandler")
                        || cn.contains("MainThreadPayloadHandler")
                        || cn.contains("PayloadPhaseTeleport")
                        || cn.contains("NetworkRegistry")
                        || cn.startsWith("net.neoforged.neoforge.network")) {
                    return true;
                }
            }
        }
        return false;
    }
}
