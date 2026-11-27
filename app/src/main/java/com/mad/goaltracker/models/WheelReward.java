package com.mad.goaltracker.models;

/**
 * Mô hình đại diện cho một ô phần thưởng trên Vòng Quay Phần Thưởng.
 */
public class WheelReward {

    public enum RewardType {
        XP,
        STREAK_SHIELD,
        FREE_SPIN,
        DOUBLE_XP
    }

    private final int index;
    private final RewardType type;
    private final String shortLabel;
    private final String title;
    private final String description;
    private final int amount;
    private final String colorHex;
    private final int weight;

    public WheelReward(int index, RewardType type, String shortLabel, String title,
                       String description, int amount, String colorHex, int weight) {
        this.index = index;
        this.type = type;
        this.shortLabel = shortLabel;
        this.title = title;
        this.description = description;
        this.amount = Math.max(1, amount);
        this.colorHex = colorHex;
        this.weight = Math.max(1, weight);
    }

    public int getIndex() { return index; }
    public RewardType getType() { return type; }
    public String getShortLabel() { return shortLabel; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public int getAmount() { return amount; }
    public String getColorHex() { return colorHex; }
    public int getWeight() { return weight; }
}
