package com.mad.goaltracker.activities;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.mad.goaltracker.R;
import com.mad.goaltracker.adapters.BadgeAdapter;
import com.mad.goaltracker.database.DatabaseHelper;
import com.mad.goaltracker.gamification.DailyQuestStore;
import com.mad.goaltracker.gamification.DailyQuestUiHelper;
import com.mad.goaltracker.gamification.DatabaseGamificationDataSource;
import com.mad.goaltracker.gamification.GamificationFeedbackHelper;
import com.mad.goaltracker.gamification.GamificationManager;
import com.mad.goaltracker.gamification.GamificationProgressEngine;
import com.mad.goaltracker.gamification.StreakCalculator;
import com.mad.goaltracker.gamification.StreakShieldHelper;
import com.mad.goaltracker.gamification.StreakSummary;
import com.mad.goaltracker.gamification.WheelRewardCatalog;
import com.mad.goaltracker.gamification.XpLevelCalculator;
import com.mad.goaltracker.models.Badge;
import com.mad.goaltracker.models.DailyQuest;
import com.mad.goaltracker.utils.StatisticsDateUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Màn hình Thành Tích & Gamification phong cách Duolingo của GoalTracker.
 * Hiển thị:
 * - Cấp độ & Điểm kinh nghiệm (XP & Level Progress Card)
 * - Hero Streak Card + Dải lịch hoạt động 7 ngày (T2 - CN)
 * - 3 Nhiệm vụ hằng ngày (Daily Quests) nhận thưởng XP
 * - Tủ huy hiệu 2 cột hiển thị đầy đủ 8 huy hiệu thành tích
 * - Dialog ăn mừng kèm hiệu ứng Confetti khi mở khóa huy hiệu hoặc lên cấp mới
 */
public class GamificationActivity extends AppCompatActivity implements BadgeAdapter.OnBadgeClickListener {

    private static final String KEY_HAS_EVALUATED = "key_has_evaluated";

    private DatabaseHelper dbHelper;
    private GamificationManager gamificationManager;
    private GamificationProgressEngine progressEngine;
    private BadgeAdapter badgeAdapter;

    private ExecutorService executor;
    private Handler mainHandler;

    private TextView btnToggleSound;
    private TextView tvLevelTitle;
    private TextView tvTotalXpPill;
    private ProgressBar pbLevelXp;
    private TextView tvLevelXpRemaining;
    private View cardWheelBanner;
    private TextView tvGamificationWheelSummary;
    private Button btnOpenLuckyWheel;

    private ImageView ivStreakFlame;
    private TextView tvCurrentStreakNumber;
    private TextView tvLongestStreak;
    private TextView tvGamificationShieldCount;
    private TextView tvGamificationStreakMultiplier;
    private TextView tvStreakEncouragement;
    private LinearLayout layoutStreakWeekStrip;
    private LinearLayout layoutDailyQuestsContainer;
    private TextView tvBadgeProgressSummary;
    private RecyclerView rvBadges;
    private ProgressBar progressBarLoading;
    private ImageButton btnBack;
    private Button btnRefreshGamification;

    private boolean hasEvaluatedBadges = false;
    private boolean firstResumeSkipped = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_gamification);

        dbHelper = new DatabaseHelper(this);
        DatabaseGamificationDataSource dataSource = new DatabaseGamificationDataSource(dbHelper);
        gamificationManager = new GamificationManager(dataSource);
        progressEngine = new GamificationProgressEngine(this, dbHelper);

        executor = Executors.newSingleThreadExecutor();
        mainHandler = new Handler(Looper.getMainLooper());

        initViews();
        setupRecyclerView();
        updateSoundToggleUi();

        if (savedInstanceState != null) {
            hasEvaluatedBadges = savedInstanceState.getBoolean(KEY_HAS_EVALUATED, false);
        }

        loadGamificationData(!hasEvaluatedBadges);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!firstResumeSkipped) {
            firstResumeSkipped = true;
            return;
        }
        loadGamificationData(false);
    }

    private void initViews() {
        btnToggleSound = findViewById(R.id.btnToggleSound);
        tvLevelTitle = findViewById(R.id.tvLevelTitle);
        tvTotalXpPill = findViewById(R.id.tvTotalXpPill);
        pbLevelXp = findViewById(R.id.pbLevelXp);
        tvLevelXpRemaining = findViewById(R.id.tvLevelXpRemaining);
        cardWheelBanner = findViewById(R.id.cardWheelBanner);
        tvGamificationWheelSummary = findViewById(R.id.tvGamificationWheelSummary);
        btnOpenLuckyWheel = findViewById(R.id.btnOpenLuckyWheel);

        ivStreakFlame = findViewById(R.id.ivStreakFlame);
        tvCurrentStreakNumber = findViewById(R.id.tvCurrentStreakNumber);
        tvLongestStreak = findViewById(R.id.tvLongestStreak);
        tvGamificationShieldCount = findViewById(R.id.tvGamificationShieldCount);
        tvGamificationStreakMultiplier = findViewById(R.id.tvGamificationStreakMultiplier);
        tvStreakEncouragement = findViewById(R.id.tvStreakEncouragement);
        layoutStreakWeekStrip = findViewById(R.id.layoutStreakWeekStrip);
        layoutDailyQuestsContainer = findViewById(R.id.layoutDailyQuestsContainer);
        tvBadgeProgressSummary = findViewById(R.id.tvBadgeProgressSummary);
        rvBadges = findViewById(R.id.rvBadges);
        progressBarLoading = findViewById(R.id.progressBarLoading);
        btnBack = findViewById(R.id.btnBack);
        btnRefreshGamification = findViewById(R.id.btnRefreshGamification);

        btnBack.setOnClickListener(v -> onBackPressed());
        btnRefreshGamification.setOnClickListener(v -> loadGamificationData(true));

        View.OnClickListener wheelListener = v -> startActivity(new Intent(GamificationActivity.this, LuckyWheelActivity.class));
        if (btnOpenLuckyWheel != null) btnOpenLuckyWheel.setOnClickListener(wheelListener);
        if (cardWheelBanner != null) cardWheelBanner.setOnClickListener(wheelListener);

        if (btnToggleSound != null) {
            btnToggleSound.setOnClickListener(v -> {
                boolean next = !progressEngine.getStore().isSoundEnabled();
                progressEngine.getStore().setSoundEnabled(next);
                updateSoundToggleUi();
                GamificationFeedbackHelper.triggerHaptic(v);
                if (next) {
                    GamificationFeedbackHelper.playChimeAsync(false);
                }
            });
        }
    }

    private void updateSoundToggleUi() {
        if (btnToggleSound == null) return;
        boolean enabled = progressEngine.getStore().isSoundEnabled();
        btnToggleSound.setText(enabled ? "🔊 Âm thanh: Bật" : "🔇 Âm thanh: Tắt");
        btnToggleSound.setTextColor(Color.parseColor(enabled ? "#1899D6" : "#777777"));
    }

    private void setupRecyclerView() {
        badgeAdapter = new BadgeAdapter(new ArrayList<Badge>(), this);
        rvBadges.setLayoutManager(new GridLayoutManager(this, 2));
        rvBadges.setAdapter(badgeAdapter);
    }

    private void loadGamificationData(final boolean shouldEvaluateBadges) {
        if (progressBarLoading != null) {
            progressBarLoading.setVisibility(View.VISIBLE);
        }

        executor.execute(() -> {
            try {
                List<Badge> badgesToCelebrate = com.mad.goaltracker.gamification.AchievementEventCoordinator
                        .getPendingBadgesToCelebrate(GamificationActivity.this, dbHelper);
                if (badgesToCelebrate == null) {
                    badgesToCelebrate = new ArrayList<>();
                }

                if (badgesToCelebrate.isEmpty() && shouldEvaluateBadges) {
                    List<Badge> newlyEvaluated = gamificationManager.evaluateAndUnlockBadges();
                    if (newlyEvaluated != null && !newlyEvaluated.isEmpty()) {
                        badgesToCelebrate = newlyEvaluated;
                    }
                }

                final List<Badge> newlyUnlocked = badgesToCelebrate;
                final StreakShieldHelper.ShieldProtectionResult shieldResult = progressEngine.applyStreakShieldsIfNeeded();
                final List<String> activityDates = dbHelper.getAllActivityDates();
                final Set<String> shieldedDates = progressEngine.getStore().getShieldedDates();
                final StreakSummary streakSummary = new StreakCalculator().calculate(
                        shieldResult.getCombinedActiveDates(), StatisticsDateUtils.getTodayDateString()
                );
                final List<Badge> allBadges = dbHelper.getAllBadges();
                final int unlockedCount = dbHelper.getUnlockedBadgesCount();
                final XpLevelCalculator.LevelProgress levelProgress = progressEngine.getCurrentLevelProgress();
                final int availableXp = progressEngine.getAvailableSpendableXp();
                final List<DailyQuest> dailyQuests = progressEngine.getTodayQuests();
                final int newLevelUp = progressEngine.consumeLevelUpIfAny();

                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed()) return;

                    bindGamificationData(levelProgress, availableXp, streakSummary, activityDates, shieldedDates, dailyQuests, allBadges, unlockedCount);

                    if (shieldResult.didProtectAnyDay()) {
                        Toast.makeText(GamificationActivity.this,
                                "🛡️ Khiên Streak đã tự động bảo vệ chuỗi ngày của bạn!",
                                Toast.LENGTH_LONG).show();
                    }

                    if (newlyUnlocked != null && !newlyUnlocked.isEmpty()) {
                        showAchievementDialog(newlyUnlocked);
                    } else if (newLevelUp > 0) {
                        showLevelUpDialog(newLevelUp, XpLevelCalculator.getRankTitleForLevel(newLevelUp));
                    }

                    hasEvaluatedBadges = true;

                    if (progressBarLoading != null) {
                        progressBarLoading.setVisibility(View.GONE);
                    }
                });

            } catch (final Throwable t) {
                mainHandler.post(() -> {
                    if (progressBarLoading != null) {
                        progressBarLoading.setVisibility(View.GONE);
                    }
                    Toast.makeText(GamificationActivity.this,
                            "Không thể tải dữ liệu thành tích. Vui lòng thử lại!",
                            Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void bindGamificationData(XpLevelCalculator.LevelProgress levelProgress, int availableXp, StreakSummary streak,
                                      List<String> activityDates, Set<String> shieldedDates, List<DailyQuest> quests,
                                      List<Badge> badges, int unlockedCount) {
        if (levelProgress != null) {
            tvLevelTitle.setText(String.format(Locale.US, "Level %d • %s", levelProgress.getLevel(), levelProgress.getRankTitle()));
            tvTotalXpPill.setText(String.format(Locale.US, "%d XP", levelProgress.getTotalXp()));
            pbLevelXp.setProgress(levelProgress.getProgressPercent());
            int todayXp = progressEngine.getTodayEarnedXp();
            int dailyTarget = progressEngine.getDailyXpTarget();
            String dailyStatus = String.format(Locale.US, "\n⚡ Hôm nay: %d/%d XP%s",
                    todayXp, dailyTarget, todayXp >= dailyTarget ? " (Đã đạt!)" : "");
            tvLevelXpRemaining.setText(String.format(Locale.US, "%d / %d XP (còn %d XP lên cấp tiếp theo)%s",
                    levelProgress.getCurrentLevelXp(), levelProgress.getXpForNextLevel(), levelProgress.getXpRemaining(), dailyStatus));
        }

        DailyQuestStore store = progressEngine.getStore();
        int shields = store.getStreakShieldCount();
        int freeSpins = store.getFreeSpinCount();
        int doubleXp = store.getDoubleXpCharges();
        if (tvGamificationWheelSummary != null) {
            tvGamificationWheelSummary.setText(String.format(Locale.US,
                    "Khả dụng: %d XP • 🛡️ %d • 🎟️ %d • ⚡ %d", availableXp, shields, freeSpins, doubleXp));
        }
        if (btnOpenLuckyWheel != null) {
            btnOpenLuckyWheel.setText(freeSpins > 0
                    ? String.format(Locale.US, "QUAY FREE (%d)", freeSpins)
                    : String.format(Locale.US, "QUAY (-%d XP)", WheelRewardCatalog.SPIN_COST_XP));
        }
        if (tvGamificationShieldCount != null) {
            tvGamificationShieldCount.setText(String.format(Locale.US, "🛡️ %d Khiên", shields));
        }

        int currentStreak = (streak != null) ? streak.getCurrentStreak() : 0;
        int longestStreak = (streak != null) ? streak.getLongestStreak() : 0;

        if (tvGamificationStreakMultiplier != null) {
            int bonusPct = com.mad.goaltracker.gamification.DailyCheckInHelper.getStreakBonusPercent(currentStreak);
            if (bonusPct > 0) {
                tvGamificationStreakMultiplier.setText(String.format(Locale.US, "⚡ Hệ số Chuỗi: +%d%% XP mỗi việc!", bonusPct));
            } else {
                tvGamificationStreakMultiplier.setText("⚡ Đạt Streak 3 ngày để nhận +10% XP");
            }
        }

        tvCurrentStreakNumber.setText(String.format(Locale.US, "%d NGÀY", currentStreak));
        tvLongestStreak.setText(getString(R.string.streak_record_label, longestStreak));

        if (currentStreak > 0 && ivStreakFlame != null) {
            ivStreakFlame.setScaleX(0.75f);
            ivStreakFlame.setScaleY(0.75f);
            ivStreakFlame.animate()
                    .scaleX(1.0f)
                    .scaleY(1.0f)
                    .setDuration(450)
                    .setInterpolator(new OvershootInterpolator(2.0f))
                    .start();
        }

        if (currentStreak == 0) {
            tvStreakEncouragement.setVisibility(View.VISIBLE);
        } else {
            tvStreakEncouragement.setVisibility(View.GONE);
        }

        renderStreakWeekStrip(activityDates, shieldedDates);
        renderDailyQuests(quests);

        int totalBadges = (badges != null && !badges.isEmpty()) ? badges.size() : 8;
        tvBadgeProgressSummary.setText(getString(R.string.badge_progress_summary, unlockedCount, totalBadges));

        if (badgeAdapter != null && badges != null) {
            badgeAdapter.updateBadges(badges);
        }
    }

    private void renderDailyQuests(List<DailyQuest> quests) {
        DailyQuestUiHelper.renderQuests(
                this,
                layoutDailyQuestsContainer,
                R.layout.item_daily_quest,
                quests,
                this::handleClaimQuest
        );
    }

    private void handleClaimQuest(final DailyQuest quest, final View anchorView) {
        executor.execute(() -> {
            boolean claimed = progressEngine.claimQuestReward(quest);
            if (!claimed) return;

            final XpLevelCalculator.LevelProgress updatedLevel = progressEngine.getCurrentLevelProgress();
            final int updatedAvailableXp = progressEngine.getAvailableSpendableXp();
            final int newLevelUp = progressEngine.consumeLevelUpIfAny();
            final List<DailyQuest> updatedQuests = progressEngine.getTodayQuests();

            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                GamificationFeedbackHelper.playTaskCompleteFeedback(
                        GamificationActivity.this, anchorView, quest.getRewardXp(), newLevelUp > 0
                );
                tvLevelTitle.setText(String.format(Locale.US, "Level %d • %s", updatedLevel.getLevel(), updatedLevel.getRankTitle()));
                tvTotalXpPill.setText(String.format(Locale.US, "%d XP", updatedLevel.getTotalXp()));
                pbLevelXp.setProgress(updatedLevel.getProgressPercent());
                tvLevelXpRemaining.setText(String.format(Locale.US, "%d / %d XP (còn %d XP lên cấp tiếp theo)",
                        updatedLevel.getCurrentLevelXp(), updatedLevel.getXpForNextLevel(), updatedLevel.getXpRemaining()));
                DailyQuestStore store = progressEngine.getStore();
                if (tvGamificationWheelSummary != null) {
                    tvGamificationWheelSummary.setText(String.format(Locale.US,
                            "Khả dụng: %d XP • 🛡️ %d • 🎟️ %d • ⚡ %d",
                            updatedAvailableXp, store.getStreakShieldCount(), store.getFreeSpinCount(), store.getDoubleXpCharges()));
                }
                renderDailyQuests(updatedQuests);

                if (newLevelUp > 0) {
                    showLevelUpDialog(newLevelUp, XpLevelCalculator.getRankTitleForLevel(newLevelUp));
                }
            });
        });
    }

    private void renderStreakWeekStrip(List<String> activityDates, Set<String> shieldedDates) {
        if (layoutStreakWeekStrip == null) return;
        layoutStreakWeekStrip.removeAllViews();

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
            layoutStreakWeekStrip.addView(col);
        }
    }

    private void showAchievementDialog(List<Badge> newlyUnlocked) {
        if (newlyUnlocked == null || newlyUnlocked.isEmpty()) return;
        if (isFinishing() || isDestroyed() || getSupportFragmentManager().isStateSaved()) return;
        if (getSupportFragmentManager().findFragmentByTag(AchievementDialogFragment.TAG) != null) return;

        AchievementDialogFragment dialog = AchievementDialogFragment.newCelebrationInstance(new ArrayList<>(newlyUnlocked));
        dialog.show(getSupportFragmentManager(), AchievementDialogFragment.TAG);
    }

    private void showLevelUpDialog(int newLevel, String rankTitle) {
        if (isFinishing() || isDestroyed() || getSupportFragmentManager().isStateSaved()) return;
        if (getSupportFragmentManager().findFragmentByTag(AchievementDialogFragment.TAG) != null) return;

        AchievementDialogFragment dialog = AchievementDialogFragment.newLevelUpInstance(newLevel, rankTitle);
        dialog.show(getSupportFragmentManager(), AchievementDialogFragment.TAG);
    }

    @Override
    public void onBadgeClick(Badge badge) {
        if (badge == null) return;
        AchievementDialogFragment dialog = AchievementDialogFragment.newDetailInstance(badge);
        dialog.show(getSupportFragmentManager(), AchievementDialogFragment.TAG);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(KEY_HAS_EVALUATED, hasEvaluatedBadges);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (executor != null && !executor.isShutdown()) {
            executor.shutdown();
        }
    }
}
