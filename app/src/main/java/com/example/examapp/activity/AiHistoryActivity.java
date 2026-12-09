package com.example.examapp.activity;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputFilter;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.PopupMenu;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.examapp.R;
import com.example.examapp.adapter.AiHistoryAdapter;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.model.AiSession;

import java.util.ArrayList;
import java.util.List;

public class AiHistoryActivity extends AppCompatActivity {
    static final String EXTRA_SESSION_ID = "session_id";
    private ImageView backButton;
    private RecyclerView historyRecyclerView;
    private TextView emptyText;

    private DatabaseHelper dbHelper;
    private List<AiSession> sessionList;
    private AiHistoryAdapter adapter;

    /** 初始化 AI 会话历史页，绑定列表及会话打开和管理功能。 */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ai_history);

        initViews();
        initData();
        setupListeners();
    }

    /** 返回历史页时重新读取会话列表。 */
    @Override
    protected void onResume() {
        super.onResume();
        loadHistory();
    }

    /** 绑定历史列表、空状态和返回按钮。 */
    private void initViews() {
        backButton = findViewById(R.id.back_button);
        historyRecyclerView = findViewById(R.id.history_recycler_view);
        emptyText = findViewById(R.id.empty_text);
    }

    /** 初始化数据库和会话适配器。 */
    private void initData() {
        dbHelper = new DatabaseHelper(this);
        sessionList = new ArrayList<>();
        adapter = new AiHistoryAdapter(this, sessionList, session -> {
            setResult(RESULT_OK, new Intent().putExtra(EXTRA_SESSION_ID, session.getId()));
            finish();
        }, this::showSessionActions);
        historyRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        historyRecyclerView.setAdapter(adapter);
    }

    /** 绑定历史页的返回按钮；会话行的操作由适配器回调处理。 */
    private void setupListeners() {
        backButton.setOnClickListener(v -> finish());
    }

    /** 为指定会话显示重命名与删除选项。 */
    private void showSessionActions(View anchor, AiSession session) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add("重命名").setOnMenuItemClickListener(item -> {
            renameSession(session);
            return true;
        });
        menu.getMenu().add("删除").setOnMenuItemClickListener(item -> {
            new AlertDialog.Builder(this)
                    .setTitle("删除会话？")
                    .setMessage("将删除「" + session.getTitle() + "」及其中的全部消息。")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("删除", (dialog, which) -> {
                        if (!dbHelper.deleteAiSession(session.getId())) {
                            Toast.makeText(this, "会话已不存在", Toast.LENGTH_SHORT).show();
                        }
                        loadHistory();
                    })
                    .show();
            return true;
        });
        menu.show();
    }

    /** 校验新标题，写入会话后刷新列表。 */
    private void renameSession(AiSession session) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});
        input.setText(session.getTitle());
        input.selectAll();
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("重命名会话")
                .setView(input)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", null)
                .create();
        dialog.show();
        input.requestFocus();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String title = input.getText().toString().trim();
            if (title.isEmpty()) {
                input.setError("请输入会话名称");
                return;
            }
            if (!dbHelper.renameAiSession(session.getId(), title)) {
                Toast.makeText(this, "会话已不存在", Toast.LENGTH_SHORT).show();
            }
            dialog.dismiss();
            loadHistory();
        });
    }

    /** 加载本地 AI 会话，更新历史列表及空状态。 */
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
