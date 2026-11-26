package com.mad.goaltracker.models;

/**
 * Mô hình dữ liệu cho một Nhiệm vụ hằng ngày (Daily Quest kiểu Duolingo).
 */
public class DailyQuest {

    public static final String QUEST_DAILY_TASKS = "QUEST_DAILY_TASKS";
    public static final String QUEST_DAILY_JOURNAL = "QUEST_DAILY_JOURNAL";
    public static final String QUEST_HIGH_PRIORITY = "QUEST_HIGH_PRIORITY";

    private final String id;
    private final String title;
    private final String description;
    private final int currentProgress;
    private final int targetProgress;
    private final int rewardXp;
    private final boolean claimed;

    public DailyQuest(String id, String title, String description,
                      int currentProgress, int targetProgress, int rewardXp, boolean claimed) {
        this.id = id;
        this.title = title;
        this.description = description;
        this.targetProgress = Math.max(1, targetProgress);
        this.currentProgress = Math.min(this.targetProgress, Math.max(0, currentProgress));
        this.rewardXp = Math.max(0, rewardXp);
        this.claimed = claimed;
    }

    public String getId() { return id; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public int getCurrentProgress() { return currentProgress; }
    public int getTargetProgress() { return targetProgress; }
    public int getRewardXp() { return rewardXp; }
    public boolean isClaimed() { return claimed; }

    public boolean isCompleted() {
        return currentProgress >= targetProgress;
    }

    public boolean isReadyToClaim() {
        return isCompleted() && !claimed;
    }

    public int getProgressPercent() {
        return Math.min(100, Math.round(((float) currentProgress / targetProgress) * 100f));
    }
}
