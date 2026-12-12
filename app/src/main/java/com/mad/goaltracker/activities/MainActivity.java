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

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.mad.goaltracker.GoalTrackerApp;
import com.mad.goaltracker.R;
import com.mad.goaltracker.adapters.GoalAdapter;
import com.mad.goaltracker.database.DatabaseHelper;
import com.mad.goaltracker.gamification.AchievementEventCoordinator;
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
 * Màn hình Trang Chủ tối giản của GoalTracker với 2 trụ cột chính:
 * 1. Thẻ tóm tắt Gamification (Streak, Level, thanh XP, mục tiêu XP trong ngày).
 * 2. Danh sách Mục tiêu cá nhân + thanh 4 nút chuyển nhanh sang các tính năng phụ
 *    (Thành tích & Nhiệm vụ, Vòng quay, Thống kê, Nhắc nhở).
 */
public class MainActivity extends AppCompatActivity {

    private DatabaseHelper dbHelper;
    private RecyclerView rvGoals;
    private GoalAdapter goalAdapter;
    private TextView tvGoalCount, tvEmptyGoals;
    private ChipGroup chipGroupCategory;
    private FloatingActionButton fabAddGoal;
    private ImageButton btnSecuritySettings;

    // Navigation & Minimal Hero Gamification Views
    private View btnStatistics;
    private View btnGamification;
    private View btnNotificationSettings;
    private View btnDashboardWheel;
    private LinearLayout layoutTopHud;
    private CardView cardDashboardGamification;
    private TextView tvDashboardWheelLabel;
    private TextView tvDashboardGamificationLabel;
    private TextView tvDashboardStreak;
    private TextView tvDashboardBadgeCount;
    private TextView tvDashboardQuestSummary;
    private TextView tvDashboardDailyXp;
    private TextView tvDashboardLevel;
    private TextView tvDashboardXpText;
    private ProgressBar pbDashboardXp;
    private final ExecutorService xpExecutor = Executors.newSingleThreadExecutor();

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

        btnStatistics = findViewById(R.id.btnStatistics);
        btnGamification = findViewById(R.id.btnGamification);
        btnNotificationSettings = findViewById(R.id.btnNotificationSettings);
        btnDashboardWheel = findViewById(R.id.btnDashboardWheel);
        layoutTopHud = findViewById(R.id.layoutTopHud);
        cardDashboardGamification = findViewById(R.id.cardDashboardGamification);
        tvDashboardWheelLabel = findViewById(R.id.tvDashboardWheelLabel);
        tvDashboardGamificationLabel = findViewById(R.id.tvDashboardGamificationLabel);
        tvDashboardStreak = findViewById(R.id.tvDashboardStreak);
        tvDashboardBadgeCount = findViewById(R.id.tvDashboardBadgeCount);
        tvDashboardQuestSummary = findViewById(R.id.tvDashboardQuestSummary);
        tvDashboardDailyXp = findViewById(R.id.tvDashboardDailyXp);
        tvDashboardLevel = findViewById(R.id.tvDashboardLevel);
        tvDashboardXpText = findViewById(R.id.tvDashboardXpText);
        pbDashboardXp = findViewById(R.id.pbDashboardXp);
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

        View.OnClickListener statsListener = v -> startActivity(new Intent(MainActivity.this, StatisticsActivity.class));
        if (btnStatistics != null) btnStatistics.setOnClickListener(statsListener);

        View.OnClickListener gamificationListener = v -> startActivity(new Intent(MainActivity.this, GamificationActivity.class));
        if (btnGamification != null) btnGamification.setOnClickListener(gamificationListener);
        if (layoutTopHud != null) layoutTopHud.setOnClickListener(gamificationListener);
        if (cardDashboardGamification != null) cardDashboardGamification.setOnClickListener(gamificationListener);

        View.OnClickListener notifListener = v -> startActivity(new Intent(MainActivity.this, NotificationSettingsActivity.class));
        if (btnNotificationSettings != null) btnNotificationSettings.setOnClickListener(notifListener);

        if (btnDashboardWheel != null) {
            btnDashboardWheel.setOnClickListener(v -> startActivity(new Intent(MainActivity.this, LuckyWheelActivity.class)));
        }
    }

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
            final XpLevelCalculator.LevelProgress lp = engine.getCurrentLevelProgress();
            final List<DailyQuest> quests = engine.getTodayQuests();
            final int freeSpins = engine.getStore().getFreeSpinCount();
            final int todayXp = engine.getTodayEarnedXp();
            final int dailyXpTarget = engine.getDailyXpTarget();

            int readyCount = 0;
            int claimedCount = 0;
            for (DailyQuest q : quests) {
                if (q.isClaimed()) {
                    claimedCount++;
                } else if (q.isReadyToClaim()) {
                    readyCount++;
                }
            }
            final int readyQuests = readyCount;
            final int claimedQuests = claimedCount;

            final List<Badge> pendingBadges = checkCelebrations
                    ? AchievementEventCoordinator.getPendingBadgesToCelebrate(MainActivity.this, dbHelper)
                    : null;
            final int newLevelUp = (checkCelebrations && (pendingBadges == null || pendingBadges.isEmpty()))
                    ? engine.consumeLevelUpIfAny()
                    : -1;

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;

                goalAdapter.setGoalList(goals);
                tvGoalCount.setText(goals.size() + " mục tiêu");
                if (goals.isEmpty()) {
                    tvEmptyGoals.setVisibility(View.VISIBLE);
                    rvGoals.setVisibility(View.GONE);
                } else {
                    tvEmptyGoals.setVisibility(View.GONE);
                    rvGoals.setVisibility(View.VISIBLE);
                }

                if (tvDashboardBadgeCount != null) {
                    tvDashboardBadgeCount.setText("⭐ " + unlockedBadges + "/" + totalBadges);
                }
                if (tvDashboardDailyXp != null) {
                    tvDashboardDailyXp.setText(todayXp >= dailyXpTarget
                            ? ("Hôm nay: " + todayXp + "/" + dailyXpTarget + " XP ✓")
                            : ("Hôm nay: " + todayXp + "/" + dailyXpTarget + " XP"));
                }
                if (tvDashboardQuestSummary != null) {
                    if (readyQuests > 0) {
                        tvDashboardQuestSummary.setText("🎁 " + readyQuests + " nhiệm vụ chờ nhận XP!");
                        tvDashboardQuestSummary.setTextColor(getResources().getColor(R.color.duo_green_dark));
                    } else {
                        tvDashboardQuestSummary.setText("🎯 Nhiệm vụ: " + claimedQuests + "/" + quests.size());
                        tvDashboardQuestSummary.setTextColor(getResources().getColor(R.color.text_secondary));
                    }
                }
                if (tvDashboardGamificationLabel != null) {
                    tvDashboardGamificationLabel.setText(readyQuests > 0
                            ? ("Nhiệm vụ (" + readyQuests + ")")
                            : getString(R.string.nav_gamification));
                }
                if (tvDashboardStreak != null && combinedStreak != null) {
                    int s = combinedStreak.getCurrentStreak();
                    String suffix = (s > 0 && activeToday) ? " ngày ✓" : (s > 0 ? " ngày ⏳" : " ngày");
                    tvDashboardStreak.setText(s + suffix);
                }
                if (tvDashboardWheelLabel != null) {
                    tvDashboardWheelLabel.setText(freeSpins > 0 ? ("Quay Free (" + freeSpins + ")") : "Vòng quay");
                }
                if (milestoneNotice != null) {
                    android.widget.Toast.makeText(MainActivity.this,
                            "🔥 Chúc mừng đạt " + milestoneNotice, android.widget.Toast.LENGTH_LONG).show();
                }
                bindLevelProgressUi(lp);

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
}
