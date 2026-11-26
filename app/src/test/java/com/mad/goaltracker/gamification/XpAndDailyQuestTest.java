package com.mad.goaltracker.gamification;

import com.mad.goaltracker.models.DailyQuest;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class XpAndDailyQuestTest {

    @Test
    public void testComputeTotalXp_HandlesNormalAndNegativeInputs() {
        int total = XpLevelCalculator.computeTotalXp(250, 1, 3, 5, 30);
        // 250 + 100 + 45 + 250 + 30 = 675
        assertEquals(675, total);

        int zeroSafe = XpLevelCalculator.computeTotalXp(-10, -2, -1, -3, -50);
        assertEquals(0, zeroSafe);
    }

    @Test
    public void testLevelProgression_BoundariesAndRanks() {
        XpLevelCalculator.LevelProgress lv1 = XpLevelCalculator.calculateLevelProgress(0);
        assertEquals(1, lv1.getLevel());
        assertEquals("Người Mới", lv1.getRankTitle());
        assertEquals(0, lv1.getCurrentLevelXp());
        assertEquals(100, lv1.getXpForNextLevel());

        XpLevelCalculator.LevelProgress lv2 = XpLevelCalculator.calculateLevelProgress(100);
        assertEquals(2, lv2.getLevel());
        assertEquals("Bền Bỉ", lv2.getRankTitle());
        assertEquals(0, lv2.getCurrentLevelXp());
        assertEquals(150, lv2.getXpForNextLevel());

        // Lv1=100, Lv2=150, Lv3=200 => 450 XP starts Lv4 (Chiến Binh, need 250)
        XpLevelCalculator.LevelProgress lv4 = XpLevelCalculator.calculateLevelProgress(645);
        assertEquals(4, lv4.getLevel());
        assertEquals("Chiến Binh", lv4.getRankTitle());
        assertEquals(195, lv4.getCurrentLevelXp());
        assertEquals(250, lv4.getXpForNextLevel());
        assertEquals(55, lv4.getXpRemaining());

        // Reaching 700 XP levels up to Lv5 (Bậc Thầy)
        XpLevelCalculator.LevelProgress lv5 = XpLevelCalculator.calculateLevelProgress(700);
        assertEquals(5, lv5.getLevel());
        assertEquals("Bậc Thầy", lv5.getRankTitle());
        assertEquals(0, lv5.getCurrentLevelXp());
        assertEquals(300, lv5.getXpForNextLevel());
    }

    @Test
    public void testDailyQuest_StatesAndClamping() {
        DailyQuest inProgress = new DailyQuest(
                DailyQuest.QUEST_DAILY_TASKS, "Test", "Desc", 1, 2, 30, false
        );
        assertFalse(inProgress.isCompleted());
        assertFalse(inProgress.isReadyToClaim());
        assertEquals(50, inProgress.getProgressPercent());

        DailyQuest ready = new DailyQuest(
                DailyQuest.QUEST_DAILY_TASKS, "Test", "Desc", 5, 2, 30, false
        );
        assertTrue(ready.isCompleted());
        assertTrue(ready.isReadyToClaim());
        assertEquals(2, ready.getCurrentProgress());
        assertEquals(100, ready.getProgressPercent());

        DailyQuest claimed = new DailyQuest(
                DailyQuest.QUEST_DAILY_TASKS, "Test", "Desc", 2, 2, 30, true
        );
        assertTrue(claimed.isCompleted());
        assertFalse(claimed.isReadyToClaim());
        assertTrue(claimed.isClaimed());
    }
}
