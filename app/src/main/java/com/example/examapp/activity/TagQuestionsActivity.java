package com.example.examapp.activity;

import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.examapp.R;
import com.example.examapp.adapter.QuestionAdapter;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.importer.QuestionBankUriWriter;
import com.example.examapp.model.Question;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.content.Intent;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TagQuestionsActivity extends AppCompatActivity {

    private TextView tagNameText, titleText;
    private RecyclerView questionRecyclerView;
    private EditText searchInput;
    private ImageView searchButton, backButton;
    private Button importButton, exportButton;
    private LinearLayout typeFilterContainer;

    private DatabaseHelper dbHelper;
    private List<Question> questionList;
    private QuestionAdapter questionAdapter;
    private long tagId;
    private String tagName;
    private int currentTypeFilter = -1; // -1:全部 0:单选 1:多选 2:判断
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();

    private final ActivityResultLauncher<Intent> importLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK) {
                    loadQuestions();
                    sendBroadcast(new Intent("TAG_DATA_CHANGED"));
                }
            });

    private final ActivityResultLauncher<String> exportDocumentLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("application/json"), uri -> {
                if (uri != null) {
                    performExport(uri);
                }
            });

    /** 按传入的标签初始化题目列表、题型筛选和导入导出操作。 */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tag_questions);

        tagId = getIntent().getLongExtra("tag_id", -1);
        tagName = getIntent().getStringExtra("tag_name");

        initViews();
        initData();
        loadQuestions();
    }

    /** 绑定当前标签的搜索、筛选、列表及工具栏控件。 */
    private void initViews() {
        tagNameText = findViewById(R.id.tag_name_text);
        titleText = findViewById(R.id.title_text);
        questionRecyclerView = findViewById(R.id.question_recycler_view);
        searchInput = findViewById(R.id.search_input);
        searchButton = findViewById(R.id.search_button);
        backButton = findViewById(R.id.back_button);
        importButton = findViewById(R.id.tag_import_button);
        exportButton = findViewById(R.id.tag_export_button);
        typeFilterContainer = findViewById(R.id.type_filter_container);

        tagNameText.setText(tagName);
        titleText.setText(tagName + " - 题目列表");

        backButton.setOnClickListener(v -> finish());
        searchButton.setOnClickListener(v -> searchQuestions());
        importButton.setOnClickListener(v -> openImportActivity());
        exportButton.setOnClickListener(v -> startExport());
    }

    /** 结束页面持有的后台任务，释放资源。 */
    @Override
    protected void onDestroy() {
        super.onDestroy();
        ioExecutor.shutdownNow();
        if (dbHelper != null) {
            dbHelper.close();
        }
    }

    /** 携带当前标签打开题库导入页。 */
    private void openImportActivity() {
        Intent intent = new Intent(this, ImportQuestionsActivity.class);
        if (!"全部".equals(tagName) && tagId > 0) {
            intent.putExtra(ImportQuestionsActivity.EXTRA_TAG_ID, tagId);
            intent.putExtra(ImportQuestionsActivity.EXTRA_TAG_NAME, tagName);
        }
        importLauncher.launch(intent);
    }

    /** 根据当前标签启动 JSON 文件保存选择。 */
    private void startExport() {
        String fileBase = "全部".equals(tagName) || tagName == null
                ? "all"
                : tagName.replaceAll("[\\\\/:*?\"<>|\\s]+", "_");
        exportDocumentLauncher.launch("exam_bank_" + fileBase + ".json");
    }

    /** 读取该标签的题目并在后台输出为可重新导入的 JSON。 */
    private void performExport(Uri uri) {
        final long exportTagId = "全部".equals(tagName) ? -1 : tagId;
        final String exportTagName = tagName;
        ioExecutor.execute(() -> {
            try {
                int count = QuestionBankUriWriter.exportToUri(
                        getApplicationContext(), dbHelper, exportTagId, exportTagName, uri);
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, "已导出 " + count + " 道题目", Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, "导出失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
            }
        });
    }

    /** 初始化题目数据、列表适配器及点击后的详情跳转。 */
    private void initData() {
        dbHelper = new DatabaseHelper(this);
        questionList = new ArrayList<>();
        questionAdapter = new QuestionAdapter(this, questionList, question -> {
            Intent intent = new Intent(this, QuestionDetailActivity.class);
            intent.putExtra("question_id", question.getId());
            intent.putExtra("tag_id", tagId);
            startActivityForResult(intent, 100);
        });

        questionRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        questionRecyclerView.setAdapter(questionAdapter);

        // 添加题型筛选按钮
        addTypeFilterButtons();
    }

    /** 创建题型筛选按钮，并绑定点击后的列表刷新。 */
    private void addTypeFilterButtons() {
        String[] types = {"全部", "单选题", "多选题", "判断题", "填空题", "问答题"};
        int[] typeValues = {-1, 0, 1, 2, 3, 4};

        float density = getResources().getDisplayMetrics().density;
        int padH = (int) (14 * density);
        int padV = (int) (6 * density);
        int marginEnd = (int) (8 * density);

        for (int i = 0; i < types.length; i++) {
            Button typeButton = new Button(this);
            ViewCompat.setBackgroundTintList(typeButton, null);
            typeButton.setText(types[i]);
            typeButton.setTag(typeValues[i]);
            typeButton.setAllCaps(false);
            typeButton.setMinHeight(0);
            typeButton.setMinimumHeight((int) (34 * density));
            typeButton.setMinWidth(0);
            typeButton.setMinimumWidth(0);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            params.setMarginEnd(marginEnd);
            typeButton.setLayoutParams(params);
            typeButton.setPadding(padH, padV, padH, padV);
            typeButton.setTextSize(13);

            final int typeValue = typeValues[i];
            typeButton.setOnClickListener(v -> {
                currentTypeFilter = typeValue;
                loadQuestions();
                updateTypeButtonStyle(typeButton, typeValue);
            });

            typeFilterContainer.addView(typeButton);
        }
        if (typeFilterContainer.getChildCount() > 0) {
            updateTypeButtonStyle((Button) typeFilterContainer.getChildAt(0), currentTypeFilter);
        }
    }

    /** 更新启用和未启用题型按钮的显示样式。 */
    private void updateTypeButtonStyle(Button selectedButton, int typeValue) {
        int selectedTextColor = ContextCompat.getColor(this, R.color.paper_on_primary);
        int normalTextColor = ContextCompat.getColor(this, R.color.paper_text_primary);
        for (int i = 0; i < typeFilterContainer.getChildCount(); i++) {
            Button btn = (Button) typeFilterContainer.getChildAt(i);
            ViewCompat.setBackgroundTintList(btn, null);
            if ((int) btn.getTag() == typeValue && typeValue == currentTypeFilter) {
                btn.setBackgroundResource(R.drawable.tag_selected_bg);
                btn.setTextColor(selectedTextColor);
            } else {
                btn.setBackgroundResource(R.drawable.tag_normal_bg);
                btn.setTextColor(normalTextColor);
            }
        }
    }

    /** 读取当前标签下的匹配题目并刷新列表状态。 */
    private void loadQuestions() {
        SQLiteDatabase db = dbHelper.getReadableDatabase();

        String query;
        String[] args;

        if ("全部".equals(tagName)) {
            // "全部"标签：查询所有题目
            query = "SELECT q._id, q.question_text, q.question_type, q.options, q.answer, " +
                    "q.explanation, q.knowledge_point, q.image_path " +
                    "FROM " + DatabaseHelper.TABLE_QUESTIONS + " q ";

            if (currentTypeFilter != -1) {
                query += "WHERE q.question_type = ?";
                args = new String[]{String.valueOf(currentTypeFilter)};
            } else {
                args = null;
            }
        } else {
            // 其他标签：通过关联表查询
            query = "SELECT q._id, q.question_text, q.question_type, q.options, q.answer, " +
                    "q.explanation, q.knowledge_point, q.image_path " +
                    "FROM " + DatabaseHelper.TABLE_QUESTIONS + " q " +
                    "INNER JOIN " + DatabaseHelper.TABLE_QUESTION_TAG + " qt " +
                    "ON q._id = qt.question_id " +
                    "WHERE qt.tag_id = ?";

            if (currentTypeFilter != -1) {
                query += " AND q.question_type = ?";
                args = new String[]{String.valueOf(tagId), String.valueOf(currentTypeFilter)};
            } else {
                args = new String[]{String.valueOf(tagId)};
            }
        }

        query += " ORDER BY q._id DESC";

        Cursor cursor = db.rawQuery(query, args);
        questionList.clear();

        while (cursor.moveToNext()) {
            Question q = new Question();
            q.setId(cursor.getLong(0));
            q.setQuestionText(cursor.getString(1));
            q.setQuestionType(cursor.getInt(2));
            q.setAnswer(cursor.getString(4));
            q.setExplanation(cursor.getString(5));
            q.setKnowledgePoint(cursor.getString(6));
            q.setOptions(DatabaseHelper.parseOptions(cursor.getString(3)));

            questionList.add(q);
        }
        cursor.close();

        questionAdapter.notifyDataSetChanged();

        if (questionList.isEmpty()) {
            Toast.makeText(this, "该分类下暂无题目", Toast.LENGTH_SHORT).show();
        }
    }

    /** 按搜索词与已选题型更新当前标签中的题目结果。 */
    private void searchQuestions() {
        String keyword = searchInput.getText().toString().trim();
        if (keyword.isEmpty()) {
            loadQuestions();
            return;
        }

        SQLiteDatabase db = dbHelper.getReadableDatabase();
        String query;
        String[] args;

        if ("全部".equals(tagName)) {
            // "全部"标签：搜索所有题目
            query = "SELECT q._id, q.question_text, q.question_type, q.options, q.answer, " +
                    "q.explanation, q.knowledge_point, q.image_path " +
                    "FROM " + DatabaseHelper.TABLE_QUESTIONS + " q " +
                    "WHERE q.question_text LIKE ?";
            args = new String[]{"%" + keyword + "%"};
        } else {
            // 其他标签：搜索指定标签下的题目
            query = "SELECT q._id, q.question_text, q.question_type, q.options, q.answer, " +
                    "q.explanation, q.knowledge_point, q.image_path " +
                    "FROM " + DatabaseHelper.TABLE_QUESTIONS + " q " +
                    "INNER JOIN " + DatabaseHelper.TABLE_QUESTION_TAG + " qt " +
                    "ON q._id = qt.question_id " +
                    "WHERE qt.tag_id = ? AND q.question_text LIKE ?";
            args = new String[]{String.valueOf(tagId), "%" + keyword + "%"};
        }

        Cursor cursor = db.rawQuery(query, args);
        questionList.clear();

        while (cursor.moveToNext()) {
            Question q = new Question();
            q.setId(cursor.getLong(0));
            q.setQuestionText(cursor.getString(1));
            q.setQuestionType(cursor.getInt(2));
            q.setOptions(DatabaseHelper.parseOptions(cursor.getString(3)));
            q.setAnswer(cursor.getString(4));
            q.setExplanation(cursor.getString(5));
            q.setKnowledgePoint(cursor.getString(6));
            questionList.add(q);
        }
        cursor.close();

        questionAdapter.notifyDataSetChanged();

        if (questionList.isEmpty()) {
            Toast.makeText(this, "未找到相关题目", Toast.LENGTH_SHORT).show();
        }
    }

    /** 在详情或导入完成后重新读取列表，反映本地题库变动。 */
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 100 && resultCode == RESULT_OK) {
            loadQuestions(); // 刷新题目列表
        }
    }
}