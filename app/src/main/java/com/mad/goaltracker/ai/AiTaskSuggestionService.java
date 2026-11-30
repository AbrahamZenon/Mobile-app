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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dịch vụ gợi ý chia nhỏ mục tiêu thành danh sách hành động (Task).
 * Kiến trúc Hybrid: ưu tiên gọi Gemini REST API (gemini-2.5-flash) khi có mạng và API key hợp lệ,
 * tự động chuyển sang Smart Offline Breakdown Engine khi ngoại tuyến hoặc gặp lỗi API.
 */
public class AiTaskSuggestionService {

    private static final String GEMINI_ENDPOINT =
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent";
    private static final int CONNECT_TIMEOUT_MS = 8000;
    private static final int READ_TIMEOUT_MS = 10000;
    private static final int MAX_SUGGESTIONS = 6;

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

        public SuggestionResult(List<SuggestedTask> tasks, boolean fromAi, String statusMessage) {
            this.tasks = tasks;
            this.fromAi = fromAi;
            this.statusMessage = statusMessage;
        }
    }

    /**
     * Gợi ý danh sách task cho một mục tiêu. Chạy trên background thread.
     */
    public static SuggestionResult suggestTasks(Goal goal, List<String> existingTitles, String apiKey) {
        if (goal == null) {
            return new SuggestionResult(new ArrayList<>(), false, "Không có thông tin mục tiêu.");
        }

        if (apiKey != null && !apiKey.trim().isEmpty()) {
            try {
                String rawResponse = callGeminiApi(goal, existingTitles, apiKey.trim());
                String modelText = extractCandidateText(rawResponse);
                List<SuggestedTask> parsed = parseSuggestedTasksJson(
                        modelText, goal.getDeadline(), existingTitles);
                if (!parsed.isEmpty()) {
                    return new SuggestionResult(
                            parsed,
                            true,
                            "✨ Gợi ý từ Gemini AI");
                }
            } catch (Exception ignored) {
                // Tự động fallback xuống Smart Offline Engine bên dưới
            }
        }

        List<SuggestedTask> offlineTasks = generateOfflineSuggestions(goal, existingTitles);
        return new SuggestionResult(
                offlineTasks,
                false,
                "⚡ Gợi ý thông minh (Ngoại tuyến)");
    }

    private static String callGeminiApi(Goal goal, List<String> existingTitles, String apiKey)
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

        String prompt = buildPrompt(goal, existingTitles);
        String body = "{\"contents\":[{\"parts\":[{\"text\":\""
                + escapeJson(prompt)
                + "\"}]}],\"generationConfig\":{\"temperature\":0.4,\"responseMimeType\":\"application/json\"}}";

        try (OutputStream os = conn.getOutputStream()) {
            os.write(body.getBytes(StandardCharsets.UTF_8));
        }

        int code = conn.getResponseCode();
        InputStream stream = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
        String response = readStream(stream);
        conn.disconnect();

        if (code < 200 || code >= 300) {
            throw new IllegalStateException("Gemini HTTP " + code);
        }
        return response;
    }

    static String buildPrompt(Goal goal, List<String> existingTitles) {
        StringBuilder sb = new StringBuilder();
        sb.append("Bạn là trợ lý lập kế hoạch cá nhân. Hãy chia nhỏ mục tiêu sau thành 5 hành động (tasks) cụ thể, ngắn gọn bằng tiếng Việt.\n");
        sb.append("Mục tiêu: ").append(safeStr(goal.getTitle())).append("\n");
        if (goal.getDescription() != null && !goal.getDescription().trim().isEmpty()) {
            sb.append("Mô tả: ").append(goal.getDescription().trim()).append("\n");
        }
        sb.append("Danh mục: ").append(safeStr(goal.getCategory())).append("\n");
        sb.append("Độ khó: ").append(safeStr(goal.getDifficulty())).append("\n");
        sb.append("Chu kỳ: ").append(safeStr(goal.getType())).append("\n");
        sb.append("Hạn chót: ").append(safeStr(goal.getDeadline())).append("\n");
        if (existingTitles != null && !existingTitles.isEmpty()) {
            sb.append("Không trùng với các task đã có: ").append(String.join(", ", existingTitles)).append("\n");
        }
        sb.append("Trả về ĐÚNG 1 mảng JSON (không thêm giải thích), mỗi phần tử có các trường: ")
                .append("title (string, tối đa 60 ký tự), ")
                .append("priority (chỉ dùng \"Cao\", \"Trung bình\", hoặc \"Thấp\"), ")
                .append("planType (chỉ dùng \"Hàng ngày\" hoặc \"Hàng tuần\"), ")
                .append("offsetDays (số nguyên từ 1 đến 14).");
        return sb.toString();
    }

    /**
     * Trích xuất phần text bên trong JSON response của Gemini API bằng parser thuần Java
     * (tránh lỗi org.json stub khi chạy JVM unit tests).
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
     * Smart Offline Breakdown Engine: phân tích tiêu đề, mô tả, danh mục và độ khó
     * để sinh ra 4-5 bước hành động sát thực tế khi không có mạng/API key.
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
        String defaultPlan = "hàng ngày".equalsIgnoreCase(safeStr(goal.getType()))
                ? "Hàng ngày" : "Hàng tuần";
        String deadline = goal.getDeadline();

        String extractedNumber = extractFirstNumber(combined);

        if (containsAny(combined, "ielts", "toeic", "tiếng anh", "english", "từ vựng", "ngữ pháp")) {
            String vocabTarget = extractedNumber != null ? extractedNumber : "20";
            candidates.add(new SuggestedTask(
                    "Đọc hiểu & ghi chú " + vocabTarget + " từ vựng/mẫu câu trọng tâm",
                    "Cao", "Hàng ngày", computeDueDate(1, deadline)));
            candidates.add(new SuggestedTask(
                    "Luyện nghe chủ động 20 phút kèm chép chính tả",
                    "Cao", "Hàng ngày", computeDueDate(2, deadline)));
            candidates.add(new SuggestedTask(
                    "Làm 1 đề luyện tập và phân tích lỗi sai chi tiết",
                    "Trung bình", "Hàng tuần", computeDueDate(5, deadline)));
            candidates.add(new SuggestedTask(
                    "Ôn lại flashcard các phần hay nhầm lẫn",
                    "Thấp", "Hàng ngày", computeDueDate(3, deadline)));
        } else if (containsAny(combined, "code", "java", "android", "kotlin", "python", "lập trình", "app", "project", "đồ án")) {
            candidates.add(new SuggestedTask(
                    "Phác thảo cấu trúc & chia nhỏ module cho: " + shorten(title, 28),
                    "Cao", "Hàng tuần", computeDueDate(1, deadline)));
            candidates.add(new SuggestedTask(
                    "Hoàn thành phần lõi (core logic) và xử lý dữ liệu",
                    "Cao", "Hàng ngày", computeDueDate(3, deadline)));
            candidates.add(new SuggestedTask(
                    "Viết unit test và kiểm thử các trường hợp biên",
                    "Trung bình", "Hàng tuần", computeDueDate(5, deadline)));
            candidates.add(new SuggestedTask(
                    "Rà soát lại UI/UX và dọn dẹp mã nguồn",
                    "Thấp", "Hàng tuần", computeDueDate(7, deadline)));
        } else if (containsAny(combined, "chạy", "gym", "thể dục", "giảm cân", "yoga", "bơi", "workout", "sức khỏe")
                || category.contains("sức khỏe")) {
            String metric = extractedNumber != null ? extractedNumber : "30";
            candidates.add(new SuggestedTask(
                    "Khởi động kỹ 10 phút trước khi tập: " + shorten(title, 25),
                    "Trung bình", "Hàng ngày", computeDueDate(1, deadline)));
            candidates.add(new SuggestedTask(
                    "Thực hiện bài tập chính (" + metric + " phút/đơn vị mục tiêu)",
                    "Cao", "Hàng ngày", computeDueDate(2, deadline)));
            candidates.add(new SuggestedTask(
                    "Ghi lại chỉ số cơ thể & mức độ mệt mỏi cuối tuần",
                    "Trung bình", "Hàng tuần", computeDueDate(6, deadline)));
            candidates.add(new SuggestedTask(
                    "Đảm bảo uống đủ nước và ngủ đúng giờ để phục hồi",
                    "Thấp", "Hàng ngày", computeDueDate(3, deadline)));
        } else if (containsAny(combined, "tiết kiệm", "tài chính", "chi tiêu", "đầu tư", "thu nhập")
                || category.contains("tài chính")) {
            candidates.add(new SuggestedTask(
                    "Ghi chép toàn bộ khoản thu chi phát sinh trong ngày",
                    "Cao", "Hàng ngày", computeDueDate(1, deadline)));
            candidates.add(new SuggestedTask(
                    "Trích riêng khoản tiết kiệm cố định ngay đầu chu kỳ",
                    "Cao", "Hàng tuần", computeDueDate(2, deadline)));
            candidates.add(new SuggestedTask(
                    "Rà soát và cắt giảm 1 khoản chi chưa thực sự cần thiết",
                    "Trung bình", "Hàng tuần", computeDueDate(5, deadline)));
            candidates.add(new SuggestedTask(
                    "Đối chiếu tiến độ tài chính với hạn mức đề ra",
                    "Thấp", "Hàng tuần", computeDueDate(7, deadline)));
        } else if (category.contains("học tập") || containsAny(combined, "học", "đọc", "ôn", "thi", "sách")) {
            candidates.add(new SuggestedTask(
                    "Xác định tài liệu chuẩn và chia nhỏ chương mục cần học",
                    "Cao", "Hàng tuần", computeDueDate(1, deadline)));
            candidates.add(new SuggestedTask(
                    "Học tập trung 1 phiên Pomodoro (25-45 phút) mỗi ngày",
                    "Cao", "Hàng ngày", computeDueDate(2, deadline)));
            candidates.add(new SuggestedTask(
                    "Tóm tắt kiến thức cốt lõi bằng ghi chú hoặc sơ đồ tư duy",
                    "Trung bình", "Hàng tuần", computeDueDate(4, deadline)));
            candidates.add(new SuggestedTask(
                    "Tự kiểm tra lại nội dung đã học cuối tuần",
                    "Thấp", "Hàng tuần", computeDueDate(7, deadline)));
        } else {
            candidates.add(new SuggestedTask(
                    "Xác định tiêu chí hoàn thành rõ ràng cho: " + shorten(title, 26),
                    "Cao", "Hàng tuần", computeDueDate(1, deadline)));
            candidates.add(new SuggestedTask(
                    "Thực hiện bước khởi động đầu tiên trong 20 phút",
                    "Cao", defaultPlan, computeDueDate(2, deadline)));
            candidates.add(new SuggestedTask(
                    "Hoàn thành phần việc quan trọng nhất trong tuần",
                    "Trung bình", "Hàng tuần", computeDueDate(4, deadline)));
            candidates.add(new SuggestedTask(
                    "Đánh giá tiến độ và điều chỉnh kế hoạch nếu cần",
                    "Thấp", "Hàng tuần", computeDueDate(7, deadline)));
        }

        if (difficulty.contains("khó")) {
            candidates.add(new SuggestedTask(
                    "Kiểm tra chéo rủi ro và chuẩn bị phương án dự phòng",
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
        int clampedOffset = Math.max(1, Math.min(30, offsetDays));
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, clampedOffset);
        Date targetDate = cal.getTime();

        if (goalDeadline != null && !goalDeadline.trim().isEmpty()) {
            try {
                Date deadlineDate = sdf.parse(goalDeadline.trim());
                if (deadlineDate != null && targetDate.after(deadlineDate)) {
                    return sdf.format(deadlineDate);
                }
            } catch (ParseException ignored) {
                // Giữ targetDate nếu deadline không đúng chuẩn yyyy-MM-dd
            }
        }
        return sdf.format(targetDate);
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
        i++; // skip opening quote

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
