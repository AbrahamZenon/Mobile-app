package com.mad.goaltracker.gamification;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * Engine xử lý Khiên giữ Streak (Streak Shield / Freeze):
 * - Kiểm tra xem chuỗi hoạt động có bị lỡ ngay trước ngày hôm nay không.
 * - Nếu người dùng còn Khiên và có ngày hoạt động nối ngay trước khoảng nghỉ (trong giới hạn số khiên),
 *   tự động kích hoạt Khiên đóng băng các ngày lỡ đó để giữ nguyên chuỗi Streak.
 */
public final class StreakShieldHelper {

    private static final String DATE_FORMAT = "yyyy-MM-dd";

    public static final class ShieldProtectionResult {
        private final List<String> newlyProtectedDates;
        private final int remainingShields;
        private final List<String> combinedActiveDates;

        public ShieldProtectionResult(List<String> newlyProtectedDates, int remainingShields, List<String> combinedActiveDates) {
            this.newlyProtectedDates = newlyProtectedDates != null
                    ? Collections.unmodifiableList(newlyProtectedDates)
                    : Collections.emptyList();
            this.remainingShields = Math.max(0, remainingShields);
            this.combinedActiveDates = combinedActiveDates != null
                    ? Collections.unmodifiableList(combinedActiveDates)
                    : Collections.emptyList();
        }

        public List<String> getNewlyProtectedDates() { return newlyProtectedDates; }
        public int getRemainingShields() { return remainingShields; }
        public List<String> getCombinedActiveDates() { return combinedActiveDates; }
        public boolean didProtectAnyDay() { return !newlyProtectedDates.isEmpty(); }
    }

    private StreakShieldHelper() {
    }

    public static ShieldProtectionResult evaluateAutoProtection(List<String> realActivityDates,
                                                              Set<String> alreadyShieldedDates,
                                                              int availableShields,
                                                              String todayDate) {
        String safeToday = isValidDate(todayDate)
                ? todayDate
                : new SimpleDateFormat(DATE_FORMAT, Locale.US).format(new Date());

        Set<String> combined = new TreeSet<>();
        if (realActivityDates != null) {
            for (String d : realActivityDates) {
                if (isValidDate(d) && d.compareTo(safeToday) <= 0) {
                    combined.add(d);
                }
            }
        }
        if (alreadyShieldedDates != null) {
            for (String d : alreadyShieldedDates) {
                if (isValidDate(d) && d.compareTo(safeToday) <= 0) {
                    combined.add(d);
                }
            }
        }

        int shields = Math.max(0, availableShields);
        List<String> newlyProtected = new ArrayList<>();

        String yesterday = offsetDate(safeToday, -1);
        // Nếu hôm nay hoặc hôm qua đã có hoạt động/khiên thì chuỗi đang sống, không cần tiêu tốn Khiên
        boolean streakAlreadyAlive = combined.contains(safeToday) || (yesterday != null && combined.contains(yesterday));

        if (!streakAlreadyAlive && shields > 0 && !combined.isEmpty() && yesterday != null) {
            List<String> gapCandidates = new ArrayList<>();
            boolean foundAnchorBeforeGap = false;

            for (int back = 1; back <= shields + 1; back++) {
                String checkDate = offsetDate(safeToday, -back);
                if (checkDate == null) break;

                if (combined.contains(checkDate)) {
                    if (!gapCandidates.isEmpty()) {
                        foundAnchorBeforeGap = true;
                    }
                    break;
                }
                if (back <= shields) {
                    gapCandidates.add(checkDate);
                }
            }

            if (foundAnchorBeforeGap && gapCandidates.size() <= shields) {
                newlyProtected.addAll(gapCandidates);
                combined.addAll(gapCandidates);
                shields -= gapCandidates.size();
            }
        }

        return new ShieldProtectionResult(newlyProtected, shields, new ArrayList<>(combined));
    }

    private static boolean isValidDate(String dateStr) {
        if (dateStr == null) return false;
        SimpleDateFormat sdf = new SimpleDateFormat(DATE_FORMAT, Locale.US);
        sdf.setLenient(false);
        try {
            Date parsed = sdf.parse(dateStr.trim());
            return parsed != null && sdf.format(parsed).equals(dateStr.trim());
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
}
