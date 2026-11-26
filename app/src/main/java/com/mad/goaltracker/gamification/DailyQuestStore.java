package com.mad.goaltracker.gamification;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Lưu trữ trạng thái nhận thưởng Daily Quests theo ngày, tổng XP thưởng từ Quest,
 * Level gần nhất đã thấy (để bắt sự kiện Lên Cấp) và tùy chọn âm thanh hiệu ứng.
 */
public class DailyQuestStore {

    private static final String PREFS_NAME = "goal_tracker_quests_xp_prefs";
    private static final String KEY_BONUS_XP = "total_quest_bonus_xp";
    private static final String KEY_LAST_LEVEL = "last_seen_level";
    private static final String KEY_SOUND_ENABLED = "gamification_sound_enabled";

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

    private String buildClaimKey(String dateYmd, String questId) {
        return "quest_claimed_" + dateYmd.trim() + "_" + questId.trim();
    }
}
