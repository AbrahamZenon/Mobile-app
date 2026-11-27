package com.mad.goaltracker.gamification;

import com.mad.goaltracker.models.WheelReward;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class WheelAndShieldTest {

    @Test
    public void testWheelCatalog_WeightsAndWeightedSelection() {
        List<WheelReward> rewards = WheelRewardCatalog.getRewards();
        assertEquals(8, rewards.size());
        assertEquals(100, WheelRewardCatalog.getTotalWeight());
        assertEquals(50, WheelRewardCatalog.SPIN_COST_XP);

        assertEquals(0, WheelRewardCatalog.pickWeightedReward(0.0).getIndex());
        assertEquals(7, WheelRewardCatalog.pickWeightedReward(0.9999).getIndex());

        for (double p = 0.0; p < 1.0; p += 0.05) {
            WheelReward picked = WheelRewardCatalog.pickWeightedReward(p);
            assertNotNull(picked);
            assertTrue(picked.getAmount() > 0);
        }
    }

    @Test
    public void testWheelAngleMath_PointerAlwaysLandsOnTargetSlice() {
        int slices = WheelRewardCatalog.getRewards().size();
        float[] jitters = new float[]{-0.8f, -0.35f, 0f, 0.4f, 0.8f};

        for (int target = 0; target < slices; target++) {
            for (float jitter : jitters) {
                float finalRotation = WheelRewardCatalog.calculateTargetRotation(127f, target, slices, 6, jitter);
                assertTrue(finalRotation > 127f + 6 * 360f - 1f);
                int resolved = WheelRewardCatalog.resolveWinningIndex(finalRotation, slices);
                assertEquals("Target index mismatch for slice " + target + " jitter " + jitter, target, resolved);
            }
        }
    }

    @Test
    public void testStreakShield_ProtectsYesterdayGapAndPreservesStreak() {
        String today = "2026-11-27";
        // User had activity 2, 3, 4 days ago, missed 2026-11-26 (yesterday)
        List<String> activity = Arrays.asList("2026-11-23", "2026-11-24", "2026-11-25");

        // With 1 shield -> freezes 2026-11-26, streak stays 3!
        StreakShieldHelper.ShieldProtectionResult res = StreakShieldHelper.evaluateAutoProtection(
                activity, Collections.emptySet(), 1, today
        );
        assertTrue(res.didProtectAnyDay());
        assertEquals(Collections.singletonList("2026-11-26"), res.getNewlyProtectedDates());
        assertEquals(0, res.getRemainingShields());

        StreakCalculator calc = new StreakCalculator();
        assertEquals(4, calc.getCurrentStreak(res.getCombinedActiveDates(), today));
    }

    @Test
    public void testStreakShield_DoesNotConsumeWhenAliveOrGapTooLarge() {
        String today = "2026-11-27";
        List<String> aliveActivity = Arrays.asList("2026-11-25", "2026-11-26");
        StreakShieldHelper.ShieldProtectionResult aliveRes = StreakShieldHelper.evaluateAutoProtection(
                aliveActivity, Collections.emptySet(), 2, today
        );
        assertFalse(aliveRes.didProtectAnyDay());
        assertEquals(2, aliveRes.getRemainingShields());

        // Missed 2 days (25 & 26) while having only 1 shield -> do not waste the shield!
        List<String> deadActivity = Collections.singletonList("2026-11-24");
        Set<String> emptyShields = new HashSet<>();
        StreakShieldHelper.ShieldProtectionResult deadRes = StreakShieldHelper.evaluateAutoProtection(
                deadActivity, emptyShields, 1, today
        );
        assertFalse(deadRes.didProtectAnyDay());
        assertEquals(1, deadRes.getRemainingShields());
    }

    @Test
    public void testXpLevelCalculator_SixArgIncludesWheelAndBoostBonus() {
        int total = XpLevelCalculator.computeTotalXp(200, 1, 2, 3, 40, 150);
        // 200 + 100 + 30 + 150 + 40 + 150 = 670
        assertEquals(670, total);
    }
}
