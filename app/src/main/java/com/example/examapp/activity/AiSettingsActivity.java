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

    /** 打开 DeepSeek 设置，初始化当前密钥状态和历史消息上限。 */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ai_settings);

        initViews();
        loadSavedKey();
        historyLimitInput.setText(String.valueOf(DeepSeekClient.getHistoryLimit(this)));
        setupListeners();
    }

    /** 绑定密钥、历史条数输入和状态显示控件。 */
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

    /** 绑定保存密钥、清除密钥、保存历史上限和返回操作。 */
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

    /** 读取本机已保存密钥并刷新展示状态。 */
    private void loadSavedKey() {
        String apiKey = DeepSeekClient.getApiKey(this);
        apiKeyInput.setText(apiKey);
        updateStatus(apiKey);
    }

    /** 校验历史条数范围并保存请求携带条数。 */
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

    /** 显示当前密钥是否已配置及其遮盖后的摘要。 */
    private void updateStatus(String apiKey) {
        if (apiKey == null || apiKey.trim().isEmpty()) {
            statusText.setText("当前未配置 DeepSeek API Key");
        } else {
            statusText.setText("已配置：" + maskKey(apiKey));
        }
    }

    /** 遮盖密钥主体，只留下用于辨识的短片段。 */
    private String maskKey(String apiKey) {
        String value = apiKey.trim();
        if (value.length() <= 8) {
            return "********";
        }
        return value.substring(0, 4) + "****" + value.substring(value.length() - 4);
    }
}
