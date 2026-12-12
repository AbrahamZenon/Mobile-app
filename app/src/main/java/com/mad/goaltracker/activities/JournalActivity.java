package com.mad.goaltracker.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.mad.goaltracker.R;
import com.mad.goaltracker.adapters.JournalAdapter;
import com.mad.goaltracker.database.DatabaseHelper;
import com.mad.goaltracker.models.Journal;

import java.util.ArrayList;
import java.util.List;

public class JournalActivity extends AppCompatActivity {

    private int goalId = -1;
    private String goalTitle = "";
    private DatabaseHelper dbHelper;

    private RecyclerView rvJournals;
    private JournalAdapter journalAdapter;
    private TextView tvEmptyJournals, tvJournalGoalSubtitle;
    private ImageButton btnBackJournal;
    private FloatingActionButton fabAddJournal;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_journal);

        dbHelper = new DatabaseHelper(this);
        goalId = getIntent().getIntExtra("GOAL_ID", -1);
        goalTitle = getIntent().getStringExtra("GOAL_TITLE");

        initViews();
        if (tvJournalGoalSubtitle != null && goalTitle != null && !goalTitle.trim().isEmpty()) {
            tvJournalGoalSubtitle.setText(goalTitle.trim());
        }
        setupRecyclerView();
        setupFab();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadJournals();
    }

    private void initViews() {
        rvJournals = findViewById(R.id.rvJournals);
        tvEmptyJournals = findViewById(R.id.tvEmptyJournals);
        tvJournalGoalSubtitle = findViewById(R.id.tvJournalGoalSubtitle);
        btnBackJournal = findViewById(R.id.btnBackJournal);
        fabAddJournal = findViewById(R.id.fabAddJournal);

        if (btnBackJournal != null) {
            btnBackJournal.setOnClickListener(v -> finish());
        }
    }

    private void setupRecyclerView() {
        rvJournals.setLayoutManager(new LinearLayoutManager(this));
        journalAdapter = new JournalAdapter(this, new ArrayList<>());
        rvJournals.setAdapter(journalAdapter);
    }

    private void setupFab() {
        fabAddJournal.setOnClickListener(v -> {
            Intent intent = new Intent(JournalActivity.this, AddJournalActivity.class);
            intent.putExtra("GOAL_ID", goalId);
            startActivity(intent);
        });
    }

    private void loadJournals() {
        List<Journal> journals = dbHelper.getJournalsByGoal(goalId);
        journalAdapter.setJournalList(journals);

        if (journals.isEmpty()) {
            tvEmptyJournals.setVisibility(View.VISIBLE);
            rvJournals.setVisibility(View.GONE);
        } else {
            tvEmptyJournals.setVisibility(View.GONE);
            rvJournals.setVisibility(View.VISIBLE);
        }
    }
}
