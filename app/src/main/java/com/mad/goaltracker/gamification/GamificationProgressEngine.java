package com.mad.goaltracker.gamification;

import android.content.Context;

import com.mad.goaltracker.database.DatabaseHelper;
import com.mad.goaltracker.models.DailyQuest;
import com.mad.goaltracker.utils.StatisticsDateUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Engine tổng hợp XP/Level và 3 Nhiệm vụ hằng ngày (Daily Quests) từ dữ liệu thật trong SQLite.
 */
public class GamificationProgressEngine {

    private final DatabaseHelper dbHelper;
    private final DailyQuestStore store;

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

        int totalXp = XpLevelCalculator.computeTotalXp(
                taskXp, completedGoals, journalsCount, unlockedBadges, questBonusXp
        );
        return XpLevelCalculator.calculateLevelProgress(totalXp);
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
