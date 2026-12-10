package com.example.examapp.activity;

import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import com.example.examapp.R;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.model.Tag;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.content.ContentValues;
import java.util.ArrayList;
import java.util.List;

/** 新建和编辑题目共用的表单。根据题型切换输入区域，将题目字段和标签关系写入本地题库。 */
public class AddQuestionActivity extends AppCompatActivity {

    private static final String TAG = "AddQuestionActivity";
    public static final String EXTRA_QUESTION_ID = "question_id";
    public static final String EXTRA_TAG_ID = "tag_id";

    private EditText questionInput;
    private RadioGroup typeGroup;
    private LinearLayout optionsContainer;
    private EditText answerInput;
    private RadioGroup judgeAnswerGroup;
    private RadioButton judgeTrue;
    private RadioButton judgeFalse;
    private EditText fillAnswerInput;
    private EditText essayAnswerInput;
    private EditText explanationInput;
    private EditText knowledgeInput;
    private Spinner tagSpinner;
    private Button addOptionButton, saveButton, cancelButton;
    private Button addNewTagButton;
    private CardView optionsSection;
    private CardView fillSection;
    private CardView essaySection;
    private CardView normalAnswerSection;
    private CardView judgeSection;
    private TextView pageTitle;

    private DatabaseHelper dbHelper;
    private List<Tag> tagList;
    private List<String> optionList;
    private List<EditText> optionInputs;
    
    private long editQuestionId = -1;
    private long currentTagId = -1;
    private boolean isEditMode = false;

    /** 初始化录题表单，根据传入的题目 ID 进入新建或编辑模式。 */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Log.d(TAG, "=== Activity 开始创建 ===");
        
        // 检查是否为编辑模式
        editQuestionId = getIntent().getLongExtra(EXTRA_QUESTION_ID, -1);
        currentTagId = getIntent().getLongExtra(EXTRA_TAG_ID, -1);
        isEditMode = (editQuestionId != -1);
        
        if (isEditMode) {
            Log.d(TAG, "编辑模式，题目ID: " + editQuestionId);
        } else {
            Log.d(TAG, "添加模式");
        }
        
        try {
            setContentView(R.layout.activity_add_question);
            Log.d(TAG, "布局加载成功");

            initViews();
            Log.d(TAG, "视图初始化成功");
            
            // 设置页面标题
            if (pageTitle != null) {
                pageTitle.setText(isEditMode ? "编辑题目" : "添加题目");
            }
            
            initData();
            Log.d(TAG, "数据初始化成功");
            
            loadTags();
            Log.d(TAG, "标签加载成功");
            
            if (isEditMode) {
                loadQuestionForEdit();
            }
            
            setupListeners();
            Log.d(TAG, "监听器设置成功");
            
            // 如果不是编辑模式，才设置默认UI
            if (!isEditMode) {
                updateUIForQuestionType(0);
            }
            
            Log.d(TAG, "=== Activity 创建完成 ===");
        } catch (Exception e) {
            Log.e(TAG, "!!! Activity 创建失败 !!!", e);
            e.printStackTrace();
            Toast.makeText(this, "页面加载失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
        }
    }

    /** 绑定题型、答案、标签和保存等控件，准备填充表单。 */
    private void initViews() {
        Log.d(TAG, "initViews 开始");
        
        pageTitle = findViewById(R.id.page_title);
        
        questionInput = findViewById(R.id.question_input);
        
        typeGroup = findViewById(R.id.type_group);
        
        optionsContainer = findViewById(R.id.options_container);
        
        answerInput = findViewById(R.id.answer_input);
        
        judgeAnswerGroup = findViewById(R.id.judge_answer_group);
        judgeTrue = findViewById(R.id.judge_true);
        judgeFalse = findViewById(R.id.judge_false);
        
        fillAnswerInput = findViewById(R.id.fill_answer_input);
        
        essayAnswerInput = findViewById(R.id.essay_answer_input);
        
        explanationInput = findViewById(R.id.explanation_input);
        
        knowledgeInput = findViewById(R.id.knowledge_input);
        
        tagSpinner = findViewById(R.id.tag_spinner);
        
        addOptionButton = findViewById(R.id.add_option_button);
        
        addNewTagButton = findViewById(R.id.add_new_tag_button);
        
        saveButton = findViewById(R.id.save_button);
        
        cancelButton = findViewById(R.id.cancel_button);
        
        optionsSection = findViewById(R.id.options_section);
        
        fillSection = findViewById(R.id.fill_section);
        
        essaySection = findViewById(R.id.essay_section);
        
        normalAnswerSection = findViewById(R.id.normal_answer_section);
        
        judgeSection = findViewById(R.id.judge_section);
        
        if (optionsContainer == null) {
            throw new RuntimeException("options_container 视图未找到");
        }
        Log.d(TAG, "initViews 完成");
    }

    /** 加载标签并按模式填充默认表单或已有题目。 */
    private void initData() {
        Log.d(TAG, "initData 开始");
        dbHelper = new DatabaseHelper(this);
        tagList = new ArrayList<>();
        optionList = new ArrayList<>();
        optionInputs = new ArrayList<>();
        Log.d(TAG, "列表初始化完成");

        // 只有在非编辑模式下才添加默认选项输入框
        if (!isEditMode) {
            Log.d(TAG, "开始添加初始选项");
            try {
                addOptionInput();
                Log.d(TAG, "第一个选项添加成功");
                addOptionInput();
                Log.d(TAG, "第二个选项添加成功");
            } catch (Exception e) {
                Log.e(TAG, "添加选项失败", e);
                throw e;
            }
        }
        Log.d(TAG, "initData 完成，选项数量: " + optionInputs.size());
    }

    /** 读取可选标签，建立下拉选项与标签 ID 的对应关系。 */
    private void loadTags() {
        Log.d(TAG, "loadTags 开始");
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        Cursor cursor = db.query(DatabaseHelper.TABLE_TAGS,
                new String[]{"_id", "tag_name"},
                "tag_name != ?", new String[]{"全部"}, null, null, "create_time DESC");

        tagList.clear();
        List<String> tagNames = new ArrayList<>();
        tagNames.add("无标签");
        while (cursor.moveToNext()) {
            Tag tag = new Tag();
            tag.setId(cursor.getLong(0));
            tag.setTagName(cursor.getString(1));
            tagList.add(tag);
            tagNames.add(tag.getTagName());
        }
        cursor.close();
        db.close();
        Log.d(TAG, "标签数量: " + tagList.size());

        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, tagNames);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        tagSpinner.setAdapter(adapter);
        Log.d(TAG, "loadTags 完成");
    }
    
    /** 读取指定题目的字段和标签并回填；题目已不存在时提示并退出。 */
    private void loadQuestionForEdit() {
        Log.d(TAG, "加载题目进行编辑，ID: " + editQuestionId);
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        Cursor cursor = db.query(DatabaseHelper.TABLE_QUESTIONS,
                new String[]{"question_text", "question_type", "options", "answer", "explanation", "knowledge_point"},
                "_id=?", new String[]{String.valueOf(editQuestionId)}, null, null, null);

        if (cursor.moveToFirst()) {
            String questionText = cursor.getString(0);
            int questionType = cursor.getInt(1);
            String optionsStr = cursor.getString(2);
            String answer = cursor.getString(3);
            String explanation = cursor.getString(4);
            String knowledgePoint = cursor.getString(5);

            Log.d(TAG, "题目内容: " + questionText);
            Log.d(TAG, "题目类型: " + questionType);
            Log.d(TAG, "答案: " + answer);

            // 填充题目内容
            questionInput.setText(questionText);
            
            // 设置题型（先清除监听器避免触发UI更新）
            typeGroup.setOnCheckedChangeListener(null);
            typeGroup.clearCheck();
            switch (questionType) {
                case 0:
                    typeGroup.check(R.id.type_single);
                    break;
                case 1:
                    typeGroup.check(R.id.type_multi);
                    break;
                case 2:
                    typeGroup.check(R.id.type_judge);
                    break;
                case 3:
                    typeGroup.check(R.id.type_fill);
                    break;
                case 4:
                    typeGroup.check(R.id.type_essay);
                    break;
            }
            
            // 解析并填充选项
            if (optionsStr != null && !optionsStr.isEmpty() && (questionType == 0 || questionType == 1)) {
                List<String> opts = DatabaseHelper.parseOptions(optionsStr);

                // 清除默认的选项输入框
                optionsContainer.removeAllViews();
                optionInputs.clear();

                // 添加从数据库读取的选项
                for (String opt : opts) {
                    addOptionInputWithValue(opt);
                }
                Log.d(TAG, "加载了 " + opts.size() + " 个选项");
            }
            
            // 填充答案
            if (questionType == 2) {
                // 判断题
                if ("正确".equals(answer)) {
                    judgeAnswerGroup.check(R.id.judge_true);
                    Log.d(TAG, "判断题答案: 正确");
                } else if ("错误".equals(answer)) {
                    judgeAnswerGroup.check(R.id.judge_false);
                    Log.d(TAG, "判断题答案: 错误");
                }
            } else if (questionType == 3) {
                // 填空题
                fillAnswerInput.setText(answer);
                Log.d(TAG, "填空题答案: " + answer);
            } else if (questionType == 4) {
                // 问答题
                essayAnswerInput.setText(answer);
                Log.d(TAG, "问答题答案: " + answer);
            } else {
                // 单选、多选
                answerInput.setText(answer);
                Log.d(TAG, "选择题答案: " + answer);
            }
            
            // 填充解析和知识点
            if (explanation != null && !explanation.isEmpty()) {
                explanationInput.setText(explanation);
            }
            if (knowledgePoint != null && !knowledgePoint.isEmpty()) {
                knowledgeInput.setText(knowledgePoint);
            }
            
            // 先加载标签，再设置题目的标签
            loadQuestionTags();
            
            // 最后更新UI显示
            updateUIForQuestionType(questionType);
            
            // 恢复题型切换监听器
            setupTypeChangeListener();
            
            Log.d(TAG, "题目加载成功");
        } else {
            Toast.makeText(this, "题目不存在", Toast.LENGTH_SHORT).show();
            finish();
        }
        cursor.close();
        db.close();
    }
    
    /** 带着已有选项文字新增一行，用于回填选择题。 */
    private void addOptionInputWithValue(String value) {
        Log.d(TAG, "addOptionInputWithValue 被调用，值: " + value);
        appendStyledOptionRow(value);
    }

    /** 创建带输入框和删除按钮的选项行，并同步选项序号。 */
    private void appendStyledOptionRow(String initialValue) {
        float density = getResources().getDisplayMetrics().density;
        LinearLayout optionLayout = new LinearLayout(this);
        optionLayout.setOrientation(LinearLayout.HORIZONTAL);
        optionLayout.setGravity(Gravity.CENTER_VERTICAL);
        optionLayout.setPadding(0, (int) (6 * density), 0, (int) (6 * density));

        TextView prefix = new TextView(this);
        char prefixChar = (char) ('A' + optionInputs.size());
        prefix.setText(prefixChar + ".");
        prefix.setTextColor(ContextCompat.getColor(this, R.color.paper_text_primary));
        prefix.setTextSize(15);
        prefix.setPadding(0, 0, (int) (10 * density), 0);

        EditText optionInput = new EditText(this);
        if (initialValue != null) {
            optionInput.setText(initialValue);
        }
        optionInput.setHint("选项" + (optionInputs.size() + 1));
        optionInput.setTextSize(14);
        optionInput.setTextColor(ContextCompat.getColor(this, R.color.paper_text_primary));
        optionInput.setHintTextColor(ContextCompat.getColor(this, R.color.paper_text_muted));
        optionInput.setBackgroundResource(R.drawable.bg_paper_input);
        int padH = (int) (12 * density);
        int padV = (int) (10 * density);
        optionInput.setPadding(padH, padV, padH, padV);
        LinearLayout.LayoutParams inputParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        inputParams.setMarginEnd((int) (8 * density));
        optionInput.setLayoutParams(inputParams);

        Button removeButton = new Button(this);
        removeButton.setText("删除");
        removeButton.setTextSize(12);
        removeButton.setAllCaps(false);
        removeButton.setMinWidth(0);
        removeButton.setMinimumWidth(0);
        removeButton.setMinHeight(0);
        removeButton.setMinimumHeight((int) (38 * density));
        removeButton.setPadding((int) (12 * density), 0, (int) (12 * density), 0);
        ViewCompat.setBackgroundTintList(removeButton,
                ContextCompat.getColorStateList(this, R.color.paper_battle_soft));
        removeButton.setTextColor(ContextCompat.getColor(this, R.color.paper_battle));
        removeButton.setOnClickListener(v -> {
            if (optionsContainer != null && optionLayout.getParent() != null) {
                optionsContainer.removeView(optionLayout);
                optionInputs.remove(optionInput);
                updateOptionPrefixes();
            }
        });

        optionLayout.addView(prefix);
        optionLayout.addView(optionInput);
        optionLayout.addView(removeButton);

        if (optionsContainer != null) {
            optionsContainer.addView(optionLayout);
            optionInputs.add(optionInput);
            Log.d(TAG, "选项添加成功，新数量: " + optionInputs.size());
        } else {
            Log.e(TAG, "optionsContainer 为空，无法添加选项");
        }
    }
    
    /** 查询当前题目的标签关联，用于恢复编辑时的标签选择。 */
    private void loadQuestionTags() {
        Log.d(TAG, "加载题目关联的标签");
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        Cursor cursor = db.query(DatabaseHelper.TABLE_QUESTION_TAG,
                new String[]{"tag_id"},
                "question_id=?", new String[]{String.valueOf(editQuestionId)},
                null, null, null);
        
        if (cursor.moveToFirst()) {
            long tagId = cursor.getLong(0);
            // 在Spinner中选中对应的标签
            for (int i = 0; i < tagList.size(); i++) {
                if (tagList.get(i).getId() == tagId) {
                    tagSpinner.setSelection(i + 1); // +1 因为第一个是"无标签"
                    Log.d(TAG, "选中标签: " + tagList.get(i).getTagName());
                    break;
                }
            }
        } else if (currentTagId != -1) {
            // 如果没有关联标签，但有传入的tagId，则选中它
            for (int i = 0; i < tagList.size(); i++) {
                if (tagList.get(i).getId() == currentTagId) {
                    tagSpinner.setSelection(i + 1);
                    break;
                }
            }
        }
        
        cursor.close();
        db.close();
    }

    /** 在选择题表单末尾新增一个空选项。 */
    private void addOptionInput() {
        Log.d(TAG, "addOptionInput 被调用，当前选项数: " + optionInputs.size());
        appendStyledOptionRow(null);
    }

    /** 删除或增加选项后按当前顺序重新编号。 */
    private void updateOptionPrefixes() {
        for (int i = 0; i < optionsContainer.getChildCount(); i++) {
            LinearLayout layout = (LinearLayout) optionsContainer.getChildAt(i);
            TextView prefix = (TextView) layout.getChildAt(0);
            prefix.setText((char)('A' + i) + ".");
        }
    }

    /** 按选择、判断、填空或问答切换对应的答题控件。 */
    private void updateUIForQuestionType(int questionType) {
        Log.d(TAG, "updateUIForQuestionType: " + questionType);
        // 0:单选 1:多选 2:判断 3:填空 4:问答
        switch (questionType) {
            case 0: // 单选题
            case 1: // 多选题
                if (optionsSection != null) optionsSection.setVisibility(CardView.VISIBLE);
                if (fillSection != null) fillSection.setVisibility(CardView.GONE);
                if (essaySection != null) essaySection.setVisibility(CardView.GONE);
                if (normalAnswerSection != null) normalAnswerSection.setVisibility(CardView.VISIBLE);
                if (judgeSection != null) judgeSection.setVisibility(CardView.GONE);
                break;
            case 2: // 判断题
                if (optionsSection != null) optionsSection.setVisibility(CardView.GONE);
                if (fillSection != null) fillSection.setVisibility(CardView.GONE);
                if (essaySection != null) essaySection.setVisibility(CardView.GONE);
                if (normalAnswerSection != null) normalAnswerSection.setVisibility(CardView.GONE);
                if (judgeSection != null) {
                    judgeSection.setVisibility(CardView.VISIBLE);
                    // 默认选中"正确"
                    if (judgeAnswerGroup != null && judgeTrue != null) {
                        judgeAnswerGroup.check(R.id.judge_true);
                    }
                }
                break;
            case 3: // 填空题
                if (optionsSection != null) optionsSection.setVisibility(CardView.GONE);
                if (fillSection != null) fillSection.setVisibility(CardView.VISIBLE);
                if (essaySection != null) essaySection.setVisibility(CardView.GONE);
                if (normalAnswerSection != null) normalAnswerSection.setVisibility(CardView.GONE);
                if (judgeSection != null) judgeSection.setVisibility(CardView.GONE);
                break;
            case 4: // 问答题
                if (optionsSection != null) optionsSection.setVisibility(CardView.GONE);
                if (fillSection != null) fillSection.setVisibility(CardView.GONE);
                if (essaySection != null) essaySection.setVisibility(CardView.VISIBLE);
                if (normalAnswerSection != null) normalAnswerSection.setVisibility(CardView.GONE);
                if (judgeSection != null) judgeSection.setVisibility(CardView.GONE);
                break;
        }
        Log.d(TAG, "updateUIForQuestionType 完成");
    }

    /** 绑定增删选项、增标签、保存和退出等表单操作。 */
    private void setupListeners() {
        Log.d(TAG, "setupListeners 开始");
        
        if (addOptionButton != null) {
            addOptionButton.setOnClickListener(v -> {
                if (optionInputs.size() < 10) {
                    addOptionInput();
                } else {
                    Toast.makeText(this, "选项最多10个", Toast.LENGTH_SHORT).show();
                }
            });
        }

        if (addNewTagButton != null) {
            addNewTagButton.setOnClickListener(v -> showAddTagDialog());
        }

        // 只在非编辑模式下设置题型监听器
        // 编辑模式下在loadQuestionForEdit中设置
        if (!isEditMode && typeGroup != null) {
            setupTypeChangeListener();
        }

        if (saveButton != null) {
            saveButton.setOnClickListener(v -> saveQuestion());
        }

        if (cancelButton != null) {
            cancelButton.setOnClickListener(v -> finish());
        }

        View backButton = findViewById(R.id.back_button);
        if (backButton != null) {
            backButton.setOnClickListener(v -> finish());
        }
        
        Log.d(TAG, "setupListeners 完成");
    }
    
    /** 监听新题或编辑题的题型选择，切换可见的表单内容。 */
    private void setupTypeChangeListener() {
        if (typeGroup != null) {
            typeGroup.setOnCheckedChangeListener((group, checkedId) -> {
                if (checkedId == -1) {
                    Log.w(TAG, "没有选中的RadioButton");
                    return;
                }
                
                int questionType;
                if (checkedId == R.id.type_single) {
                    questionType = 0;
                    Log.d(TAG, "切换到单选题");
                } else if (checkedId == R.id.type_multi) {
                    questionType = 1;
                    Log.d(TAG, "切换到多选题");
                } else if (checkedId == R.id.type_judge) {
                    questionType = 2;
                    Log.d(TAG, "切换到判断题");
                } else if (checkedId == R.id.type_fill) {
                    questionType = 3;
                    Log.d(TAG, "切换到填空题");
                } else if (checkedId == R.id.type_essay) {
                    questionType = 4;
                    Log.d(TAG, "切换到问答题");
                } else {
                    questionType = 0;
                    Log.w(TAG, "未知的题型ID: " + checkedId);
                }
                updateUIForQuestionType(questionType);
            });
            Log.d(TAG, "题型监听器设置成功");
        }
    }

    /** 在录题页就地创建标签，成功后刷新下拉列表。 */
    private void showAddTagDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("新建标签");

        final EditText input = new EditText(this);
        input.setHint("请输入标签名称");
        builder.setView(input);

        builder.setPositiveButton("确定", (dialog, which) -> {
            String tagName = input.getText().toString().trim();
            if (tagName.isEmpty()) {
                Toast.makeText(this, "标签名不能为空", Toast.LENGTH_SHORT).show();
                return;
            }

            SQLiteDatabase db = dbHelper.getWritableDatabase();
            ContentValues values = new ContentValues();
            values.put("tag_name", tagName);
            values.put("create_time", System.currentTimeMillis());
            long newId = db.insert(DatabaseHelper.TABLE_TAGS, null, values);
            db.close();

            if (newId != -1) {
                Toast.makeText(this, "标签创建成功", Toast.LENGTH_SHORT).show();
                loadTags();
            } else {
                Toast.makeText(this, "标签已存在或创建失败", Toast.LENGTH_SHORT).show();
            }
        });

        builder.setNegativeButton("取消", null);
        builder.show();
    }

    /**
     * 收集并校验当前题型的必填字段，再更新题目和标签关系。编辑保留原题目 ID。
     * 单选、多选在本表单保存输入的答案文字，导入器才会尝试把选项字母转换成文字。
     */
    private void saveQuestion() {
        String questionText = questionInput.getText().toString().trim();
        if (questionText.isEmpty()) {
            Toast.makeText(this, "请输入题目内容", Toast.LENGTH_SHORT).show();
            return;
        }

        int questionType;
        int checkedId = typeGroup.getCheckedRadioButtonId();
        
        if (checkedId == R.id.type_single) {
            questionType = 0;
        } else if (checkedId == R.id.type_multi) {
            questionType = 1;
        } else if (checkedId == R.id.type_judge) {
            questionType = 2;
        } else if (checkedId == R.id.type_fill) {
            questionType = 3;
        } else if (checkedId == R.id.type_essay) {
            questionType = 4;
        } else {
            questionType = 0;
        }

        // 根据题型读取选项和答案。仅单选、多选在这里生成选项数组。
        String optionsJson = "[]";
        if (questionType == 0 || questionType == 1) {
            List<String> options = new ArrayList<>();
            for (EditText input : optionInputs) {
                String opt = input.getText().toString().trim();
                if (!opt.isEmpty()) {
                    options.add(opt);
                }
            }
            optionsJson = new org.json.JSONArray(options).toString();
        }

        String answer = "";
        if (questionType == 2) { // 判断题
            if (judgeAnswerGroup != null) {
                int judgeCheckedId = judgeAnswerGroup.getCheckedRadioButtonId();
                if (judgeCheckedId == R.id.judge_true) {
                    answer = "正确";
                } else if (judgeCheckedId == R.id.judge_false) {
                    answer = "错误";
                } else {
                    Toast.makeText(this, "请选择答案", Toast.LENGTH_SHORT).show();
                    return;
                }
            }
        } else if (questionType == 3) { // 填空题
            answer = fillAnswerInput.getText().toString().trim();
            if (answer.isEmpty()) {
                Toast.makeText(this, "请输入填空答案", Toast.LENGTH_SHORT).show();
                return;
            }
        } else if (questionType == 4) { // 问答题
            answer = essayAnswerInput.getText().toString().trim();
            if (answer.isEmpty()) {
                Toast.makeText(this, "请输入参考答案", Toast.LENGTH_SHORT).show();
                return;
            }
        } else { // 单选、多选
            answer = answerInput.getText().toString().trim();
            if (answer.isEmpty()) {
                Toast.makeText(this, "请输入答案", Toast.LENGTH_SHORT).show();
                return;
            }
        }

        String explanation = explanationInput.getText().toString().trim();
        String knowledgePoint = knowledgeInput.getText().toString().trim();

        int selectedPosition = tagSpinner.getSelectedItemPosition();
        Long tagId = null;
        if (selectedPosition > 0 && selectedPosition - 1 < tagList.size()) {
            tagId = tagList.get(selectedPosition - 1).getId();
        }

        Log.d(TAG, "=== 保存题目 ===");
        Log.d(TAG, "编辑模式: " + isEditMode);
        Log.d(TAG, "题目ID: " + editQuestionId);
        Log.d(TAG, "题型: " + questionType);
        Log.d(TAG, "标签ID: " + tagId);

        // 题目内容和标签关系在同一事务处理，编辑沿用原题 ID。
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();

        try {
            ContentValues values = new ContentValues();
            values.put("question_text", questionText);
            values.put("question_type", questionType);
            values.put("options", optionsJson);
            values.put("answer", answer);
            values.put("explanation", explanation);
            values.put("knowledge_point", knowledgePoint);

            long questionId;
            if (isEditMode) {
                // 更新现有题目 - 保持原ID不变
                values.put("create_time", System.currentTimeMillis()); // 更新时间戳
                int updated = db.update(DatabaseHelper.TABLE_QUESTIONS, values, "_id=?", 
                        new String[]{String.valueOf(editQuestionId)});
                questionId = editQuestionId;
                
                if (updated > 0) {
                    // 删除旧的标签关联
                    db.delete(DatabaseHelper.TABLE_QUESTION_TAG, "question_id=?", 
                            new String[]{String.valueOf(questionId)});
                    
                    Log.d(TAG, "题目更新成功，ID: " + questionId + ", 影响行数: " + updated);
                } else {
                    Log.e(TAG, "题目更新失败，未找到ID为 " + editQuestionId + " 的题目");
                    // 原题可能在编辑期间被删除，返回后由 finally 统一结束事务。
                    Toast.makeText(this, "题目不存在，更新失败", Toast.LENGTH_SHORT).show();
                    return;
                }
            } else {
                // 插入新题目
                values.put("create_time", System.currentTimeMillis());
                questionId = db.insert(DatabaseHelper.TABLE_QUESTIONS, null, values);
                Log.d(TAG, "题目添加成功，新ID: " + questionId);
            }

            // 题目记录存在且表单选了标签时，再写入新关联。
            if (questionId != -1 && tagId != null) {
                ContentValues qtValues = new ContentValues();
                qtValues.put("question_id", questionId);
                qtValues.put("tag_id", tagId);
                long result = db.insert(DatabaseHelper.TABLE_QUESTION_TAG, null, qtValues);
                Log.d(TAG, "标签关联" + (result != -1 ? "成功" : "失败"));
            }

            db.setTransactionSuccessful();
            String message = isEditMode ? "题目修改成功" : "题目添加成功";
            Log.d(TAG, message);
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
            setResult(RESULT_OK);
            finish();
        } catch (Exception e) {
            Log.e(TAG, "保存失败", e);
            Toast.makeText(this, "保存失败：" + e.getMessage(), Toast.LENGTH_SHORT).show();
        } finally {
            db.endTransaction();
            db.close();
        }
    }
}