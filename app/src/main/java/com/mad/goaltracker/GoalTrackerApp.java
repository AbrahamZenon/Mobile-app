package com.mad.goaltracker;

import android.app.Application;
import android.util.Log;

import com.mad.goaltracker.database.SampleDataSeeder;
import com.mad.goaltracker.notification.NotificationScheduler;
import com.mad.goaltracker.notification.ReminderNotificationHelper;

/**
 * Application class khởi tạo các thành phần hệ thống của ứng dụng GoalTracker.
 * Đảm bảo Notification Channel, lịch nhắc nhở mặc định và dữ liệu mẫu (nếu trống) được thiết lập.
 */
public class GoalTrackerApp extends Application {

    private static final String TAG = "GoalTrackerApp";

    @Override
    public void onCreate() {
        super.onCreate();

        try {
            // 0. Khởi tạo dữ liệu mẫu đa chủ đề nếu CSDL chưa có mục tiêu (chạy 1 lần duy nhất)
            SampleDataSeeder.seedIfNeeded(this);

            // 1. Tạo Notification Channel ổn định (API 26+)
            ReminderNotificationHelper.createNotificationChannel(this);

            // 2. Khởi tạo NotificationScheduler và lập lịch cho các reminder đang bật
            NotificationScheduler scheduler = new NotificationScheduler(this);
            scheduler.scheduleAllEnabledReminders();

            Log.i(TAG, "GoalTrackerApp đã khởi tạo hoàn tất hệ thống Notification và Scheduler.");
        } catch (Exception e) {
            Log.e(TAG, "Lỗi khi khởi tạo Notification/Scheduler trong Application: " + e.getMessage(), e);
        }
    }
}
