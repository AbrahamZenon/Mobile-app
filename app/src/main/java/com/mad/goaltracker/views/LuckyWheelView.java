package com.mad.goaltracker.views;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.Nullable;

import com.mad.goaltracker.gamification.GamificationFeedbackHelper;
import com.mad.goaltracker.gamification.WheelRewardCatalog;
import com.mad.goaltracker.models.WheelReward;

import java.util.Collections;
import java.util.List;

/**
 * Custom Canvas View vẽ Vòng Quay Phần Thưởng phong cách Duolingo 3D:
 * - Gờ nổi 3D, viền vàng với 16 bóng LED trang trí
 * - 8 ô phần thưởng đa sắc màu với nhãn & biểu tượng xoay hướng tâm
 * - Kim chỉ cố định tại vị trí 12 giờ (270 độ) đồng bộ toán học với WheelRewardCatalog
 */
public class LuckyWheelView extends View {

    public interface SpinListener {
        void onSpinCompleted(int winningIndex);
    }

    private List<WheelReward> rewards = Collections.emptyList();
    private float rotationAngle = 0f;
    private boolean spinning = false;
    private int lastTickSlice = -1;
    private ValueAnimator spinAnimator;

    private final Paint slicePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimDotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hubBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hubBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hubTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pointerFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pointerStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF wheelRect = new RectF();
    private final Path pointerPath = new Path();

    public LuckyWheelView(Context context) {
        super(context);
        init();
    }

    public LuckyWheelView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public LuckyWheelView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        rewards = WheelRewardCatalog.getRewards();

        dividerPaint.setColor(Color.WHITE);
        dividerPaint.setStyle(Paint.Style.STROKE);

        rimShadowPaint.setColor(Color.parseColor("#CECECE"));
        rimShadowPaint.setStyle(Paint.Style.FILL);

        rimPaint.setColor(Color.parseColor("#2B2D42"));
        rimPaint.setStyle(Paint.Style.FILL);

        rimDotPaint.setStyle(Paint.Style.FILL);

        textPaint.setColor(Color.WHITE);
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setShadowLayer(3f, 0f, 1.5f, Color.parseColor("#55000000"));

        iconPaint.setColor(Color.WHITE);
        iconPaint.setTextAlign(Paint.Align.CENTER);

        hubBgPaint.setColor(Color.WHITE);
        hubBgPaint.setStyle(Paint.Style.FILL);

        hubBorderPaint.setColor(Color.parseColor("#FFC800"));
        hubBorderPaint.setStyle(Paint.Style.STROKE);

        hubTextPaint.setColor(Color.parseColor("#58A700"));
        hubTextPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        hubTextPaint.setTextAlign(Paint.Align.CENTER);

        pointerFillPaint.setColor(Color.parseColor("#FF4B4B"));
        pointerFillPaint.setStyle(Paint.Style.FILL);

        pointerStrokePaint.setColor(Color.WHITE);
        pointerStrokePaint.setStyle(Paint.Style.STROKE);
        pointerStrokePaint.setStrokeJoin(Paint.Join.ROUND);
    }

    public void setRewards(List<WheelReward> rewards) {
        this.rewards = rewards != null ? rewards : Collections.emptyList();
        invalidate();
    }

    public boolean isSpinning() {
        return spinning;
    }

    public void spinToIndex(final int targetIndex, float jitterRatio, @Nullable final SpinListener listener) {
        if (spinning || rewards.isEmpty()) return;
        spinning = true;
        lastTickSlice = WheelRewardCatalog.resolveWinningIndex(rotationAngle, rewards.size());

        float targetAngle = WheelRewardCatalog.calculateTargetRotation(
                rotationAngle, targetIndex, rewards.size(), 6, jitterRatio
        );

        if (spinAnimator != null) {
            spinAnimator.cancel();
        }
        spinAnimator = ValueAnimator.ofFloat(rotationAngle, targetAngle);
        spinAnimator.setDuration(3600L);
        spinAnimator.setInterpolator(new DecelerateInterpolator(2.3f));
        spinAnimator.addUpdateListener(anim -> {
            rotationAngle = (float) anim.getAnimatedValue();
            int currentSlice = WheelRewardCatalog.resolveWinningIndex(rotationAngle, rewards.size());
            if (currentSlice != lastTickSlice) {
                lastTickSlice = currentSlice;
                GamificationFeedbackHelper.triggerHaptic(LuckyWheelView.this);
            }
            invalidate();
        });
        spinAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                spinning = false;
                rotationAngle = WheelRewardCatalog.normalizeAngle(rotationAngle);
                invalidate();
                if (listener != null) {
                    listener.onSpinCompleted(targetIndex);
                }
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                spinning = false;
            }
        });
        spinAnimator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (spinAnimator != null) {
            spinAnimator.cancel();
            spinAnimator = null;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0 || rewards.isEmpty()) return;

        float density = getResources().getDisplayMetrics().density;
        float topPadding = 14f * density;
        float size = Math.min(width, height - topPadding);
        float cx = width * 0.5f;
        float cy = topPadding + size * 0.5f;
        float outerRadius = size * 0.46f;
        float innerRadius = outerRadius - (14f * density);

        // 1. 3D Shadow ring
        canvas.drawCircle(cx, cy + (4f * density), outerRadius, rimShadowPaint);

        // 2. Dark Duolingo bezel
        canvas.drawCircle(cx, cy, outerRadius, rimPaint);

        // 3. 16 Rim LED dots
        int ledCount = 16;
        float dotRingRadius = outerRadius - (7f * density);
        float dotRadius = 3.2f * density;
        for (int i = 0; i < ledCount; i++) {
            double rad = Math.toRadians((i * 360.0 / ledCount) + (rotationAngle * 0.35));
            float dx = (float) (cx + dotRingRadius * Math.cos(rad));
            float dy = (float) (cy + dotRingRadius * Math.sin(rad));
            rimDotPaint.setColor(i % 2 == 0 ? Color.parseColor("#FFC800") : Color.parseColor("#FFFBEB"));
            canvas.drawCircle(dx, dy, dotRadius, rimDotPaint);
        }

        // 4. 8 Colored Wedges + Labels
        wheelRect.set(cx - innerRadius, cy - innerRadius, cx + innerRadius, cy + innerRadius);
        float sweep = 360f / rewards.size();
        dividerPaint.setStrokeWidth(2.4f * density);
        textPaint.setTextSize(12.5f * density);
        iconPaint.setTextSize(17f * density);

        for (int i = 0; i < rewards.size(); i++) {
            WheelReward reward = rewards.get(i);
            float startAngle = rotationAngle + (i * sweep);
            slicePaint.setColor(Color.parseColor(reward.getColorHex()));
            canvas.drawArc(wheelRect, startAngle, sweep, true, slicePaint);
            canvas.drawArc(wheelRect, startAngle, sweep, true, dividerPaint);

            // Draw emoji icon & prize label along slice bisector
            float midAngle = startAngle + (sweep * 0.5f);
            double midRad = Math.toRadians(midAngle);

            float iconR = innerRadius * 0.76f;
            float ix = (float) (cx + iconR * Math.cos(midRad));
            float iy = (float) (cy + iconR * Math.sin(midRad));

            canvas.save();
            canvas.translate(ix, iy);
            canvas.rotate(midAngle + 90f);
            canvas.drawText(getRewardIcon(reward), 0f, 5f * density, iconPaint);
            canvas.restore();

            float labelR = innerRadius * 0.52f;
            float tx = (float) (cx + labelR * Math.cos(midRad));
            float ty = (float) (cy + labelR * Math.sin(midRad));

            canvas.save();
            canvas.translate(tx, ty);
            canvas.rotate(midAngle + 90f);
            canvas.drawText(reward.getShortLabel(), 0f, 4f * density, textPaint);
            canvas.restore();
        }

        // 5. Center Hub
        float hubRadius = innerRadius * 0.23f;
        hubBorderPaint.setStrokeWidth(3.5f * density);
        canvas.drawCircle(cx, cy, hubRadius, hubBgPaint);
        canvas.drawCircle(cx, cy, hubRadius, hubBorderPaint);
        hubTextPaint.setTextSize(12f * density);
        canvas.drawText("QUAY", cx, cy + (4.5f * density), hubTextPaint);

        // 6. Top Fixed Pointer Arrow (12 o'clock / 270 deg)
        float tipY = cy - innerRadius + (7f * density);
        float baseY = cy - outerRadius - (10f * density);
        float halfW = 13f * density;
        pointerPath.reset();
        pointerPath.moveTo(cx, tipY);
        pointerPath.lineTo(cx - halfW, baseY);
        pointerPath.lineTo(cx + halfW, baseY);
        pointerPath.close();

        pointerStrokePaint.setStrokeWidth(3f * density);
        canvas.drawPath(pointerPath, pointerFillPaint);
        canvas.drawPath(pointerPath, pointerStrokePaint);
        canvas.drawCircle(cx, baseY, 5f * density, pointerFillPaint);
    }

    private String getRewardIcon(WheelReward reward) {
        switch (reward.getType()) {
            case STREAK_SHIELD:
                return "🛡";
            case FREE_SPIN:
                return "🎟";
            case DOUBLE_XP:
                return "⚡";
            case XP:
            default:
                return reward.getAmount() >= 100 ? "👑" : "🪙";
        }
    }
}
