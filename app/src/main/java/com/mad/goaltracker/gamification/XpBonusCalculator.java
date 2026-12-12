package com.mad.goaltracker.gamification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure-Java engine tính toán thưởng XP tối ưu, công bằng và có động lực:
 * - Thưởng độ khó mục tiêu (+30 Trung bình, +75 Khó) & task thuộc mục tiêu Khó (+5)
 * - Thưởng Combo hoàn thành nhiều task trong ngày (+5 / +10 / +15 XP)
 * - Thưởng Mở hàng hành động đầu tiên trong ngày (+15 XP)
 * - Thưởng Đạt Mục tiêu XP hằng ngày 100 XP (+25 XP, 1 lần/ngày)
 * - Kết hợp Hệ số Streak (+10%/+25%/+50%) và Bùa x2 XP, có bảo vệ chống farm trùng lặp
 */
public final class XpBonusCalculator {

    public static final int DAILY_XP_GOAL = 100;
    public static final int DAILY_XP_GOAL_BONUS = 25;
    public static final int FIRST_ACTION_OF_DAY_BONUS = 15;
    public static final int TASK_HARD_GOAL_BONUS = 5;
    public static final int GOAL_MEDIUM_BONUS = 30;
    public static final int GOAL_HARD_BONUS = 75;

    public static final class XpAwardBreakdown {
        private final int baseXp;
        private final int difficultyBonus;
        private final int comboBonus;
        private final int firstActionBonus;
        private final int streakBonus;
        private final int doubleXpBonus;
        private final int dailyGoalBonus;
        private final int totalAwarded;
        private final boolean duplicateReawarded;
        private final String summaryText;

        public XpAwardBreakdown(
                int baseXp,
                int difficultyBonus,
                int comboBonus,
                int firstActionBonus,
                int streakBonus,
                int doubleXpBonus,
                int dailyGoalBonus,
                int totalAwarded,
                boolean duplicateReawarded,
                String summaryText) {
            this.baseXp = Math.max(0, baseXp);
            this.difficultyBonus = Math.max(0, difficultyBonus);
            this.comboBonus = Math.max(0, comboBonus);
            this.firstActionBonus = Math.max(0, firstActionBonus);
            this.streakBonus = Math.max(0, streakBonus);
            this.doubleXpBonus = Math.max(0, doubleXpBonus);
            this.dailyGoalBonus = Math.max(0, dailyGoalBonus);
            this.totalAwarded = Math.max(0, totalAwarded);
            this.duplicateReawarded = duplicateReawarded;
            this.summaryText = summaryText != null ? summaryText : "";
        }

        public static XpAwardBreakdown zero() {
            return new XpAwardBreakdown(0, 0, 0, 0, 0, 0, 0, 0, false, "+0 XP");
        }

        public static XpAwardBreakdown duplicateGuard(int baseXp) {
            int safeBase = Math.max(0, baseXp);
            return new XpAwardBreakdown(
                    safeBase, 0, 0, 0, 0, 0, 0, safeBase, true,
                    "+" + safeBase + " XP (đã nhận thưởng nhiệm vụ này)"
            );
        }

        public int getBaseXp() { return baseXp; }
        public int getDifficultyBonus() { return difficultyBonus; }
        public int getComboBonus() { return comboBonus; }
        public int getFirstActionBonus() { return firstActionBonus; }
        public int getStreakBonus() { return streakBonus; }
        public int getDoubleXpBonus() { return doubleXpBonus; }
        public int getDailyGoalBonus() { return dailyGoalBonus; }
        public int getTotalAwarded() { return totalAwarded; }
        public boolean isDuplicateReawarded() { return duplicateReawarded; }
        public String getSummaryText() { return summaryText; }
    }

    private XpBonusCalculator() {
    }

    public static int getGoalDifficultyBonus(String difficulty) {
        if (difficulty == null) return 0;
        String lower = difficulty.trim().toLowerCase(Locale.ROOT);
        if (lower.contains("khó")) return GOAL_HARD_BONUS;
        if (lower.contains("trung bình")) return GOAL_MEDIUM_BONUS;
        return 0;
    }

    public static int getTaskDifficultyBonus(String goalDifficulty) {
        if (goalDifficulty == null) return 0;
        String lower = goalDifficulty.trim().toLowerCase(Locale.ROOT);
        return lower.contains("khó") ? TASK_HARD_GOAL_BONUS : 0;
    }

    public static int getDailyComboBonus(int completedTasksTodayAfterThis) {
        if (completedTasksTodayAfterThis >= 4) return 15;
        if (completedTasksTodayAfterThis == 3) return 10;
        if (completedTasksTodayAfterThis == 2) return 5;
        return 0;
    }

    public static String getComboLabel(int completedTasksTodayAfterThis) {
        if (completedTasksTodayAfterThis >= 4) return "Combo MAX";
        if (completedTasksTodayAfterThis == 3) return "Combo x3";
        if (completedTasksTodayAfterThis == 2) return "Combo x2";
        return "";
    }

    public static XpAwardBreakdown computeActionBreakdown(
            int baseXp,
            int difficultyBonus,
            int comboBonus,
            boolean isFirstActionToday,
            int currentStreak,
            boolean doubleXpActive,
            int todayXpBefore,
            boolean dailyGoalAlreadyClaimed) {
        if (baseXp <= 0) {
            return XpAwardBreakdown.zero();
        }

        int safeDiff = Math.max(0, difficultyBonus);
        int safeCombo = Math.max(0, comboBonus);
        int firstAction = isFirstActionToday ? FIRST_ACTION_OF_DAY_BONUS : 0;

        int subtotal = baseXp + safeDiff + safeCombo + firstAction;
        int streakPct = DailyCheckInHelper.getStreakBonusPercent(currentStreak);
        int streakBonus = Math.round(subtotal * (streakPct / 100f));
        int afterStreak = subtotal + streakBonus;

        int doubleXpBonus = doubleXpActive ? afterStreak : 0;
        int earnedBeforeDailyGoal = afterStreak + doubleXpBonus;

        int safeTodayBefore = Math.max(0, todayXpBefore);
        int dailyGoalBonus = (!dailyGoalAlreadyClaimed
                && safeTodayBefore < DAILY_XP_GOAL
                && (safeTodayBefore + earnedBeforeDailyGoal) >= DAILY_XP_GOAL)
                ? DAILY_XP_GOAL_BONUS
                : 0;

        int totalAwarded = earnedBeforeDailyGoal + dailyGoalBonus;

        List<String> parts = new ArrayList<>();
        parts.add("Gốc " + baseXp);
        if (safeDiff > 0) parts.add("Độ khó +" + safeDiff);
        if (safeCombo > 0) parts.add("Combo +" + safeCombo);
        if (firstAction > 0) parts.add("Mở hàng +" + firstAction);
        if (streakBonus > 0) parts.add("Streak +" + streakBonus);
        if (doubleXpBonus > 0) parts.add("x2 +" + doubleXpBonus);
        if (dailyGoalBonus > 0) parts.add("Đạt " + DAILY_XP_GOAL + "XP/ngày +" + dailyGoalBonus);

        String summary;
        if (parts.size() <= 1) {
            summary = "+" + totalAwarded + " XP";
        } else {
            summary = "+" + totalAwarded + " XP (" + String.join(" • ", parts) + ")";
        }

        return new XpAwardBreakdown(
                baseXp,
                safeDiff,
                safeCombo,
                firstAction,
                streakBonus,
                doubleXpBonus,
                dailyGoalBonus,
                totalAwarded,
                false,
                summary
        );
    }
}
