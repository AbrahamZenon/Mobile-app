package com.mad.goaltracker.gamification;

import com.mad.goaltracker.models.WheelReward;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RetentionMechanicsTest {

    @Test
    public void testStreakMultiplierAndDoubleXpCombo() {
        assertEquals(0, DailyCheckInHelper.getStreakBonusPercent(2));
        assertEquals(10, DailyCheckInHelper.getStreakBonusPercent(3));
        assertEquals(25, DailyCheckInHelper.getStreakBonusPercent(7));
        assertEquals(50, DailyCheckInHelper.getStreakBonusPercent(14));

        // Base 20 XP, Streak 7 (+25% = 25 XP), no Double XP -> 25 XP
        assertEquals(25, DailyCheckInHelper.computeEffectiveActionXp(20, 7, false));
        // Base 20 XP, Streak 7 (+25% = 25 XP) + Double XP (x2) -> 50 XP
        assertEquals(50, DailyCheckInHelper.computeEffectiveActionXp(20, 7, true));
    }

    @Test
    public void testWheelPitySystem_GuaranteesRareAtFifthSpin() {
        WheelReward normal = WheelRewardCatalog.pickRewardWithPity(0, 0.0);
        assertFalse(WheelRewardCatalog.isRareReward(normal));

        WheelReward pityLow = WheelRewardCatalog.pickRewardWithPity(4, 0.0);
        WheelReward pityHigh = WheelRewardCatalog.pickRewardWithPity(4, 0.99);
        assertTrue(WheelRewardCatalog.isRareReward(pityLow));
        assertTrue(WheelRewardCatalog.isRareReward(pityHigh));
    }

    @Test
    public void testExpandedRankTitles() {
        assertEquals("Tinh Anh", XpLevelCalculator.getRankTitleForLevel(6));
        assertEquals("Đại Sư", XpLevelCalculator.getRankTitleForLevel(7));
        assertEquals("Chinh Phục", XpLevelCalculator.getRankTitleForLevel(8));
        assertEquals("Kỳ Lân", XpLevelCalculator.getRankTitleForLevel(9));
        assertEquals("Huyền Thoại", XpLevelCalculator.getRankTitleForLevel(10));
    }
}
