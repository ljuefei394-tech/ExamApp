package com.example.examapp.activity;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.examapp.R;
import com.example.examapp.adapter.AiHistoryAdapter;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.model.AiSession;

import java.util.ArrayList;
import java.util.List;

public class AiHistoryActivity extends AppCompatActivity {
    private ImageView backButton;
    private RecyclerView historyRecyclerView;
    private TextView emptyText;

    private DatabaseHelper dbHelper;
    private List<AiSession> sessionList;
    private AiHistoryAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ai_history);

        initViews();
        initData();
        setupListeners();
        loadHistory();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadHistory();
    }

    private void initViews() {
        backButton = findViewById(R.id.back_button);
        historyRecyclerView = findViewById(R.id.history_recycler_view);
        emptyText = findViewById(R.id.empty_text);
    }

    private void initData() {
        dbHelper = new DatabaseHelper(this);
        sessionList = new ArrayList<>();
        adapter = new AiHistoryAdapter(this, sessionList, session -> {
            Intent intent = new Intent(this, AiChatActivity.class);
            intent.putExtra("session_id", session.getId());
            startActivity(intent);
        });
        historyRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        historyRecyclerView.setAdapter(adapter);
    }

    private void setupListeners() {
        backButton.setOnClickListener(v -> finish());
    }

    private void loadHistory() {
        if (dbHelper == null || sessionList == null) {
            return;
        }
        sessionList.clear();
        sessionList.addAll(dbHelper.getAiSessionsList());
        adapter.notifyDataSetChanged();
        emptyText.setVisibility(sessionList.isEmpty() ? View.VISIBLE : View.GONE);
        historyRecyclerView.setVisibility(sessionList.isEmpty() ? View.GONE : View.VISIBLE);
    }
}
