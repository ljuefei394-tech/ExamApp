package com.example.examapp.activity;

import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.example.examapp.R;
import com.example.examapp.database.DatabaseHelper;
import android.database.sqlite.SQLiteDatabase;
import android.content.ContentValues;
import android.content.Intent;

public class AddTagActivity extends AppCompatActivity {

    private EditText tagNameInput;
    private Button saveButton, cancelButton;
    private DatabaseHelper dbHelper;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_tag);

        initViews();
        initData();
        setupListeners();
    }

    private void initViews() {
        tagNameInput = findViewById(R.id.tag_name_input);
        saveButton = findViewById(R.id.save_button);
        cancelButton = findViewById(R.id.cancel_button);
    }

    private void initData() {
        dbHelper = new DatabaseHelper(this);
    }

    private void setupListeners() {
        saveButton.setOnClickListener(v -> saveTag());
        cancelButton.setOnClickListener(v -> finish());
        android.view.View backButton = findViewById(R.id.back_button);
        if (backButton != null) {
            backButton.setOnClickListener(v -> finish());
        }
    }

    private void saveTag() {
        String tagName = tagNameInput.getText().toString().trim();
        if (tagName.isEmpty()) {
            Toast.makeText(this, "请输入标签名称", Toast.LENGTH_SHORT).show();
            return;
        }

        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put("tag_name", tagName);
        values.put("create_time", System.currentTimeMillis());

        long result = db.insert(DatabaseHelper.TABLE_TAGS, null, values);
        db.close();

        if (result != -1) {
            Toast.makeText(this, "标签添加成功", Toast.LENGTH_SHORT).show();
            setResult(RESULT_OK);
            
            // 发送广播通知所有页面标签数据已改变
            Intent broadcastIntent = new Intent("TAG_DATA_CHANGED");
            sendBroadcast(broadcastIntent);
            
            finish();
        } else {
            Toast.makeText(this, "标签已存在或添加失败", Toast.LENGTH_SHORT).show();
        }
    }
}