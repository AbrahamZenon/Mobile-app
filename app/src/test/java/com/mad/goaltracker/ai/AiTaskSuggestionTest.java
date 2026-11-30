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
    public void generateOfflineSuggestions_adaptsToEnglishAndHardDifficulty() {
        Goal goal = new Goal(
                "Đạt 7.0 IELTS trong 30 ngày",
                "Luyện nghe nói đọc viết mỗi ngày",
                "Học tập",
                "Ngắn hạn",
                "Khó",
                "2099-12-31"
        );

        List<AiTaskSuggestionService.SuggestedTask> tasks =
                AiTaskSuggestionService.generateOfflineSuggestions(goal, null);

        assertEquals(5, tasks.size());
        assertTrue(tasks.get(0).title.contains("30"));
        assertTrue(tasks.get(4).title.contains("dự phòng"));
    }

    @Test
    public void generateOfflineSuggestions_filtersDuplicatesAndRespectsDeadline() {
        Goal goal = new Goal(
                "Chạy bộ 5km mỗi tuần",
                "Tăng sức bền",
                "Sức khỏe",
                "Ngắn hạn",
                "Trung bình",
                "2020-01-15"
        );

        List<String> existing = Arrays.asList(
                "Ghi lại chỉ số cơ thể & mức độ mệt mỏi cuối tuần"
        );

        List<AiTaskSuggestionService.SuggestedTask> tasks =
                AiTaskSuggestionService.generateOfflineSuggestions(goal, existing);

        assertEquals(3, tasks.size());
        for (AiTaskSuggestionService.SuggestedTask task : tasks) {
            assertEquals("2020-01-15", task.dueDate);
            assertFalse(task.title.equalsIgnoreCase("Ghi lại chỉ số cơ thể & mức độ mệt mỏi cuối tuần"));
        }
    }

    @Test
    public void suggestTasks_withBlankApiKeyUsesOfflineFallback() {
        Goal goal = new Goal(
                "Tiết kiệm quỹ dự phòng",
                "Quản lý chi tiêu cá nhân",
                "Tài chính",
                "Dài hạn",
                "Trung bình",
                "2099-12-31"
        );

        AiTaskSuggestionService.SuggestionResult result =
                AiTaskSuggestionService.suggestTasks(goal, null, "");

        assertFalse(result.fromAi);
        assertFalse(result.tasks.isEmpty());
        assertTrue(result.statusMessage.contains("Ngoại tuyến"));
    }
}
