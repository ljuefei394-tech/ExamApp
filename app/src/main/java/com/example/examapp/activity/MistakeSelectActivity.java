package com.example.examapp.activity;

import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.widget.CompoundButtonCompat;

import com.example.examapp.R;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.model.MistakeRecord;
import com.example.examapp.model.Question;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public class MistakeSelectActivity extends AppCompatActivity {
    private static final String STATE_CHECKED_IDS = "checked_mistake_ids";

    private static class TypeSelection {
        Button button;
        final List<CheckBox> boxes = new ArrayList<>();
    }

    private final List<MistakeRecord> mistakeList = new ArrayList<>();
    private final Map<Long, CheckBox> checkBoxes = new HashMap<>();
    private final Map<Integer, TypeSelection> typeSelections = new TreeMap<>();
    private Button selectAllButton;
    private LinearLayout typeButtons;
    private LinearLayout mistakesContainer;
    private DatabaseHelper dbHelper;
    private boolean practiceMode;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_mistake_select);

        practiceMode = "practice".equals(getIntent().getStringExtra("mode"));
        dbHelper = new DatabaseHelper(this);
        selectAllButton = findViewById(R.id.select_all_button);
        typeButtons = findViewById(R.id.question_type_buttons);
        mistakesContainer = findViewById(R.id.mistake_selection_rows);
        TextView title = findViewById(R.id.title_text);
        title.setText(practiceMode ? "选择要练习的错题" : "选择要删除的错题");
        Button confirmButton = findViewById(R.id.confirm_button);
        confirmButton.setText(practiceMode ? "开始重做" : "确认删除");
        if (!practiceMode) {
            confirmButton.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.paper_battle));
            confirmButton.setTextColor(ContextCompat.getColor(this, R.color.paper_on_battle));
        }
        confirmButton.setOnClickListener(v -> confirmSelection());
        findViewById(R.id.back_button).setOnClickListener(v -> finish());

        loadMistakes(getIntent().getStringArrayListExtra("tag_names"));
        displayMistakeList(savedInstanceState);
        setupQuickSelection();

        boolean empty = mistakeList.isEmpty();
        findViewById(R.id.empty_mistakes_text).setVisibility(empty ? View.VISIBLE : View.GONE);
        findViewById(R.id.mistake_selection_scroll).setVisibility(empty ? View.GONE : View.VISIBLE);
        confirmButton.setEnabled(!empty);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        List<MistakeRecord> selection = getSelectedMistakes();
        long[] ids = new long[selection.size()];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = selection.get(i).getId();
        }
        outState.putLongArray(STATE_CHECKED_IDS, ids);
    }

    @Override
    protected void onDestroy() {
        dbHelper.close();
        super.onDestroy();
    }

    private void loadMistakes(List<String> tagNames) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        StringBuilder query = new StringBuilder();
        query.append("SELECT DISTINCT m._id, m.question_id, m.mistake_count, m.last_mistake_time, ")
                .append("q.question_text, q.question_type ")
                .append("FROM ").append(DatabaseHelper.TABLE_MISTAKES).append(" m ")
                .append("INNER JOIN ").append(DatabaseHelper.TABLE_QUESTIONS).append(" q ")
                .append("ON m.question_id = q._id ");

        if (tagNames != null && !tagNames.isEmpty()) {
            query.append("INNER JOIN ").append(DatabaseHelper.TABLE_QUESTION_TAG).append(" qt ")
                    .append("ON q._id = qt.question_id ")
                    .append("INNER JOIN ").append(DatabaseHelper.TABLE_TAGS).append(" t ")
                    .append("ON qt.tag_id = t._id ")
                    .append("WHERE t.tag_name IN (");
            for (int i = 0; i < tagNames.size(); i++) {
                if (i > 0) {
                    query.append(",");
                }
                query.append("?");
            }
            query.append(")");
        }
        query.append(" ORDER BY m.last_mistake_time DESC");

        String[] args = tagNames == null ? null : tagNames.toArray(new String[0]);
        try (Cursor cursor = db.rawQuery(query.toString(), args)) {
            while (cursor.moveToNext()) {
                MistakeRecord record = new MistakeRecord();
                record.setId(cursor.getLong(0));
                record.setQuestionId(cursor.getLong(1));
                record.setMistakeCount(cursor.getInt(2));
                record.setLastMistakeTime(cursor.getLong(3));

                Question question = new Question();
                question.setId(record.getQuestionId());
                question.setQuestionText(cursor.getString(4));
                question.setQuestionType(cursor.getInt(5));
                record.setQuestion(question);
                mistakeList.add(record);
            }
        }
    }

    private void displayMistakeList(Bundle savedInstanceState) {
        Set<Long> savedSelection = new HashSet<>();
        long[] savedIds = savedInstanceState == null ? null : savedInstanceState.getLongArray(STATE_CHECKED_IDS);
        if (savedIds != null) {
            for (long id : savedIds) {
                savedSelection.add(id);
            }
        }

        float density = getResources().getDisplayMetrics().density;
        int padH = (int) (14 * density);
        int padV = (int) (12 * density);
        int primaryTextColor = ContextCompat.getColor(this, R.color.paper_text_primary);
        int secondaryTextColor = ContextCompat.getColor(this, R.color.paper_text_secondary);
        int dividerColor = ContextCompat.getColor(this, R.color.paper_border);
        android.content.res.ColorStateList tintList =
                ContextCompat.getColorStateList(this, R.color.primary_color);

        for (MistakeRecord record : mistakeList) {
            Question question = record.getQuestion();
            int type = question.getQuestionType();
            TypeSelection group = typeSelections.get(type);
            if (group == null) {
                group = new TypeSelection();
                typeSelections.put(type, group);
            }

            LinearLayout itemLayout = new LinearLayout(this);
            itemLayout.setOrientation(LinearLayout.HORIZONTAL);
            itemLayout.setPadding(padH, padV, padH, padV);
            itemLayout.setGravity(android.view.Gravity.CENTER_VERTICAL);

            CheckBox checkBox = new CheckBox(this);
            checkBox.setTag(record.getId());
            checkBox.setContentDescription(question.getQuestionText());
            checkBox.setChecked(savedSelection.contains(record.getId()));
            CompoundButtonCompat.setButtonTintList(checkBox, tintList);
            checkBox.setOnClickListener(v -> updateQuickButtons());
            checkBoxes.put(record.getId(), checkBox);
            group.boxes.add(checkBox);

            LinearLayout textLayout = new LinearLayout(this);
            textLayout.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
            textParams.setMarginStart((int) (6 * density));
            textLayout.setLayoutParams(textParams);

            TextView questionText = new TextView(this);
            questionText.setText(question.getQuestionText());
            questionText.setTextColor(primaryTextColor);
            questionText.setTextSize(14);
            questionText.setMaxLines(2);

            TextView infoText = new TextView(this);
            infoText.setText(getQuestionTypeString(type) + " | 做错" + record.getMistakeCount() + "次");
            infoText.setTextSize(12);
            infoText.setTextColor(secondaryTextColor);
            infoText.setPadding(0, (int) (4 * density), 0, 0);

            textLayout.addView(questionText);
            textLayout.addView(infoText);
            itemLayout.addView(checkBox);
            itemLayout.addView(textLayout);
            mistakesContainer.addView(itemLayout);

            View divider = new View(this);
            divider.setBackgroundColor(dividerColor);
            divider.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1));
            mistakesContainer.addView(divider);
        }
    }

    private void setupQuickSelection() {
        selectAllButton.setEnabled(!checkBoxes.isEmpty());
        selectAllButton.setOnClickListener(v -> toggleSelection(checkBoxes.values()));

        for (Map.Entry<Integer, TypeSelection> entry : typeSelections.entrySet()) {
            TypeSelection group = entry.getValue();
            group.button = (Button) getLayoutInflater().inflate(R.layout.item_mistake_quick_button, typeButtons, false);
            group.button.setText(getQuestionTypeString(entry.getKey()));
            group.button.setOnClickListener(v -> toggleSelection(group.boxes));
            typeButtons.addView(group.button);
        }
        updateQuickButtons();
    }

    private void toggleSelection(Iterable<CheckBox> boxes) {
        boolean shouldCheck = !allChecked(boxes);
        for (CheckBox checkBox : boxes) {
            checkBox.setChecked(shouldCheck);
        }
        updateQuickButtons();
    }

    private void updateQuickButtons() {
        boolean allSelected = !checkBoxes.isEmpty() && allChecked(checkBoxes.values());
        selectAllButton.setText(allSelected ? R.string.clear_all_selection : R.string.select_all);
        selectAllButton.setSelected(allSelected);
        for (TypeSelection group : typeSelections.values()) {
            group.button.setSelected(allChecked(group.boxes));
        }
    }

    private boolean allChecked(Iterable<CheckBox> boxes) {
        for (CheckBox checkBox : boxes) {
            if (!checkBox.isChecked()) {
                return false;
            }
        }
        return true;
    }

    private String getQuestionTypeString(int questionType) {
        switch (questionType) {
            case 0: return "单选";
            case 1: return "多选";
            case 2: return "判断";
            case 3: return "填空";
            case 4: return "问答";
            default: return "未知";
        }
    }

    private List<MistakeRecord> getSelectedMistakes() {
        List<MistakeRecord> selected = new ArrayList<>();
        for (MistakeRecord record : mistakeList) {
            if (checkBoxes.get(record.getId()).isChecked()) {
                selected.add(record);
            }
        }
        return selected;
    }

    private void confirmSelection() {
        List<MistakeRecord> selected = getSelectedMistakes();
        if (selected.isEmpty()) {
            Toast.makeText(this, "请至少选择一项", Toast.LENGTH_SHORT).show();
            return;
        }
        if (practiceMode) {
            practiceSelectedMistakes(selected);
        } else {
            deleteSelectedMistakes(selected);
        }
    }

    private void practiceSelectedMistakes(List<MistakeRecord> selected) {
        List<Long> questionIds = new ArrayList<>();
        for (MistakeRecord record : selected) {
            questionIds.add(record.getQuestionId());
        }

        Intent intent = new Intent(this, PracticeActivity.class);
        intent.putExtra("question_count", questionIds.size());
        intent.putExtra("question_type", -1);
        intent.putExtra("is_random", false);
        intent.putExtra("custom_question_ids", TextUtils.join(",", questionIds));
        startActivity(intent);
        finish();
    }

    private void deleteSelectedMistakes(List<MistakeRecord> selected) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        int deleted = 0;
        db.beginTransaction();
        try {
            for (MistakeRecord record : selected) {
                deleted += db.delete(DatabaseHelper.TABLE_MISTAKES, "_id=?",
                        new String[]{String.valueOf(record.getId())});
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        Toast.makeText(this, "已删除" + deleted + "条错题记录", Toast.LENGTH_SHORT).show();
        finish();
    }
}
