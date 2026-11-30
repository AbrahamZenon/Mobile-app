package com.mad.goaltracker.gamification;

import com.mad.goaltracker.models.WheelReward;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Danh mục 8 ô phần thưởng, trọng số xác suất và thuật toán tính góc kim chỉ (270 độ)
 * cho Vòng Quay Phần Thưởng.
 */
public final class WheelRewardCatalog {

    public static final int SPIN_COST_XP = 50;
    public static final int PITY_THRESHOLD = 5;
    public static final float POINTER_ANGLE_DEGREES = 270f;

    private static final List<WheelReward> REWARDS;

    static {
        List<WheelReward> list = new ArrayList<>(8);
        list.add(new WheelReward(
                0,
                WheelReward.RewardType.XP,
                "+25 XP",
                "Túi XP Khởi Động (+25 XP)",
                "Cộng trực tiếp 25 điểm kinh nghiệm vào cấp độ và số dư quay.",
                25,
                "#FFC800",
                24
        ));
        list.add(new WheelReward(
                1,
                WheelReward.RewardType.STREAK_SHIELD,
                "Khiên x1",
                "Khiên Giữ Streak (+1)",
                "Tự động bảo vệ chuỗi ngày hoạt động nếu bạn lỡ bận rộn 1 ngày.",
                1,
                "#1CB0F6",
                16
        ));
        list.add(new WheelReward(
                2,
                WheelReward.RewardType.XP,
                "+60 XP",
                "Rương XP Lớn (+60 XP)",
                "Nhận ngay 60 XP để bứt phá lên cấp bậc tiếp theo.",
                60,
                "#58CC02",
                14
        ));
        list.add(new WheelReward(
                3,
                WheelReward.RewardType.FREE_SPIN,
                "Vé Free",
                "Vé Quay Miễn Phí (+1)",
                "Tặng 1 lượt quay 0 XP — giữ lại quay tiếp bất cứ lúc nào!",
                1,
                "#CE82FF",
                12
        ));
        list.add(new WheelReward(
                4,
                WheelReward.RewardType.DOUBLE_XP,
                "x2 XP",
                "Bùa Nhân Đôi XP (3 lượt)",
                "Nhân đôi điểm XP cho 3 lần hoàn thành nhiệm vụ hoặc viết nhật ký tới.",
                3,
                "#FF4B4B",
                10
        ));
        list.add(new WheelReward(
                5,
                WheelReward.RewardType.XP,
                "+40 XP",
                "Hộp XP Bứt Phá (+40 XP)",
                "Nhận thêm 40 XP để tiếp sức hành trình chinh phục mục tiêu.",
                40,
                "#FF9600",
                16
        ));
        list.add(new WheelReward(
                6,
                WheelReward.RewardType.STREAK_SHIELD,
                "Khiên x2",
                "Bộ Đôi Khiên Bảo Vệ (+2)",
                "Phần quà hiếm! Tặng 2 Khiên giữ Streak chống đứt chuỗi dài ngày.",
                2,
                "#1899D6",
                5
        ));
        list.add(new WheelReward(
                7,
                WheelReward.RewardType.XP,
                "+150 XP",
                "ĐỘC ĐẮC +150 XP!",
                "Chúc mừng! Bạn trúng ô Jackpot lớn nhất của Vòng Quay Phần Thưởng.",
                150,
                "#58A700",
                3
        ));
        REWARDS = Collections.unmodifiableList(list);
    }

    private WheelRewardCatalog() {
    }

    public static List<WheelReward> getRewards() {
        return REWARDS;
    }

    public static int getTotalWeight() {
        int sum = 0;
        for (WheelReward reward : REWARDS) {
            sum += reward.getWeight();
        }
        return sum;
    }

    /**
     * Kiểm tra một ô phần thưởng có thuộc nhóm Quà Hiếm (để reset Thanh Bảo Hiểm May Mắn) hay không.
     */
    public static boolean isRareReward(WheelReward reward) {
        if (reward == null) return false;
        return reward.getType() == WheelReward.RewardType.DOUBLE_XP
                || (reward.getType() == WheelReward.RewardType.STREAK_SHIELD && reward.getAmount() >= 2)
                || (reward.getType() == WheelReward.RewardType.XP && reward.getAmount() >= 100);
    }

    /**
     * Chọn phần thưởng có hỗ trợ Thanh Bảo Hiểm May Mắn (Pity System):
     * Nếu đã quay liên tiếp PITY_THRESHOLD - 1 lần không trúng Quà Hiếm, lần quay này
     * chắc chắn rơi vào 1 trong các ô Quà Hiếm (Bùa x2 XP, Khiên x2, hoặc Jackpot +150 XP).
     */
    public static WheelReward pickRewardWithPity(int currentPityCount, double random01) {
        if (currentPityCount >= PITY_THRESHOLD - 1) {
            List<WheelReward> rareList = new ArrayList<>();
            int rareWeightSum = 0;
            for (WheelReward r : REWARDS) {
                if (isRareReward(r)) {
                    rareList.add(r);
                    rareWeightSum += r.getWeight();
                }
            }
            if (!rareList.isEmpty() && rareWeightSum > 0) {
                double clamped = Math.max(0.0, Math.min(0.9999999, random01));
                double target = clamped * rareWeightSum;
                double cum = 0.0;
                for (WheelReward r : rareList) {
                    cum += r.getWeight();
                    if (target < cum) return r;
                }
                return rareList.get(0);
            }
        }
        return pickWeightedReward(random01);
    }

    /**
     * Chọn ngẫu nhiên có trọng số một phần thưởng từ giá trị random01 trong khoảng [0.0, 1.0).
     */
    public static WheelReward pickWeightedReward(double random01) {
        double clamped = Math.max(0.0, Math.min(0.9999999, random01));
        double target = clamped * getTotalWeight();
        double cumulative = 0.0;
        for (WheelReward reward : REWARDS) {
            cumulative += reward.getWeight();
            if (target < cumulative) {
                return reward;
            }
        }
        return REWARDS.get(0);
    }

    /**
     * Tính góc quay đích tuyệt đối sao cho tâm ô targetIndex dừng dưới kim chỉ 270 độ
     * sau minFullTurns vòng quay, cộng thêm độ lệch nhẹ an toàn trong phạm vi ô.
     *
     * @param currentRotation Góc hiện tại của bánh xe (độ)
     * @param targetIndex     Chỉ số ô trúng thưởng (0..N-1)
     * @param sliceCount      Tổng số ô trên vòng quay
     * @param fullTurns       Số vòng quay tối thiểu
     * @param jitterRatio     Tỉ lệ lệch ngẫu nhiên trong ô [-1.0, +1.0], giữ an toàn +-30% bề rộng ô
     */
    public static float calculateTargetRotation(float currentRotation, int targetIndex,
                                                int sliceCount, int fullTurns, float jitterRatio) {
        if (sliceCount <= 0) return currentRotation;
        float sweepAngle = 360f / sliceCount;
        float sliceCenterAtZero = targetIndex * sweepAngle + sweepAngle * 0.5f;
        float safeJitter = Math.max(-1f, Math.min(1f, jitterRatio)) * (sweepAngle * 0.28f);

        float desiredMod = normalizeAngle(POINTER_ANGLE_DEGREES - sliceCenterAtZero + safeJitter);
        float currentMod = normalizeAngle(currentRotation);
        float deltaMod = normalizeAngle(desiredMod - currentMod);
        int turns = Math.max(1, fullTurns);
        return currentRotation + (turns * 360f) + deltaMod;
    }

    /**
     * Giải mã ngược chỉ số ô nằm dưới kim 270 độ từ góc quay hiện tại để đảm bảo nhất quán tuyệt đối.
     */
    public static int resolveWinningIndex(float rotationAngle, int sliceCount) {
        if (sliceCount <= 0) return 0;
        float sweepAngle = 360f / sliceCount;
        float relativeAngle = normalizeAngle(POINTER_ANGLE_DEGREES - rotationAngle);
        int index = (int) Math.floor(relativeAngle / sweepAngle);
        if (index < 0) return 0;
        if (index >= sliceCount) return sliceCount - 1;
        return index;
    }

    public static float normalizeAngle(float angle) {
        float mod = angle % 360f;
        return mod < 0f ? mod + 360f : mod;
    }
}
