package com.maixr.entropytech.gametest;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.meteor.CatalystRoomBlockEntity;
import com.maixr.entropytech.content.meteor.CentrifugalDegradationRoomBlockEntity;
import com.maixr.entropytech.content.meteor.MeteorBreedingChamberBlockEntity;
import com.maixr.entropytech.registry.EntropyBlockEntities;
import com.maixr.entropytech.registry.EntropyBlocks;

import java.util.EnumSet;

import appeng.api.orientation.RelativeSide;
import appeng.core.definitions.AEItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * 2026-12-10 用户报障的回归测试（0.18.0）：
 * 「无法被管道抽入抽出」「SFM 无法识别 / 无法输入输出」「输入槽没有过滤」。
 *
 * <h2>覆盖的 7 条验收项</h2>
 * <ol>
 *   <li>每台机器每个面 {@code Capabilities.ItemHandler.BLOCK} 非 null；</li>
 *   <li>合法输入（活性陨 / 陨铁 / 陨石粉）插入成功；</li>
 *   <li>非法物品（{@code minecraft:dirt}）插入被拒 —— 这就是「配方驱动过滤」；</li>
 *   <li>输出槽可抽、输入槽不可抽；</li>
 *   <li>输出槽的可抽面由机器自己的 {@code allowedOutputs} 决定；</li>
 *   <li>催化室可灌水 / 岩浆，非白名单流体被拒；</li>
 *   <li>存档往返（{@code saveAdditional} → 新 BE {@code loadTag}）物品还在。</li>
 * </ol>
 *
 * <p>槽位下标（对外 handler 的角度 = 机器槽位数组的下标，见 {@code docs/ARCHITECTURE.md}）：
 * <ul>
 *   <li>催生室：输入 0/1，输出 2..17</li>
 *   <li>繁育仓：输入 0/1/2，输出 3</li>
 *   <li>离心室：输入 0，输出 1..14</li>
 * </ul>
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MeteorMachineCapabilityGameTest {

    private static final String EMPTY = "empty";
    private static final BlockPos POS = new BlockPos(1, 1, 1);

    private MeteorMachineCapabilityGameTest() {
    }

    private static Item item(String path) {
        return BuiltInRegistries.ITEM.get(EntropyTech.id(path));
    }

    private static ItemStack living(int count) {
        return new ItemStack(item("living_yunkuang"), count);
    }

    private static ItemStack meteorIron(int count) {
        return new ItemStack(item("meteor_iron"), count);
    }

    /** 富陨池里的矿（{@code catalyst_room_rich_meteor_gold}），用于富陨催生室的期望槽。 */
    private static ItemStack meteorGold(int count) {
        return new ItemStack(item("meteor_gold"), count);
    }

    private static IItemHandler handlerAt(GameTestHelper helper, BlockPos pos, Direction side) {
        return helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(pos), side);
    }

    /** 1) 每台机器（贫/富催生室、繁育仓、离心室）每个面都必须暴露物品能力。 */
    @GameTest(template = EMPTY)
    public static void itemCapabilityPresentOnEveryFace(GameTestHelper helper) {
        var blocks = new net.minecraft.world.level.block.Block[] {
                EntropyBlocks.POOR_METEOR_CATALYST_ROOM.block(),
                EntropyBlocks.RICH_METEOR_CATALYST_ROOM.block(),
                EntropyBlocks.METEOR_BREEDING_CHAMBER.block(),
                EntropyBlocks.CENTRIFUGAL_DEGRADATION_ROOM.block(),
        };
        for (int i = 0; i < blocks.length; i++) {
            BlockPos pos = POS.offset(i, 0, 0);
            helper.setBlock(pos, blocks[i]);
            for (Direction side : Direction.values()) {
                if (handlerAt(helper, pos, side) == null) {
                    helper.fail(blocks[i].getName().getString() + " 的 " + side + " 面没有物品能力");
                    return;
                }
            }
            // 不带方向的查询（部分管道 / SFM 的探测会这样问）同样要有
            if (handlerAt(helper, pos, null) == null) {
                helper.fail(blocks[i].getName().getString() + " 的无方向查询没有物品能力");
                return;
            }
        }
        helper.succeed();
    }

    /** 2) + 3) 催生室：活性陨可插、期望槽只收本档位能产出的陨孕矿、脏土一律拒绝。 */
    @GameTest(template = EMPTY)
    public static void catalystRoomAcceptsOnlyRecipeInputs(GameTestHelper helper) {
        helper.setBlock(POS, EntropyBlocks.RICH_METEOR_CATALYST_ROOM.block());
        IItemHandler h = handlerAt(helper, POS, Direction.UP);
        if (h == null) {
            helper.fail("催化室没有物品能力");
            return;
        }
        var be = helper.getBlockEntity(POS);
        if (!(be instanceof CatalystRoomBlockEntity room)) {
            helper.fail("方块实体类型不对：" + be);
            return;
        }
        if (h.getSlots() != CatalystRoomBlockEntity.SLOTS) {
            helper.fail("对外 handler 槽位数应为 " + CatalystRoomBlockEntity.SLOTS + "（输入 "
                    + CatalystRoomBlockEntity.INPUT_SLOT_COUNT + " + 输出 "
                    + CatalystRoomBlockEntity.OUTPUT_SLOT_COUNT + "），实际 " + h.getSlots());
            return;
        }

        // 合法：活性陨（槽 0）
        ItemStack rest = h.insertItem(CatalystRoomBlockEntity.ACTIVE_SLOT, living(4), false);
        if (!rest.isEmpty()) {
            helper.fail("活性陨应被槽 0 接受，却退回 " + rest);
            return;
        }
        if (room.getInventory().getStackInSlot(CatalystRoomBlockEntity.ACTIVE_SLOT).getCount() != 4) {
            helper.fail("插入后槽 0 数量不对："
                    + room.getInventory().getStackInSlot(CatalystRoomBlockEntity.ACTIVE_SLOT));
            return;
        }

        // 合法：期望槽只收「本档位配方能产出」的陨孕矿（富陨池里有 meteor_gold）
        ItemStack expected = meteorGold(2);
        if (!h.insertItem(CatalystRoomBlockEntity.EXPECTED_SLOT, expected.copy(), false).isEmpty()) {
            helper.fail("富陨池里的陨金应被期望槽接受");
            return;
        }
        // 反例：meteor_iron 只属于贫陨池，富陨催生室的期望槽必须拒收。
        // 注意 IItemHandler#insertItem 返回的是「<b>没插进去的剩余</b>」：
        // 剩余 == 原数量 才是"被拒"，剩余为空才是"被接受"。
        ItemStack ironLeftover = h.insertItem(CatalystRoomBlockEntity.EXPECTED_SLOT, meteorIron(1), false);
        if (ironLeftover.getCount() != 1) {
            helper.fail("富陨催生室的期望槽收下了贫陨池的陨铁（只退回 " + ironLeftover.getCount()
                    + "/1）—— 期望槽不是按档位配方过滤的");
            return;
        }

        // 非法：脏土进输入段任何一格都必须被拒，且槽位不变
        for (int slot = 0; slot < CatalystRoomBlockEntity.INPUT_SLOT_COUNT; slot++) {
            ItemStack before = room.getInventory().getStackInSlot(slot).copy();
            ItemStack dirt = new ItemStack(Items.DIRT, 3);
            ItemStack rejected = h.insertItem(slot, dirt, false);
            if (rejected.getCount() != dirt.getCount()) {
                helper.fail("槽 " + slot + " 接受了脏土（退回 " + rejected + "）—— 配方驱动过滤失效");
                return;
            }
            if (!ItemStack.matches(before, room.getInventory().getStackInSlot(slot))) {
                helper.fail("拒绝脏土后槽 " + slot + " 的内容被改了");
                return;
            }
        }
        helper.succeed();
    }

    /** 2) + 3) 繁育仓：活性陨 + 陨石粉可插、脏土被拒。 */
    @GameTest(template = EMPTY)
    public static void breedingChamberAcceptsOnlyRecipeInputs(GameTestHelper helper) {
        helper.setBlock(POS, EntropyBlocks.METEOR_BREEDING_CHAMBER.block());
        IItemHandler h = handlerAt(helper, POS, Direction.NORTH);
        if (h == null) {
            helper.fail("繁育仓没有物品能力");
            return;
        }
        var be = helper.getBlockEntity(POS);
        if (!(be instanceof MeteorBreedingChamberBlockEntity room)) {
            helper.fail("方块实体类型不对：" + be);
            return;
        }
        if (h.getSlots() != MeteorBreedingChamberBlockEntity.SLOTS) {
            helper.fail("对外 handler 槽位数应为 " + MeteorBreedingChamberBlockEntity.SLOTS + "，实际 " + h.getSlots());
            return;
        }

        if (!h.insertItem(0, living(4), false).isEmpty()) {
            helper.fail("活性陨应被繁育仓槽 0 接受");
            return;
        }
        ItemStack dust = new ItemStack(AEItems.SKY_DUST.get(), 4);
        if (!h.insertItem(MeteorBreedingChamberBlockEntity.DUST_SLOT, dust, false).isEmpty()) {
            helper.fail("陨石粉应被繁育仓槽 " + MeteorBreedingChamberBlockEntity.DUST_SLOT + " 接受");
            return;
        }
        for (int slot = 0; slot < MeteorBreedingChamberBlockEntity.INPUT_SLOT_COUNT; slot++) {
            ItemStack before = room.getInventory().getStackInSlot(slot).copy();
            // insertItem 返回「没插进去的剩余」：整份退回（count == 2）才算被拒
            ItemStack rejected = h.insertItem(slot, new ItemStack(Items.DIRT, 2), false);
            if (rejected.getCount() != 2) {
                helper.fail("繁育仓槽 " + slot + " 接受了脏土（只退回 " + rejected.getCount() + "/2）");
                return;
            }
            if (!ItemStack.matches(before, room.getInventory().getStackInSlot(slot))) {
                helper.fail("拒绝脏土后繁育仓槽 " + slot + " 的内容被改了");
                return;
            }
        }
        helper.succeed();
    }

    /** 2) + 3) 离心室：陨铁可插、脏土被拒。 */
    @GameTest(template = EMPTY)
    public static void centrifugalRoomAcceptsOnlyRecipeInputs(GameTestHelper helper) {
        helper.setBlock(POS, EntropyBlocks.CENTRIFUGAL_DEGRADATION_ROOM.block());
        IItemHandler h = handlerAt(helper, POS, Direction.WEST);
        if (h == null) {
            helper.fail("离心室没有物品能力");
            return;
        }
        var be = helper.getBlockEntity(POS);
        if (!(be instanceof CentrifugalDegradationRoomBlockEntity room)) {
            helper.fail("方块实体类型不对：" + be);
            return;
        }
        if (h.getSlots() != CentrifugalDegradationRoomBlockEntity.SLOTS) {
            helper.fail("对外 handler 槽位数应为 " + CentrifugalDegradationRoomBlockEntity.SLOTS
                    + "，实际 " + h.getSlots());
            return;
        }
        if (!h.insertItem(CentrifugalDegradationRoomBlockEntity.INPUT_SLOT, meteorIron(4), false).isEmpty()) {
            helper.fail("陨铁应被离心室输入槽接受");
            return;
        }
        ItemStack before = room.getInventory()
                .getStackInSlot(CentrifugalDegradationRoomBlockEntity.INPUT_SLOT).copy();
        // insertItem 返回「没插进去的剩余」：整份退回（count == 2）才算被拒
        ItemStack rejected = h.insertItem(CentrifugalDegradationRoomBlockEntity.INPUT_SLOT,
                new ItemStack(Items.DIRT, 2), false);
        if (rejected.getCount() != 2) {
            helper.fail("离心室输入槽接受了脏土（只退回 " + rejected.getCount() + "/2）");
            return;
        }
        if (!ItemStack.matches(before, room.getInventory()
                .getStackInSlot(CentrifugalDegradationRoomBlockEntity.INPUT_SLOT))) {
            helper.fail("拒绝脏土后离心室输入槽内容被改了");
            return;
        }
        helper.succeed();
    }

    /** 4) 输出槽可抽、输入槽不可抽（三台机器一起验）。 */
    @GameTest(template = EMPTY)
    public static void outputsExtractableInputsNot(GameTestHelper helper) {
        // --- 催生室：输出从槽 2 开始
        helper.setBlock(POS, EntropyBlocks.RICH_METEOR_CATALYST_ROOM.block());
        if (!checkInputLockedOutputOpen(helper, POS, CatalystRoomBlockEntity.ACTIVE_SLOT,
                CatalystRoomBlockEntity.OUTPUT_FIRST, meteorIron(5), "催生室")) {
            return;
        }
        // --- 繁育仓：输入 0..2，输出 3
        BlockPos breeding = POS.offset(0, 0, 2);
        helper.setBlock(breeding, EntropyBlocks.METEOR_BREEDING_CHAMBER.block());
        if (!checkInputLockedOutputOpen(helper, breeding, 0,
                MeteorBreedingChamberBlockEntity.OUTPUT_FIRST, living(5), "繁育仓")) {
            return;
        }
        // --- 离心室：输入 0，输出 1..14
        BlockPos centrifugal = POS.offset(0, 0, 4);
        helper.setBlock(centrifugal, EntropyBlocks.CENTRIFUGAL_DEGRADATION_ROOM.block());
        if (!checkInputLockedOutputOpen(helper, centrifugal, CentrifugalDegradationRoomBlockEntity.INPUT_SLOT,
                CentrifugalDegradationRoomBlockEntity.OUTPUT_FIRST, meteorIron(5), "离心室")) {
            return;
        }
        helper.succeed();
    }

    /**
     * 往 {@code inputSlot} 与 {@code outputSlot} 各塞一份物品，然后：
     * 输入必须抽不出来；输出必须抽得出来且槽位减少。
     */
    private static boolean checkInputLockedOutputOpen(GameTestHelper helper, BlockPos pos, int inputSlot,
            int outputSlot, ItemStack sample, String name) {
        IItemHandler h = handlerAt(helper, pos, Direction.UP);
        if (h == null) {
            helper.fail(name + " 没有物品能力");
            return false;
        }
        var be = helper.getBlockEntity(pos);
        if (!(be instanceof appeng.blockentity.grid.AENetworkedPoweredBlockEntity powered)) {
            helper.fail(name + " 的方块实体不是 AE 电力机器：" + be);
            return false;
        }
        var inv = powered.getInternalInventory();
        inv.setItemDirect(inputSlot, sample.copy());
        inv.setItemDirect(outputSlot, sample.copy());

        ItemStack fromInput = h.extractItem(inputSlot, 1, false);
        if (!fromInput.isEmpty()) {
            helper.fail(name + " 从输入槽 " + inputSlot + " 抽出了 " + fromInput + "（反应物保护失效）");
            return false;
        }
        ItemStack fromOutput = h.extractItem(outputSlot, 1, false);
        if (fromOutput.isEmpty()) {
            helper.fail(name + " 从输出槽 " + outputSlot + " 抽不出东西（管道 / SFM 的核心症状）");
            return false;
        }
        if (inv.getStackInSlot(outputSlot).getCount() != sample.getCount() - 1) {
            helper.fail(name + " 抽取后输出槽数量不对：" + inv.getStackInSlot(outputSlot));
            return false;
        }
        return true;
    }

    /** 5) 输出槽能不能被抽，要由机器自己的「输出方向」决定。 */
    @GameTest(template = EMPTY)
    public static void extractionFollowsConfiguredOutputSides(GameTestHelper helper) {
        helper.setBlock(POS, EntropyBlocks.METEOR_BREEDING_CHAMBER.block());
        var be = helper.getBlockEntity(POS);
        if (!(be instanceof MeteorBreedingChamberBlockEntity room)) {
            helper.fail("方块实体类型不对：" + be);
            return;
        }
        ItemStack sample = living(5);
        java.util.function.BiFunction<Direction, String, Boolean> tryExtract = (side, tag) -> {
            IItemHandler h = handlerAt(helper, POS, side);
            if (h == null) {
                helper.fail(tag + "：" + side + " 面没有物品能力");
                return false;
            }
            room.getInventory().setItemDirect(MeteorBreedingChamberBlockEntity.OUTPUT_FIRST, sample.copy());
            ItemStack got = h.extractItem(MeteorBreedingChamberBlockEntity.OUTPUT_FIRST, 1, false);
            return !got.isEmpty();
        };

        // 只留 TOP：UP 可抽、DOWN 不可抽（水平朝向策略下 TOP 恒为 UP）
        room.updateOutputSides(EnumSet.of(RelativeSide.TOP));
        if (!tryExtract.apply(Direction.UP, "TOP 已打开")) {
            helper.fail("只开 TOP 时 UP 面却抽不出产物");
            return;
        }
        if (tryExtract.apply(Direction.DOWN, "TOP 已打开")) {
            helper.fail("只开 TOP 时 DOWN 面竟然能抽产物 —— 输出方向没有作用到物品能力上");
            return;
        }

        // 全部关掉时面板语义是「全开」（updateOutputSides 把空集收敛成全开）
        room.updateOutputSides(EnumSet.noneOf(RelativeSide.class));
        if (!tryExtract.apply(Direction.DOWN, "空集收敛为全开")) {
            helper.fail("输出方向为空集时应收敛为全开，但 DOWN 面抽不出产物");
            return;
        }
        helper.succeed();
    }

    /** 6) 催化室流体能力：水 / 岩浆可灌，非白名单流体被拒。 */
    @GameTest(template = EMPTY)
    public static void catalystRoomFluidAcceptsWaterAndLavaOnly(GameTestHelper helper) {
        helper.setBlock(POS, EntropyBlocks.RICH_METEOR_CATALYST_ROOM.block());
        IFluidHandler tank = helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,
                helper.absolutePos(POS), Direction.UP);
        if (tank == null) {
            helper.fail("催化室没有流体能力");
            return;
        }
        var be = helper.getBlockEntity(POS);
        if (!(be instanceof CatalystRoomBlockEntity room)) {
            helper.fail("方块实体类型不对：" + be);
            return;
        }

        int water = tank.fill(new FluidStack(Fluids.WATER, 1_000), IFluidHandler.FluidAction.EXECUTE);
        if (water != 1_000) {
            helper.fail("水应被全部接受，实际 " + water);
            return;
        }
        tank.drain(1_000, IFluidHandler.FluidAction.EXECUTE);
        if (room.getFluidAmount() != 0) {
            helper.fail("排水后应为 0，实际 " + room.getFluidAmount());
            return;
        }

        int lava = tank.fill(new FluidStack(Fluids.LAVA, 1_000), IFluidHandler.FluidAction.EXECUTE);
        if (lava != 1_000) {
            helper.fail("岩浆应被全部接受，实际 " + lava);
            return;
        }
        tank.drain(1_000, IFluidHandler.FluidAction.EXECUTE);

        // 非法：流动水（白名单只认 Fluids.WATER / Fluids.LAVA 这两个源流体）
        int flowing = tank.fill(new FluidStack(Fluids.FLOWING_WATER, 1_000), IFluidHandler.FluidAction.EXECUTE);
        if (flowing != 0) {
            helper.fail("非白名单流体（流动水）竟然被接受了 " + flowing + " mB —— 流体过滤失效");
            return;
        }
        if (room.getFluidAmount() != 0) {
            helper.fail("拒绝非法流体后槽内应为 0，实际 " + room.getFluidAmount());
            return;
        }
        helper.succeed();
    }

    /** 7) 存档兼容：往槽里放东西 → saveAdditional → 新 BE loadTag → 物品还在。 */
    @GameTest(template = EMPTY)
    public static void slotContentsSurviveSaveLoad(GameTestHelper helper) {
        helper.setBlock(POS, EntropyBlocks.RICH_METEOR_CATALYST_ROOM.block());
        var be = helper.getBlockEntity(POS);
        if (!(be instanceof CatalystRoomBlockEntity room)) {
            helper.fail("方块实体类型不对：" + be);
            return;
        }
        ItemStack living = living(7);
        ItemStack expected = meteorIron(3);
        ItemStack output = meteorIron(9);
        room.getInventory().setItemDirect(CatalystRoomBlockEntity.ACTIVE_SLOT, living.copy());
        room.getInventory().setItemDirect(CatalystRoomBlockEntity.EXPECTED_SLOT, expected.copy());
        room.getInventory().setItemDirect(CatalystRoomBlockEntity.OUTPUT_FIRST, output.copy());

        CompoundTag tag = new CompoundTag();
        room.saveAdditional(tag, helper.getLevel().registryAccess());
        if (!tag.contains("inv")) {
            helper.fail("saveAdditional 里没有 inv 键 —— 槽位内容没有持久化");
            return;
        }

        var reloaded = new CatalystRoomBlockEntity(
                EntropyBlockEntities.RICH_METEOR_CATALYST_ROOM.get(), POS, helper.getBlockState(POS));
        reloaded.loadTag(tag, helper.getLevel().registryAccess());

        assertStack(helper, "槽 0（活性陨）", living, reloaded.getInventory().getStackInSlot(0));
        assertStack(helper, "槽 1（期望槽）", expected, reloaded.getInventory().getStackInSlot(1));
        assertStack(helper, "槽 2（输出）", output,
                reloaded.getInventory().getStackInSlot(CatalystRoomBlockEntity.OUTPUT_FIRST));

        // 繁育仓与离心室同一套机制，顺手各验一格
        BlockPos breeding = POS.offset(2, 0, 0);
        helper.setBlock(breeding, EntropyBlocks.METEOR_BREEDING_CHAMBER.block());
        var bbe = helper.getBlockEntity(breeding);
        if (!(bbe instanceof MeteorBreedingChamberBlockEntity breedingRoom)) {
            helper.fail("繁育仓方块实体类型不对：" + bbe);
            return;
        }
        breedingRoom.getInventory().setItemDirect(MeteorBreedingChamberBlockEntity.DUST_SLOT,
                new ItemStack(AEItems.SKY_DUST.get(), 5));
        CompoundTag btag = new CompoundTag();
        breedingRoom.saveAdditional(btag, helper.getLevel().registryAccess());
        var reBreeding = new MeteorBreedingChamberBlockEntity(
                EntropyBlockEntities.METEOR_BREEDING_CHAMBER.get(), breeding, helper.getBlockState(breeding));
        reBreeding.loadTag(btag, helper.getLevel().registryAccess());
        if (reBreeding.getInventory().getStackInSlot(MeteorBreedingChamberBlockEntity.DUST_SLOT)
                .getCount() != 5) {
            helper.fail("繁育仓读档后陨石粉丢失："
                    + reBreeding.getInventory().getStackInSlot(MeteorBreedingChamberBlockEntity.DUST_SLOT));
            return;
        }

        BlockPos centrifugal = POS.offset(4, 0, 0);
        helper.setBlock(centrifugal, EntropyBlocks.CENTRIFUGAL_DEGRADATION_ROOM.block());
        var cbe = helper.getBlockEntity(centrifugal);
        if (!(cbe instanceof CentrifugalDegradationRoomBlockEntity centRoom)) {
            helper.fail("离心室方块实体类型不对：" + cbe);
            return;
        }
        centRoom.getInventory().setItemDirect(CentrifugalDegradationRoomBlockEntity.OUTPUT_FIRST, output.copy());
        CompoundTag ctag = new CompoundTag();
        centRoom.saveAdditional(ctag, helper.getLevel().registryAccess());
        var reCent = new CentrifugalDegradationRoomBlockEntity(
                EntropyBlockEntities.CENTRIFUGAL_DEGRADATION_ROOM.get(), centrifugal,
                helper.getBlockState(centrifugal));
        reCent.loadTag(ctag, helper.getLevel().registryAccess());
        assertStack(helper, "离心室槽 1（输出）", output,
                reCent.getInventory().getStackInSlot(CentrifugalDegradationRoomBlockEntity.OUTPUT_FIRST));

        helper.succeed();
    }

    private static void assertStack(GameTestHelper helper, String what, ItemStack expected, ItemStack actual) {
        if (actual.isEmpty() || actual.getCount() != expected.getCount()
                || !ItemStack.isSameItemSameComponents(actual, expected)) {
            helper.fail(what + " 读档后不对：期望 " + expected + "，实际 " + actual);
        }
    }
}
