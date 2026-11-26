package com.mad.goaltracker.gamification;

import android.content.Context;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.mad.goaltracker.R;
import com.mad.goaltracker.models.DailyQuest;

import java.util.List;
import java.util.Locale;

/**
 * Helper dùng chung để hiển thị danh sách Nhiệm vụ hằng ngày (Daily Quests)
 * và trạng thái nút nhận thưởng XP trên cả Dashboard và màn Thành Tích.
 */
public final class DailyQuestUiHelper {

    public interface OnQuestClaimListener {
        void onClaimQuest(DailyQuest quest, View anchorView);
    }

    private DailyQuestUiHelper() {
    }

    /**
     * Nạp danh sách Daily Quests vào LinearLayout container theo layout item truyền vào.
     */
    public static void renderQuests(Context context,
                                    LinearLayout container,
                                    int itemLayoutResId,
                                    List<DailyQuest> quests,
                                    OnQuestClaimListener listener) {
        if (context == null || container == null) return;
        container.removeAllViews();
        if (quests == null || quests.isEmpty()) return;

        LayoutInflater inflater = LayoutInflater.from(context);
        for (int i = 0; i < quests.size(); i++) {
            final DailyQuest q = quests.get(i);
            View row = inflater.inflate(itemLayoutResId, container, false);
            if (i == quests.size() - 1 && row.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                ((LinearLayout.LayoutParams) row.getLayoutParams()).bottomMargin = 0;
            }

            TextView tvTitle = row.findViewById(R.id.tvQuestTitle);
            TextView tvDesc = row.findViewById(R.id.tvQuestDesc);
            ProgressBar pb = row.findViewById(R.id.pbQuestProgress);
            TextView tvCounter = row.findViewById(R.id.tvQuestCounter);
            Button btnClaim = row.findViewById(R.id.btnClaimQuest);

            if (tvTitle != null) {
                tvTitle.setText(q.getTitle());
            }
            if (tvDesc != null) {
                tvDesc.setText(q.getDescription());
            }
            if (pb != null) {
                pb.setProgress(q.getProgressPercent());
            }
            if (tvCounter != null) {
                tvCounter.setText(String.format(Locale.US, "%d / %d", q.getCurrentProgress(), q.getTargetProgress()));
            }
            if (btnClaim != null) {
                if (q.isClaimed()) {
                    btnClaim.setText("Đã nhận ✓");
                    btnClaim.setEnabled(false);
                    btnClaim.setBackgroundResource(R.drawable.bg_status_pill_unlocked);
                    btnClaim.setTextColor(Color.parseColor("#58A700"));
                } else if (q.isReadyToClaim()) {
                    btnClaim.setText("NHẬN +" + q.getRewardXp() + " XP");
                    btnClaim.setEnabled(true);
                    btnClaim.setBackgroundResource(R.drawable.btn_duo_green);
                    btnClaim.setTextColor(Color.WHITE);
                    btnClaim.setOnClickListener(v -> {
                        if (listener != null) {
                            listener.onClaimQuest(q, v);
                        }
                    });
                } else {
                    btnClaim.setText("+" + q.getRewardXp() + " XP");
                    btnClaim.setEnabled(false);
                    btnClaim.setBackgroundResource(R.drawable.bg_status_pill_locked);
                    btnClaim.setTextColor(Color.parseColor("#777777"));
                }
            }

            container.addView(row);
        }
    }
}
