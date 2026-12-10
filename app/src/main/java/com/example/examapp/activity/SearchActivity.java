package com.example.examapp.activity;

import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.examapp.R;
import com.example.examapp.adapter.QuestionAdapter;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.model.Question;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.content.Intent;
import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

public class SearchActivity extends AppCompatActivity {

    private EditText searchInput;
    private Button searchButton;
    private ImageView backButton;
    private RecyclerView resultRecyclerView;
    private TextView resultCountText;

    private DatabaseHelper dbHelper;
    private List<Question> searchResults;
    private QuestionAdapter adapter;
    private String mode; // "global" 或 "tag"
    private long tagId;

    /** 创建题库搜索页，初始化输入模式、结果列表和搜索操作。 */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_search);

        mode = getIntent().getStringExtra("mode");
        tagId = getIntent().getLongExtra("tag_id", -1);

        initViews();
        initData();
        setupListeners();
    }

    /** 绑定搜索输入、查询模式切换及结果控件。 */
    private void initViews() {
        searchInput = findViewById(R.id.search_input);
        searchButton = findViewById(R.id.search_button);
        backButton = findViewById(R.id.back_button);
        resultRecyclerView = findViewById(R.id.result_recycler_view);
        resultCountText = findViewById(R.id.result_count_text);

        backButton.setOnClickListener(v -> finish());
    }

    /** 初始化题库查询和列表点击后打开题目详情的行为。 */
    private void initData() {
        dbHelper = new DatabaseHelper(this);
        searchResults = new ArrayList<>();
        adapter = new QuestionAdapter(this, searchResults, question -> {
            Intent intent = new Intent(this, QuestionDetailActivity.class);
            intent.putExtra("question_id", question.getId());
            startActivity(intent);
        });

        resultRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        resultRecyclerView.setAdapter(adapter);
    }

    /** 绑定返回、搜索按钮及输入法提交搜索动作。 */
    private void setupListeners() {
        searchButton.setOnClickListener(v -> performSearch());

        // 支持回车搜索
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            performSearch();
            return true;
        });
    }

    /** 按当前模式执行本地题库查询并显示匹配的题目。 */
    private void performSearch() {
        String keyword = searchInput.getText().toString().trim();
        if (keyword.isEmpty()) {
            Toast.makeText(this, "请输入搜索关键词", Toast.LENGTH_SHORT).show();
            return;
        }

        SQLiteDatabase db = dbHelper.getReadableDatabase();
        Set<Long> questionIds = new HashSet<>();

        // 1. 搜索题目内容
        String questionQuery;
        String[] questionArgs;
        
        if ("global".equals(mode)) {
            questionQuery = "SELECT _id FROM " + DatabaseHelper.TABLE_QUESTIONS +
                    " WHERE question_text LIKE ? OR answer LIKE ? OR explanation LIKE ? OR knowledge_point LIKE ?";
            questionArgs = new String[]{"%" + keyword + "%", "%" + keyword + "%", "%" + keyword + "%", "%" + keyword + "%"};
        } else {
            questionQuery = "SELECT q._id FROM " + DatabaseHelper.TABLE_QUESTIONS + " q " +
                    "INNER JOIN " + DatabaseHelper.TABLE_QUESTION_TAG + " qt ON q._id = qt.question_id " +
                    "WHERE qt.tag_id = ? AND (q.question_text LIKE ? OR q.answer LIKE ? OR q.explanation LIKE ? OR q.knowledge_point LIKE ?)";
            questionArgs = new String[]{String.valueOf(tagId), "%" + keyword + "%", "%" + keyword + "%", "%" + keyword + "%", "%" + keyword + "%"};
        }

        Cursor cursor = db.rawQuery(questionQuery, questionArgs);
        while (cursor.moveToNext()) {
            questionIds.add(cursor.getLong(0));
        }
        cursor.close();

        // 2. 搜索标签名称
        String tagQuery = "SELECT t._id FROM " + DatabaseHelper.TABLE_TAGS + " t " +
                "WHERE t.tag_name LIKE ?";
        Cursor tagCursor = db.rawQuery(tagQuery, new String[]{"%" + keyword + "%"});
        
        List<Long> matchedTagIds = new ArrayList<>();
        while (tagCursor.moveToNext()) {
            long matchedTagId = tagCursor.getLong(0);
            matchedTagIds.add(matchedTagId);
            
            // 获取该标签下的所有题目ID
            String tagQuestionsQuery = "SELECT qt.question_id FROM " + DatabaseHelper.TABLE_QUESTION_TAG + " qt " +
                    "WHERE qt.tag_id = ?";
            Cursor tqCursor = db.rawQuery(tagQuestionsQuery, new String[]{String.valueOf(matchedTagId)});
            while (tqCursor.moveToNext()) {
                questionIds.add(tqCursor.getLong(0));
            }
            tqCursor.close();
        }
        tagCursor.close();

        // 3. 根据收集到的题目ID查询完整的题目信息
        searchResults.clear();
        if (!questionIds.isEmpty()) {
            StringBuilder idList = new StringBuilder();
            for (Long id : questionIds) {
                if (idList.length() > 0) {
                    idList.append(",");
                }
                idList.append(id);
            }

            String finalQuery = "SELECT _id, question_text, question_type, options, answer, explanation, knowledge_point " +
                    "FROM " + DatabaseHelper.TABLE_QUESTIONS +
                    " WHERE _id IN (" + idList.toString() + ")" +
                    " ORDER BY _id DESC";

            Cursor resultCursor = db.rawQuery(finalQuery, null);
            while (resultCursor.moveToNext()) {
                Question q = new Question();
                q.setId(resultCursor.getLong(0));
                q.setQuestionText(resultCursor.getString(1));
                q.setQuestionType(resultCursor.getInt(2));
                q.setAnswer(resultCursor.getString(4));
                q.setExplanation(resultCursor.getString(5));
                q.setKnowledgePoint(resultCursor.getString(6));
                
                // 解析选项
                String optionsStr = resultCursor.getString(3);
                if (optionsStr != null && !optionsStr.isEmpty()) {
                    optionsStr = optionsStr.replace("[", "").replace("]", "").replace("\"", "");
                    String[] opts = optionsStr.split(",");
                    List<String> options = new ArrayList<>();
                    for (String opt : opts) {
                        options.add(opt.trim());
                    }
                    q.setOptions(options);
                }
                
                searchResults.add(q);
            }
            resultCursor.close();
        }

        db.close();

        adapter.notifyDataSetChanged();
        resultCountText.setText("找到 " + searchResults.size() + " 条结果");

        if (searchResults.isEmpty()) {
            Toast.makeText(this, "未找到相关题目或标签", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "搜索完成", Toast.LENGTH_SHORT).show();
        }
    }
}