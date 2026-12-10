package com.example.examapp.activity;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.example.examapp.R;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.utils.QuestionCountFields;
import java.util.ArrayList;
import java.util.List;

/** 根据首页选中的标签配置抽题顺序和题量，将题型、配额与随机选项传给练习页。 */
public class PracticeSettingActivity extends AppCompatActivity {

    private EditText questionCountInput;
    private CheckBox typeSingle, typeMulti, typeJudge, typeFill, typeEssay;
    private Button enterButton;
    private QuestionCountFields countFields;
    private ImageView backButton;

    private int totalCount;
    private String selectedTags;

    /** 加载练习配置页面，恢复标签范围并初始化题量和题型输入。 */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_practice_setting);

        totalCount = getIntent().getIntExtra("total_count", 0);
        selectedTags = getIntent().getStringExtra("selected_tags");

        initViews();
        setupListeners();
    }

    /** 保存手动输入的总题量，供界面重建后恢复。 */
    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("manual_question_count", countFields.getManualTotal());
    }

    /** 还原手动总量并重新计算题量组件的显示状态。 */
    @Override
    protected void onRestoreInstanceState(Bundle state) {
        super.onRestoreInstanceState(state);
        String manualTotal = state.getString("manual_question_count");
        if (manualTotal != null) countFields.restoreManualTotal(manualTotal);
    }

    /** 绑定题数、题型和出题顺序的控件，建立共用题量输入组件。 */
    private void initViews() {
        questionCountInput = findViewById(R.id.question_count_input);
        typeSingle = findViewById(R.id.type_single);
        typeMulti = findViewById(R.id.type_multi);
        typeJudge = findViewById(R.id.type_judge);
        typeFill = findViewById(R.id.type_fill);
        typeEssay = findViewById(R.id.type_essay);
        enterButton = findViewById(R.id.enter_button);
        backButton = findViewById(R.id.back_button);

        questionCountInput.setText(String.valueOf(Math.min(10, totalCount)));
        
        countFields = new QuestionCountFields(this, questionCountInput, "按总题数抽取所选题型",
                typeSingle, typeMulti, typeJudge, typeFill, typeEssay);
        try (DatabaseHelper dbHelper = new DatabaseHelper(this)) {
            countFields.setAvailable(dbHelper.getQuestionCountsByType(selectedTags));
        }

        // 设置返回按钮点击事件
        backButton.setOnClickListener(v -> finish());
    }

    /** 校验当前练习设置并将题型、配额、标签和顺序传给答题页。 */
    private void setupListeners() {
        enterButton.setOnClickListener(v -> {
            int[] typeCounts;
            int count;
            try {
                typeCounts = countFields.validatedCounts(Integer.MAX_VALUE);
                count = typeCounts == null ? Integer.parseInt(questionCountInput.getText().toString().trim())
                        : (int) QuestionCountFields.sum(typeCounts);
            } catch (NumberFormatException ex) {
                Toast.makeText(this, "请输入有效的练习题目数量", Toast.LENGTH_SHORT).show();
                return;
            } catch (IllegalArgumentException ex) {
                Toast.makeText(this, ex.getMessage(), Toast.LENGTH_SHORT).show();
                return;
            }
            if (count <= 0 || (typeCounts == null && count > totalCount)) {
                Toast.makeText(this, "请输入 1 到 " + totalCount + " 之间的题目数量", Toast.LENGTH_SHORT).show();
                return;
            }

            List<Integer> selectedTypes = getSelectedQuestionTypes();
            if (selectedTypes.isEmpty()) {
                Toast.makeText(this, "请至少选择一种题型", Toast.LENGTH_SHORT).show();
                return;
            }

            boolean isRandom = ((android.widget.RadioButton) findViewById(R.id.random_order)).isChecked();

            Intent intent = new Intent(this, PracticeActivity.class);
            intent.putExtra("question_count", count);
            if (typeCounts != null) intent.putExtra("type_counts", typeCounts);
            
            // 将选中的题型转换为字符串传递
            StringBuilder typesStr = new StringBuilder();
            for (int i = 0; i < selectedTypes.size(); i++) {
                if (i > 0) {
                    typesStr.append(",");
                }
                typesStr.append(selectedTypes.get(i));
            }
            intent.putExtra("question_types", typesStr.toString());
            
            intent.putExtra("is_random", isRandom);
            if (selectedTags != null && !selectedTags.isEmpty()) {
                intent.putExtra("selected_tags", selectedTags);
            }
            startActivity(intent);
        });
    }

    /** 把已勾选的题型控件转换为数据库使用的题型编号。 */
    private List<Integer> getSelectedQuestionTypes() {
        List<Integer> types = new ArrayList<>();
        if (typeSingle.isChecked()) {
            types.add(0);
        }
        if (typeMulti.isChecked()) {
            types.add(1);
        }
        if (typeJudge.isChecked()) {
            types.add(2);
        }
        if (typeFill.isChecked()) {
            types.add(3);
        }
        if (typeEssay.isChecked()) {
            types.add(4);
        }
        return types;
    }
}