package com.mad.goaltracker;

import android.app.Application;
import android.content.Context;
import android.util.Log;

import com.mad.goaltracker.database.SampleDataSeeder;
import com.mad.goaltracker.notification.NotificationScheduler;
import com.mad.goaltracker.notification.ReminderNotificationHelper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Application class khởi tạo các thành phần hệ thống của ứng dụng GoalTracker.
 * Đẩy các tác vụ SQLite/Seeder/Scheduler sang luồng nền để tránh giật đen màn hình lúc khởi động.
 */
public class GoalTrackerApp extends Application {

    private static final String TAG = "GoalTrackerApp";
    private static final ExecutorService STARTUP_EXECUTOR = Executors.newSingleThreadExecutor();
    private static volatile Future<?> startupFuture;

    @Override
    public void onCreate() {
        super.onCreate();

        try {
            // Notification Channel là tác vụ nhẹ trên hệ thống (API 26+)
            ReminderNotificationHelper.createNotificationChannel(this);
        } catch (Exception e) {
            Log.e(TAG, "Lỗi khi tạo NotificationChannel: " + e.getMessage(), e);
        }

        final Context appContext = getApplicationContext();
        startupFuture = STARTUP_EXECUTOR.submit(() -> {
            try {
                // 0. Khởi tạo dữ liệu mẫu đa chủ đề nếu CSDL chưa có mục tiêu (chạy 1 lần duy nhất)
                SampleDataSeeder.seedIfNeeded(appContext);

                // 1. Khởi tạo NotificationScheduler và lập lịch cho các reminder đang bật
                NotificationScheduler scheduler = new NotificationScheduler(appContext);
                scheduler.scheduleAllEnabledReminders();

                Log.i(TAG, "GoalTrackerApp đã khởi tạo hoàn tất hệ thống dữ liệu & Scheduler ở luồng nền.");
            } catch (Exception e) {
                Log.e(TAG, "Lỗi khi khởi tạo nền trong Application: " + e.getMessage(), e);
            }
        });
    }

    /**
     * Cho phép các luồng nền (như MainActivity loader) đợi tác vụ seed lần đầu hoàn tất
     * trước khi đọc danh sách mục tiêu, không bao giờ chặn Main UI Thread.
     */
    public static void awaitStartupTasks() {
        Future<?> future = startupFuture;
        if (future != null && !future.isDone()) {
            try {
                future.get(4, TimeUnit.SECONDS);
            } catch (Exception ignored) {
            }
        }
    }
}
