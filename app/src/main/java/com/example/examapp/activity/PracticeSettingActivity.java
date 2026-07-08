package com.example.examapp.activity;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.example.examapp.R;
import java.util.ArrayList;
import java.util.List;

public class PracticeSettingActivity extends AppCompatActivity {

    private EditText questionCountInput;
    private LinearLayout questionTypeContainer;
    private CheckBox typeSingle, typeMulti, typeJudge, typeFill, typeEssay;
    private android.widget.RadioGroup orderGroup;
    private Button enterButton;
    private ImageView backButton;

    private int totalCount;
    private String selectedTags;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_practice_setting);

        totalCount = getIntent().getIntExtra("total_count", 0);
        selectedTags = getIntent().getStringExtra("selected_tags");

        initViews();
        setupListeners();
    }

    private void initViews() {
        questionCountInput = findViewById(R.id.question_count_input);
        questionTypeContainer = findViewById(R.id.question_type_container);
        typeSingle = findViewById(R.id.type_single);
        typeMulti = findViewById(R.id.type_multi);
        typeJudge = findViewById(R.id.type_judge);
        typeFill = findViewById(R.id.type_fill);
        typeEssay = findViewById(R.id.type_essay);
        orderGroup = findViewById(R.id.order_group);
        enterButton = findViewById(R.id.enter_button);
        backButton = findViewById(R.id.back_button);

        questionCountInput.setText(String.valueOf(Math.min(10, totalCount)));
        
        // 默认全选所有题型
        typeSingle.setChecked(true);
        typeMulti.setChecked(true);
        typeJudge.setChecked(true);
        typeFill.setChecked(true);
        typeEssay.setChecked(true);
        
        // 设置返回按钮点击事件
        backButton.setOnClickListener(v -> finish());
    }

    private void setupListeners() {
        enterButton.setOnClickListener(v -> {
            String countStr = questionCountInput.getText().toString();
            if (countStr.isEmpty()) {
                Toast.makeText(this, "请输入练习题目数量", Toast.LENGTH_SHORT).show();
                return;
            }

            int count = Integer.parseInt(countStr);
            if (count <= 0) {
                Toast.makeText(this, "题目数量必须大于0", Toast.LENGTH_SHORT).show();
                return;
            }
            if (count > totalCount) {
                Toast.makeText(this, "题目数量不能超过" + totalCount, Toast.LENGTH_SHORT).show();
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