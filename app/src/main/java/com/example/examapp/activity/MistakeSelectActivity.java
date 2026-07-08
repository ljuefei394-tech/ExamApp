package com.example.examapp.activity;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.examapp.R;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.model.MistakeRecord;
import com.example.examapp.model.Question;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.content.ContentValues;
import android.content.Intent;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;

public class MistakeSelectActivity extends AppCompatActivity {

    private RecyclerView mistakeRecyclerView;
    private Button selectAllButton, clearButton, confirmButton;
    private TextView titleText;
    private ImageView backButton;

    private DatabaseHelper dbHelper;
    private List<MistakeRecord> mistakeList;
    private Map<Long, Boolean> selectedMap;
    private String mode; // "practice" 或 "delete"
    private List<String> tagNames;
    private LinearLayout mistakesContainer; // 保存容器的引用

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_mistake_select);

        mode = getIntent().getStringExtra("mode");
        tagNames = getIntent().getStringArrayListExtra("tag_names");

        initViews();
        initData();
        loadMistakes();
        setupListeners();
    }

    private void initViews() {
        mistakeRecyclerView = findViewById(R.id.mistake_recycler_view);
        selectAllButton = findViewById(R.id.select_all_button);
        clearButton = findViewById(R.id.clear_button);
        confirmButton = findViewById(R.id.confirm_button);
        titleText = findViewById(R.id.title_text);
        backButton = findViewById(R.id.back_button);

        if ("practice".equals(mode)) {
            titleText.setText("选择要练习的错题");
            confirmButton.setText("开始重做");
            selectAllButton.setText("全选");
            clearButton.setText("取消全选");
        } else {
            titleText.setText("选择要删除的错题");
            confirmButton.setText("确认删除");
            selectAllButton.setText("全选");
            clearButton.setText("取消全选");
        }
        
        // 设置返回按钮点击事件
        backButton.setOnClickListener(v -> finish());
    }

    private void initData() {
        dbHelper = new DatabaseHelper(this);
        mistakeList = new ArrayList<>();
        selectedMap = new HashMap<>();
    }

    private void loadMistakes() {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        StringBuilder query = new StringBuilder();
        query.append("SELECT m._id, m.question_id, m.mistake_count, m.last_mistake_time, ")
                .append("q.question_text, q.question_type, q.options, q.answer, q.explanation, ")
                .append("q.knowledge_point, q.image_path ")
                .append("FROM ").append(DatabaseHelper.TABLE_MISTAKES).append(" m ")
                .append("INNER JOIN ").append(DatabaseHelper.TABLE_QUESTIONS).append(" q ")
                .append("ON m.question_id = q._id ");

        if (tagNames != null && !tagNames.isEmpty()) {
            query.append("INNER JOIN ").append(DatabaseHelper.TABLE_QUESTION_TAG).append(" qt ")
                    .append("ON q._id = qt.question_id ")
                    .append("INNER JOIN ").append(DatabaseHelper.TABLE_TAGS).append(" t ")
                    .append("ON qt.tag_id = t._id ")
                    .append("WHERE t.tag_name IN (");
            for (int i = 0; i < tagNames.size(); i++) {
                if (i > 0) query.append(",");
                query.append("?");
            }
            query.append(")");
        }
        query.append(" ORDER BY m.last_mistake_time DESC");

        String[] args = tagNames != null ? tagNames.toArray(new String[0]) : null;
        Cursor cursor = db.rawQuery(query.toString(), args);

        mistakeList.clear();
        while (cursor.moveToNext()) {
            MistakeRecord record = new MistakeRecord();
            record.setId(cursor.getLong(0));
            record.setQuestionId(cursor.getLong(1));
            record.setMistakeCount(cursor.getInt(2));
            record.setLastMistakeTime(cursor.getLong(3));

            Question question = new Question();
            question.setId(cursor.getLong(1));
            question.setQuestionText(cursor.getString(4));
            question.setQuestionType(cursor.getInt(5));
            question.setAnswer(cursor.getString(7));
            question.setExplanation(cursor.getString(8));

            // 解析选项
            String optionsStr = cursor.getString(6);
            if (optionsStr != null && !optionsStr.isEmpty()) {
                optionsStr = optionsStr.replace("[", "").replace("]", "").replace("\"", "");
                String[] opts = optionsStr.split(",");
                List<String> options = new ArrayList<>();
                for (String opt : opts) {
                    options.add(opt.trim());
                }
                question.setOptions(options);
            }

            record.setQuestion(question);
            mistakeList.add(record);
            selectedMap.put(record.getId(), false);
        }
        cursor.close();
        db.close();

        // 使用自定义适配器显示带CheckBox的错题列表
        displayMistakeList();
    }

    private void displayMistakeList() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(16, 16, 16, 16);
        container.setId(View.generateViewId());
        
        // 保存容器引用
        mistakesContainer = container;

        for (MistakeRecord record : mistakeList) {
            LinearLayout itemLayout = new LinearLayout(this);
            itemLayout.setOrientation(LinearLayout.HORIZONTAL);
            itemLayout.setPadding(16, 24, 16, 24);
            itemLayout.setBackgroundResource(android.R.drawable.list_selector_background);

            CheckBox checkBox = new CheckBox(this);
            checkBox.setTag(record.getId());
            checkBox.setChecked(selectedMap.get(record.getId()));
            checkBox.setOnCheckedChangeListener((buttonView, isChecked) ->
                    selectedMap.put(record.getId(), isChecked));

            LinearLayout textLayout = new LinearLayout(this);
            textLayout.setOrientation(LinearLayout.VERTICAL);
            textLayout.setLayoutParams(new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

            TextView questionText = new TextView(this);
            questionText.setText(record.getQuestion().getQuestionText());
            questionText.setTextSize(14);
            questionText.setMaxLines(2);

            TextView infoText = new TextView(this);
            String typeStr = getQuestionTypeString(record.getQuestion().getQuestionType());
            infoText.setText(typeStr + " | 做错" + record.getMistakeCount() + "次");
            infoText.setTextSize(12);
            infoText.setTextColor(ContextCompat.getColor(this, android.R.color.darker_gray));

            textLayout.addView(questionText);
            textLayout.addView(infoText);

            itemLayout.addView(checkBox);
            itemLayout.addView(textLayout);
            container.addView(itemLayout);

            // 添加分割线
            View divider = new View(this);
            divider.setBackgroundColor(ContextCompat.getColor(this, android.R.color.darker_gray));
            divider.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 1));
            container.addView(divider);
        }

        ScrollView scrollView = new ScrollView(this);
        scrollView.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1));
        scrollView.setFillViewport(true);
        scrollView.addView(container);

        // 替换RecyclerView为ScrollView
        mistakeRecyclerView.setVisibility(View.GONE);
        LinearLayout parent = (LinearLayout) mistakeRecyclerView.getParent();
        int index = parent.indexOfChild(mistakeRecyclerView);
        parent.removeView(mistakeRecyclerView);
        parent.addView(scrollView, index);

        if (mistakeList.isEmpty()) {
            TextView emptyText = new TextView(this);
            emptyText.setText("暂无错题");
            emptyText.setTextSize(16);
            emptyText.setGravity(android.view.Gravity.CENTER);
            emptyText.setPadding(32, 100, 32, 100);
            parent.addView(emptyText);
        }
    }
    
    private String getQuestionTypeString(int questionType) {
        switch (questionType) {
            case 0: return "单选";
            case 1: return "多选";
            case 2: return "判断";
            case 3: return "填空";
            case 4: return "问答";
            default: return "未知";
        }
    }

    private void setupListeners() {
        selectAllButton.setOnClickListener(v -> {
            Log.d("MistakeSelectActivity", "点击全选按钮");
            for (MistakeRecord record : mistakeList) {
                selectedMap.put(record.getId(), true);
            }
            updateCheckBoxes(true);
            Log.d("MistakeSelectActivity", "全选完成，共" + mistakeList.size() + "项");
        });

        clearButton.setOnClickListener(v -> {
            Log.d("MistakeSelectActivity", "点击取消全选按钮");
            for (MistakeRecord record : mistakeList) {
                selectedMap.put(record.getId(), false);
            }
            updateCheckBoxes(false);
            Log.d("MistakeSelectActivity", "取消全选完成");
        });

        confirmButton.setOnClickListener(v -> {
            List<Long> selectedIds = new ArrayList<>();
            for (Map.Entry<Long, Boolean> entry : selectedMap.entrySet()) {
                if (entry.getValue()) {
                    selectedIds.add(entry.getKey());
                }
            }

            if (selectedIds.isEmpty()) {
                Toast.makeText(this, "请至少选择一项", Toast.LENGTH_SHORT).show();
                return;
            }

            if ("practice".equals(mode)) {
                practiceSelectedMistakes(selectedIds);
            } else {
                deleteSelectedMistakes(selectedIds);
            }
        });
    }

    private void updateCheckBoxes(boolean checked) {
        Log.d("MistakeSelectActivity", "updateCheckBoxes called, checked=" + checked);
        Log.d("MistakeSelectActivity", "mistakesContainer=" + (mistakesContainer != null ? "not null" : "null"));
        
        if (mistakesContainer == null) {
            Log.e("MistakeSelectActivity", "mistakesContainer is null!");
            return;
        }
        
        int childCount = mistakesContainer.getChildCount();
        Log.d("MistakeSelectActivity", "容器子视图数量: " + childCount);
        
        int checkBoxCount = 0;
        for (int i = 0; i < childCount; i++) {
            View child = mistakesContainer.getChildAt(i);
            if (child instanceof LinearLayout) {
                LinearLayout item = (LinearLayout) child;
                for (int j = 0; j < item.getChildCount(); j++) {
                    View v = item.getChildAt(j);
                    if (v instanceof CheckBox) {
                        CheckBox cb = (CheckBox) v;
                        cb.setChecked(checked);
                        checkBoxCount++;
                        Log.d("MistakeSelectActivity", "更新CheckBox #" + checkBoxCount + ", ID=" + cb.getTag());
                        break;
                    }
                }
            }
        }
        
        Log.d("MistakeSelectActivity", "共更新了 " + checkBoxCount + " 个CheckBox");
    }

    private void practiceSelectedMistakes(List<Long> selectedIds) {
        List<Question> questionsToPractice = new ArrayList<>();
        for (MistakeRecord record : mistakeList) {
            if (selectedIds.contains(record.getId())) {
                questionsToPractice.add(record.getQuestion());
            }
        }

        if (questionsToPractice.isEmpty()) {
            Toast.makeText(this, "没有可练习的题目", Toast.LENGTH_SHORT).show();
            return;
        }

        StringBuilder questionIds = new StringBuilder();
        for (int i = 0; i < questionsToPractice.size(); i++) {
            if (i > 0) {
                questionIds.append(",");
            }
            questionIds.append(questionsToPractice.get(i).getId());
        }

        Intent intent = new Intent(this, PracticeActivity.class);
        intent.putExtra("question_count", questionsToPractice.size());
        intent.putExtra("question_type", -1);
        intent.putExtra("is_random", false);
        intent.putExtra("custom_question_ids", questionIds.toString());
        startActivity(intent);
        finish();
    }

    private void deleteSelectedMistakes(List<Long> selectedIds) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        int deleted = 0;
        for (Long id : selectedIds) {
            deleted += db.delete(DatabaseHelper.TABLE_MISTAKES, "_id=?", new String[]{String.valueOf(id)});
        }
        db.close();

        Toast.makeText(this, "已删除" + deleted + "条错题记录", Toast.LENGTH_SHORT).show();
        finish();
    }
}