package com.example.examapp.activity;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.example.examapp.R;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.model.Question;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.content.ContentValues;
import android.content.Intent;
import java.util.ArrayList;
import java.util.List;

public class QuestionDetailActivity extends AppCompatActivity {

    private TextView questionText, typeText, answerText, explanationText, knowledgePointText;
    private LinearLayout optionsContainer;
    private Button editButton, deleteButton, backButton;

    private DatabaseHelper dbHelper;
    private long questionId;
    private long tagId;
    private Question question;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_question_detail);

        questionId = getIntent().getLongExtra("question_id", -1);
        tagId = getIntent().getLongExtra("tag_id", -1);

        initViews();
        initData();
        loadQuestionDetail();
        setupListeners();
    }

    private void initViews() {
        questionText = findViewById(R.id.question_text);
        typeText = findViewById(R.id.type_text);
        answerText = findViewById(R.id.answer_text);
        explanationText = findViewById(R.id.explanation_text);
        knowledgePointText = findViewById(R.id.knowledge_point_text);
        optionsContainer = findViewById(R.id.options_container);
        editButton = findViewById(R.id.edit_button);
        deleteButton = findViewById(R.id.delete_button);
        backButton = findViewById(R.id.back_button);
    }

    private void initData() {
        dbHelper = new DatabaseHelper(this);
        question = new Question();
    }

    private void loadQuestionDetail() {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        Cursor cursor = db.query(DatabaseHelper.TABLE_QUESTIONS,
                new String[]{"question_text", "question_type", "options", "answer", "explanation", "knowledge_point"},
                "_id=?", new String[]{String.valueOf(questionId)}, null, null, null);

        if (cursor.moveToFirst()) {
            question.setQuestionText(cursor.getString(0));
            question.setQuestionType(cursor.getInt(1));
            question.setAnswer(cursor.getString(3));
            question.setExplanation(cursor.getString(4));
            question.setKnowledgePoint(cursor.getString(5));

            displayQuestionDetail();

            // 解析并显示选项
            String optionsStr = cursor.getString(2);
            if (optionsStr != null && !optionsStr.isEmpty()) {
                optionsStr = optionsStr.replace("[", "").replace("]", "").replace("\"", "");
                String[] opts = optionsStr.split(",");
                for (int i = 0; i < opts.length; i++) {
                    TextView optionView = new TextView(this);
                    optionView.setText((char)('A' + i) + ". " + opts[i].trim());
                    optionView.setPadding(16, 12, 16, 12);
                    optionView.setTextSize(14);
                    optionsContainer.addView(optionView);
                }
            }
        }
        cursor.close();
        db.close();
    }

    private void displayQuestionDetail() {
        questionText.setText(question.getQuestionText());

        String typeString;
        switch (question.getQuestionType()) {
            case 0: typeString = "【单选题】"; break;
            case 1: typeString = "【多选题】"; break;
            case 2: typeString = "【判断题】"; break;
            case 3: typeString = "【填空题】"; break;
            case 4: typeString = "【问答题】"; break;
            default: typeString = "【未知题型】";
        }
        typeText.setText(typeString);

        answerText.setText("正确答案：" + question.getAnswer());

        if (question.getExplanation() != null && !question.getExplanation().isEmpty()) {
            explanationText.setText("解析：" + question.getExplanation());
        } else {
            explanationText.setText("暂无解析");
        }

        if (question.getKnowledgePoint() != null && !question.getKnowledgePoint().isEmpty()) {
            knowledgePointText.setText("知识点：" + question.getKnowledgePoint());
            knowledgePointText.setVisibility(View.VISIBLE);
        } else {
            knowledgePointText.setVisibility(View.GONE);
        }
    }

    private void setupListeners() {
        editButton.setOnClickListener(v -> {
            Intent intent = new Intent(QuestionDetailActivity.this, AddQuestionActivity.class);
            intent.putExtra(AddQuestionActivity.EXTRA_QUESTION_ID, questionId);
            intent.putExtra(AddQuestionActivity.EXTRA_TAG_ID, tagId);
            startActivityForResult(intent, 100);
        });
        deleteButton.setOnClickListener(v -> confirmDelete());
        backButton.setOnClickListener(v -> finish());
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 100 && resultCode == RESULT_OK) {
            // 重新加载题目详情
            loadQuestionDetail();
            Toast.makeText(this, "题目已更新", Toast.LENGTH_SHORT).show();
            // 设置结果码，通知上游页面刷新
            setResult(RESULT_OK);
        }
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this)
                .setTitle("确认删除")
                .setMessage("确定要删除这道题目吗？删除后不可恢复。")
                .setPositiveButton("确定", (dialog, which) -> deleteQuestion())
                .setNegativeButton("取消", null)
                .show();
    }

    private void deleteQuestion() {
        SQLiteDatabase db = dbHelper.getWritableDatabase();

        // 删除题目关联的标签关系
        db.delete(DatabaseHelper.TABLE_QUESTION_TAG, "question_id=?", new String[]{String.valueOf(questionId)});
        // 删除错题记录
        db.delete(DatabaseHelper.TABLE_MISTAKES, "question_id=?", new String[]{String.valueOf(questionId)});
        // 删除题目
        int deleted = db.delete(DatabaseHelper.TABLE_QUESTIONS, "_id=?", new String[]{String.valueOf(questionId)});
        db.close();

        if (deleted > 0) {
            Toast.makeText(this, "删除成功", Toast.LENGTH_SHORT).show();
            setResult(RESULT_OK);
            finish();
        } else {
            Toast.makeText(this, "删除失败", Toast.LENGTH_SHORT).show();
        }
    }
}