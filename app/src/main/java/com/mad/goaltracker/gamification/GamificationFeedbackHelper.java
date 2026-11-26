package com.mad.goaltracker.gamification;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.mad.goaltracker.R;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Trợ giúp phản hồi đa giác quan kiểu Duolingo:
 * - Rung nhẹ xúc giác (Haptic Feedback)
 * - Âm thanh chime 2 nốt vui tai tổng hợp bằng AudioTrack (không cần file MP3 ngoài)
 * - Hiệu ứng pill "+XP!" nổi lên trên màn hình
 */
public final class GamificationFeedbackHelper {

    private static final ExecutorService SOUND_EXECUTOR = Executors.newSingleThreadExecutor();
    private static final int SAMPLE_RATE = 44100;

    private GamificationFeedbackHelper() {
    }

    public static void playTaskCompleteFeedback(Context context, View anchorView, int xpEarned, boolean isLevelUp) {
        if (anchorView != null) {
            triggerHaptic(anchorView);
        }
        if (context != null) {
            DailyQuestStore store = new DailyQuestStore(context);
            if (store.isSoundEnabled()) {
                playChimeAsync(isLevelUp);
            }
            if (xpEarned > 0 && anchorView != null) {
                showFloatingXpNearRoot(anchorView, xpEarned);
            }
        }
    }

    public static void triggerHaptic(View view) {
        if (view == null) return;
        try {
            int flag = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
                    ? HapticFeedbackConstants.CONFIRM
                    : HapticFeedbackConstants.KEYBOARD_TAP;
            view.performHapticFeedback(flag);
        } catch (Exception ignored) {
        }
    }

    public static void playChimeAsync(final boolean isFanfare) {
        SOUND_EXECUTOR.execute(() -> {
            try {
                double[] freqs = isFanfare
                        ? new double[]{1046.50, 1318.51, 1567.98} // C6 - E6 - G6 fanfare
                        : new double[]{1046.50, 1567.98};         // C6 - G6 chime
                int noteMs = isFanfare ? 90 : 85;
                int samplesPerNote = (SAMPLE_RATE * noteMs) / 1000;
                short[] buffer = new short[samplesPerNote * freqs.length];

                for (int n = 0; n < freqs.length; n++) {
                    double freq = freqs[n];
                    for (int i = 0; i < samplesPerNote; i++) {
                        double t = (double) i / SAMPLE_RATE;
                        double env = Math.sin(Math.PI * i / samplesPerNote); // smooth fade in/out
                        double sample = Math.sin(2.0 * Math.PI * freq * t) * env * 0.32;
                        buffer[n * samplesPerNote + i] = (short) (sample * Short.MAX_VALUE);
                    }
                }

                int minBuf = AudioTrack.getMinBufferSize(
                        SAMPLE_RATE,
                        AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT
                );
                int bufBytes = Math.max(minBuf, buffer.length * 2);

                AudioTrack track = new AudioTrack(
                        new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build(),
                        new AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(SAMPLE_RATE)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build(),
                        bufBytes,
                        AudioTrack.MODE_STATIC,
                        AudioManager.AUDIO_SESSION_ID_GENERATE
                );

                track.write(buffer, 0, buffer.length);
                track.play();
                Thread.sleep((long) freqs.length * noteMs + 60);
                track.stop();
                track.release();
            } catch (Throwable ignored) {
                // An toàn trên emulator không có audio hardware hoặc unit test
            }
        });
    }

    private static void showFloatingXpNearRoot(View anyView, int xpEarned) {
        try {
            View root = anyView.getRootView();
            View contentView = root.findViewById(android.R.id.content);
            if (!(contentView instanceof ViewGroup)) return;
            final ViewGroup overlay = (ViewGroup) contentView;

            final TextView pill = new TextView(anyView.getContext());
            pill.setText("+" + xpEarned + " XP!");
            pill.setTextColor(Color.parseColor("#3C3C3C"));
            pill.setTextSize(16f);
            pill.setTypeface(null, Typeface.BOLD);
            pill.setBackgroundResource(R.drawable.bg_duo_xp_pill);

            float density = anyView.getResources().getDisplayMetrics().density;
            int padH = (int) (18 * density);
            int padV = (int) (8 * density);
            pill.setPadding(padH, padV, padH, padV);

            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
            lp.topMargin = (int) (140 * density);

            overlay.addView(pill, lp);

            pill.setScaleX(0.5f);
            pill.setScaleY(0.5f);
            pill.setAlpha(0f);

            pill.animate()
                    .alpha(1f)
                    .scaleX(1.08f)
                    .scaleY(1.08f)
                    .translationY(-45 * density)
                    .setDuration(280)
                    .setInterpolator(new OvershootInterpolator(2.0f))
                    .setListener(new AnimatorListenerAdapter() {
                        @Override
                        public void onAnimationEnd(Animator animation) {
                            pill.animate()
                                    .alpha(0f)
                                    .translationY(-95 * density)
                                    .setStartDelay(350)
                                    .setDuration(420)
                                    .setListener(new AnimatorListenerAdapter() {
                                        @Override
                                        public void onAnimationEnd(Animator anim) {
                                            overlay.removeView(pill);
                                        }
                                    })
                                    .start();
                        }
                    })
                    .start();
        } catch (Exception ignored) {
        }
    }
}
