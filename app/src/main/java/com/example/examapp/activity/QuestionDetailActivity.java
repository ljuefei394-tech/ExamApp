package com.example.examapp.activity;

import android.os.Bundle;
import android.widget.Button;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.example.examapp.R;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.model.Question;
import android.database.sqlite.SQLiteDatabase;
import android.content.Intent;

public class QuestionDetailActivity extends AppCompatActivity {

    private Button editButton, deleteButton, backButton;

    private DatabaseHelper dbHelper;
    private long questionId;
    private long tagId;

    /** 加载题目详情，绑定编辑、删除和关闭操作。 */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_question_detail);

        questionId = getIntent().getLongExtra("question_id", -1);
        tagId = getIntent().getLongExtra("tag_id", -1);

        initViews();
        dbHelper = new DatabaseHelper(this);
        loadQuestionDetail();
        setupListeners();
    }

    /** 绑定详情页的编辑、删除及返回按钮。 */
    private void initViews() {
        editButton = findViewById(R.id.edit_button);
        deleteButton = findViewById(R.id.delete_button);
        backButton = findViewById(R.id.back_button);
    }

    /** 按传入 ID 加载题目模型，并复用详情视图绑定方法。 */
    private void loadQuestionDetail() {
        Question question = dbHelper.getQuestionById(questionId);
        if (question != null) {
            QuestionDetailViews.bind(findViewById(android.R.id.content), question);
        }
    }

    /** 将题目和标签 ID 传给编辑页，或发起删除确认。 */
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

    /** 编辑成功后重新读取本题，并向上游报告内容已更新。 */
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

    /** 在删除题目和关联记录前显示用户确认。 */
    private void confirmDelete() {
        new AlertDialog.Builder(this)
                .setTitle("确认删除")
                .setMessage("确定要删除这道题目吗？删除后不可恢复。")
                .setPositiveButton("确定", (dialog, which) -> deleteQuestion())
                .setNegativeButton("取消", null)
                .show();
    }

    /** 显式删除题目对应的标签关系、错题记录和题目本身。 */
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