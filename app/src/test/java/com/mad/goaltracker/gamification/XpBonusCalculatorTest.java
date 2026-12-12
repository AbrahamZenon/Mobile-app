package com.mad.goaltracker.gamification;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class XpBonusCalculatorTest {

    @Test
    public void goalAndTaskDifficultyBonuses_scaleCorrectly() {
        assertEquals(0, XpBonusCalculator.getGoalDifficultyBonus("Dễ"));
        assertEquals(30, XpBonusCalculator.getGoalDifficultyBonus("Trung bình"));
        assertEquals(75, XpBonusCalculator.getGoalDifficultyBonus("Khó"));
        assertEquals(5, XpBonusCalculator.getTaskDifficultyBonus("Khó"));
        assertEquals(0, XpBonusCalculator.getTaskDifficultyBonus("Dễ"));
    }

    @Test
    public void dailyComboBonus_andLabels_scaleAcrossTasksCompletedToday() {
        assertEquals(0, XpBonusCalculator.getDailyComboBonus(1));
        assertEquals(5, XpBonusCalculator.getDailyComboBonus(2));
        assertEquals(10, XpBonusCalculator.getDailyComboBonus(3));
        assertEquals(15, XpBonusCalculator.getDailyComboBonus(4));
        assertEquals(15, XpBonusCalculator.getDailyComboBonus(8));

        assertEquals("", XpBonusCalculator.getComboLabel(1));
        assertEquals("Combo x2", XpBonusCalculator.getComboLabel(2));
        assertEquals("Combo x3", XpBonusCalculator.getComboLabel(3));
        assertEquals("Combo MAX", XpBonusCalculator.getComboLabel(5));
    }

    @Test
    public void computeActionBreakdown_combinesBonusesAndAwardsDailyGoalOnce() {
        // Base 35 + Diff 5 + Combo 10 + FirstAction 15 = 65 subtotal
        // Streak 7 days (+25%) => Math.round(65 * 0.25) = 16 => 81 afterStreak
        // Double XP active => +81 => 162 beforeDailyGoal
        // todayXpBefore = 20 => 20 + 162 = 182 >= 100 => Daily Goal Bonus +25 => 187 total
        XpBonusCalculator.XpAwardBreakdown breakdown = XpBonusCalculator.computeActionBreakdown(
                35, 5, 10, true, 7, true, 20, false
        );

        assertEquals(35, breakdown.getBaseXp());
        assertEquals(5, breakdown.getDifficultyBonus());
        assertEquals(10, breakdown.getComboBonus());
        assertEquals(15, breakdown.getFirstActionBonus());
        assertEquals(16, breakdown.getStreakBonus());
        assertEquals(81, breakdown.getDoubleXpBonus());
        assertEquals(25, breakdown.getDailyGoalBonus());
        assertEquals(187, breakdown.getTotalAwarded());
        assertFalse(breakdown.isDuplicateReawarded());
        assertTrue(breakdown.getSummaryText().contains("Mở hàng +15"));
        assertTrue(breakdown.getSummaryText().contains("Đạt 100XP/ngày +25"));

        // If dailyGoalAlreadyClaimed is true, no extra +25 XP
        XpBonusCalculator.XpAwardBreakdown second = XpBonusCalculator.computeActionBreakdown(
                35, 5, 10, false, 7, false, 20, true
        );
        assertEquals(0, second.getDailyGoalBonus());
        assertEquals(63, second.getTotalAwarded());
    }

    @Test
    public void duplicateGuard_preventsExtraFarmAndFlagsDuplicate() {
        XpBonusCalculator.XpAwardBreakdown guard = XpBonusCalculator.XpAwardBreakdown.duplicateGuard(35);
        assertTrue(guard.isDuplicateReawarded());
        assertEquals(35, guard.getBaseXp());
        assertEquals(35, guard.getTotalAwarded());
        assertEquals(0, guard.getDoubleXpBonus());
        assertTrue(guard.getSummaryText().contains("đã nhận thưởng"));
    }
}
