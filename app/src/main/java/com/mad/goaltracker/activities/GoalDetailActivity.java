package com.mad.goaltracker.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.mad.goaltracker.R;
import com.mad.goaltracker.adapters.TaskAdapter;
import com.mad.goaltracker.ai.AiKeyStore;
import com.mad.goaltracker.ai.AiTaskSuggestionService;
import com.mad.goaltracker.database.DatabaseHelper;
import com.mad.goaltracker.models.Goal;
import com.mad.goaltracker.models.Task;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class GoalDetailActivity extends AppCompatActivity implements TaskAdapter.OnTaskStatusChangeListener {

    private Goal goal;
    private DatabaseHelper dbHelper;

    private TextView tvDetailTitle, tvDetailDesc, tvDetailCategory, tvDetailDifficulty, tvDetailDeadline, tvDetailProgressText, tvEmptyTasks, tvAiSuggestLabel, tvTaskCount;
    private ProgressBar progressBarDetail;
    private View btnOpenJournal, btnAiSuggestTasks, btnAiSettings;
    private Button btnAddTask;
    private ImageButton btnDeleteGoal, btnBackDetail;
    private final ExecutorService aiExecutor = Executors.newSingleThreadExecutor();
    private EditText etTaskTitle;
    private Spinner spPlanType, spTaskPriority;
    private RecyclerView rvTasks;
    private TaskAdapter taskAdapter;

    private final String[] planTypes = {"Hàng ngày", "Hàng tuần"};
    private final String[] priorities = {"Cao", "Trung bình", "Thấp"};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_goal_detail);

        dbHelper = new DatabaseHelper(this);
        goal = (Goal) getIntent().getSerializableExtra("GOAL_OBJECT");

        if (goal == null) {
            Toast.makeText(this, "Không tìm thấy dữ liệu mục tiêu!", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        initViews();
        displayGoalInfo();
        setupSpinners();
        setupRecyclerView();
        setupListeners();
        loadTasks();
    }

    private void initViews() {
        tvDetailTitle = findViewById(R.id.tvDetailTitle);
        tvDetailDesc = findViewById(R.id.tvDetailDesc);
        tvDetailCategory = findViewById(R.id.tvDetailCategory);
        tvDetailDifficulty = findViewById(R.id.tvDetailDifficulty);
        tvDetailDeadline = findViewById(R.id.tvDetailDeadline);
        tvDetailProgressText = findViewById(R.id.tvDetailProgressText);
        tvEmptyTasks = findViewById(R.id.tvEmptyTasks);
        tvAiSuggestLabel = findViewById(R.id.tvAiSuggestLabel);
        tvTaskCount = findViewById(R.id.tvTaskCount);
        progressBarDetail = findViewById(R.id.progressBarDetail);
        btnOpenJournal = findViewById(R.id.btnOpenJournal);
        btnBackDetail = findViewById(R.id.btnBackDetail);
        btnDeleteGoal = findViewById(R.id.btnDeleteGoal);
        etTaskTitle = findViewById(R.id.etTaskTitle);
        btnAddTask = findViewById(R.id.btnAddTask);
        btnAiSuggestTasks = findViewById(R.id.btnAiSuggestTasks);
        btnAiSettings = findViewById(R.id.btnAiSettings);
        spPlanType = findViewById(R.id.spPlanType);
        spTaskPriority = findViewById(R.id.spTaskPriority);
        rvTasks = findViewById(R.id.rvTasks);
    }

    private void displayGoalInfo() {
        tvDetailTitle.setText(goal.getTitle());
        String desc = goal.getDescription();
        if (desc != null && !desc.trim().isEmpty()) {
            tvDetailDesc.setVisibility(View.VISIBLE);
            tvDetailDesc.setText(desc.trim());
        } else {
            tvDetailDesc.setVisibility(View.GONE);
        }
        tvDetailCategory.setText(goal.getCategory());
        tvDetailDifficulty.setText(goal.getDifficulty() + " • " + goal.getShortTypeLabel());
        tvDetailDeadline.setText(goal.hasDeadline() ? ("Hạn chót: " + goal.getDeadline()) : "Thời hạn: Không giới hạn");
        updateProgressViews(goal.getProgress());
    }

    private void updateProgressViews(int progress) {
        progressBarDetail.setProgress(progress);
        tvDetailProgressText.setText(progress + "%");
    }

    private void setupSpinners() {
        ArrayAdapter<String> planAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, planTypes);
        spPlanType.setAdapter(planAdapter);

        ArrayAdapter<String> priorityAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, priorities);
        spTaskPriority.setAdapter(priorityAdapter);
    }

    private void setupRecyclerView() {
        rvTasks.setLayoutManager(new LinearLayoutManager(this));
        taskAdapter = new TaskAdapter(this, new ArrayList<>(), this);
        rvTasks.setAdapter(taskAdapter);
    }

    private void setupListeners() {
        btnAddTask.setOnClickListener(v -> {
            String title = etTaskTitle.getText().toString().trim();
            if (title.isEmpty()) {
                etTaskTitle.setError("Nhập tên nhiệm vụ cần làm!");
                return;
            }

            String planType = spPlanType.getSelectedItem().toString();
            String priority = spTaskPriority.getSelectedItem().toString();

            String dueDate = goal.hasDeadline() ? goal.getDeadline() : "Linh hoạt";
            Task task = new Task(goal.getId(), title, priority, planType, dueDate);
            dbHelper.insertTask(task);
            etTaskTitle.setText("");
            Toast.makeText(this, "Đã thêm hành động vào kế hoạch!", Toast.LENGTH_SHORT).show();

            loadTasks();
            refreshGoalProgress();
        });

        btnAiSuggestTasks.setOnClickListener(v -> requestAiSuggestions());
        if (btnAiSettings != null) {
            btnAiSettings.setOnClickListener(v -> showAiKeySettingsDialog());
        }
        if (btnBackDetail != null) {
            btnBackDetail.setOnClickListener(v -> finish());
        }

        btnOpenJournal.setOnClickListener(v -> {
            Intent intent = new Intent(GoalDetailActivity.this, JournalActivity.class);
            intent.putExtra("GOAL_ID", goal.getId());
            intent.putExtra("GOAL_TITLE", goal.getTitle());
            startActivity(intent);
        });

        btnDeleteGoal.setOnClickListener(v -> {
            new AlertDialog.Builder(this)
                    .setTitle("Xác nhận xóa")
                    .setMessage("Bạn có chắc chắn muốn xóa mục tiêu này cùng toàn bộ kế hoạch và nhật ký liên quan không?")
                    .setPositiveButton("Xóa", (dialog, which) -> {
                        dbHelper.deleteGoal(goal.getId());
                        Toast.makeText(this, "Đã xóa mục tiêu!", Toast.LENGTH_SHORT).show();
                        finish();
                    })
                    .setNegativeButton("Hủy", null)
                    .show();
        });
    }

    private void loadTasks() {
        List<Task> tasks = dbHelper.getTasksByGoal(goal.getId());
        taskAdapter.setTaskList(tasks);

        if (tvTaskCount != null) {
            int done = 0;
            for (Task t : tasks) {
                if (t.isCompleted()) done++;
            }
            tvTaskCount.setText(done + "/" + tasks.size() + " xong");
        }

        if (tasks.isEmpty()) {
            tvEmptyTasks.setVisibility(View.VISIBLE);
            rvTasks.setVisibility(View.GONE);
        } else {
            tvEmptyTasks.setVisibility(View.GONE);
            rvTasks.setVisibility(View.VISIBLE);
        }
    }

    private void refreshGoalProgress() {
        List<Goal> goals = dbHelper.getAllGoals("Tất cả");
        for (Goal g : goals) {
            if (g.getId() == goal.getId()) {
                goal.setProgress(g.getProgress());
                updateProgressViews(g.getProgress());
                break;
            }
        }
    }

    @Override
    public void onStatusChanged(Task task, boolean isCompleted) {
        int oldProgress = goal.getProgress();
        boolean transitioned = dbHelper.updateTaskCompletion(task.getId(), isCompleted, goal.getId());
        refreshGoalProgress();
        loadTasks();
        if (transitioned) {
            boolean goalJustCompleted = (oldProgress < 100 && goal.getProgress() == 100);
            com.mad.goaltracker.gamification.GamificationProgressEngine engine =
                    new com.mad.goaltracker.gamification.GamificationProgressEngine(GoalDetailActivity.this, dbHelper);
            com.mad.goaltracker.gamification.XpBonusCalculator.XpAwardBreakdown breakdown =
                    engine.awardTaskCompletionXp(
                            task.getId(),
                            task.getPriority(),
                            goal.getId(),
                            goal.getDifficulty(),
                            goalJustCompleted
                    );
            com.mad.goaltracker.gamification.GamificationFeedbackHelper.playTaskCompleteFeedback(
                    GoalDetailActivity.this, rvTasks, breakdown.getTotalAwarded(), goal.getProgress() == 100
            );
            if (breakdown.getTotalAwarded() > breakdown.getBaseXp() || breakdown.isDuplicateReawarded()) {
                Toast.makeText(GoalDetailActivity.this, breakdown.getSummaryText(), Toast.LENGTH_SHORT).show();
            }
            com.mad.goaltracker.gamification.AchievementEventCoordinator.triggerEvaluation(GoalDetailActivity.this);
        }
    }

    @Override
    public void onDeleteTask(Task task) {
        dbHelper.deleteTask(task.getId(), goal.getId());
        refreshGoalProgress();
        loadTasks();
    }

    private void requestAiSuggestions() {
        btnAiSuggestTasks.setEnabled(false);
        if (tvAiSuggestLabel != null) {
            tvAiSuggestLabel.setText("⏳ Đang gợi ý...");
        }

        List<Task> existingTasks = dbHelper.getTasksByGoal(goal.getId());
        List<String> existingTitles = new ArrayList<>();
        for (Task t : existingTasks) {
            if (t.getTitle() != null) {
                existingTitles.add(t.getTitle());
            }
        }

        final String effectiveKey = AiKeyStore.getEffectiveApiKey(this);

        aiExecutor.execute(() -> {
            AiTaskSuggestionService.SuggestionResult result =
                    AiTaskSuggestionService.suggestTasks(goal, existingTitles, effectiveKey);

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                btnAiSuggestTasks.setEnabled(true);
                if (tvAiSuggestLabel != null) {
                    tvAiSuggestLabel.setText("AI Gợi ý");
                }

                if (result.tasks.isEmpty()) {
                    Toast.makeText(this, "Không còn gợi ý mới nào chưa có trong kế hoạch.", Toast.LENGTH_SHORT).show();
                    return;
                }
                showAiSuggestionsDialog(result);
            });
        });
    }

    private void showAiSuggestionsDialog(AiTaskSuggestionService.SuggestionResult result) {
        List<AiTaskSuggestionService.SuggestedTask> suggestions = result.tasks;
        CharSequence[] labels = new CharSequence[suggestions.size()];
        boolean[] checked = new boolean[suggestions.size()];

        for (int i = 0; i < suggestions.size(); i++) {
            AiTaskSuggestionService.SuggestedTask s = suggestions.get(i);
            labels[i] = s.title + "\n[" + s.priority + " • " + s.planType + " • Hạn: " + s.dueDate + "]";
            checked[i] = true;
        }

        android.widget.LinearLayout headerLayout = new android.widget.LinearLayout(this);
        headerLayout.setOrientation(android.widget.LinearLayout.VERTICAL);
        headerLayout.setPadding(56, 36, 56, 12);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(result.statusMessage);
        tvTitle.setTextSize(17);
        tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        tvTitle.setTextColor(getResources().getColor(R.color.text_primary));
        headerLayout.addView(tvTitle);

        if (!result.fromAi && !result.fallbackReason.isEmpty()) {
            TextView tvReason = new TextView(this);
            tvReason.setText("Lý do: " + result.fallbackReason);
            tvReason.setTextSize(12);
            tvReason.setPadding(0, 6, 0, 0);
            tvReason.setTextColor(getResources().getColor(R.color.duo_orange_dark));
            headerLayout.addView(tvReason);
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setCustomTitle(headerLayout)
                .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("Thêm các mục đã chọn", (dialog, which) -> {
                    int addedCount = 0;
                    for (int i = 0; i < suggestions.size(); i++) {
                        if (checked[i]) {
                            AiTaskSuggestionService.SuggestedTask s = suggestions.get(i);
                            Task newTask = new Task(goal.getId(), s.title, s.priority, s.planType, s.dueDate);
                            dbHelper.insertTask(newTask);
                            addedCount++;
                        }
                    }
                    if (addedCount > 0) {
                        loadTasks();
                        refreshGoalProgress();
                        Toast.makeText(this, "Đã thêm " + addedCount + " hành động từ gợi ý!", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, "Chưa có mục nào được chọn.", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Đóng", null);

        if (!result.fromAi) {
            builder.setNeutralButton("⚙️ Nhập API Key", (dialog, which) -> showAiKeySettingsDialog());
        }
        builder.show();
    }

    private void showAiKeySettingsDialog() {
        android.widget.LinearLayout container = new android.widget.LinearLayout(this);
        container.setOrientation(android.widget.LinearLayout.VERTICAL);
        container.setPadding(52, 24, 52, 8);

        TextView tvStatus = new TextView(this);
        String userKey = AiKeyStore.getUserApiKey(this);
        String effectiveKey = AiKeyStore.getEffectiveApiKey(this);
        if (!userKey.isEmpty()) {
            tvStatus.setText("Trạng thái: Đang dùng Key cá nhân (" + AiKeyStore.maskKey(userKey) + ")");
        } else if (!effectiveKey.isEmpty()) {
            tvStatus.setText("Trạng thái: Đang dùng Key cục bộ (" + AiKeyStore.maskKey(effectiveKey) + ")");
        } else {
            tvStatus.setText("Trạng thái: Chưa có Key (đang chạy Ngoại tuyến thông minh).");
        }
        tvStatus.setTextSize(13);
        tvStatus.setPadding(0, 0, 0, 16);
        container.addView(tvStatus);

        EditText etKey = new EditText(this);
        etKey.setHint("Dán Gemini API Key (AIza...)");
        etKey.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        etKey.setSingleLine(true);
        if (!userKey.isEmpty()) {
            etKey.setText(userKey);
        }
        container.addView(etKey);

        new AlertDialog.Builder(this)
                .setTitle("⚙️ Cài đặt Gemini AI (BYOK)")
                .setView(container)
                .setPositiveButton("Lưu Key", (dialog, which) -> {
                    String input = etKey.getText().toString().trim();
                    AiKeyStore.saveApiKey(this, input);
                    Toast.makeText(this,
                            input.isEmpty() ? "Đã xóa Key cá nhân." : "Đã lưu Gemini API Key!",
                            Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("Xóa Key", (dialog, which) -> {
                    AiKeyStore.saveApiKey(this, "");
                    Toast.makeText(this, "Đã xóa Key cá nhân.", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        aiExecutor.shutdownNow();
    }
}
