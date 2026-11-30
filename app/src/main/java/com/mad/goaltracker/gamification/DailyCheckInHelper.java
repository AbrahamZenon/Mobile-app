package com.mad.goaltracker.gamification;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Engine xử lý 2 cơ chế giữ chân người dùng hằng ngày chuẩn thị trường:
 * 1. Điểm danh 7 ngày leo thang (Daily Check-In Escalation) + Thưởng cột mốc Streak (3/7/14/30 ngày).
 * 2. Hệ số thưởng XP theo chuỗi Streak (Streak XP Multiplier: +10% / +25% / +50%).
 */
public final class DailyCheckInHelper {

    private static final String DATE_FORMAT = "yyyy-MM-dd";

    public static final class CheckInReward {
        private final int dayNumber; // 1..7
        private final int xpBonus;
        private final int freeSpins;
        private final int streakShields;
        private final String label;

        public CheckInReward(int dayNumber, int xpBonus, int freeSpins, int streakShields, String label) {
            this.dayNumber = dayNumber;
            this.xpBonus = xpBonus;
            this.freeSpins = freeSpins;
            this.streakShields = streakShields;
            this.label = label;
        }

        public int getDayNumber() { return dayNumber; }
        public int getXpBonus() { return xpBonus; }
        public int getFreeSpins() { return freeSpins; }
        public int getStreakShields() { return streakShields; }
        public String getLabel() { return label; }
    }

    public static final class CheckInStatus {
        private final boolean canCheckInToday;
        private final int currentCycleDay; // 1..7
        private final CheckInReward todayReward;

        public CheckInStatus(boolean canCheckInToday, int currentCycleDay, CheckInReward todayReward) {
            this.canCheckInToday = canCheckInToday;
            this.currentCycleDay = currentCycleDay;
            this.todayReward = todayReward;
        }

        public boolean canCheckInToday() { return canCheckInToday; }
        public int getCurrentCycleDay() { return currentCycleDay; }
        public CheckInReward getTodayReward() { return todayReward; }
    }

    private static final CheckInReward[] CYCLE_REWARDS = new CheckInReward[]{
            new CheckInReward(1, 10, 0, 0, "+10 XP"),
            new CheckInReward(2, 15, 0, 0, "+15 XP"),
            new CheckInReward(3, 20, 0, 0, "+20 XP"),
            new CheckInReward(4, 15, 1, 0, "+15 XP & 🎟️ 1 Vé Quay"),
            new CheckInReward(5, 30, 0, 0, "+30 XP"),
            new CheckInReward(6, 40, 0, 0, "+40 XP"),
            new CheckInReward(7, 60, 0, 1, "+60 XP & 🛡️ 1 Khiên")
    };

    private DailyCheckInHelper() {
    }

    public static CheckInReward getRewardForDay(int day1To7) {
        int idx = Math.max(0, Math.min(6, day1To7 - 1));
        return CYCLE_REWARDS[idx];
    }

    public static CheckInStatus evaluateCheckInStatus(String lastCheckInDate, int lastCycleDay, String todayDate) {
        String safeToday = isValidDate(todayDate) ? todayDate : getTodayString();
        if (lastCheckInDate != null && lastCheckInDate.equals(safeToday)) {
            int day = Math.max(1, Math.min(7, lastCycleDay));
            return new CheckInStatus(false, day, getRewardForDay(day));
        }

        int nextDay = 1;
        String yesterday = offsetDate(safeToday, -1);
        if (lastCheckInDate != null && yesterday != null && lastCheckInDate.equals(yesterday)) {
            nextDay = (lastCycleDay >= 7 || lastCycleDay < 1) ? 1 : (lastCycleDay + 1);
        }

        return new CheckInStatus(true, nextDay, getRewardForDay(nextDay));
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

    public static final int[] STREAK_MILESTONES = {3, 7, 14, 30};

    private static boolean isValidDate(String dateStr) {
        if (dateStr == null) return false;
        SimpleDateFormat sdf = new SimpleDateFormat(DATE_FORMAT, Locale.US);
        sdf.setLenient(false);
        try {
            Date d = sdf.parse(dateStr.trim());
            return d != null && sdf.format(d).equals(dateStr.trim());
        } catch (ParseException e) {
            return false;
        }
    }

    private static String offsetDate(String dateStr, int deltaDays) {
        SimpleDateFormat sdf = new SimpleDateFormat(DATE_FORMAT, Locale.US);
        sdf.setLenient(false);
        try {
            Date parsed = sdf.parse(dateStr);
            if (parsed == null) return null;
            Calendar cal = Calendar.getInstance();
            cal.setTime(parsed);
            cal.add(Calendar.DAY_OF_MONTH, deltaDays);
            return sdf.format(cal.getTime());
        } catch (ParseException e) {
            return null;
        }
    }

    private static String getTodayString() {
        return new SimpleDateFormat(DATE_FORMAT, Locale.US).format(new Date());
    }
}
