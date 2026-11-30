package com.mad.goaltracker.gamification;

import com.mad.goaltracker.models.WheelReward;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RetentionMechanicsTest {

    @Test
    public void testDailyCheckIn_SevenDayEscalationAndReset() {
        // Never checked in -> Day 1 (+10 XP)
        DailyCheckInHelper.CheckInStatus day1 = DailyCheckInHelper.evaluateCheckInStatus("", 0, "2026-11-30");
        assertTrue(day1.canCheckInToday());
        assertEquals(1, day1.getCurrentCycleDay());
        assertEquals(10, day1.getTodayReward().getXpBonus());

        // Checked in yesterday on Day 3 -> Today is Day 4 (Free Spin!)
        DailyCheckInHelper.CheckInStatus day4 = DailyCheckInHelper.evaluateCheckInStatus("2026-11-29", 3, "2026-11-30");
        assertTrue(day4.canCheckInToday());
        assertEquals(4, day4.getCurrentCycleDay());
        assertEquals(1, day4.getTodayReward().getFreeSpins());

        // Checked in yesterday on Day 6 -> Today is Day 7 (60 XP + 1 Shield)
        DailyCheckInHelper.CheckInStatus day7 = DailyCheckInHelper.evaluateCheckInStatus("2026-11-29", 6, "2026-11-30");
        assertTrue(day7.canCheckInToday());
        assertEquals(7, day7.getCurrentCycleDay());
        assertEquals(60, day7.getTodayReward().getXpBonus());
        assertEquals(1, day7.getTodayReward().getStreakShields());

        // Missed a day -> resets back to Day 1
        DailyCheckInHelper.CheckInStatus missed = DailyCheckInHelper.evaluateCheckInStatus("2026-11-27", 5, "2026-11-30");
        assertTrue(missed.canCheckInToday());
        assertEquals(1, missed.getCurrentCycleDay());

        // Already checked in today -> cannot claim twice
        DailyCheckInHelper.CheckInStatus already = DailyCheckInHelper.evaluateCheckInStatus("2026-11-30", 4, "2026-11-30");
        assertFalse(already.canCheckInToday());
        assertEquals(4, already.getCurrentCycleDay());
    }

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
        // Normal pity < 4 allows non-rare reward at random01=0.0 (+25 XP)
        WheelReward normal = WheelRewardCatalog.pickRewardWithPity(0, 0.0);
        assertFalse(WheelRewardCatalog.isRareReward(normal));

        // At pity == 4 (5th spin), MUST return a rare reward even at random01=0.0 or 0.99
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
