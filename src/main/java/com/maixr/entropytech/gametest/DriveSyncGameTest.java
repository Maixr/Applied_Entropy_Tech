package com.maixr.entropytech.gametest;

import java.util.ArrayList;
import java.util.List;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.machine.PrimitiveDriveBlockEntity;
import com.maixr.entropytech.registry.EntropyBlocks;
import com.maixr.entropytech.registry.EntropyItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 驱动器「插入元件 → 外观变化」的回归测试。
 *
 * <h2>要钉住的缺陷</h2>
 * 元件外观由方块实体渲染器 {@code DriveSlotsRenderer} 在<b>客户端</b>绘制，
 * 而它读的 {@code getCellItem(slot)} 在客户端必须返回
 * {@code clientSideCellItems[slot]} —— 这份缓存只能由
 * {@code writeToStream} / {@code readFromStream} 送来。
 *
 * <p>最初完全没实现这对方法，于是：<b>服务端一切正常</b>（存储能挂载、界面槽位能放），
 * 但客户端读到的永远是 null → 插入磁盘后外观毫无变化。
 * 这类"服务端对、客户端错"的缺陷用普通 GameTest 很难抓到（GameTest 跑在服务端），
 * 所以下面直接<b>手工走一遍同步缓冲</b>：服务端写 → 客户端读，再比对结果。
 *
 * <h2>做法</h2>
 * 在服务端方块实体里塞一个元件，把它 {@code writeToStream} 进一个缓冲区，
 * 然后在<b>另一个实例</b>上 {@code readFromStream}，检查该实例的
 * {@code getCellItem} 是否拿到了同一个物品 —— 这正是客户端会看到的东西。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DriveSyncGameTest {

    private DriveSyncGameTest() {
    }

    /** 找一个 AE2 认得的存储元件（用于放进驱动器）。 */
    private static ItemStack anyStorageCell() {
        for (Item item : BuiltInRegistries.ITEM) {
            ItemStack stack = new ItemStack(item);
            if (!stack.isEmpty() && appeng.api.storage.StorageCells.isCellHandled(stack)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    /**
     * 模拟一次「服务端 → 客户端」的状态同步，断言元件的可见外观被正确送达。
     *
     * <p>这里用真实注册的方块实体而不是 mock：只有真实例才会走
     * {@code resolveTier} 等分支，槽位数才对得上。
     */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void insertedCellIsVisibleOnClient(GameTestHelper helper) {
        ItemStack cell = anyStorageCell();
        if (cell.isEmpty()) {
            helper.fail("找不到任何 AE2 存储元件，无法测试（环境里应至少有 ae2 自带的元件）");
            return;
        }

        // 四个档次各测一遍：槽位数不同，写入/读取的位置也必须一致。
        List<String> ids = new ArrayList<>(List.of(
                "primitive_drive", "rough_drive", "flawed_drive", "simple_drive"));
        int[] expectedSlots = { 2, 4, 6, 8 };

        for (int t = 0; t < ids.size(); t++) {
            String id = ids.get(t);
            int slots = expectedSlots[t];
            // 每个档次放在不同的位置，避免互相干扰
            BlockPos pos = new BlockPos(1 + t * 2, 1, 1);

            var def = switch (id) {
                case "primitive_drive" -> EntropyBlocks.PRIMITIVE_DRIVE;
                case "rough_drive" -> EntropyBlocks.ROUGH_DRIVE;
                case "flawed_drive" -> EntropyBlocks.FLAWED_DRIVE;
                default -> EntropyBlocks.SIMPLE_DRIVE;
            };
            helper.setBlock(pos, def.block());
        }

        helper.runAfterDelay(5, () -> {
            for (int t = 0; t < ids.size(); t++) {
                String id = ids.get(t);
                int slots = expectedSlots[t];
                BlockPos pos = new BlockPos(1 + t * 2, 1, 1);

                PrimitiveDriveBlockEntity server = helper.getBlockEntity(pos);
                if (server == null) {
                    helper.fail(id + " 没有方块实体");
                    return;
                }
                if (server.getCellCount() != slots) {
                    helper.fail(id + " 槽位数=" + server.getCellCount() + "，期望 " + slots);
                    return;
                }

                // 往最后一个槽塞元件（覆盖边界下标，最容易越界的地方）
                int slot = slots - 1;
                server.getInternalInventory().setItemDirect(slot, cell.copy());
                server.onChangeInventory(null, slot);

                // ★ 服务端 -> 缓冲区
                RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(
                        io.netty.buffer.Unpooled.buffer(),
                        helper.getLevel().registryAccess());
                server.writeToStream(buf);

                // ★ 缓冲区 -> 「客户端」实例：读进第二个方块实体
                //    直接 new 一个同类型的实例，模拟客户端独立持有状态。
                // 用世界里真实的方块状态构造，保证 tier 推导与放置时一致
                PrimitiveDriveBlockEntity client = new PrimitiveDriveBlockEntity(
                        com.maixr.entropytech.registry.EntropyBlockEntities.PRIMITIVE_DRIVE.get(),
                        pos, helper.getBlockState(pos));
                // ★ 刻意<b>不</b>给 client 设 level：getCellItem 的客户端分支是
                //   「level == null 或 isClientSide」。若在这里塞一个服务端 level，
                //   getCellItem 会走服务端分支去读 client 自己那个空库存 ——
                //   于是测试必然失败，但失败原因是测试搭错了，不是产品有 bug。
                //   （这个坑我真的踩了一次：第一版就是 setLevel(serverLevel)。）
                int before = buf.readerIndex();
                client.readFromStream(buf);
                if (buf.readerIndex() == before) {
                    helper.fail(id + " readFromStream 没有消费任何字节 —— 同步数据是空的");
                    return;
                }

                Item serverItem = server.getCellItem(slot);
                if (serverItem == null) {
                    helper.fail(id + " 服务端自己都没读到元件（测试前提不成立）");
                    return;
                }
                Item clientItem = client.getCellItem(slot);
                if (clientItem != serverItem) {
                    helper.fail(id + " 客户端看到的元件是 " + clientItem + "，服务端是 " + serverItem
                            + " —— 插入磁盘后外观不会变化（writeToStream/readFromStream 没同步物品）");
                    return;
                }
                // 其他槽位必须是空的，避免"全部格子都画上元件"
                for (int s = 0; s < slots; s++) {
                    if (s != slot && client.getCellItem(s) != null) {
                        helper.fail(id + " 槽 " + s + " 在客户端意外有元件（应为空）");
                        return;
                    }
                }
            }
            helper.succeed();
        });
    }
}
