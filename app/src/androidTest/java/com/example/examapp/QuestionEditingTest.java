package com.example.examapp;

import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.widget.EditText;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.example.examapp.activity.AddQuestionActivity;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.model.Question;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** 覆盖题库编辑页的正常保存和题目在编辑期间消失后的失败路径。 */
@RunWith(AndroidJUnit4.class)
public class QuestionEditingTest {
    private static final String ORIGINAL_TEXT = "编辑回归测试原题";
    private static final String UPDATED_TEXT = "编辑回归测试修改后的题干";

    /** 题目仍在库中时，点击保存应更新同一条题目记录。 */
    @Test
    public void savesEditsToExistingQuestion() {
        long questionId = insertQuestion();
        try {
            try (ActivityScenario<AddQuestionActivity> scenario = openEditor(questionId)) {
                scenario.onActivity(this::changeTextAndSave);
            }
            try (DatabaseHelper dbHelper = new DatabaseHelper(targetContext())) {
                Question question = dbHelper.getQuestionById(questionId);
                assertNotNull(question);
                assertEquals(UPDATED_TEXT, question.getQuestionText());
            }
        } finally {
            deleteQuestion(questionId);
        }
    }

    /** 编辑页加载后原题被删，保存应正常返回并保留表单，数据库中仍找不到该题。 */
    @Test
    public void staysInEditorIfQuestionWasDeletedBeforeSave() {
        long questionId = insertQuestion();
        try (ActivityScenario<AddQuestionActivity> scenario = openEditor(questionId)) {
            scenario.onActivity(activity -> {
                EditText questionInput = activity.findViewById(R.id.question_input);
                assertEquals(ORIGINAL_TEXT, questionInput.getText().toString());
                assertEquals(1, deleteQuestion(questionId));

                changeTextAndSave(activity);

                assertFalse(activity.isFinishing());
                assertEquals(UPDATED_TEXT, questionInput.getText().toString());
            });
            try (DatabaseHelper dbHelper = new DatabaseHelper(targetContext())) {
                assertNull(dbHelper.getQuestionById(questionId));
            }
        } finally {
            deleteQuestion(questionId);
        }
    }

    /** 在主线程修改题干，并触发和用户点击相同的保存监听器。 */
    private void changeTextAndSave(AddQuestionActivity activity) {
        EditText questionInput = activity.findViewById(R.id.question_input);
        questionInput.setText(UPDATED_TEXT);
        assertTrue(activity.findViewById(R.id.save_button).performClick());
    }

    /** 写入只供本用例使用的合法单选题，并返回它的 ID。 */
    private static long insertQuestion() {
        ContentValues values = new ContentValues();
        values.put("question_text", ORIGINAL_TEXT);
        values.put("question_type", 0);
        values.put("options", "[\"甲\",\"乙\"]");
        values.put("answer", "甲");
        try (DatabaseHelper dbHelper = new DatabaseHelper(targetContext())) {
            return dbHelper.getWritableDatabase().insertOrThrow(DatabaseHelper.TABLE_QUESTIONS, null, values);
        }
    }

    /** 仅删除指定的测试题目，返回受影响的行数。 */
    private static int deleteQuestion(long questionId) {
        try (DatabaseHelper dbHelper = new DatabaseHelper(targetContext())) {
            return dbHelper.getWritableDatabase().delete(DatabaseHelper.TABLE_QUESTIONS, "_id=?",
                    new String[]{String.valueOf(questionId)});
        }
    }

    /** 携带真实题目 ID 打开现有录题页，使之进入编辑模式。 */
    private static ActivityScenario<AddQuestionActivity> openEditor(long questionId) {
        Intent intent = new Intent(targetContext(), AddQuestionActivity.class);
        intent.putExtra(AddQuestionActivity.EXTRA_QUESTION_ID, questionId);
        return ActivityScenario.launch(intent);
    }

    /** 返回当前仪器测试所安装的目标应用上下文。 */
    private static Context targetContext() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }
}
