package com.example.examapp.activity;

import android.os.Bundle;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.examapp.R;
import com.example.examapp.ai.DeepSeekClient;
import com.example.examapp.utils.ThemeManager;
import com.google.android.material.switchmaterial.SwitchMaterial;

public class AiSettingsActivity extends AppCompatActivity {
    private EditText apiKeyInput;
    private EditText historyLimitInput;
    private TextView statusText;
    private Button saveButton;
    private Button clearButton;
    private ImageView backButton;
    private SwitchMaterial darkModeSwitch;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ai_settings);

        initViews();
        loadSavedKey();
        historyLimitInput.setText(String.valueOf(DeepSeekClient.getHistoryLimit(this)));
        setupListeners();
    }

    private void initViews() {
        apiKeyInput = findViewById(R.id.api_key_input);
        historyLimitInput = findViewById(R.id.history_limit_input);
        statusText = findViewById(R.id.key_status_text);
        saveButton = findViewById(R.id.save_key_button);
        clearButton = findViewById(R.id.clear_key_button);
        backButton = findViewById(R.id.back_button);
        darkModeSwitch = findViewById(R.id.dark_mode_switch);
        apiKeyInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        if (darkModeSwitch != null) {
            darkModeSwitch.setChecked(ThemeManager.isDarkMode(this));
        }
    }

    private void setupListeners() {
        backButton.setOnClickListener(v -> finish());
        if (darkModeSwitch != null) {
            darkModeSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                    ThemeManager.setDarkMode(this, isChecked));
        }
        findViewById(R.id.save_history_limit_button).setOnClickListener(v -> saveHistoryLimit());
        saveButton.setOnClickListener(v -> {
            String apiKey = apiKeyInput.getText().toString().trim();
            if (apiKey.isEmpty()) {
                Toast.makeText(this, "请输入 DeepSeek API Key", Toast.LENGTH_SHORT).show();
                return;
            }
            DeepSeekClient.saveApiKey(this, apiKey);
            updateStatus(apiKey);
            Toast.makeText(this, "API Key 已保存", Toast.LENGTH_SHORT).show();
        });

        clearButton.setOnClickListener(v -> {
            DeepSeekClient.clearApiKey(this);
            apiKeyInput.setText("");
            updateStatus("");
            Toast.makeText(this, "API Key 已清除", Toast.LENGTH_SHORT).show();
        });
    }

    private void loadSavedKey() {
        String apiKey = DeepSeekClient.getApiKey(this);
        apiKeyInput.setText(apiKey);
        updateStatus(apiKey);
    }

    private void saveHistoryLimit() {
        int limit;
        try {
            limit = Integer.parseInt(historyLimitInput.getText().toString().trim());
        } catch (NumberFormatException e) {
            historyLimitInput.setError(getString(R.string.ai_history_limit_invalid));
            return;
        }
        if (limit < 0) {
            historyLimitInput.setError(getString(R.string.ai_history_limit_invalid));
            return;
        }
        DeepSeekClient.saveHistoryLimit(this, limit);
        Toast.makeText(this, R.string.ai_history_limit_saved, Toast.LENGTH_SHORT).show();
    }

    private void updateStatus(String apiKey) {
        if (apiKey == null || apiKey.trim().isEmpty()) {
            statusText.setText("当前未配置 DeepSeek API Key");
        } else {
            statusText.setText("已配置：" + maskKey(apiKey));
        }
    }

    private String maskKey(String apiKey) {
        String value = apiKey.trim();
        if (value.length() <= 8) {
            return "********";
        }
        return value.substring(0, 4) + "****" + value.substring(value.length() - 4);
    }
}
