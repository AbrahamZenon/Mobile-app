package com.mad.goaltracker.activities;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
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
import com.mad.goaltracker.gamification.DailyCheckInHelper;
import com.mad.goaltracker.gamification.GamificationProgressEngine;
import com.mad.goaltracker.gamification.StreakCalculator;
import com.mad.goaltracker.gamification.StreakShieldHelper;
import com.mad.goaltracker.gamification.StreakSummary;
import com.mad.goaltracker.gamification.XpLevelCalculator;
import com.mad.goaltracker.models.Badge;
import com.mad.goaltracker.models.DailyQuest;
import com.mad.goaltracker.models.Goal;
import com.mad.goaltracker.utils.StatisticsDateUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Màn hình Trang Chủ tối giản của GoalTracker với 2 trụ cột nổi bật:
 * 1. Hero Streak Card (Chuỗi hoạt động 7 ngày, Kỷ lục, Khiên bảo vệ, Hệ số thưởng XP).
 * 2. Danh sách Mục tiêu cá nhân + thanh 4 nút chuyển sang các tính năng phụ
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

    // Navigation & Signature Streak Views
    private View btnStatistics;
    private View btnGamification;
    private View btnNotificationSettings;
    private View btnDashboardWheel;
    private LinearLayout layoutTopHud;
    private TextView tvDashboardLevelPill;
    private TextView tvDashboardWheelLabel;
    private TextView tvDashboardGamificationLabel;

    private ImageView ivDashboardStreakFlame;
    private TextView tvDashboardStreakNumber;
    private LinearLayout layoutDashboardStreakWeekStrip;
    private TextView tvDashboardLongestStreak;
    private TextView tvDashboardShieldCount;
    private TextView tvDashboardStreakMultiplier;
    private TextView tvDashboardStreakEncouragement;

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
        tvDashboardLevelPill = findViewById(R.id.tvDashboardLevelPill);
        tvDashboardWheelLabel = findViewById(R.id.tvDashboardWheelLabel);
        tvDashboardGamificationLabel = findViewById(R.id.tvDashboardGamificationLabel);

        ivDashboardStreakFlame = findViewById(R.id.ivDashboardStreakFlame);
        tvDashboardStreakNumber = findViewById(R.id.tvDashboardStreakNumber);
        layoutDashboardStreakWeekStrip = findViewById(R.id.layoutDashboardStreakWeekStrip);
        tvDashboardLongestStreak = findViewById(R.id.tvDashboardLongestStreak);
        tvDashboardShieldCount = findViewById(R.id.tvDashboardShieldCount);
        tvDashboardStreakMultiplier = findViewById(R.id.tvDashboardStreakMultiplier);
        tvDashboardStreakEncouragement = findViewById(R.id.tvDashboardStreakEncouragement);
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

            GamificationProgressEngine engine = new GamificationProgressEngine(MainActivity.this, dbHelper);
            engine.ensureDailyFreeSpinGranted();
            final StreakShieldHelper.ShieldProtectionResult shieldResult = engine.applyStreakShieldsIfNeeded();
            final List<String> activityDates = dbHelper.getAllActivityDates();
            final Set<String> shieldedDates = engine.getStore().getShieldedDates();
            final StreakSummary combinedStreak = new StreakCalculator().calculate(
                    shieldResult.getCombinedActiveDates(), StatisticsDateUtils.getTodayDateString()
            );

            final String milestoneNotice = combinedStreak != null
                    ? engine.checkAndClaimStreakMilestones(combinedStreak.getCurrentStreak())
                    : null;
            final XpLevelCalculator.LevelProgress lp = engine.getCurrentLevelProgress();
            final List<DailyQuest> quests = engine.getTodayQuests();
            final int shields = engine.getStore().getStreakShieldCount();
            final int freeSpins = engine.getStore().getFreeSpinCount();
            final int todayXp = engine.getTodayEarnedXp();
            final int dailyXpTarget = engine.getDailyXpTarget();

            int readyCount = 0;
            for (DailyQuest q : quests) {
                if (!q.isClaimed() && q.isReadyToClaim()) {
                    readyCount++;
                }
            }
            final int readyQuests = readyCount;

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

                if (tvDashboardLevelPill != null && lp != null) {
                    String xpTick = todayXp >= dailyXpTarget ? " ✓" : "";
                    tvDashboardLevelPill.setText(String.format(Locale.US, "Lv.%d • %d/%d XP%s",
                            lp.getLevel(), todayXp, dailyXpTarget, xpTick));
                }

                int currentStreak = combinedStreak != null ? combinedStreak.getCurrentStreak() : 0;
                int longestStreak = combinedStreak != null ? combinedStreak.getLongestStreak() : 0;

                if (tvDashboardStreakNumber != null) {
                    tvDashboardStreakNumber.setText(String.format(Locale.US, "%d NGÀY", currentStreak));
                }
                if (tvDashboardLongestStreak != null) {
                    tvDashboardLongestStreak.setText(getString(R.string.streak_record_label, longestStreak));
                }
                if (tvDashboardShieldCount != null) {
                    tvDashboardShieldCount.setText(String.format(Locale.US, "🛡️ %d Khiên", shields));
                }
                if (tvDashboardStreakMultiplier != null) {
                    int bonusPct = DailyCheckInHelper.getStreakBonusPercent(currentStreak);
                    if (bonusPct > 0) {
                        tvDashboardStreakMultiplier.setText(
                                String.format(Locale.US, "Hệ số Chuỗi: +%d%% XP mỗi việc!", bonusPct));
                    } else {
                        tvDashboardStreakMultiplier.setText("Đạt Streak 3 ngày để nhận +10% XP");
                    }
                }
                if (tvDashboardStreakEncouragement != null) {
                    tvDashboardStreakEncouragement.setVisibility(currentStreak == 0 ? View.VISIBLE : View.GONE);
                }
                if (currentStreak > 0 && ivDashboardStreakFlame != null) {
                    ivDashboardStreakFlame.setScaleX(0.75f);
                    ivDashboardStreakFlame.setScaleY(0.75f);
                    ivDashboardStreakFlame.animate()
                            .scaleX(1.0f)
                            .scaleY(1.0f)
                            .setDuration(450)
                            .setInterpolator(new OvershootInterpolator(2.0f))
                            .start();
                }

                renderStreakWeekStrip(activityDates, shieldedDates);

                if (tvDashboardGamificationLabel != null) {
                    tvDashboardGamificationLabel.setText(readyQuests > 0
                            ? ("Nhiệm vụ (" + readyQuests + ")")
                            : getString(R.string.nav_gamification));
                }
                if (tvDashboardWheelLabel != null) {
                    tvDashboardWheelLabel.setText(freeSpins > 0 ? ("Quay Free (" + freeSpins + ")") : "Vòng quay");
                }

                if (shieldResult.didProtectAnyDay()) {
                    Toast.makeText(MainActivity.this,
                            "🛡️ Khiên Streak đã tự động bảo vệ chuỗi ngày của bạn!",
                            Toast.LENGTH_LONG).show();
                }
                if (milestoneNotice != null) {
                    Toast.makeText(MainActivity.this,
                            "🔥 Chúc mừng đạt " + milestoneNotice, Toast.LENGTH_LONG).show();
                }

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

    private void renderStreakWeekStrip(List<String> activityDates, Set<String> shieldedDates) {
        if (layoutDashboardStreakWeekStrip == null) return;
        layoutDashboardStreakWeekStrip.removeAllViews();

        Set<String> activeSet = new HashSet<>();
        if (activityDates != null) {
            activeSet.addAll(activityDates);
        }
        Set<String> shieldSet = shieldedDates != null ? shieldedDates : new HashSet<>();

        List<String> last7Days = StatisticsDateUtils.getLast7Days();
        float density = getResources().getDisplayMetrics().density;
        int dotSizePx = (int) (30 * density);

        for (int i = 0; i < last7Days.size(); i++) {
            String dateStr = last7Days.get(i);
            boolean isActive = activeSet.contains(dateStr);
            boolean isShielded = !isActive && shieldSet.contains(dateStr);
            boolean isToday = (i == last7Days.size() - 1);
            String dayLabel = StatisticsDateUtils.getDayOfWeekLabel(dateStr);

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams colParams = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
            col.setLayoutParams(colParams);

            TextView tvDay = new TextView(this);
            tvDay.setText(dayLabel);
            tvDay.setTextSize(11f);
            tvDay.setGravity(Gravity.CENTER);
            tvDay.setTextColor(isToday ? Color.parseColor("#E07E00") : Color.parseColor("#777777"));
            tvDay.setTypeface(null, android.graphics.Typeface.BOLD);

            TextView dot = new TextView(this);
            LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dotSizePx, dotSizePx);
            dotParams.topMargin = (int) (4 * density);
            dot.setLayoutParams(dotParams);
            dot.setGravity(Gravity.CENTER);
            dot.setTextSize(13f);
            dot.setTypeface(null, android.graphics.Typeface.BOLD);

            if (isActive) {
                dot.setBackgroundResource(R.drawable.bg_duo_day_active);
                dot.setText("✓");
                dot.setTextColor(Color.WHITE);
            } else if (isShielded) {
                dot.setBackgroundResource(R.drawable.bg_duo_day_shielded);
                dot.setText("🛡");
                dot.setTextColor(Color.WHITE);
            } else {
                dot.setBackgroundResource(R.drawable.bg_duo_day_inactive);
                dot.setText(isToday ? "•" : "");
                dot.setTextColor(Color.parseColor("#AFAFAF"));
            }

            col.addView(tvDay);
            col.addView(dot);
            layoutDashboardStreakWeekStrip.addView(col);
        }
    }
}
