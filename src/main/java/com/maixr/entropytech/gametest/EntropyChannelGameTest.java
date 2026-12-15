package com.maixr.entropytech.gametest;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.entropy.EntropyKey;
import com.maixr.entropytech.content.entropy.EntropyKeyType;
import com.maixr.entropytech.content.entropy.EntropyKeys;
import com.maixr.entropytech.content.entropy.EntropyVariant;
import com.maixr.entropytech.registry.EntropyItems;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.AEKeyTypes;

import io.netty.buffer.Unpooled;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 「熵」存储通道的回归测试。
 *
 * <p>覆盖：类型注册、5 个变体、单位/密度、恒熵元件的类型上限与过滤、
 * 存档与网络序列化的往返一致性。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EntropyChannelGameTest {

    private EntropyChannelGameTest() {
    }

    /** 类型必须真的注册进 AE2 的注册表（不是只 new 出来一个对象）。 */
    @GameTest(template = "empty")
    public static void keyTypeRegistered(GameTestHelper helper) {
        AEKeyType byId = AEKeyTypes.get(EntropyKeyType.ID);
        if (byId == null) {
            helper.fail("AEKeyTypes.get(" + EntropyKeyType.ID + ") 返回 null —— 类型没注册进去");
            return;
        }
        if (byId != EntropyKeyType.INSTANCE) {
            helper.fail("注册表里取回的不是同一个实例");
            return;
        }
        if (!byId.getKeyClass().equals(EntropyKey.class)) {
            helper.fail("keyClass 不对: " + byId.getKeyClass());
            return;
        }
        helper.succeed();
    }

    /** 单位符号 S、8 熵/字节、5 个变体。 */
    @GameTest(template = "empty")
    public static void typeMetadata(GameTestHelper helper) {
        EntropyKeyType type = EntropyKeyType.INSTANCE;
        if (!"S".equals(type.getUnitSymbol())) {
            helper.fail("单位符号应为 S，实际 " + type.getUnitSymbol());
            return;
        }
        if (type.getAmountPerByte() != 8) {
            helper.fail("每字节应为 8 熵，实际 " + type.getAmountPerByte());
            return;
        }
        if (EntropyKeys.all().size() != EntropyVariant.values().length) {
            helper.fail("熵键数量与变体数量不一致");
            return;
        }
        if (EntropyVariant.values().length != 5) {
            helper.fail("需求是 5 个变体，实际 " + EntropyVariant.values().length);
            return;
        }
        for (EntropyKey key : EntropyKeys.all()) {
            if (!key.getId().getNamespace().equals(EntropyTech.MOD_ID)) {
                helper.fail("熵 key 的命名空间不对: " + key.getId());
                return;
            }
            if (!key.getType().equals(type)) {
                helper.fail(key.getId() + " 的 getType() 不是熵类型");
                return;
            }
        }
        helper.succeed();
    }

    /** 存档 / 网络序列化往返。 */
    @GameTest(template = "empty")
    public static void serializationRoundTrip(GameTestHelper helper) {
        var level = helper.getLevel();
        for (EntropyKey key : EntropyKeys.all()) {
            var tag = key.toTag(level.registryAccess());
            var restored = EntropyKeyType.INSTANCE.loadKeyFromTag(level.registryAccess(), tag);
            if (!key.equals(restored)) {
                helper.fail("NBT 往返失败: " + key.getId() + " -> " + restored);
                return;
            }

            var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
            key.writeToPacket(buf);
            var fromPacket = EntropyKeyType.INSTANCE.readFromPacket(buf);
            if (!key.equals(fromPacket)) {
                helper.fail("网络包往返失败: " + key.getId() + " -> " + fromPacket);
                return;
            }
        }
        helper.succeed();
    }

    /** 恒熵元件：3 种类型上限、只收熵。 */
    @GameTest(template = "empty")
    public static void storageCellFilters(GameTestHelper helper) {
        ItemStack cell = new ItemStack(EntropyItems.entropyStorageCell(0).get());
        var item = (com.maixr.entropytech.content.entropy.EntropyStorageCell) cell.getItem();

        if (item.getKeyType() != EntropyKeyType.INSTANCE) {
            helper.fail("恒熵元件的 keyType 不是熵类型");
            return;
        }
        if (item.getTotalTypes(cell) != 3) {
            helper.fail("需求是每个元件 3 种类型，实际 " + item.getTotalTypes(cell));
            return;
        }
        if (item.getBytes(cell) <= 0) {
            helper.fail("元件容量 <= 0");
            return;
        }

        // 物品不该被收
        if (!item.isBlackListed(cell, AEItemKey.of(net.minecraft.world.item.Items.DIRT))) {
            helper.fail("恒熵元件竟然接受物品（泥土）");
            return;
        }
        // 熵应该被收
        for (EntropyKey key : EntropyKeys.all()) {
            if (item.isBlackListed(cell, key)) {
                helper.fail("恒熵元件拒绝了熵: " + key.getId());
                return;
            }
        }
        helper.succeed();
    }

    /** 五档恒熵元件：档位越高字节越多，但类型上限恒为 3。 */
    @GameTest(template = "empty")
    public static void storageCellTiers(GameTestHelper helper) {
        if (EntropyItems.ENTROPY_STORAGE_CELLS.size() != 5) {
            helper.fail("恒熵元件应为 5 档，实际 " + EntropyItems.ENTROPY_STORAGE_CELLS.size());
            return;
        }
        int previousBytes = -1;
        for (int i = 0; i < EntropyItems.ENTROPY_STORAGE_CELLS.size(); i++) {
            var def = EntropyItems.entropyStorageCell(i);
            ItemStack cell = new ItemStack(def.get());
            var item = (com.maixr.entropytech.content.entropy.EntropyStorageCell) cell.getItem();
            int bytes = item.getBytes(cell);
            if (bytes <= previousBytes) {
                helper.fail("第 " + i + " 档容量没有递增: " + bytes + " <= " + previousBytes);
                return;
            }
            if (item.getTotalTypes(cell) != 3) {
                helper.fail("第 " + i + " 档类型上限应为 3，实际 " + item.getTotalTypes(cell));
                return;
            }
            previousBytes = bytes;
        }
        helper.succeed();
    }

    /** 未知变体 id 必须被拒绝，而不是悄悄生成一个空键。 */
    @GameTest(template = "empty")
    public static void unknownVariantRejected(GameTestHelper helper) {
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putString(EntropyKey.TAG_VARIANT, "entropy_tech:not_a_real_entropy");
        var loaded = EntropyKeyType.INSTANCE.loadKeyFromTag(helper.getLevel().registryAccess(), tag);
        if (loaded != null) {
            helper.fail("未知熵变体应返回 null，实际 " + loaded);
            return;
        }
        if (EntropyKeys.exists(ResourceLocation.parse("entropy_tech:not_a_real_entropy"))) {
            helper.fail("未知熵变体不该存在");
            return;
        }
        helper.succeed();
    }
}