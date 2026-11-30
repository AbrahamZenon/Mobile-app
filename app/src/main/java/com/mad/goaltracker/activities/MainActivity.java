package com.mad.goaltracker.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.mad.goaltracker.GoalTrackerApp;
import com.mad.goaltracker.R;
import com.mad.goaltracker.adapters.GoalAdapter;
import com.mad.goaltracker.database.DatabaseHelper;
import com.mad.goaltracker.gamification.AchievementEventCoordinator;
import com.mad.goaltracker.gamification.DailyCheckInHelper;
import com.mad.goaltracker.gamification.DailyQuestUiHelper;
import com.mad.goaltracker.gamification.GamificationFeedbackHelper;
import com.mad.goaltracker.gamification.GamificationProgressEngine;
import com.mad.goaltracker.gamification.StreakSummary;
import com.mad.goaltracker.gamification.XpLevelCalculator;
import com.mad.goaltracker.models.Badge;
import com.mad.goaltracker.models.DailyQuest;
import com.mad.goaltracker.models.Goal;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Màn hình Dashboard chính của ứng dụng GoalTracker.
 * Tích hợp toàn diện các phân hệ của Thành viên 2 (Prompt 8):
 * - Điều hướng: StatisticsActivity, GamificationActivity, NotificationSettingsActivity.
 * - Thanh HUD góc trên trái: Streak (icon + số ngày), Level & thanh XP.
 * - Khối Nhiệm vụ hằng ngày (Daily Quests) + tiến độ huy hiệu.
 * - Tự động hiển thị Achievement Dialog khi có thành tích mới sau các thao tác nghiệp vụ.
 */
public class MainActivity extends AppCompatActivity {

    private DatabaseHelper dbHelper;
    private RecyclerView rvGoals;
    private GoalAdapter goalAdapter;
    private TextView tvGoalCount, tvEmptyGoals;
    private ChipGroup chipGroupCategory;
    private FloatingActionButton fabAddGoal;
    private ImageButton btnSecuritySettings;

    // Navigation & Gamification Views (Prompt 8)
    private ImageButton btnStatistics;
    private ImageButton btnGamification;
    private ImageButton btnNotificationSettings;
    private LinearLayout layoutTopHud;
    private LinearLayout layoutDashboardQuestHeader;
    private LinearLayout layoutDailyCheckInBar;
    private TextView tvCheckInPrompt;
    private android.widget.Button btnClaimCheckIn;
    private LinearLayout layoutDashboardDailyQuests;
    private CardView cardDashboardGamification;
    private TextView btnDashboardWheel;
    private TextView tvDashboardStreak;
    private TextView tvDashboardBadgeCount;
    private TextView tvDashboardLevel;
    private TextView tvDashboardXpText;
    private ProgressBar pbDashboardXp;
    private final ExecutorService xpExecutor = Executors.newSingleThreadExecutor();
    private MaterialButton btnNavStatistics;
    private MaterialButton btnNavGamification;
    private MaterialButton btnNavNotifications;

    private String currentCategoryFilter = "Tất cả";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        dbHelper = new DatabaseHelper(this);

        initViews();
        setupRecyclerView();
        setupCategoryFilter();
        setupListeners();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadDashboardAndGoalsAsync(true);
    }

    private void showLevelUpDialog(final int newLevel) {
        final String rankTitle = XpLevelCalculator.getRankTitleForLevel(newLevel);
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed() || getSupportFragmentManager().isStateSaved()) return;
            if (getSupportFragmentManager().findFragmentByTag(AchievementDialogFragment.TAG) != null) return;
            AchievementDialogFragment dialog = AchievementDialogFragment.newLevelUpInstance(newLevel, rankTitle);
            dialog.show(getSupportFragmentManager(), AchievementDialogFragment.TAG);
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        xpExecutor.shutdown();
    }

    private void initViews() {
        rvGoals = findViewById(R.id.rvGoals);
        tvGoalCount = findViewById(R.id.tvGoalCount);
        tvEmptyGoals = findViewById(R.id.tvEmptyGoals);
        chipGroupCategory = findViewById(R.id.chipGroupCategory);
        fabAddGoal = findViewById(R.id.fabAddGoal);
        btnSecuritySettings = findViewById(R.id.btnSecuritySettings);

        // Prompt 8 Navigation & Gamification views
        btnStatistics = findViewById(R.id.btnStatistics);
        btnGamification = findViewById(R.id.btnGamification);
        btnNotificationSettings = findViewById(R.id.btnNotificationSettings);
        layoutTopHud = findViewById(R.id.layoutTopHud);
        layoutDashboardQuestHeader = findViewById(R.id.layoutDashboardQuestHeader);
        layoutDailyCheckInBar = findViewById(R.id.layoutDailyCheckInBar);
        tvCheckInPrompt = findViewById(R.id.tvCheckInPrompt);
        btnClaimCheckIn = findViewById(R.id.btnClaimCheckIn);
        layoutDashboardDailyQuests = findViewById(R.id.layoutDashboardDailyQuests);
        cardDashboardGamification = findViewById(R.id.cardDashboardGamification);
        btnDashboardWheel = findViewById(R.id.btnDashboardWheel);
        tvDashboardStreak = findViewById(R.id.tvDashboardStreak);
        tvDashboardBadgeCount = findViewById(R.id.tvDashboardBadgeCount);
        tvDashboardLevel = findViewById(R.id.tvDashboardLevel);
        tvDashboardXpText = findViewById(R.id.tvDashboardXpText);
        pbDashboardXp = findViewById(R.id.pbDashboardXp);
        btnNavStatistics = findViewById(R.id.btnNavStatistics);
        btnNavGamification = findViewById(R.id.btnNavGamification);
        btnNavNotifications = findViewById(R.id.btnNavNotifications);
    }

    private void setupRecyclerView() {
        rvGoals.setLayoutManager(new LinearLayoutManager(this));
        goalAdapter = new GoalAdapter(this, new ArrayList<>());
        rvGoals.setAdapter(goalAdapter);
    }

    private void setupCategoryFilter() {
        chipGroupCategory.setOnCheckedChangeListener((group, checkedId) -> {
            Chip chip = findViewById(checkedId);
            if (chip != null) {
                currentCategoryFilter = chip.getText().toString();
            } else {
                currentCategoryFilter = "Tất cả";
            }
            loadDashboardAndGoalsAsync(false);
        });
    }

    private void setupListeners() {
        fabAddGoal.setOnClickListener(v -> {
            Intent intent = new Intent(MainActivity.this, AddEditGoalActivity.class);
            startActivity(intent);
        });

        btnSecuritySettings.setOnClickListener(v -> {
            Intent intent = new Intent(MainActivity.this, SecurityPinActivity.class);
            intent.putExtra(SecurityPinActivity.EXTRA_IS_SETTINGS_MODE, true);
            startActivity(intent);
        });

        // Prompt 8 Navigation Listeners
        View.OnClickListener statsListener = v -> startActivity(new Intent(MainActivity.this, StatisticsActivity.class));
        if (btnStatistics != null) btnStatistics.setOnClickListener(statsListener);
        if (btnNavStatistics != null) btnNavStatistics.setOnClickListener(statsListener);

        View.OnClickListener gamificationListener = v -> startActivity(new Intent(MainActivity.this, GamificationActivity.class));
        if (btnGamification != null) btnGamification.setOnClickListener(gamificationListener);
        if (btnNavGamification != null) btnNavGamification.setOnClickListener(gamificationListener);
        if (layoutTopHud != null) layoutTopHud.setOnClickListener(gamificationListener);
        if (layoutDashboardQuestHeader != null) layoutDashboardQuestHeader.setOnClickListener(gamificationListener);
        if (cardDashboardGamification != null) cardDashboardGamification.setOnClickListener(gamificationListener);

        View.OnClickListener notifListener = v -> startActivity(new Intent(MainActivity.this, NotificationSettingsActivity.class));
        if (btnNotificationSettings != null) btnNotificationSettings.setOnClickListener(notifListener);
        if (btnNavNotifications != null) btnNavNotifications.setOnClickListener(notifListener);

        if (btnDashboardWheel != null) {
            btnDashboardWheel.setOnClickListener(v -> startActivity(new Intent(MainActivity.this, LuckyWheelActivity.class)));
        }
        if (btnClaimCheckIn != null) {
            btnClaimCheckIn.setOnClickListener(this::handleClaimDailyCheckIn);
        }
    }

    /**
     * Tải toàn bộ danh sách mục tiêu và dữ liệu Gamification trên luồng nền
     * sau khi đảm bảo quá trình seed lần đầu của Application đã hoàn tất,
     * tránh chặn Main Thread lúc khởi động gây đen màn hình.
     */
    private void loadDashboardAndGoalsAsync(final boolean checkCelebrations) {
        final String filter = currentCategoryFilter;
        xpExecutor.execute(() -> {
            GoalTrackerApp.awaitStartupTasks();

            final List<Goal> goals = dbHelper.getAllGoals(filter);
            final int unlockedBadges = dbHelper.getUnlockedBadgesCount();
            final int badgeCountRaw = dbHelper.getAllBadges().size();
            final int totalBadges = badgeCountRaw > 0 ? badgeCountRaw : 8;

            GamificationProgressEngine engine = new GamificationProgressEngine(MainActivity.this, dbHelper);
            engine.ensureDailyFreeSpinGranted();
            final StreakSummary combinedStreak = engine.getCombinedStreakSummary();
            final boolean activeToday = engine.hasActivityToday();
            final String milestoneNotice = combinedStreak != null
                    ? engine.checkAndClaimStreakMilestones(combinedStreak.getCurrentStreak())
                    : null;
            final DailyCheckInHelper.CheckInStatus checkInStatus = engine.getCheckInStatus();
            final XpLevelCalculator.LevelProgress lp = engine.getCurrentLevelProgress();
            final List<DailyQuest> quests = engine.getTodayQuests();
            final int freeSpins = engine.getStore().getFreeSpinCount();

            final List<Badge> pendingBadges = checkCelebrations
                    ? AchievementEventCoordinator.getPendingBadgesToCelebrate(MainActivity.this, dbHelper)
                    : null;
            final int newLevelUp = (checkCelebrations && (pendingBadges == null || pendingBadges.isEmpty()))
                    ? engine.consumeLevelUpIfAny()
                    : -1;

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;

                goalAdapter.setGoalList(goals);
                tvGoalCount.setText("Đang quản lý " + goals.size() + " mục tiêu");
                if (goals.isEmpty()) {
                    tvEmptyGoals.setVisibility(View.VISIBLE);
                    rvGoals.setVisibility(View.GONE);
                } else {
                    tvEmptyGoals.setVisibility(View.GONE);
                    rvGoals.setVisibility(View.VISIBLE);
                }

                if (tvDashboardBadgeCount != null) {
                    tvDashboardBadgeCount.setText(unlockedBadges + " / " + totalBadges);
                }
                if (tvDashboardStreak != null && combinedStreak != null) {
                    int s = combinedStreak.getCurrentStreak();
                    String suffix = (s > 0 && activeToday) ? " ngày ✓" : (s > 0 ? " ngày ⏳" : " ngày");
                    tvDashboardStreak.setText(s + suffix);
                }
                if (btnDashboardWheel != null) {
                    btnDashboardWheel.setText(freeSpins > 0 ? ("🎡 Free (" + freeSpins + ")") : "🎡 Quay");
                }
                if (layoutDailyCheckInBar != null) {
                    if (checkInStatus != null && checkInStatus.canCheckInToday()) {
                        layoutDailyCheckInBar.setVisibility(View.VISIBLE);
                        if (tvCheckInPrompt != null) {
                            tvCheckInPrompt.setText("🎁 Điểm danh Ngày "
                                    + checkInStatus.getCurrentCycleDay() + ": "
                                    + checkInStatus.getTodayReward().getLabel());
                        }
                    } else {
                        layoutDailyCheckInBar.setVisibility(View.GONE);
                    }
                }
                if (milestoneNotice != null) {
                    android.widget.Toast.makeText(MainActivity.this,
                            "🔥 Chúc mừng đạt " + milestoneNotice, android.widget.Toast.LENGTH_LONG).show();
                }
                bindLevelProgressUi(lp);
                DailyQuestUiHelper.renderQuests(
                        MainActivity.this,
                        layoutDashboardDailyQuests,
                        R.layout.item_dashboard_daily_quest,
                        quests,
                        MainActivity.this::handleClaimQuest
                );

                if (checkCelebrations) {
                    if (pendingBadges != null && !pendingBadges.isEmpty()) {
                        if (!getSupportFragmentManager().isStateSaved()
                                && getSupportFragmentManager().findFragmentByTag(AchievementDialogFragment.TAG) == null) {
                            AchievementDialogFragment.newCelebrationInstance(new ArrayList<>(pendingBadges))
                                    .show(getSupportFragmentManager(), AchievementDialogFragment.TAG);
                        }
                    } else if (newLevelUp > 0) {
                        showLevelUpDialog(newLevelUp);
                    }
                }
            });
        });
    }

    private void bindLevelProgressUi(XpLevelCalculator.LevelProgress lp) {
        if (lp == null) return;
        if (tvDashboardLevel != null) {
            tvDashboardLevel.setText("Lv." + lp.getLevel() + " • " + lp.getRankTitle());
        }
        if (tvDashboardXpText != null) {
            tvDashboardXpText.setText(lp.getCurrentLevelXp() + "/" + lp.getXpForNextLevel() + " XP");
        }
        if (pbDashboardXp != null) {
            pbDashboardXp.setProgress(lp.getProgressPercent());
        }
    }

    private void handleClaimDailyCheckIn(final View anchorView) {
        xpExecutor.execute(() -> {
            GamificationProgressEngine engine = new GamificationProgressEngine(MainActivity.this, dbHelper);
            final DailyCheckInHelper.CheckInReward reward = engine.claimDailyCheckIn();
            if (reward == null) return;

            final XpLevelCalculator.LevelProgress updatedLevel = engine.getCurrentLevelProgress();
            final int newLevelUp = engine.consumeLevelUpIfAny();
            final int freeSpins = engine.getStore().getFreeSpinCount();

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                GamificationFeedbackHelper.playTaskCompleteFeedback(
                        MainActivity.this, anchorView, reward.getXpBonus(), newLevelUp > 0
                );
                if (layoutDailyCheckInBar != null) {
                    layoutDailyCheckInBar.setVisibility(View.GONE);
                }
                if (btnDashboardWheel != null) {
                    btnDashboardWheel.setText(freeSpins > 0 ? ("🎡 Free (" + freeSpins + ")") : "🎡 Quay");
                }
                bindLevelProgressUi(updatedLevel);
                android.widget.Toast.makeText(MainActivity.this,
                        "🎉 Điểm danh Ngày " + reward.getDayNumber() + ": " + reward.getLabel(),
                        android.widget.Toast.LENGTH_SHORT).show();
                if (newLevelUp > 0) {
                    showLevelUpDialog(newLevelUp);
                }
            });
        });
    }

    private void handleClaimQuest(final DailyQuest quest, final View anchorView) {
        xpExecutor.execute(() -> {
            GamificationProgressEngine engine = new GamificationProgressEngine(MainActivity.this, dbHelper);
            if (!engine.claimQuestReward(quest)) return;

            final XpLevelCalculator.LevelProgress updatedLevel = engine.getCurrentLevelProgress();
            final int newLevelUp = engine.consumeLevelUpIfAny();
            final List<DailyQuest> updatedQuests = engine.getTodayQuests();

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                GamificationFeedbackHelper.playTaskCompleteFeedback(
                        MainActivity.this, anchorView, quest.getRewardXp(), newLevelUp > 0
                );
                bindLevelProgressUi(updatedLevel);
                DailyQuestUiHelper.renderQuests(
                        MainActivity.this,
                        layoutDashboardDailyQuests,
                        R.layout.item_dashboard_daily_quest,
                        updatedQuests,
                        MainActivity.this::handleClaimQuest
                );
                if (newLevelUp > 0) {
                    showLevelUpDialog(newLevelUp);
                }
            });
        });
    }
}
