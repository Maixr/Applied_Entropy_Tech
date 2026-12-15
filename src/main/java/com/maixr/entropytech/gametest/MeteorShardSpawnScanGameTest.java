package com.maixr.entropytech.gametest;

import java.util.function.IntPredicate;

import com.maixr.entropytech.EntropyTech;
import com.maixr.entropytech.content.items.MeteorShardItem;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 传送落点扫描（{@link MeteorShardItem#scanForSpawnY}）的回归测试。
 *
 * <p>存在的理由是一个真实事故：落点用高度图算，而目标区块没生成时高度图返回世界底部，
 * 玩家被直接扔到基岩层然后掉进虚空。
 *
 * <p>这里用「哪一层是实心」这一个事实推出两个谓词（脚下实心 / 会挡人），
 * 避免手工写两套互相矛盾的判断 —— 上一版就是这么把三个用例写错的。
 */
@GameTestHolder(EntropyTech.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MeteorShardSpawnScanGameTest {

    private MeteorShardSpawnScanGameTest() {
    }

    private static IntPredicate below(IntPredicate solidBlock) {
        return y -> solidBlock.test(y - 1);
    }

    /** 超平坦：-64~-62 是实心，-61 起是空气 → 从生成器建议的 -61 直接落地。 */
    @GameTest(template = "empty")
    public static void flatSurface(GameTestHelper helper) {
        IntPredicate solid = y -> y >= -64 && y <= -62;
        int y = MeteorShardItem.scanForSpawnY(-61, 320, below(solid), solid);
        if (y != -61) {
            helper.fail("超平坦应从 -61 直接落地，实际算成 " + y);
            return;
        }
        helper.succeed();
    }

    /** 落点被埋：-64~0 全是实心，必须一路爬到 y=1。 */
    @GameTest(template = "empty")
    public static void buriedMustRiseToSurface(GameTestHelper helper) {
        IntPredicate solid = y -> y >= -64 && y <= 0;
        int y = MeteorShardItem.scanForSpawnY(-61, 320, below(solid), solid);
        if (y != 1) {
            helper.fail("被埋 61 格时应该爬到 y=1，实际算出 " + y);
            return;
        }
        helper.succeed();
    }

    /** 头顶被挡：地面上方一格悬着方块，必须再抬一格到 -58。 */
    @GameTest(template = "empty")
    public static void blockedHeadKeepsRising(GameTestHelper helper) {
        IntPredicate solid = y -> (y >= -64 && y <= -61) || y == -59;
        int y = MeteorShardItem.scanForSpawnY(-60, 320, below(solid), solid);
        if (y != -58) {
            helper.fail("头顶被挡时应落到 -58，实际算出 " + y);
            return;
        }
        helper.succeed();
    }

    /** 虚空：整列没有实心方块 → 必须返回 -1，让调用方铺垫脚石，而不是把人扔下去。 */
    @GameTest(template = "empty")
    public static void voidColumnReturnsMinusOne(GameTestHelper helper) {
        IntPredicate solid = y -> false;
        int y = MeteorShardItem.scanForSpawnY(-61, 320, below(solid), solid);
        if (y != -1) {
            helper.fail("虚空列应返回 -1（触发铺垫脚石），实际返回 " + y);
            return;
        }
        helper.succeed();
    }

    /**
     * 反例：结果必须随起始高度变化，且**负 Y 不能被夹到 1**。
     * 上一版函数里写了 Math.max(startY, 1)，这一条会直接红。
     */
    @GameTest(template = "empty")
    public static void startHeightIsRespected(GameTestHelper helper) {
        // 地面在下面，另有一块悬空岛在 y=100
        IntPredicate solid = y -> (y >= -64 && y <= -62) || y == 100;
        int fromSurface = MeteorShardItem.scanForSpawnY(-61, 320, below(solid), solid);
        int fromIsland = MeteorShardItem.scanForSpawnY(101, 320, below(solid), solid);
        if (fromSurface != -61) {
            helper.fail("负 Y 起步的结果是 " + fromSurface + "，应为 -61（负 Y 被夹到 1 了？）");
            return;
        }
        if (fromIsland != 101) {
            helper.fail("从 101 起步的结果是 " + fromIsland + "，应为 101");
            return;
        }
        helper.succeed();
    }
}
