package com.mad.goaltracker.ai;

import com.mad.goaltracker.models.Goal;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AiTaskSuggestionTest {

    @Test
    public void parseSuggestedTasksJson_handlesMarkdownFenceAndNormalizesFields() {
        String fenced = "```json\n"
                + "[\n"
                + "  {\"title\": \"Ôn 20 từ vựng IELTS\", \"priority\": \"high\", \"planType\": \"daily\", \"offsetDays\": 1},\n"
                + "  {\"title\": \"Làm đề Listening\", \"priority\": \"Trung bình\", \"planType\": \"Hàng tuần\", \"offsetDays\": 5},\n"
                + "  {\"title\": \"Ôn 20 từ vựng IELTS\", \"priority\": \"Thấp\", \"planType\": \"Hàng ngày\", \"offsetDays\": 2}\n"
                + "]\n"
                + "```";

        List<AiTaskSuggestionService.SuggestedTask> tasks = AiTaskSuggestionService.parseSuggestedTasksJson(
                fenced,
                "2099-12-31",
                Collections.singletonList("Làm đề Listening")
        );

        assertEquals(1, tasks.size());
        assertEquals("Ôn 20 từ vựng IELTS", tasks.get(0).title);
        assertEquals("Cao", tasks.get(0).priority);
        assertEquals("Hàng ngày", tasks.get(0).planType);
    }

    @Test
    public void extractCandidateText_readsGeminiPartsText() {
        String geminiJson = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"[{\\\"title\\\":\\\"Test Task\\\",\\\"priority\\\":\\\"Cao\\\",\\\"planType\\\":\\\"Hàng ngày\\\",\\\"offsetDays\\\":2}]\"}]}}]}";
        String extracted = AiTaskSuggestionService.extractCandidateText(geminiJson);
        List<AiTaskSuggestionService.SuggestedTask> parsed =
                AiTaskSuggestionService.parseSuggestedTasksJson(extracted, "2099-12-31", null);

        assertEquals(1, parsed.size());
        assertEquals("Test Task", parsed.get(0).title);
        assertEquals("Cao", parsed.get(0).priority);
        assertEquals("Hàng ngày", parsed.get(0).planType);
    }

    @Test
    public void generateOfflineSuggestions_adaptsToEnglishAndHardDifficultyWithMoreTasks() {
        Goal goal = new Goal(
                "Đạt 7.0 IELTS trong 30 ngày",
                "Luyện nghe nói đọc viết mỗi ngày",
                "Học tập",
                Goal.TYPE_TARGET_WITH_DEADLINE,
                "Khó",
                "2099-12-31"
        );

        List<AiTaskSuggestionService.SuggestedTask> tasks =
                AiTaskSuggestionService.generateOfflineSuggestions(goal, null);

        assertEquals(8, tasks.size());
        assertTrue(tasks.stream().anyMatch(t -> t.title.contains("30")));
        assertTrue(tasks.stream().anyMatch(t -> t.title.contains("dự phòng")));
    }

    @Test
    public void generateOfflineSuggestions_targetNoDeadlineUsesFlexibleDueDateAndMilestones() {
        Goal goal = new Goal(
                "Tiết kiệm quỹ dự phòng 50 triệu",
                "Tích lũy bền vững",
                "Tài chính",
                Goal.TYPE_TARGET_NO_DEADLINE,
                "Trung bình",
                ""
        );

        assertFalse(goal.hasDeadline());
        assertTrue(goal.isTargetNoDeadline());
        assertEquals("Có đích • Mở", goal.getShortTypeLabel());

        List<AiTaskSuggestionService.SuggestedTask> tasks =
                AiTaskSuggestionService.generateOfflineSuggestions(goal, null);

        assertEquals(8, tasks.size());
        for (AiTaskSuggestionService.SuggestedTask t : tasks) {
            assertEquals("Linh hoạt", t.dueDate);
        }
        assertTrue(tasks.stream().anyMatch(t -> t.title.contains("25% - 50% - 75% - 100%")));
    }

    @Test
    public void generateOfflineSuggestions_habitOnlySuggestsConsistencyAndTwoMinuteRule() {
        Goal goal = new Goal(
                "Chạy bộ 20 phút mỗi sáng",
                "Rèn thể lực đều đặn",
                "Sức khỏe",
                Goal.TYPE_DEADLINE_NO_TARGET,
                "Trung bình",
                "2099-12-31"
        );

        assertTrue(goal.hasDeadline());
        assertTrue(goal.isHabitOnly());
        assertEquals("Thói quen • Hạn", goal.getShortTypeLabel());

        List<AiTaskSuggestionService.SuggestedTask> tasks =
                AiTaskSuggestionService.generateOfflineSuggestions(goal, null);

        assertEquals(8, tasks.size());
        assertTrue(tasks.stream().anyMatch(t -> t.title.contains("khung giờ vàng")));
        assertTrue(tasks.stream().anyMatch(t -> t.title.contains("quy tắc 2 phút")));
    }

    @Test
    public void generateOfflineSuggestions_filtersDuplicatesAndRespectsDeadline() {
        Goal goal = new Goal(
                "Chạy bộ 5km mỗi tuần",
                "Tăng sức bền",
                "Sức khỏe",
                Goal.TYPE_TARGET_WITH_DEADLINE,
                "Trung bình",
                "2020-01-15"
        );

        List<String> existing = Arrays.asList(
                "Đo chỉ số nền ban đầu & chuẩn bị lịch tập phù hợp thể lực"
        );

        List<AiTaskSuggestionService.SuggestedTask> tasks =
                AiTaskSuggestionService.generateOfflineSuggestions(goal, existing);

        assertEquals(6, tasks.size());
        for (AiTaskSuggestionService.SuggestedTask task : tasks) {
            assertEquals("2020-01-15", task.dueDate);
            assertFalse(task.title.equalsIgnoreCase("Đo chỉ số nền ban đầu & chuẩn bị lịch tập phù hợp thể lực"));
        }
    }

    @Test
    public void suggestTasks_withBlankApiKeyUsesOfflineFallback() {
        Goal goal = new Goal(
                "Tiết kiệm quỹ dự phòng",
                "Quản lý chi tiêu cá nhân",
                "Tài chính",
                Goal.TYPE_TARGET_WITH_DEADLINE,
                "Trung bình",
                "2099-12-31"
        );

        AiTaskSuggestionService.SuggestionResult result =
                AiTaskSuggestionService.suggestTasks(goal, null, "");

        assertFalse(result.fromAi);
        assertEquals(7, result.tasks.size());
        assertTrue(result.statusMessage.contains("ngoại tuyến"));
        assertTrue(result.fallbackReason.contains("Chưa nhập Gemini API Key"));
    }

    @Test
    public void aiKeyStore_maskKeyHidesMiddleCharacters() {
        assertEquals("", AiKeyStore.maskKey(null));
        assertEquals("", AiKeyStore.maskKey("   "));
        assertEquals("****", AiKeyStore.maskKey("12345678"));
        assertEquals("AIza...wxyz", AiKeyStore.maskKey("AIzaSyAbCdEfGhIjKlMnOpQrstuvwxyz"));
    }
}
