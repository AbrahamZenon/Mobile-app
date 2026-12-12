package com.mad.goaltracker.adapters;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.mad.goaltracker.R;
import com.mad.goaltracker.models.Task;

import java.util.List;

public class TaskAdapter extends RecyclerView.Adapter<TaskAdapter.TaskViewHolder> {

    public interface OnTaskStatusChangeListener {
        void onStatusChanged(Task task, boolean isCompleted);
        void onDeleteTask(Task task);
    }

    private final Context context;
    private List<Task> taskList;
    private final OnTaskStatusChangeListener listener;

    public TaskAdapter(Context context, List<Task> taskList, OnTaskStatusChangeListener listener) {
        this.context = context;
        this.taskList = taskList;
        this.listener = listener;
    }

    public void setTaskList(List<Task> taskList) {
        this.taskList = taskList;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public TaskViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_task, parent, false);
        return new TaskViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull TaskViewHolder holder, int position) {
        Task task = taskList.get(position);
        holder.tvTaskTitle.setText(task.getTitle());
        holder.cbTask.setChecked(task.isCompleted());
        holder.tvPriority.setText(task.getPriority());
        holder.tvPlanType.setText("• " + (task.getPlanType() != null ? task.getPlanType() : "Hàng ngày"));
        holder.tvDueDate.setText(task.getDueDate() != null && !task.getDueDate().isEmpty() ? "Hạn: " + task.getDueDate() : "");

        if (task.isCompleted()) {
            holder.tvTaskTitle.setPaintFlags(holder.tvTaskTitle.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
            holder.tvTaskTitle.setTextColor(Color.parseColor("#9CA3AF"));
        } else {
            holder.tvTaskTitle.setPaintFlags(holder.tvTaskTitle.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG));
            holder.tvTaskTitle.setTextColor(Color.parseColor("#3C3C3C"));
        }

        holder.tvPriority.setBackgroundResource(R.drawable.bg_rounded_chip);
        if ("Cao".equalsIgnoreCase(task.getPriority())) {
            holder.tvPriority.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#FFE5E5")));
            holder.tvPriority.setTextColor(Color.parseColor("#EA2B2B"));
        } else if ("Trung bình".equalsIgnoreCase(task.getPriority())) {
            holder.tvPriority.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#FFF4D6")));
            holder.tvPriority.setTextColor(Color.parseColor("#C27D00"));
        } else {
            holder.tvPriority.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#E6F9D8")));
            holder.tvPriority.setTextColor(Color.parseColor("#4A9E00"));
        }

        holder.cbTask.setOnClickListener(v -> {
            boolean isChecked = holder.cbTask.isChecked();
            task.setCompleted(isChecked);
            if (listener != null) {
                listener.onStatusChanged(task, isChecked);
            }
        });

        if (holder.layoutTaskBody != null) {
            holder.layoutTaskBody.setOnClickListener(v -> holder.cbTask.performClick());
        }

        holder.btnDeleteTask.setOnClickListener(v -> {
            if (listener != null) {
                listener.onDeleteTask(task);
            }
        });
    }

    @Override
    public int getItemCount() {
        return taskList != null ? taskList.size() : 0;
    }

    static class TaskViewHolder extends RecyclerView.ViewHolder {
        CheckBox cbTask;
        View layoutTaskBody;
        TextView tvTaskTitle, tvPriority, tvPlanType, tvDueDate;
        ImageButton btnDeleteTask;

        public TaskViewHolder(@NonNull View itemView) {
            super(itemView);
            cbTask = itemView.findViewById(R.id.cbTask);
            layoutTaskBody = itemView.findViewById(R.id.layoutTaskBody);
            tvTaskTitle = itemView.findViewById(R.id.tvTaskTitle);
            tvPriority = itemView.findViewById(R.id.tvTaskPriority);
            tvPlanType = itemView.findViewById(R.id.tvTaskPlanType);
            tvDueDate = itemView.findViewById(R.id.tvTaskDueDate);
            btnDeleteTask = itemView.findViewById(R.id.btnDeleteTask);
        }
    }
}
