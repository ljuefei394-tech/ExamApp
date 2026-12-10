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

    /** 创建新增标签页面，并初始化视图和写入所需的数据对象。 */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_tag);

        initViews();
        initData();
        setupListeners();
    }

    /** 绑定标签名称输入和保存、取消按钮。 */
    private void initViews() {
        tagNameInput = findViewById(R.id.tag_name_input);
        saveButton = findViewById(R.id.save_button);
        cancelButton = findViewById(R.id.cancel_button);
    }

    /** 初始化本地数据库帮助对象。 */
    private void initData() {
        dbHelper = new DatabaseHelper(this);
    }

    /** 将保存按钮连到标签校验，取消直接关闭页面。 */
    private void setupListeners() {
        saveButton.setOnClickListener(v -> saveTag());
        cancelButton.setOnClickListener(v -> finish());
        android.view.View backButton = findViewById(R.id.back_button);
        if (backButton != null) {
            backButton.setOnClickListener(v -> finish());
        }
    }

    /** 校验标签名称并写入本地题库，再通知相关页面更新。 */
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