package com.mad.goaltracker.ai;

import com.mad.goaltracker.models.Goal;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dịch vụ gợi ý chia nhỏ mục tiêu thành danh sách hành động (Task).
 * Kiến trúc Hybrid: ưu tiên gọi Gemini REST API (gemini-2.5-flash) khi có mạng và API key hợp lệ,
 * tự động chuyển sang Smart Offline Breakdown Engine khi ngoại tuyến hoặc gặp lỗi API.
 * Hỗ trợ đầy đủ 3 loại mục tiêu:
 * 1. Có đích, không thời hạn
 * 2. Có đích, có thời hạn
 * 3. Có thời hạn, không có đích (rèn thói quen / duy trì chu kỳ)
 */
public class AiTaskSuggestionService {

    private static final String GEMINI_ENDPOINT =
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent";
    private static final int CONNECT_TIMEOUT_MS = 8000;
    private static final int READ_TIMEOUT_MS = 10000;
    private static final int MAX_SUGGESTIONS = 8;

    public static class SuggestedTask {
        public final String title;
        public final String priority;
        public final String planType;
        public final String dueDate;

        public SuggestedTask(String title, String priority, String planType, String dueDate) {
            this.title = title;
            this.priority = priority;
            this.planType = planType;
            this.dueDate = dueDate;
        }
    }

    public static class SuggestionResult {
        public final List<SuggestedTask> tasks;
        public final boolean fromAi;
        public final String statusMessage;
        public final String fallbackReason;

        public SuggestionResult(List<SuggestedTask> tasks, boolean fromAi, String statusMessage) {
            this(tasks, fromAi, statusMessage, "");
        }

        public SuggestionResult(List<SuggestedTask> tasks, boolean fromAi, String statusMessage, String fallbackReason) {
            this.tasks = tasks;
            this.fromAi = fromAi;
            this.statusMessage = statusMessage;
            this.fallbackReason = fallbackReason == null ? "" : fallbackReason;
        }
    }

    private static class ApiHttpException extends Exception {
        final int statusCode;

        ApiHttpException(int statusCode) {
            super("Gemini HTTP " + statusCode);
            this.statusCode = statusCode;
        }
    }

    /**
     * Gợi ý danh sách task cho một mục tiêu. Chạy trên background thread.
     */
    public static SuggestionResult suggestTasks(Goal goal, List<String> existingTitles, String apiKey) {
        return suggestTasks(goal, existingTitles, apiKey, null);
    }

    public static SuggestionResult suggestTasks(
            Goal goal,
            List<String> existingTitles,
            String apiKey,
            String extraHint) {
        if (goal == null) {
            return new SuggestionResult(new ArrayList<>(), false, "Không có thông tin mục tiêu.", "");
        }

        String fallbackReason;
        if (apiKey == null || apiKey.trim().isEmpty()) {
            fallbackReason = "Chưa nhập Gemini API Key (đang dùng gợi ý ngoại tuyến).";
        } else {
            try {
                String rawResponse = callGeminiApi(goal, existingTitles, apiKey.trim(), extraHint);
                String modelText = extractCandidateText(rawResponse);
                List<SuggestedTask> parsed = parseSuggestedTasksJson(
                        modelText, goal.getDeadline(), existingTitles);
                if (!parsed.isEmpty()) {
                    return new SuggestionResult(
                            parsed,
                            true,
                            "✨ Gợi ý thông minh từ Gemini AI (" + parsed.size() + " bước)",
                            "");
                }
                fallbackReason = "Phản hồi AI chưa đúng định dạng JSON, đã chuyển sang gợi ý ngoại tuyến.";
            } catch (ApiHttpException e) {
                if (e.statusCode == 400 || e.statusCode == 401 || e.statusCode == 403) {
                    fallbackReason = "API Key chưa hợp lệ hoặc chưa bật quyền Gemini (HTTP " + e.statusCode + ").";
                } else if (e.statusCode == 429) {
                    fallbackReason = "API Key đã chạm giới hạn lượt gọi (HTTP 429).";
                } else {
                    fallbackReason = "Lỗi máy chủ Gemini (HTTP " + e.statusCode + ").";
                }
            } catch (Exception e) {
                fallbackReason = "Không có kết nối mạng hoặc hết thời gian chờ.";
            }
        }

        List<SuggestedTask> offlineTasks = generateOfflineSuggestions(goal, existingTitles);
        return new SuggestionResult(
                offlineTasks,
                false,
                "⚡ Gợi ý thông minh ngoại tuyến (" + offlineTasks.size() + " bước)",
                fallbackReason);
    }

    private static String callGeminiApi(Goal goal, List<String> existingTitles, String apiKey, String extraHint)
            throws Exception {
        String urlStr = GEMINI_ENDPOINT;
        if (apiKey.startsWith("AIza")) {
            urlStr = GEMINI_ENDPOINT + "?key=" + apiKey;
        }

        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
        conn.setReadTimeout(READ_TIMEOUT_MS);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        conn.setRequestProperty("x-goog-api-key", apiKey);

        String prompt = buildPrompt(goal, existingTitles, extraHint);
        String body = "{\"contents\":[{\"parts\":[{\"text\":\""
                + escapeJson(prompt)
                + "\"}]}],\"generationConfig\":{\"temperature\":0.5,\"responseMimeType\":\"application/json\"}}";

        try (OutputStream os = conn.getOutputStream()) {
            os.write(body.getBytes(StandardCharsets.UTF_8));
        }

        int code = conn.getResponseCode();
        InputStream stream = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
        String response = readStream(stream);
        conn.disconnect();

        if (code < 200 || code >= 300) {
            throw new ApiHttpException(code);
        }
        return response;
    }

    static String buildPrompt(Goal goal, List<String> existingTitles) {
        return buildPrompt(goal, existingTitles, null);
    }

    static String buildPrompt(Goal goal, List<String> existingTitles, String extraHint) {
        StringBuilder sb = new StringBuilder();
        sb.append("Bạn là chuyên gia lập kế hoạch và xây dựng thói quen cá nhân. ")
                .append("Hãy chia nhỏ mục tiêu sau thành 7 đến 8 hành động (tasks) thật cụ thể, thực tế và theo trình tự hợp lý bằng tiếng Việt.\n");
        sb.append("Mục tiêu: ").append(safeStr(goal.getTitle())).append("\n");
        if (goal.getDescription() != null && !goal.getDescription().trim().isEmpty()) {
            sb.append("Mô tả: ").append(goal.getDescription().trim()).append("\n");
        }
        sb.append("Danh mục: ").append(safeStr(goal.getCategory())).append("\n");
        sb.append("Độ khó: ").append(safeStr(goal.getDifficulty())).append("\n");
        sb.append("Loại mục tiêu: ").append(safeStr(goal.getType())).append("\n");

        if (goal.isTargetNoDeadline()) {
            sb.append("Chiến lược: Đây là mục tiêu CÓ ĐÍCH, KHÔNG THỜI HẠN. Hãy chia thành các cột mốc tăng dần (khởi động -> nền tảng -> tăng tốc -> kiểm tra cột mốc -> về đích), không gây áp lực deadline gấp.\n");
        } else if (goal.isHabitOnly()) {
            sb.append("Chiến lược: Đây là mục tiêu CÓ THỜI HẠN, KHÔNG CÓ ĐÍCH (rèn thói quen/duy trì). Hãy gợi ý các hành động lặp lại hằng ngày/hằng tuần, mẹo giữ nhịp độ, xử lý ngày lười và tổng kết cuối chu kỳ.\n");
        } else {
            sb.append("Chiến lược: Đây là mục tiêu CÓ ĐÍCH VÀ CÓ THỜI HẠN. Hãy lập kế hoạch ngược từ hạn chót: khởi động nhanh -> phần lõi -> rà soát tiến độ -> về đích.\n");
        }

        if (goal.hasDeadline()) {
            long daysLeft = computeDaysUntilDeadline(goal.getDeadline());
            sb.append("Hạn chót: ").append(goal.getDeadline().trim());
            if (daysLeft >= 0) {
                sb.append(" (còn ").append(daysLeft).append(" ngày)");
            }
            sb.append("\n");
        } else {
            sb.append("Hạn chót: Không thời hạn\n");
        }

        if (existingTitles != null && !existingTitles.isEmpty()) {
            sb.append("Không trùng hoặc lặp ý với các task đã có: ").append(String.join(", ", existingTitles)).append("\n");
        }
        sb.append("Trả về ĐÚNG 1 mảng JSON (không thêm giải thích), mỗi phần tử có các trường: ")
                .append("title (string, rõ nghĩa, tối đa 70 ký tự), ")
                .append("priority (chỉ dùng \"Cao\", \"Trung bình\", hoặc \"Thấp\"), ")
                .append("planType (chỉ dùng \"Hàng ngày\" hoặc \"Hàng tuần\"), ")
                .append("offsetDays (số nguyên từ 1 đến 21).");
        return sb.toString();
    }

    /**
     * Trích xuất phần text bên trong JSON response của Gemini API bằng parser thuần Java.
     */
    static String extractCandidateText(String geminiResponseJson) {
        if (geminiResponseJson == null || geminiResponseJson.trim().isEmpty()) {
            return "";
        }
        int partsIdx = geminiResponseJson.indexOf("\"parts\"");
        int searchFrom = partsIdx >= 0 ? partsIdx : 0;
        String text = extractJsonStringValue(geminiResponseJson, "text", searchFrom);
        if (text != null) {
            return text;
        }
        return geminiResponseJson;
    }

    /**
     * Parse mảng JSON chứa danh sách task gợi ý (hỗ trợ cả JSON bọc trong ```json ... ```).
     */
    public static List<SuggestedTask> parseSuggestedTasksJson(
            String rawJson,
            String goalDeadline,
            List<String> existingTitles) {
        List<SuggestedTask> results = new ArrayList<>();
        if (rawJson == null || rawJson.trim().isEmpty()) {
            return results;
        }

        String cleaned = stripCodeFence(rawJson.trim());
        int startArr = cleaned.indexOf('[');
        int endArr = cleaned.lastIndexOf(']');
        if (startArr < 0 || endArr <= startArr) {
            return results;
        }
        String arrayBody = cleaned.substring(startArr + 1, endArr);
        List<String> objectBlocks = splitTopLevelObjects(arrayBody);

        Set<String> seen = normalizeTitleSet(existingTitles);
        for (String obj : objectBlocks) {
            if (results.size() >= MAX_SUGGESTIONS) {
                break;
            }
            String title = extractJsonStringValue(obj, "title", 0);
            if (title == null || title.trim().isEmpty()) {
                continue;
            }
            title = title.trim();
            String normalizedKey = title.toLowerCase(Locale.ROOT);
            if (seen.contains(normalizedKey)) {
                continue;
            }
            seen.add(normalizedKey);

            String priority = normalizePriority(extractJsonStringValue(obj, "priority", 0));
            String planType = normalizePlanType(extractJsonStringValue(obj, "planType", 0));
            int offsetDays = extractJsonIntValue(obj, "offsetDays", 3);
            String dueDate = computeDueDate(offsetDays, goalDeadline);

            results.add(new SuggestedTask(title, priority, planType, dueDate));
        }
        return results;
    }

    /**
     * Smart Offline Breakdown Engine:
     * Phân tích loại mục tiêu (3 chế độ), lĩnh vực, độ khó, số liệu trong tiêu đề và số ngày còn lại
     * để sinh ra 6-8 bước hành động sát thực tế và thông minh hơn khi ngoại tuyến.
     */
    public static List<SuggestedTask> generateOfflineSuggestions(
            Goal goal,
            List<String> existingTitles) {
        List<SuggestedTask> candidates = new ArrayList<>();
        if (goal == null) {
            return candidates;
        }

        String title = safeStr(goal.getTitle());
        String desc = safeStr(goal.getDescription());
        String combined = (title + " " + desc).toLowerCase(Locale.ROOT);
        String category = safeStr(goal.getCategory()).toLowerCase(Locale.ROOT);
        String difficulty = safeStr(goal.getDifficulty()).toLowerCase(Locale.ROOT);
        String deadline = goal.hasDeadline() ? goal.getDeadline().trim() : "";

        long daysLeft = goal.hasDeadline() ? computeDaysUntilDeadline(deadline) : -1;
        boolean isUrgent = daysLeft >= 0 && daysLeft <= 7;
        String habitOrWeekly = goal.isHabitOnly() ? "Hàng ngày" : "Hàng tuần";

        String extractedNumber = extractFirstNumber(combined);

        if (containsAny(combined, "ielts", "toeic", "tiếng anh", "english", "từ vựng", "ngữ pháp", "ngoại ngữ", "nhật", "hàn", "trung")) {
            String vocabTarget = extractedNumber != null ? extractedNumber : "20";
            candidates.add(new SuggestedTask(
                    "Kiểm tra trình độ đầu vào & chốt giáo trình trọng tâm",
                    "Cao", "Hàng tuần", computeDueDate(1, deadline)));
            candidates.add(new SuggestedTask(
                    "Học & đặt câu ví dụ với " + vocabTarget + " từ vựng/mẫu câu mới",
                    "Cao", "Hàng ngày", computeDueDate(1, deadline)));
            candidates.add(new SuggestedTask(
                    "Luyện nghe chủ động 20 phút kèm chép chính tả/shadowing",
                    "Cao", "Hàng ngày", computeDueDate(2, deadline)));
            candidates.add(new SuggestedTask(
                    "Đọc 1 bài ngắn theo chủ đề mục tiêu và gạch ý chính",
                    "Trung bình", "Hàng ngày", computeDueDate(3, deadline)));
            candidates.add(new SuggestedTask(
                    "Ôn lại flashcard các phần hay sai bằng lặp lại ngắt quãng",
                    "Trung bình", "Hàng ngày", computeDueDate(4, deadline)));
            candidates.add(new SuggestedTask(
                    "Làm 1 bài test mô phỏng và lập bảng phân tích lỗi sai",
                    "Cao", "Hàng tuần", computeDueDate(6, deadline)));
        } else if (containsAny(combined, "code", "java", "android", "kotlin", "python", "web", "lập trình", "app", "project", "đồ án", "phần mềm")) {
            candidates.add(new SuggestedTask(
                    "Phân rã yêu cầu & vẽ luồng chính cho: " + shorten(title, 28),
                    "Cao", "Hàng tuần", computeDueDate(1, deadline)));
            candidates.add(new SuggestedTask(
                    "Thiết lập khung dự án, dữ liệu mẫu & cấu trúc thư mục",
                    "Cao", "Hàng tuần", computeDueDate(2, deadline)));
            candidates.add(new SuggestedTask(
                    "Hoàn thiện luồng xử lý lõi (core logic) trước tiên",
                    "Cao", "Hàng ngày", computeDueDate(3, deadline)));
            candidates.add(new SuggestedTask(
                    "Xây dựng giao diện sạch sẽ, dễ thao tác cho người dùng",
                    "Trung bình", "Hàng ngày", computeDueDate(4, deadline)));
            candidates.add(new SuggestedTask(
                    "Viết unit test & kiểm thử các trường hợp ngoại lệ",
                    "Cao", "Hàng tuần", computeDueDate(5, deadline)));
            candidates.add(new SuggestedTask(
                    "Chạy thử trên thiết bị/máy ảo và dọn dẹp mã nguồn",
                    "Trung bình", "Hàng tuần", computeDueDate(7, deadline)));
        } else if (containsAny(combined, "chạy", "gym", "thể dục", "giảm cân", "tăng cân", "yoga", "bơi", "workout", "ngủ", "nước", "sức khỏe")
                || category.contains("sức khỏe")) {
            String metric = extractedNumber != null ? extractedNumber : "30";
            candidates.add(new SuggestedTask(
                    "Đo chỉ số nền ban đầu & chuẩn bị lịch tập phù hợp thể lực",
                    "Cao", "Hàng tuần", computeDueDate(1, deadline)));
            candidates.add(new SuggestedTask(
                    "Khởi động kỹ 10 phút khớp và cơ trước khi vào bài tập",
                    "Trung bình", "Hàng ngày", computeDueDate(1, deadline)));
            candidates.add(new SuggestedTask(
                    "Thực hiện bài tập chính (" + metric + " phút/đơn vị mục tiêu)",
                    "Cao", "Hàng ngày", computeDueDate(2, deadline)));
            candidates.add(new SuggestedTask(
                    "Kiểm soát dinh dưỡng, uống đủ nước & hạn chế đồ ngọt/khuya",
                    "Trung bình", "Hàng ngày", computeDueDate(3, deadline)));
            candidates.add(new SuggestedTask(
                    "Ngủ đủ giấc và giãn cơ nhẹ để phục hồi sau buổi tập",
                    "Thấp", "Hàng ngày", computeDueDate(4, deadline)));
            candidates.add(new SuggestedTask(
                    "Cân đo/đối chiếu lại chỉ số cơ thể và mức độ bền bỉ cuối tuần",
                    "Trung bình", "Hàng tuần", computeDueDate(7, deadline)));
        } else if (containsAny(combined, "tiết kiệm", "tài chính", "chi tiêu", "đầu tư", "thu nhập", "quỹ", "nợ")
                || category.contains("tài chính")) {
            candidates.add(new SuggestedTask(
                    "Thống kê toàn bộ khoản thu/chi cố định và biến đổi tháng này",
                    "Cao", "Hàng tuần", computeDueDate(1, deadline)));
            candidates.add(new SuggestedTask(
                    "Trích riêng khoản tiết kiệm/quỹ mục tiêu ngay đầu chu kỳ",
                    "Cao", "Hàng tuần", computeDueDate(2, deadline)));
            candidates.add(new SuggestedTask(
                    "Ghi chép 100% khoản chi phát sinh mỗi ngày trước khi ngủ",
                    "Cao", "Hàng ngày", computeDueDate(2, deadline)));
            candidates.add(new SuggestedTask(
                    "Rà soát và cắt giảm ít nhất 1-2 khoản chi chưa cần thiết",
                    "Trung bình", "Hàng tuần", computeDueDate(4, deadline)));
            candidates.add(new SuggestedTask(
                    "Áp dụng quy tắc chờ 24 giờ trước các món mua ngoài kế hoạch",
                    "Thấp", "Hàng ngày", computeDueDate(5, deadline)));
            candidates.add(new SuggestedTask(
                    "Đối chiếu số dư thực tế với hạn mức đề ra cuối tuần",
                    "Trung bình", "Hàng tuần", computeDueDate(7, deadline)));
        } else if (category.contains("học tập") || containsAny(combined, "học", "đọc", "ôn", "thi", "sách", "môn", "bài")) {
            String unit = extractedNumber != null ? extractedNumber : "1";
            candidates.add(new SuggestedTask(
                    "Liệt kê toàn bộ đầu mục/chương cần học và xếp thứ tự ưu tiên",
                    "Cao", "Hàng tuần", computeDueDate(1, deadline)));
            candidates.add(new SuggestedTask(
                    "Học tập trung " + unit + " phiên Pomodoro (25-45 phút) mỗi ngày",
                    "Cao", "Hàng ngày", computeDueDate(2, deadline)));
            candidates.add(new SuggestedTask(
                    "Ghi chú nhanh 3 ý cốt lõi sau mỗi buổi học bằng lời của mình",
                    "Trung bình", "Hàng ngày", computeDueDate(3, deadline)));
            candidates.add(new SuggestedTask(
                    "Vẽ sơ đồ tư duy hoặc tổng hợp công thức/khái niệm trọng tâm",
                    "Trung bình", "Hàng tuần", computeDueDate(5, deadline)));
            candidates.add(new SuggestedTask(
                    "Làm bài tập thực hành/tự kiểm tra không nhìn tài liệu",
                    "Cao", "Hàng tuần", computeDueDate(6, deadline)));
            candidates.add(new SuggestedTask(
                    "Ôn lại các điểm còn hổng kiến thức vào cuối tuần",
                    "Thấp", "Hàng tuần", computeDueDate(7, deadline)));
        } else {
            candidates.add(new SuggestedTask(
                    "Xác định rõ tiêu chí hoàn thành & tài nguyên cho: " + shorten(title, 26),
                    "Cao", "Hàng tuần", computeDueDate(1, deadline)));
            candidates.add(new SuggestedTask(
                    "Chia nhỏ thành 3 chặng và thực hiện bước khởi động 20 phút",
                    "Cao", habitOrWeekly, computeDueDate(2, deadline)));
            candidates.add(new SuggestedTask(
                    "Dành khung giờ tập trung không xao nhãng cho đầu việc chính",
                    "Cao", "Hàng ngày", computeDueDate(3, deadline)));
            candidates.add(new SuggestedTask(
                    "Ghi lại vướng mắc phát sinh vào nhật ký để xử lý sớm",
                    "Trung bình", "Hàng tuần", computeDueDate(4, deadline)));
            candidates.add(new SuggestedTask(
                    "Rà soát tiến độ giữa tuần và điều chỉnh thứ tự ưu tiên",
                    "Trung bình", "Hàng tuần", computeDueDate(5, deadline)));
            candidates.add(new SuggestedTask(
                    "Tổng kết kết quả đạt được và lên kế hoạch bước tiếp theo",
                    "Thấp", "Hàng tuần", computeDueDate(7, deadline)));
        }

        // Bổ sung chiến lược riêng theo 3 loại mục tiêu
        if (goal.isTargetNoDeadline()) {
            candidates.add(new SuggestedTask(
                    "Chốt các cột mốc 25% - 50% - 75% - 100% để tự thưởng khi đạt",
                    "Trung bình", "Hàng tuần", computeDueDate(3, deadline)));
            candidates.add(new SuggestedTask(
                    "Kiểm tra chất lượng đầu ra trước khi chuyển sang cột mốc mới",
                    "Thấp", "Hàng tuần", computeDueDate(7, deadline)));
        } else if (goal.isHabitOnly()) {
            candidates.add(new SuggestedTask(
                    "Cố định 1 khung giờ vàng mỗi ngày gắn với thói quen sẵn có",
                    "Cao", "Hàng ngày", computeDueDate(1, deadline)));
            candidates.add(new SuggestedTask(
                    "Áp dụng quy tắc 2 phút vào ngày bận để không đứt chuỗi",
                    "Trung bình", "Hàng ngày", computeDueDate(2, deadline)));
        } else {
            // Có đích, có thời hạn (hoặc mục tiêu legacy có deadline)
            if (isUrgent) {
                candidates.add(new SuggestedTask(
                        "Tăng tốc nước rút: ưu tiên hoàn thành phần lõi trước hạn " + deadline,
                        "Cao", "Hàng ngày", computeDueDate(1, deadline)));
            }
            candidates.add(new SuggestedTask(
                    "Kiểm tra chéo tiến độ khi qua 50% thời gian và rà soát trước hạn",
                    "Cao", "Hàng tuần", computeDueDate(4, deadline)));
        }

        if (difficulty.contains("khó")) {
            candidates.add(new SuggestedTask(
                    "Liệt kê rủi ro lớn nhất có thể làm chậm tiến độ & phương án dự phòng",
                    "Cao", "Hàng tuần", computeDueDate(3, deadline)));
        }

        Set<String> seen = normalizeTitleSet(existingTitles);
        List<SuggestedTask> filtered = new ArrayList<>();
        for (SuggestedTask task : candidates) {
            String key = task.title.trim().toLowerCase(Locale.ROOT);
            if (!seen.contains(key)) {
                seen.add(key);
                filtered.add(task);
            }
            if (filtered.size() >= MAX_SUGGESTIONS) {
                break;
            }
        }
        return filtered;
    }

    static String computeDueDate(int offsetDays, String goalDeadline) {
        if (goalDeadline == null || goalDeadline.trim().isEmpty()) {
            return "Linh hoạt";
        }
        int clampedOffset = Math.max(1, Math.min(30, offsetDays));
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, clampedOffset);
        Date targetDate = cal.getTime();

        try {
            Date deadlineDate = sdf.parse(goalDeadline.trim());
            if (deadlineDate != null && targetDate.after(deadlineDate)) {
                return sdf.format(deadlineDate);
            }
        } catch (ParseException ignored) {
            // Giữ targetDate nếu deadline không đúng chuẩn yyyy-MM-dd
        }
        return sdf.format(targetDate);
    }

    static long computeDaysUntilDeadline(String goalDeadline) {
        if (goalDeadline == null || goalDeadline.trim().isEmpty()) {
            return -1;
        }
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            Date deadlineDate = sdf.parse(goalDeadline.trim());
            if (deadlineDate == null) return -1;
            long diffMs = deadlineDate.getTime() - System.currentTimeMillis();
            return TimeUnit.MILLISECONDS.toDays(diffMs);
        } catch (ParseException ignored) {
            return -1;
        }
    }

    private static String normalizePriority(String raw) {
        if (raw == null) return "Trung bình";
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        if (lower.contains("cao") || lower.contains("high")) return "Cao";
        if (lower.contains("thấp") || lower.contains("thap") || lower.contains("low")) return "Thấp";
        return "Trung bình";
    }

    private static String normalizePlanType(String raw) {
        if (raw == null) return "Hàng ngày";
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        if (lower.contains("tuần") || lower.contains("tuan") || lower.contains("week")) {
            return "Hàng tuần";
        }
        return "Hàng ngày";
    }

    private static String stripCodeFence(String text) {
        if (text.startsWith("```")) {
            int firstNewline = text.indexOf('\n');
            if (firstNewline >= 0) {
                text = text.substring(firstNewline + 1);
            }
            int lastFence = text.lastIndexOf("```");
            if (lastFence >= 0) {
                text = text.substring(0, lastFence);
            }
        }
        return text.trim();
    }

    private static List<String> splitTopLevelObjects(String arrayBody) {
        List<String> objects = new ArrayList<>();
        int depth = 0;
        int start = -1;
        boolean inString = false;
        boolean escaped = false;

        for (int i = 0; i < arrayBody.length(); i++) {
            char c = arrayBody.charAt(i);
            if (escaped) {
                escaped = false;
                continue;
            }
            if (c == '\\' && inString) {
                escaped = true;
                continue;
            }
            if (c == '"') {
                inString = !inString;
                continue;
            }
            if (!inString) {
                if (c == '{') {
                    if (depth == 0) start = i;
                    depth++;
                } else if (c == '}') {
                    depth--;
                    if (depth == 0 && start >= 0) {
                        objects.add(arrayBody.substring(start, i + 1));
                        start = -1;
                    }
                }
            }
        }
        return objects;
    }

    private static String extractJsonStringValue(String json, String key, int fromIndex) {
        String keyPattern = "\"" + key + "\"";
        int keyIdx = json.indexOf(keyPattern, fromIndex);
        if (keyIdx < 0) return null;

        int colonIdx = json.indexOf(':', keyIdx + keyPattern.length());
        if (colonIdx < 0) return null;

        int i = colonIdx + 1;
        while (i < json.length() && Character.isWhitespace(json.charAt(i))) {
            i++;
        }
        if (i >= json.length() || json.charAt(i) != '"') {
            return null;
        }
        i++;

        StringBuilder sb = new StringBuilder();
        boolean escaped = false;
        while (i < json.length()) {
            char c = json.charAt(i);
            if (escaped) {
                switch (c) {
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case '"': sb.append('"'); break;
                    case '\\': sb.append('\\'); break;
                    default: sb.append(c); break;
                }
                escaped = false;
            } else if (c == '\\') {
                escaped = true;
            } else if (c == '"') {
                return sb.toString();
            } else {
                sb.append(c);
            }
            i++;
        }
        return null;
    }

    private static int extractJsonIntValue(String json, String key, int defaultValue) {
        Pattern p = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(-?\\d+)");
        Matcher m = p.matcher(json);
        if (m.find()) {
            try {
                return Integer.parseInt(m.group(1));
            } catch (NumberFormatException ignored) {
                return defaultValue;
            }
        }
        return defaultValue;
    }

    private static Set<String> normalizeTitleSet(List<String> titles) {
        Set<String> set = new HashSet<>();
        if (titles != null) {
            for (String t : titles) {
                if (t != null && !t.trim().isEmpty()) {
                    set.add(t.trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        return set;
    }

    private static boolean containsAny(String haystack, String... needles) {
        for (String n : needles) {
            if (haystack.contains(n)) return true;
        }
        return false;
    }

    private static String extractFirstNumber(String text) {
        Matcher m = Pattern.compile("(?<![\\d.])(\\d{1,4})(?![\\d.])").matcher(text);
        return m.find() ? m.group(1) : null;
    }

    private static String shorten(String text, int maxLen) {
        if (text == null) return "";
        String t = text.trim();
        if (t.length() <= maxLen) return t;
        return t.substring(0, Math.max(0, maxLen - 1)).trim() + "…";
    }

    private static String safeStr(String s) {
        return s == null ? "" : s.trim();
    }

    private static String escapeJson(String s) {
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "");
    }

    private static String readStream(InputStream is) throws Exception {
        if (is == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }
}
