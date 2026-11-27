package com.mad.goaltracker.database;

import android.content.Context;
import android.content.SharedPreferences;

import com.mad.goaltracker.gamification.DatabaseGamificationDataSource;
import com.mad.goaltracker.gamification.GamificationManager;
import com.mad.goaltracker.models.Goal;
import com.mad.goaltracker.models.Journal;
import com.mad.goaltracker.models.Task;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/**
 * Khởi tạo dữ liệu mẫu thực tế (chỉ chạy 1 lần khi CSDL chưa có mục tiêu nào)
 * để minh họa đầy đủ 5 danh mục, các cấp độ tiến độ (0%, 50%, 60%, 100%, quá hạn),
 * các task nhỏ bên trong và nhiều trạng thái Gamification khác nhau.
 */
public final class SampleDataSeeder {

    private static final String PREFS_NAME = "goal_tracker_seed_prefs";
    private static final String KEY_SEEDED_V1 = "sample_data_seeded_v1";

    private SampleDataSeeder() {
    }

    public static void seedIfNeeded(Context context) {
        if (context == null) return;

        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (prefs.getBoolean(KEY_SEEDED_V1, false)) {
            return;
        }

        DatabaseHelper dbHelper = new DatabaseHelper(context);
        try {
            if (dbHelper.getTotalGoalsCount() > 0) {
                prefs.edit().putBoolean(KEY_SEEDED_V1, true).apply();
                return;
            }

            // 1. HỌC TẬP — Đang thực hiện (60%: 3/5 tasks xong)
            long studyGoalId = dbHelper.insertGoal(new Goal(
                    "Chinh phục IELTS 7.5",
                    "Hoàn thiện cả 4 kỹ năng Nghe, Nói, Đọc, Viết để đủ điều kiện tốt nghiệp và săn học bổng.",
                    "Học tập",
                    "Dài hạn",
                    "Khó",
                    relativeDate(30)
            ));
            insertSampleTask(dbHelper, (int) studyGoalId, "Hoàn thành bộ đề Cambridge 18 Listening Test 1", "Cao", "Hàng ngày", relativeDate(7), true, relativeTimestamp(-4, "19:30:00"));
            insertSampleTask(dbHelper, (int) studyGoalId, "Học và ôn 50 từ vựng chủ đề Environment", "Trung bình", "Hàng ngày", relativeDate(5), true, relativeTimestamp(-3, "20:15:00"));
            insertSampleTask(dbHelper, (int) studyGoalId, "Viết bài luận IELTS Writing Task 2 về AI", "Cao", "Hàng tuần", relativeDate(3), true, relativeTimestamp(-1, "21:05:00"));
            insertSampleTask(dbHelper, (int) studyGoalId, "Luyện Speaking Part 2 (chủ đề Công nghệ) 20 phút", "Cao", "Hàng ngày", relativeDate(1), false, null);
            insertSampleTask(dbHelper, (int) studyGoalId, "Chấm và sửa lỗi đề Reading Test 2", "Trung bình", "Hàng tuần", relativeDate(2), false, null);

            dbHelper.insertJournal(new Journal(
                    (int) studyGoalId,
                    relativeDate(-1),
                    "Tốt 😊",
                    "Làm phần Listening đạt 34/40 câu, tiến bộ rõ rệt so với tuần trước.",
                    "Nghe kỹ đoạn nối âm ở Part 3 và gạch chân từ khóa trước khi audio chạy."
            ));
            dbHelper.insertJournal(new Journal(
                    (int) studyGoalId,
                    relativeDate(-3),
                    "Tuyệt vời ⭐",
                    "Thuộc trọn vẹn 50 từ vựng chủ đề Environment và áp dụng vào đoạn văn ngắn.",
                    "Ôn lại bằng flashcard 15 phút mỗi sáng."
            ));

            // 2. SỨC KHỎE — Hoàn thành 100% (3/3 tasks xong -> mở khóa Người Chinh Phục)
            long healthGoalId = dbHelper.insertGoal(new Goal(
                    "Chạy bộ 5km mỗi tuần & Ngủ sớm",
                    "Nâng cao sức bền tim mạch, duy trì thói quen vận động buổi sáng và ngủ đủ giấc.",
                    "Sức khỏe",
                    "Ngắn hạn",
                    "Trung bình",
                    relativeDate(10)
            ));
            insertSampleTask(dbHelper, (int) healthGoalId, "Chạy bền công viên 3km buổi sáng", "Cao", "Hàng ngày", relativeDate(4), true, relativeTimestamp(-3, "06:45:00"));
            insertSampleTask(dbHelper, (int) healthGoalId, "Chạy 5km cuối tuần không nghỉ giữa chừng", "Cao", "Hàng tuần", relativeDate(6), true, relativeTimestamp(-2, "07:10:00"));
            insertSampleTask(dbHelper, (int) healthGoalId, "Tắt điện thoại trước 23:00 liên tục 3 tối", "Thấp", "Hàng ngày", relativeDate(5), true, relativeTimestamp(-1, "22:50:00"));

            dbHelper.insertJournal(new Journal(
                    (int) healthGoalId,
                    relativeDate(-2),
                    "Tuyệt vời ⭐",
                    "Lần đầu chạy liền mạch 5km hết 32 phút, cơ thể rất nhẹ nhàng và tỉnh táo.",
                    "Uống đủ nước điện giải và giãn cơ 5 phút sau khi chạy."
            ));

            // 3. CÔNG VIỆC — Đang thực hiện (50%: 2/4 tasks xong)
            long workGoalId = dbHelper.insertGoal(new Goal(
                    "Hoàn thiện Đồ án Lập trình Mobile",
                    "Xây dựng ứng dụng GoalTracker hoàn chỉnh, viết test tự động và chuẩn bị bảo vệ.",
                    "Công việc",
                    "Ngắn hạn",
                    "Khó",
                    relativeDate(5)
            ));
            insertSampleTask(dbHelper, (int) workGoalId, "Thiết kế giao diện Duolingo 3D & Biểu đồ thống kê", "Cao", "Hàng tuần", relativeDate(2), true, relativeTimestamp(-2, "16:20:00"));
            insertSampleTask(dbHelper, (int) workGoalId, "Kiểm thử 158 Unit Test & nâng cấp SQLite v3", "Cao", "Hàng tuần", relativeDate(2), true, relativeTimestamp(-1, "15:40:00"));
            insertSampleTask(dbHelper, (int) workGoalId, "Chạy demo thông báo nhắc nhở sáng/tối trên Pixel 5", "Trung bình", "Hàng ngày", relativeDate(1), false, null);
            insertSampleTask(dbHelper, (int) workGoalId, "Tổng hợp nội dung ôn tập vấn đáp 10 phút", "Cao", "Hàng ngày", relativeDate(1), false, null);

            // 4. TÀI CHÍNH — Mới bắt đầu (0%: 0/3 tasks xong)
            long financeGoalId = dbHelper.insertGoal(new Goal(
                    "Tiết kiệm quỹ dự phòng 5 triệu",
                    "Kiểm soát chi tiêu sinh hoạt hằng tuần và trích quỹ dự phòng đều đặn.",
                    "Tài chính",
                    "Dài hạn",
                    "Trung bình",
                    relativeDate(45)
            ));
            insertSampleTask(dbHelper, (int) financeGoalId, "Ghi chép toàn bộ chi tiêu ăn uống tuần này", "Cao", "Hàng ngày", relativeDate(3), false, null);
            insertSampleTask(dbHelper, (int) financeGoalId, "Chuyển khoản tiết kiệm tự động 500k đầu tháng", "Trung bình", "Hàng tuần", relativeDate(7), false, null);
            insertSampleTask(dbHelper, (int) financeGoalId, "Hạn chế đặt đồ uống ngoài xuống 1 lần/tuần", "Thấp", "Hàng tuần", relativeDate(7), false, null);

            // 5. SỞ THÍCH — Quá hạn (deadline -2 ngày, 50%: 1/2 tasks xong -> thể hiện KPI Quá hạn = 1)
            long hobbyGoalId = dbHelper.insertGoal(new Goal(
                    "Đọc hết cuốn Nhà Giả Kim",
                    "Duy trì thói quen đọc sách giấy mỗi tối trước khi ngủ để thư giãn đầu óc.",
                    "Sở thích",
                    "Ngắn hạn",
                    "Dễ",
                    relativeDate(-2)
            ));
            insertSampleTask(dbHelper, (int) hobbyGoalId, "Đọc xong 100 trang đầu trước giờ ngủ", "Thấp", "Hàng ngày", relativeDate(-3), true, relativeTimestamp(-4, "22:15:00"));
            insertSampleTask(dbHelper, (int) hobbyGoalId, "Đọc nốt phần kết và ghi tóm tắt cảm nhận", "Trung bình", "Hàng tuần", relativeDate(-2), false, null);

            // Đồng bộ mở khóa sẵn các huy hiệu tương ứng với lịch sử mẫu (không đưa vào hàng đợi popup khi mới mở app)
            // Trạng thái đạt được: 5/8 huy hiệu đã mở (FIRST_GOAL, FIRST_TASK, FIRST_JOURNAL, STREAK_3, GOAL_COMPLETED)
            // Còn 3 huy hiệu đang khóa: PRODUCTIVITY_10 (hiện tại 9/10 task -> tick 1 task nữa là mở ngay!), STREAK_7 (4/7), STREAK_30
            GamificationManager gamificationManager = new GamificationManager(new DatabaseGamificationDataSource(dbHelper));
            gamificationManager.evaluateAndUnlockBadges();

            // Ghi nhận Level ban đầu (Lv.4) làm mốc so sánh để khi người dùng tick thêm 1 task -> lên Lv.5 sẽ bật chúc mừng Level Up
            com.mad.goaltracker.gamification.GamificationProgressEngine progressEngine =
                    new com.mad.goaltracker.gamification.GamificationProgressEngine(context, dbHelper);
            progressEngine.syncInitialLevelBaseline();
            progressEngine.getStore().addStreakShields(1);

            prefs.edit().putBoolean(KEY_SEEDED_V1, true).apply();
        } finally {
            dbHelper.close();
        }
    }

    private static void insertSampleTask(DatabaseHelper dbHelper, int goalId, String title,
                                         String priority, String planType, String dueDate,
                                         boolean completed, String completedAt) {
        Task task = new Task(goalId, title, priority, planType, dueDate);
        task.setCompleted(completed);
        task.setCompletedAt(completedAt);
        dbHelper.insertTask(task);
    }

    private static String relativeDate(int offsetDays) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_MONTH, offsetDays);
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.getTime());
    }

    private static String relativeTimestamp(int offsetDays, String timePart) {
        return relativeDate(offsetDays) + " " + timePart;
    }
}
