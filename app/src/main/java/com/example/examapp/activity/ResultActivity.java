package com.example.examapp.activity;

import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

import com.example.examapp.MainActivity;
import com.example.examapp.R;

public class ResultActivity extends AppCompatActivity {

    private TextView resultText;
    private Button backHomeButton;

    /** 读取上游练习结算传入的题量和正确数，显示成绩及返回入口。 */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_result);

        int correctCount = getIntent().getIntExtra("correct_count", 0);
        int totalCount = getIntent().getIntExtra("total_count", 0);

        resultText = findViewById(R.id.result_text);
        backHomeButton = findViewById(R.id.back_home_button);

        resultText.setText("答对：" + correctCount + "题\n答错：" + (totalCount - correctCount) + "题\n正确率：" +
                (totalCount > 0 ? (correctCount * 100 / totalCount) : 0) + "%");

        backHomeButton.setOnClickListener(v -> {
            android.content.Intent intent = new android.content.Intent(this, MainActivity.class);
            intent.setFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(intent);
            finish();
        });
    }
}