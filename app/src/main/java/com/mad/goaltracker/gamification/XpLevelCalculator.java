package com.mad.goaltracker.gamification;

/**
 * Pure-Java engine calculating XP totals, Level progression, and Rank titles.
 */
public final class XpLevelCalculator {

    public static final int XP_TASK_HIGH = 35;
    public static final int XP_TASK_MEDIUM = 20;
    public static final int XP_TASK_LOW = 10;
    public static final int XP_GOAL_COMPLETED = 100;
    public static final int XP_JOURNAL = 15;
    public static final int XP_BADGE_UNLOCKED = 50;

    public static final class LevelProgress {
        private final int totalXp;
        private final int level;
        private final String rankTitle;
        private final int currentLevelXp;
        private final int xpForNextLevel;

        public LevelProgress(int totalXp, int level, String rankTitle, int currentLevelXp, int xpForNextLevel) {
            this.totalXp = Math.max(0, totalXp);
            this.level = Math.max(1, level);
            this.rankTitle = rankTitle != null ? rankTitle : "Người Mới";
            this.currentLevelXp = Math.max(0, currentLevelXp);
            this.xpForNextLevel = Math.max(1, xpForNextLevel);
        }

        public int getTotalXp() { return totalXp; }
        public int getLevel() { return level; }
        public String getRankTitle() { return rankTitle; }
        public int getCurrentLevelXp() { return currentLevelXp; }
        public int getXpForNextLevel() { return xpForNextLevel; }

        public int getXpRemaining() {
            return Math.max(0, xpForNextLevel - currentLevelXp);
        }

        public int getProgressPercent() {
            return Math.min(100, Math.round(((float) currentLevelXp / xpForNextLevel) * 100f));
        }
    }

    private XpLevelCalculator() {
    }

    public static int computeTotalXp(int taskXp, int completedGoalsCount, int journalsCount,
                                     int unlockedBadgesCount, int claimedQuestBonusXp) {
        return computeTotalXp(taskXp, completedGoalsCount, journalsCount, unlockedBadgesCount, claimedQuestBonusXp, 0);
    }

    public static int computeTotalXp(int taskXp, int completedGoalsCount, int journalsCount,
                                     int unlockedBadgesCount, int claimedQuestBonusXp, int extraBonusXp) {
        int safeTaskXp = Math.max(0, taskXp);
        int safeGoals = Math.max(0, completedGoalsCount);
        int safeJournals = Math.max(0, journalsCount);
        int safeBadges = Math.max(0, unlockedBadgesCount);
        int safeQuestBonus = Math.max(0, claimedQuestBonusXp);
        int safeExtraBonus = Math.max(0, extraBonusXp);

        return safeTaskXp
                + (safeGoals * XP_GOAL_COMPLETED)
                + (safeJournals * XP_JOURNAL)
                + (safeBadges * XP_BADGE_UNLOCKED)
                + safeQuestBonus
                + safeExtraBonus;
    }

    public static int getXpRequiredForLevel(int level) {
        int safeLevel = Math.max(1, level);
        return 100 + (safeLevel - 1) * 50;
    }

    public static String getRankTitleForLevel(int level) {
        if (level <= 1) return "Người Mới";
        if (level == 2) return "Bền Bỉ";
        if (level == 3) return "Kiên Định";
        if (level == 4) return "Chiến Binh";
        if (level == 5) return "Bậc Thầy";
        if (level == 6) return "Tinh Anh";
        if (level == 7) return "Đại Sư";
        if (level == 8) return "Chinh Phục";
        if (level == 9) return "Kỳ Lân";
        return "Huyền Thoại";
    }

    public static LevelProgress calculateLevelProgress(int totalXp) {
        int remaining = Math.max(0, totalXp);
        int level = 1;

        while (true) {
            int required = getXpRequiredForLevel(level);
            if (remaining < required) {
                return new LevelProgress(Math.max(0, totalXp), level, getRankTitleForLevel(level), remaining, required);
            }
            remaining -= required;
            level++;
        }
    }
}
