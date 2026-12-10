package com.example.examapp.activity;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.example.examapp.R;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.model.Question;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.content.ContentValues;
import java.util.ArrayList;
import java.util.List;

public class MistakeDetailActivity extends AppCompatActivity {

    private TextView questionText, typeText, answerText, explanationText, mistakeCountText;
    private TextView optionsText, knowledgePointText;
    private Button deleteButton, backButton, aiHelpButton;

    private DatabaseHelper dbHelper;
    private long mistakeId;
    private long questionId;
    private Question question;
    private int mistakeCount;

    /** 读取错题记录和题目 ID，初始化详情并绑定操作。 */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_mistake_detail);

        mistakeId = getIntent().getLongExtra("mistake_id", -1);
        questionId = getIntent().getLongExtra("question_id", -1);

        initViews();
        initData();
        loadMistakeDetail();
    }

    /** 绑定题目详情、错题次数、AI 答疑和移除操作控件。 */
    private void initViews() {
        questionText = findViewById(R.id.question_text);
        typeText = findViewById(R.id.type_text);
        answerText = findViewById(R.id.answer_text);
        explanationText = findViewById(R.id.explanation_text);
        mistakeCountText = findViewById(R.id.mistake_count_text);
        optionsText = findViewById(R.id.options_text);
        knowledgePointText = findViewById(R.id.knowledge_point_text);
        deleteButton = findViewById(R.id.delete_button);
        backButton = findViewById(R.id.back_button);
        aiHelpButton = findViewById(R.id.ai_help_button);
        aiHelpButton.setEnabled(false);

        deleteButton.setOnClickListener(v -> deleteMistake());
        backButton.setOnClickListener(v -> finish());
        aiHelpButton.setOnClickListener(v -> {
            Intent intent = new Intent(this, AiChatActivity.class);
            intent.putExtra(AiChatActivity.EXTRA_DRAFT_QUESTION_ID, questionId);
            startActivity(intent);
        });
    }

    /** 创建本地数据库帮助对象和用于展示的题目对象。 */
    private void initData() {
        dbHelper = new DatabaseHelper(this);
        question = new Question();
    }

    /** 读取错题发生次数及关联题目信息，再渲染详情。 */
    private void loadMistakeDetail() {
        SQLiteDatabase db = dbHelper.getReadableDatabase();

        // 查询错题记录
        Cursor mistakeCursor = db.query(DatabaseHelper.TABLE_MISTAKES,
                new String[]{"mistake_count"},
                "_id=?", new String[]{String.valueOf(mistakeId)}, null, null, null);
        if (mistakeCursor.moveToFirst()) {
            mistakeCount = mistakeCursor.getInt(0);
            mistakeCountText.setText("做错次数：" + mistakeCount);
        }
        mistakeCursor.close();

        // 查询题目详情
        Cursor questionCursor = db.query(DatabaseHelper.TABLE_QUESTIONS,
                new String[]{"question_text", "question_type", "options", "answer", "explanation", "knowledge_point"},
                "_id=?", new String[]{String.valueOf(questionId)}, null, null, null);

        if (questionCursor.moveToFirst()) {
            aiHelpButton.setEnabled(true);
            question.setQuestionText(questionCursor.getString(0));
            question.setQuestionType(questionCursor.getInt(1));
            question.setAnswer(questionCursor.getString(3));
            question.setExplanation(questionCursor.getString(4));
            question.setKnowledgePoint(questionCursor.getString(5));

            // 解析选项
            String optionsStr = questionCursor.getString(2);
            if (optionsStr != null && !optionsStr.isEmpty()) {
                optionsStr = optionsStr.replace("[", "").replace("]", "").replace("\"", "");
                String[] opts = optionsStr.split(",");
                StringBuilder optionsBuilder = new StringBuilder();
                if (question.getQuestionType()==0||question.getQuestionType()==1||question.getQuestionType()==2) {
                    for (int i = 0; i < opts.length; i++) {
                        optionsBuilder.append((char) ('A' + i)).append(". ").append(opts[i].trim()).append("\n");
                    }
                    optionsText.setText(optionsBuilder.toString());
                } else if (question.getQuestionType()==3||question.getQuestionType()==4) {
                    optionsText.setText(optionsBuilder.toString());
                }
            } else {
                optionsText.setText("无选项");
            }

            displayQuestionDetail();
        }
        questionCursor.close();
        db.close();
    }

    /** 显示题型、题干、标准答案和解析等字段。 */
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

    /** 仅删除本条错题记录，成功后返回并通知列表更新。 */
    private void deleteMistake() {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        int deleted = db.delete(DatabaseHelper.TABLE_MISTAKES, "_id=?", new String[]{String.valueOf(mistakeId)});
        db.close();

        if (deleted > 0) {
            Toast.makeText(this, "已从错题集中移除", Toast.LENGTH_SHORT).show();
            finish();
        } else {
            Toast.makeText(this, "删除失败", Toast.LENGTH_SHORT).show();
        }
    }
}
