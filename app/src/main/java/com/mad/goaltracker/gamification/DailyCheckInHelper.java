package com.mad.goaltracker.gamification;

/**
 * Engine xử lý Hệ số thưởng XP theo chuỗi Streak (+10% / +25% / +50%)
 * và phần thưởng các cột mốc Streak (3 / 7 / 14 / 30 ngày).
 */
public final class DailyCheckInHelper {

    public static final int[] STREAK_MILESTONES = {3, 7, 14, 30};

    private DailyCheckInHelper() {
    }

    /**
     * Hệ số thưởng XP theo chuỗi Streak hiện tại:
     * - 0..2 ngày: +0%
     * - 3..6 ngày: +10%
     * - 7..13 ngày: +25%
     * - 14+ ngày: +50%
     */
    public static int getStreakBonusPercent(int currentStreak) {
        if (currentStreak >= 14) return 50;
        if (currentStreak >= 7) return 25;
        if (currentStreak >= 3) return 10;
        return 0;
    }

    /**
     * Tính XP thực nhận khi áp dụng cả Hệ số Streak lẫn Bùa x2 XP.
     */
    public static int computeEffectiveActionXp(int baseXp, int currentStreak, boolean doubleXpActive) {
        if (baseXp <= 0) return 0;
        int bonusPercent = getStreakBonusPercent(currentStreak);
        int withStreak = baseXp + Math.round(baseXp * (bonusPercent / 100f));
        return doubleXpActive ? (withStreak * 2) : withStreak;
    }

    public static int getMilestoneXpReward(int milestoneDays) {
        switch (milestoneDays) {
            case 3: return 30;
            case 7: return 75;
            case 14: return 150;
            case 30: return 300;
            default: return 0;
        }
    }

    public static int getMilestoneShieldReward(int milestoneDays) {
        if (milestoneDays == 7 || milestoneDays == 14) return 1;
        if (milestoneDays == 30) return 2;
        return 0;
    }
}
