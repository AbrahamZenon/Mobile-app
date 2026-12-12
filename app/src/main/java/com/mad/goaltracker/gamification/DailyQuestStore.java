package com.mad.goaltracker.gamification;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Lưu trữ trạng thái nhận thưởng Daily Quests theo ngày, ví XP vòng quay,
 * kho vật phẩm (Khiên giữ Streak, Vé quay miễn phí, Bùa x2 XP),
 * các ngày đã được Khiên bảo vệ, Level gần nhất và tùy chọn âm thanh.
 */
public class DailyQuestStore {

    private static final String PREFS_NAME = "goal_tracker_quests_xp_prefs";
    private static final String KEY_BONUS_XP = "total_quest_bonus_xp";
    private static final String KEY_EXTRA_BONUS_XP = "extra_wheel_and_boost_xp";
    private static final String KEY_SPENT_SPIN_XP = "spent_wheel_spin_xp";
    private static final String KEY_STREAK_SHIELDS = "streak_shield_count";
    private static final String KEY_FREE_SPINS = "free_spin_count";
    private static final String KEY_DOUBLE_XP_CHARGES = "double_xp_charges";
    private static final String KEY_SHIELDED_DATES = "streak_shielded_dates";
    private static final String KEY_SPIN_HISTORY = "wheel_spin_history_v1";
    private static final String KEY_DAILY_FREE_SPIN_DATE = "daily_free_spin_date";
    private static final String KEY_WHEEL_PITY_COUNT = "wheel_pity_count";
    private static final String KEY_MILESTONE_PREFIX = "streak_milestone_claimed_";
    private static final String KEY_LAST_LEVEL = "last_seen_level";
    private static final String KEY_SOUND_ENABLED = "gamification_sound_enabled";
    private static final String KEY_REWARDED_TASK_IDS = "rewarded_task_bonus_ids";
    private static final String KEY_REWARDED_GOAL_IDS = "rewarded_goal_bonus_ids";
    private static final String KEY_DAILY_XP_PREFIX = "daily_earned_xp_";
    private static final String KEY_FIRST_ACTION_PREFIX = "first_action_bonus_";
    private static final String KEY_DAILY_XP_GOAL_PREFIX = "daily_xp_goal_bonus_";

    private final SharedPreferences prefs;

    public DailyQuestStore(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public boolean isQuestClaimed(String dateYmd, String questId) {
        if (dateYmd == null || questId == null) return false;
        return prefs.getBoolean(buildClaimKey(dateYmd, questId), false);
    }

    public boolean markQuestClaimed(String dateYmd, String questId, int rewardXp) {
        if (dateYmd == null || questId == null || isQuestClaimed(dateYmd, questId)) {
            return false;
        }
        int currentBonus = getTotalClaimedQuestBonusXp();
        prefs.edit()
                .putBoolean(buildClaimKey(dateYmd, questId), true)
                .putInt(KEY_BONUS_XP, currentBonus + Math.max(0, rewardXp))
                .apply();
        return true;
    }

    public int getTotalClaimedQuestBonusXp() {
        return prefs.getInt(KEY_BONUS_XP, 0);
    }

    public int getExtraBonusXp() {
        return prefs.getInt(KEY_EXTRA_BONUS_XP, 0);
    }

    public void addExtraBonusXp(int amount) {
        if (amount <= 0) return;
        prefs.edit().putInt(KEY_EXTRA_BONUS_XP, getExtraBonusXp() + amount).apply();
    }

    public int getSpentSpinXp() {
        return prefs.getInt(KEY_SPENT_SPIN_XP, 0);
    }

    public void addSpentSpinXp(int costXp) {
        if (costXp <= 0) return;
        prefs.edit().putInt(KEY_SPENT_SPIN_XP, getSpentSpinXp() + costXp).apply();
    }

    public int getStreakShieldCount() {
        return Math.max(0, prefs.getInt(KEY_STREAK_SHIELDS, 0));
    }

    public void setStreakShieldCount(int count) {
        prefs.edit().putInt(KEY_STREAK_SHIELDS, Math.max(0, count)).apply();
    }

    public void addStreakShields(int delta) {
        if (delta <= 0) return;
        setStreakShieldCount(getStreakShieldCount() + delta);
    }

    public int getFreeSpinCount() {
        return Math.max(0, prefs.getInt(KEY_FREE_SPINS, 0));
    }

    public void addFreeSpins(int delta) {
        if (delta <= 0) return;
        prefs.edit().putInt(KEY_FREE_SPINS, getFreeSpinCount() + delta).apply();
    }

    public boolean consumeFreeSpin() {
        int current = getFreeSpinCount();
        if (current <= 0) return false;
        prefs.edit().putInt(KEY_FREE_SPINS, current - 1).apply();
        return true;
    }

    public int getDoubleXpCharges() {
        return Math.max(0, prefs.getInt(KEY_DOUBLE_XP_CHARGES, 0));
    }

    public void addDoubleXpCharges(int charges) {
        if (charges <= 0) return;
        prefs.edit().putInt(KEY_DOUBLE_XP_CHARGES, getDoubleXpCharges() + charges).apply();
    }

    public boolean consumeDoubleXpCharge() {
        int current = getDoubleXpCharges();
        if (current <= 0) return false;
        prefs.edit().putInt(KEY_DOUBLE_XP_CHARGES, current - 1).apply();
        return true;
    }

    public Set<String> getShieldedDates() {
        Set<String> stored = prefs.getStringSet(KEY_SHIELDED_DATES, null);
        return stored != null ? new HashSet<>(stored) : new HashSet<>();
    }

    public void addShieldedDates(List<String> dates) {
        if (dates == null || dates.isEmpty()) return;
        Set<String> updated = getShieldedDates();
        updated.addAll(dates);
        prefs.edit().putStringSet(KEY_SHIELDED_DATES, updated).apply();
    }

    public void recordSpinHistory(String rewardTitle, int spentXp) {
        if (rewardTitle == null) return;
        String ts = new SimpleDateFormat("HH:mm dd/MM", Locale.US).format(new Date());
        String costText = spentXp > 0 ? ("-" + spentXp + " XP") : "Vé Free";
        String entry = ts + " • " + rewardTitle + " (" + costText + ")";
        String raw = prefs.getString(KEY_SPIN_HISTORY, "");
        List<String> lines = new ArrayList<>();
        lines.add(entry);
        if (raw != null && !raw.isEmpty()) {
            String[] old = raw.split("\n");
            for (String s : old) {
                if (!s.trim().isEmpty() && lines.size() < 8) {
                    lines.add(s);
                }
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(lines.get(i));
        }
        prefs.edit().putString(KEY_SPIN_HISTORY, sb.toString()).apply();
    }

    public List<String> getSpinHistory() {
        String raw = prefs.getString(KEY_SPIN_HISTORY, "");
        List<String> list = new ArrayList<>();
        if (raw != null && !raw.trim().isEmpty()) {
            for (String line : raw.split("\n")) {
                if (!line.trim().isEmpty()) {
                    list.add(line);
                }
            }
        }
        return list;
    }

    public int getLastSeenLevel() {
        return prefs.getInt(KEY_LAST_LEVEL, -1);
    }

    public void setLastSeenLevel(int level) {
        prefs.edit().putInt(KEY_LAST_LEVEL, Math.max(1, level)).apply();
    }

    public boolean isSoundEnabled() {
        return prefs.getBoolean(KEY_SOUND_ENABLED, true);
    }

    public void setSoundEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_SOUND_ENABLED, enabled).apply();
    }

    public boolean hasGrantedDailyFreeSpin(String dateYmd) {
        if (dateYmd == null) return false;
        return dateYmd.trim().equals(prefs.getString(KEY_DAILY_FREE_SPIN_DATE, ""));
    }

    public void markDailyFreeSpinGranted(String dateYmd) {
        if (dateYmd == null) return;
        prefs.edit().putString(KEY_DAILY_FREE_SPIN_DATE, dateYmd.trim()).apply();
    }

    public int getWheelPityCount() {
        return Math.max(0, prefs.getInt(KEY_WHEEL_PITY_COUNT, 0));
    }

    public void setWheelPityCount(int count) {
        prefs.edit().putInt(KEY_WHEEL_PITY_COUNT, Math.max(0, count)).apply();
    }

    public boolean isStreakMilestoneClaimed(int milestoneDays) {
        return prefs.getBoolean(KEY_MILESTONE_PREFIX + milestoneDays, false);
    }

    public void markStreakMilestoneClaimed(int milestoneDays) {
        prefs.edit().putBoolean(KEY_MILESTONE_PREFIX + milestoneDays, true).apply();
    }

    public boolean hasRewardedTaskBonus(int taskId) {
        if (taskId <= 0) return false;
        Set<String> stored = prefs.getStringSet(KEY_REWARDED_TASK_IDS, null);
        return stored != null && stored.contains(String.valueOf(taskId));
    }

    public void markTaskBonusRewarded(int taskId) {
        if (taskId <= 0) return;
        Set<String> stored = prefs.getStringSet(KEY_REWARDED_TASK_IDS, null);
        Set<String> updated = stored != null ? new HashSet<>(stored) : new HashSet<>();
        if (updated.add(String.valueOf(taskId))) {
            prefs.edit().putStringSet(KEY_REWARDED_TASK_IDS, updated).apply();
        }
    }

    public boolean hasRewardedGoalBonus(int goalId) {
        if (goalId <= 0) return false;
        Set<String> stored = prefs.getStringSet(KEY_REWARDED_GOAL_IDS, null);
        return stored != null && stored.contains(String.valueOf(goalId));
    }

    public void markGoalBonusRewarded(int goalId) {
        if (goalId <= 0) return;
        Set<String> stored = prefs.getStringSet(KEY_REWARDED_GOAL_IDS, null);
        Set<String> updated = stored != null ? new HashSet<>(stored) : new HashSet<>();
        if (updated.add(String.valueOf(goalId))) {
            prefs.edit().putStringSet(KEY_REWARDED_GOAL_IDS, updated).apply();
        }
    }

    public int getTodayEarnedXp(String dateYmd) {
        if (dateYmd == null || dateYmd.trim().isEmpty()) return 0;
        return Math.max(0, prefs.getInt(KEY_DAILY_XP_PREFIX + dateYmd.trim(), 0));
    }

    public void addTodayEarnedXp(String dateYmd, int deltaXp) {
        if (dateYmd == null || dateYmd.trim().isEmpty() || deltaXp <= 0) return;
        String key = KEY_DAILY_XP_PREFIX + dateYmd.trim();
        prefs.edit().putInt(key, getTodayEarnedXp(dateYmd) + deltaXp).apply();
    }

    public boolean isFirstActionBonusClaimed(String dateYmd) {
        if (dateYmd == null || dateYmd.trim().isEmpty()) return false;
        return prefs.getBoolean(KEY_FIRST_ACTION_PREFIX + dateYmd.trim(), false);
    }

    public void markFirstActionBonusClaimed(String dateYmd) {
        if (dateYmd == null || dateYmd.trim().isEmpty()) return;
        prefs.edit().putBoolean(KEY_FIRST_ACTION_PREFIX + dateYmd.trim(), true).apply();
    }

    public boolean isDailyXpGoalBonusClaimed(String dateYmd) {
        if (dateYmd == null || dateYmd.trim().isEmpty()) return false;
        return prefs.getBoolean(KEY_DAILY_XP_GOAL_PREFIX + dateYmd.trim(), false);
    }

    public void markDailyXpGoalBonusClaimed(String dateYmd) {
        if (dateYmd == null || dateYmd.trim().isEmpty()) return;
        prefs.edit().putBoolean(KEY_DAILY_XP_GOAL_PREFIX + dateYmd.trim(), true).apply();
    }

    private String buildClaimKey(String dateYmd, String questId) {
        return "quest_claimed_" + dateYmd.trim() + "_" + questId.trim();
    }
}
