package com.mad.goaltracker.activities;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.mad.goaltracker.R;
import com.mad.goaltracker.database.DatabaseHelper;
import com.mad.goaltracker.gamification.DailyQuestStore;
import com.mad.goaltracker.gamification.GamificationFeedbackHelper;
import com.mad.goaltracker.gamification.GamificationProgressEngine;
import com.mad.goaltracker.gamification.WheelRewardCatalog;
import com.mad.goaltracker.gamification.XpLevelCalculator;
import com.mad.goaltracker.models.WheelReward;
import com.mad.goaltracker.views.ConfettiView;
import com.mad.goaltracker.views.LuckyWheelView;

import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Màn hình Vòng Quay Phần Thưởng sử dụng điểm EXP (hoặc Vé Quay Miễn Phí)
 * để nhận Khiên giữ Streak, XP thưởng, Bùa x2 XP hoặc Vé quay thêm.
 */
public class LuckyWheelActivity extends AppCompatActivity {

    private DatabaseHelper dbHelper;
    private GamificationProgressEngine progressEngine;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Random uiRandom = new Random();

    private ImageButton btnWheelBack;
    private TextView tvWheelXpChip;
    private TextView tvWheelLevelText;
    private TextView tvWheelShields;
    private TextView tvWheelFreeSpins;
    private TextView tvWheelDoubleXp;
    private LuckyWheelView luckyWheelView;
    private LinearLayout layoutWheelResultBanner;
    private TextView tvWheelResultTitle;
    private TextView tvWheelResultDesc;
    private Button btnSpinWheel;
    private TextView tvWheelSpinHint;
    private TextView tvWheelPityLabel;
    private android.widget.ProgressBar pbWheelPity;
    private TextView tvWheelHistory;
    private ConfettiView wheelConfettiView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lucky_wheel);

        dbHelper = new DatabaseHelper(this);
        progressEngine = new GamificationProgressEngine(this, dbHelper);

        initViews();
        refreshStateAsync();
    }

    private void initViews() {
        btnWheelBack = findViewById(R.id.btnWheelBack);
        tvWheelXpChip = findViewById(R.id.tvWheelXpChip);
        tvWheelLevelText = findViewById(R.id.tvWheelLevelText);
        tvWheelShields = findViewById(R.id.tvWheelShields);
        tvWheelFreeSpins = findViewById(R.id.tvWheelFreeSpins);
        tvWheelDoubleXp = findViewById(R.id.tvWheelDoubleXp);
        luckyWheelView = findViewById(R.id.luckyWheelView);
        layoutWheelResultBanner = findViewById(R.id.layoutWheelResultBanner);
        tvWheelResultTitle = findViewById(R.id.tvWheelResultTitle);
        tvWheelResultDesc = findViewById(R.id.tvWheelResultDesc);
        btnSpinWheel = findViewById(R.id.btnSpinWheel);
        tvWheelSpinHint = findViewById(R.id.tvWheelSpinHint);
        tvWheelPityLabel = findViewById(R.id.tvWheelPityLabel);
        pbWheelPity = findViewById(R.id.pbWheelPity);
        tvWheelHistory = findViewById(R.id.tvWheelHistory);
        wheelConfettiView = findViewById(R.id.wheelConfettiView);

        btnWheelBack.setOnClickListener(v -> {
            if (!luckyWheelView.isSpinning()) {
                finish();
            } else {
                Toast.makeText(this, "Vòng quay đang chạy, chờ một chút nhé!", Toast.LENGTH_SHORT).show();
            }
        });

        btnSpinWheel.setOnClickListener(v -> startSpin());
    }

    private void refreshStateAsync() {
        executor.execute(() -> {
            progressEngine.ensureDailyFreeSpinGranted();
            final XpLevelCalculator.LevelProgress lp = progressEngine.getCurrentLevelProgress();
            final int availableXp = progressEngine.getAvailableSpendableXp();
            DailyQuestStore store = progressEngine.getStore();
            final int shields = store.getStreakShieldCount();
            final int freeSpins = store.getFreeSpinCount();
            final int doubleXp = store.getDoubleXpCharges();
            final int pity = store.getWheelPityCount();
            final List<String> history = store.getSpinHistory();

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                bindState(lp, availableXp, shields, freeSpins, doubleXp, pity, history);
            });
        });
    }

    private void bindState(XpLevelCalculator.LevelProgress lp, int availableXp,
                           int shields, int freeSpins, int doubleXp, int pity, List<String> history) {
        tvWheelXpChip.setText(String.format(Locale.US, "%d XP", availableXp));
        if (lp != null) {
            tvWheelLevelText.setText(String.format(Locale.US, "Lv.%d • %s", lp.getLevel(), lp.getRankTitle()));
        }
        tvWheelShields.setText(String.format(Locale.US, "🛡️ %d", shields));
        tvWheelFreeSpins.setText(String.format(Locale.US, "🎟️ %d", freeSpins));
        tvWheelDoubleXp.setText(String.format(Locale.US, "⚡ %d", doubleXp));
        if (pbWheelPity != null) {
            pbWheelPity.setMax(WheelRewardCatalog.PITY_THRESHOLD);
            pbWheelPity.setProgress(Math.min(WheelRewardCatalog.PITY_THRESHOLD, pity));
        }
        if (tvWheelPityLabel != null) {
            if (pity >= WheelRewardCatalog.PITY_THRESHOLD - 1) {
                tvWheelPityLabel.setText("🔥 ĐÃ ĐẦY! Lượt quay này CHẮC CHẮN trúng Quà Hiếm!");
                tvWheelPityLabel.setTextColor(Color.parseColor("#FF4B4B"));
            } else {
                tvWheelPityLabel.setText(String.format(Locale.US,
                        "🔥 Bảo hiểm Quà Hiếm: %d / %d (Còn %d lượt chắc chắn trúng Hiếm!)",
                        pity, WheelRewardCatalog.PITY_THRESHOLD, WheelRewardCatalog.PITY_THRESHOLD - pity));
                tvWheelPityLabel.setTextColor(Color.parseColor("#E07E00"));
            }
        }

        if (!luckyWheelView.isSpinning()) {
            if (freeSpins > 0) {
                btnSpinWheel.setEnabled(true);
                btnSpinWheel.setBackgroundResource(R.drawable.btn_duo_blue);
                btnSpinWheel.setText(String.format(Locale.US, "QUAY MIỄN PHÍ! (Còn %d vé)", freeSpins));
                btnSpinWheel.setTextColor(Color.WHITE);
                tvWheelSpinHint.setText("Đang sử dụng Vé Quay Miễn Phí — không tốn XP!");
            } else if (availableXp >= WheelRewardCatalog.SPIN_COST_XP) {
                btnSpinWheel.setEnabled(true);
                btnSpinWheel.setBackgroundResource(R.drawable.btn_duo_green);
                btnSpinWheel.setText(String.format(Locale.US, "QUAY NGAY (-%d XP)", WheelRewardCatalog.SPIN_COST_XP));
                btnSpinWheel.setTextColor(Color.WHITE);
                tvWheelSpinHint.setText(String.format(Locale.US,
                        "Mỗi lượt tốn %d XP khả dụng • Bạn có thể quay tối đa %d lượt",
                        WheelRewardCatalog.SPIN_COST_XP, availableXp / WheelRewardCatalog.SPIN_COST_XP));
            } else {
                btnSpinWheel.setEnabled(false);
                btnSpinWheel.setBackgroundResource(R.drawable.bg_status_pill_locked);
                btnSpinWheel.setText(String.format(Locale.US, "CẦN %d XP ĐỂ QUAY", WheelRewardCatalog.SPIN_COST_XP));
                btnSpinWheel.setTextColor(Color.parseColor("#777777"));
                tvWheelSpinHint.setText("Hoàn thành thêm nhiệm vụ, nhật ký hoặc Daily Quests để tích XP!");
            }
        }

        if (history == null || history.isEmpty()) {
            tvWheelHistory.setText("Chưa có lịch sử quay. Bấm QUAY NGAY để thử vận may!");
        } else {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < history.size(); i++) {
                if (i > 0) sb.append('\n');
                sb.append("• ").append(history.get(i));
            }
            tvWheelHistory.setText(sb.toString());
        }
    }

    private void startSpin() {
        if (luckyWheelView.isSpinning()) return;
        btnSpinWheel.setEnabled(false);
        layoutWheelResultBanner.setVisibility(View.GONE);

        executor.execute(() -> {
            final GamificationProgressEngine.SpinExecutionResult result = progressEngine.executeWheelSpin();
            final int postDeductXp = result.isSuccess()
                    ? (progressEngine.getAvailableSpendableXp() - (result.getReward().getType() == WheelReward.RewardType.XP ? result.getReward().getAmount() : 0))
                    : progressEngine.getAvailableSpendableXp();

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (!result.isSuccess()) {
                    Toast.makeText(LuckyWheelActivity.this, result.getErrorMessage(), Toast.LENGTH_SHORT).show();
                    refreshStateAsync();
                    return;
                }

                // Hiển thị số dư sau khi trừ phí quay trước khi bánh xe dừng để tạo cảm giác thật
                tvWheelXpChip.setText(String.format(Locale.US, "%d XP", Math.max(0, postDeductXp)));
                btnSpinWheel.setText("ĐANG QUAY...");
                btnSpinWheel.setBackgroundResource(R.drawable.bg_status_pill_locked);
                btnSpinWheel.setTextColor(Color.parseColor("#777777"));

                final WheelReward reward = result.getReward();
                float jitter = (uiRandom.nextFloat() * 1.4f) - 0.7f; // [-0.7, +0.7] an toàn trong ô
                luckyWheelView.spinToIndex(reward.getIndex(), jitter, winningIndex -> handleSpinWin(reward));
            });
        });
    }

    private void handleSpinWin(final WheelReward reward) {
        if (isFinishing() || isDestroyed()) return;

        layoutWheelResultBanner.setVisibility(View.VISIBLE);
        tvWheelResultTitle.setText("🎉 TRÚNG THƯỞNG: " + reward.getTitle());
        tvWheelResultDesc.setText(reward.getDescription());

        if (wheelConfettiView != null) {
            wheelConfettiView.startBurst();
        }

        executor.execute(() -> {
            final int newLevelUp = progressEngine.consumeLevelUpIfAny();
            final XpLevelCalculator.LevelProgress lp = progressEngine.getCurrentLevelProgress();
            final int availableXp = progressEngine.getAvailableSpendableXp();
            DailyQuestStore store = progressEngine.getStore();
            final int shields = store.getStreakShieldCount();
            final int freeSpins = store.getFreeSpinCount();
            final int doubleXp = store.getDoubleXpCharges();
            final int pity = store.getWheelPityCount();
            final List<String> history = store.getSpinHistory();

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;

                if (reward.getType() == WheelReward.RewardType.XP) {
                    GamificationFeedbackHelper.playTaskCompleteFeedback(
                            LuckyWheelActivity.this, btnSpinWheel, reward.getAmount(), true
                    );
                } else {
                    GamificationFeedbackHelper.triggerHaptic(btnSpinWheel);
                    if (progressEngine.getStore().isSoundEnabled()) {
                        GamificationFeedbackHelper.playChimeAsync(true);
                    }
                }

                bindState(lp, availableXp, shields, freeSpins, doubleXp, pity, history);

                if (newLevelUp > 0 && !getSupportFragmentManager().isStateSaved()
                        && getSupportFragmentManager().findFragmentByTag(AchievementDialogFragment.TAG) == null) {
                    String rankTitle = XpLevelCalculator.getRankTitleForLevel(newLevelUp);
                    AchievementDialogFragment.newLevelUpInstance(newLevelUp, rankTitle)
                            .show(getSupportFragmentManager(), AchievementDialogFragment.TAG);
                }
            });
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdown();
    }
}
