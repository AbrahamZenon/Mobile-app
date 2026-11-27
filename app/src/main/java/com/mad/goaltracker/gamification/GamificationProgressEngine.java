package com.mad.goaltracker.gamification;

import android.content.Context;

import com.mad.goaltracker.database.DatabaseHelper;
import com.mad.goaltracker.models.DailyQuest;
import com.mad.goaltracker.models.WheelReward;
import com.mad.goaltracker.utils.StatisticsDateUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Engine tổng hợp XP/Level, 3 Nhiệm vụ hằng ngày (Daily Quests),
 * Khiên giữ Streak, Boost x2 XP và logic quay Vòng Quay Phần Thưởng từ dữ liệu SQLite.
 */
public class GamificationProgressEngine {

    public static final class SpinExecutionResult {
        private final boolean success;
        private final WheelReward reward;
        private final int spentXp;
        private final boolean usedFreeTicket;
        private final String errorMessage;

        private SpinExecutionResult(boolean success, WheelReward reward, int spentXp, boolean usedFreeTicket, String errorMessage) {
            this.success = success;
            this.reward = reward;
            this.spentXp = spentXp;
            this.usedFreeTicket = usedFreeTicket;
            this.errorMessage = errorMessage;
        }

        public static SpinExecutionResult ok(WheelReward reward, int spentXp, boolean usedFreeTicket) {
            return new SpinExecutionResult(true, reward, spentXp, usedFreeTicket, null);
        }

        public static SpinExecutionResult fail(String message) {
            return new SpinExecutionResult(false, null, 0, false, message);
        }

        public boolean isSuccess() { return success; }
        public WheelReward getReward() { return reward; }
        public int getSpentXp() { return spentXp; }
        public boolean isUsedFreeTicket() { return usedFreeTicket; }
        public String getErrorMessage() { return errorMessage; }
    }

    private final DatabaseHelper dbHelper;
    private final DailyQuestStore store;
    private final Random random = new Random();

    public GamificationProgressEngine(Context context, DatabaseHelper dbHelper) {
        this.dbHelper = dbHelper;
        this.store = new DailyQuestStore(context);
    }

    public XpLevelCalculator.LevelProgress getCurrentLevelProgress() {
        int taskXp = dbHelper.getCompletedTasksXp();
        int completedGoals = dbHelper.getCompletedGoalsCount();
        int journalsCount = dbHelper.getTotalJournalsCount();
        int unlockedBadges = dbHelper.getUnlockedBadgesCount();
        int questBonusXp = store.getTotalClaimedQuestBonusXp();
        int extraBonusXp = store.getExtraBonusXp();

        int totalXp = XpLevelCalculator.computeTotalXp(
                taskXp, completedGoals, journalsCount, unlockedBadges, questBonusXp, extraBonusXp
        );
        return XpLevelCalculator.calculateLevelProgress(totalXp);
    }

    /**
     * Số dư XP khả dụng để chi tiêu quay Vòng Quay Phần Thưởng (Total Earned XP - Spent Spin XP).
     * Điểm Level vẫn tính theo tổng XP tích lũy để người dùng không bị tụt cấp khi quay thưởng.
     */
    public int getAvailableSpendableXp() {
        int earned = getCurrentLevelProgress().getTotalXp();
        return Math.max(0, earned - store.getSpentSpinXp());
    }

    /**
     * Kiểm tra và áp dụng Bùa Nhân Đôi XP (nếu còn lượt) cho một thao tác vừa thưởng baseXp.
     *
     * @return Tổng XP thực nhận (baseXp * 2 nếu có bùa, ngược lại baseXp)
     */
    public int tryApplyDoubleXpBonus(int baseXp) {
        if (baseXp <= 0) return 0;
        if (store.consumeDoubleXpCharge()) {
            store.addExtraBonusXp(baseXp);
            return baseXp * 2;
        }
        return baseXp;
    }

    /**
     * Tự động kích hoạt Khiên giữ Streak nếu người dùng có Khiên và bị lỡ ngày liền trước.
     */
    public StreakShieldHelper.ShieldProtectionResult applyStreakShieldsIfNeeded() {
        String today = StatisticsDateUtils.getTodayDateString();
        List<String> realDates = dbHelper.getAllActivityDates();
        Set<String> alreadyShielded = store.getShieldedDates();
        int availableShields = store.getStreakShieldCount();

        StreakShieldHelper.ShieldProtectionResult result = StreakShieldHelper.evaluateAutoProtection(
                realDates, alreadyShielded, availableShields, today
        );

        if (result.didProtectAnyDay()) {
            store.addShieldedDates(result.getNewlyProtectedDates());
            store.setStreakShieldCount(result.getRemainingShields());
        }
        return result;
    }

    /**
     * Tính Streak tổng hợp bao gồm cả ngày hoạt động thật và các ngày đã được Khiên bảo vệ.
     */
    public StreakSummary getCombinedStreakSummary() {
        StreakShieldHelper.ShieldProtectionResult shieldResult = applyStreakShieldsIfNeeded();
        StreakCalculator calculator = new StreakCalculator();
        return calculator.calculate(shieldResult.getCombinedActiveDates(), StatisticsDateUtils.getTodayDateString());
    }

    /**
     * Thực hiện trừ 50 XP (hoặc 1 Vé quay miễn phí), chọn ô phần thưởng ngẫu nhiên có trọng số
     * và ghi vào kho vật phẩm (cần gọi trước khi bắt đầu hiệu ứng quay trên UI).
     */
    public SpinExecutionResult executeWheelSpin() {
        boolean usedFreeTicket = false;
        int spentCost = 0;

        if (store.consumeFreeSpin()) {
            usedFreeTicket = true;
        } else {
            int available = getAvailableSpendableXp();
            if (available < WheelRewardCatalog.SPIN_COST_XP) {
                return SpinExecutionResult.fail(
                        "Bạn cần tối thiểu " + WheelRewardCatalog.SPIN_COST_XP + " XP để quay!"
                );
            }
            spentCost = WheelRewardCatalog.SPIN_COST_XP;
            store.addSpentSpinXp(spentCost);
        }

        WheelReward reward = WheelRewardCatalog.pickWeightedReward(random.nextDouble());
        applyWheelReward(reward);
        store.recordSpinHistory(reward.getTitle(), spentCost);

        return SpinExecutionResult.ok(reward, spentCost, usedFreeTicket);
    }

    private void applyWheelReward(WheelReward reward) {
        if (reward == null) return;
        switch (reward.getType()) {
            case XP:
                store.addExtraBonusXp(reward.getAmount());
                break;
            case STREAK_SHIELD:
                store.addStreakShields(reward.getAmount());
                break;
            case FREE_SPIN:
                store.addFreeSpins(reward.getAmount());
                break;
            case DOUBLE_XP:
                store.addDoubleXpCharges(reward.getAmount());
                break;
        }
    }

    /**
     * Kiểm tra xem người dùng có vừa lên cấp mới so với lần ghi nhận trước không.
     */
    public int consumeLevelUpIfAny() {
        XpLevelCalculator.LevelProgress current = getCurrentLevelProgress();
        int currentLevel = current.getLevel();
        int lastSeen = store.getLastSeenLevel();

        if (lastSeen <= 0) {
            store.setLastSeenLevel(currentLevel);
            return -1;
        }
        if (currentLevel > lastSeen) {
            store.setLastSeenLevel(currentLevel);
            return currentLevel;
        }
        return -1;
    }

    public void syncInitialLevelBaseline() {
        if (store.getLastSeenLevel() <= 0) {
            store.setLastSeenLevel(getCurrentLevelProgress().getLevel());
        }
    }

    public List<DailyQuest> getTodayQuests() {
        String today = StatisticsDateUtils.getTodayDateString();
        int completedToday = dbHelper.getCompletedTasksCountByDate(today);
        int journalsToday = dbHelper.getJournalsCountByDate(today);
        int highPriorityToday = dbHelper.getCompletedHighPriorityTasksCountByDate(today);

        List<DailyQuest> quests = new ArrayList<>(3);

        quests.add(new DailyQuest(
                DailyQuest.QUEST_DAILY_TASKS,
                "Hoàn thành 2 nhiệm vụ hôm nay",
                "Duy trì nhịp độ bằng cách hoàn thành 2 bước hành động trong ngày",
                completedToday,
                2,
                30,
                store.isQuestClaimed(today, DailyQuest.QUEST_DAILY_TASKS)
        ));

        quests.add(new DailyQuest(
                DailyQuest.QUEST_DAILY_JOURNAL,
                "Viết 1 bài nhật ký hành trình",
                "Ghi lại cảm xúc và chiến lược học tập/làm việc hôm nay",
                journalsToday,
                1,
                20,
                store.isQuestClaimed(today, DailyQuest.QUEST_DAILY_JOURNAL)
        ));

        quests.add(new DailyQuest(
                DailyQuest.QUEST_HIGH_PRIORITY,
                "Chinh phục 1 việc ưu tiên Cao",
                "Ưu tiên giải quyết nhiệm vụ quan trọng nhất trong ngày",
                highPriorityToday,
                1,
                40,
                store.isQuestClaimed(today, DailyQuest.QUEST_HIGH_PRIORITY)
        ));

        return quests;
    }

    public boolean claimQuestReward(DailyQuest quest) {
        if (quest == null || !quest.isReadyToClaim()) {
            return false;
        }
        String today = StatisticsDateUtils.getTodayDateString();
        return store.markQuestClaimed(today, quest.getId(), quest.getRewardXp());
    }

    public DailyQuestStore getStore() {
        return store;
    }
}
