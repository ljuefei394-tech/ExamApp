package com.example.examapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.example.examapp.activity.MistakeSelectActivity;
import com.example.examapp.activity.PracticeActivity;
import com.example.examapp.database.DatabaseHelper;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@RunWith(AndroidJUnit4.class)
public class MistakeQuickSelectionTest {
    @Test
    public void manualAndTypeSelectionSynchronizeAndPracticeUsesCheckedQuestions() {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(PracticeActivity.class.getName(), null, false);
        try (Fixture fixture = new Fixture()) {
            try (ActivityScenario<MistakeSelectActivity> scenario =
                         ActivityScenario.launch(fixture.selectionIntent("practice"))) {
                scenario.onActivity(activity -> {
                    LinearLayout types = activity.findViewById(R.id.question_type_buttons);
                    assertEquals(2, types.getChildCount());
                    Button single = (Button) types.getChildAt(0);
                    Button judgment = (Button) types.getChildAt(1);
                    Button all = activity.findViewById(R.id.select_all_button);
                    assertEquals("单选", single.getText().toString());
                    assertEquals("判断", judgment.getText().toString());
                    LinearLayout rows = activity.findViewById(R.id.mistake_selection_rows);
                    assertEquals(6, rows.getChildCount());
                    assertNull(rows.findViewWithTag(fixture.outside.id));
                    CheckBox first = rows.findViewWithTag(fixture.first.id);
                    CheckBox second = rows.findViewWithTag(fixture.second.id);
                    CheckBox third = rows.findViewWithTag(fixture.third.id);
                    first.performClick();
                    assertFalse(single.isSelected());
                    assertEquals("全选", all.getText().toString());
                    second.performClick();
                    assertTrue(single.isSelected());
                    single.performClick();
                    assertFalse(first.isChecked());
                    assertFalse(second.isChecked());

                    judgment.performClick();
                    first.performClick();
                    single.performClick();
                    assertTrue(third.isChecked());
                    assertTrue(single.isSelected());
                    assertEquals("取消全选", all.getText().toString());
                    second.performClick();
                    assertFalse(single.isSelected());
                    assertTrue(judgment.isSelected());
                    assertEquals("全选", all.getText().toString());
                    all.performClick();
                    all.performClick();
                    assertFalse(first.isChecked());
                    assertFalse(second.isChecked());
                    assertFalse(third.isChecked());
                    judgment.performClick();
                });
                scenario.recreate();
                scenario.onActivity(activity -> {
                    LinearLayout types = activity.findViewById(R.id.question_type_buttons);
                    assertTrue(types.getChildAt(1).isSelected());
                    activity.findViewById(R.id.confirm_button).performClick();
                });
                Activity practice = instrumentation.waitForMonitorWithTimeout(monitor, 5000);
                assertNotNull("练习页应收到勾选题目", practice);
                try {
                    assertEquals(String.valueOf(fixture.third.questionId),
                            practice.getIntent().getStringExtra("custom_question_ids"));
                    assertEquals(1, practice.getIntent().getIntExtra("question_count", -1));
                } finally {
                    instrumentation.runOnMainSync(practice::finish);
                }
            }
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }

    @Test
    public void deleteOnlyRemovesTheCheckedTypeWithinCurrentTags() {
        try (Fixture fixture = new Fixture();
             ActivityScenario<MistakeSelectActivity> scenario =
                     ActivityScenario.launch(fixture.selectionIntent("delete"))) {
            scenario.onActivity(activity -> {
                LinearLayout types = activity.findViewById(R.id.question_type_buttons);
                types.getChildAt(0).performClick();
                activity.findViewById(R.id.confirm_button).performClick();
            });
            assertFalse(fixture.hasMistake(fixture.first));
            assertFalse(fixture.hasMistake(fixture.second));
            assertTrue(fixture.hasMistake(fixture.third));
            assertTrue(fixture.hasMistake(fixture.outside));
        }
    }

    private static class Fixture implements AutoCloseable {
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final DatabaseHelper helper = new DatabaseHelper(context);
        final SQLiteDatabase db = helper.getWritableDatabase();
        final String tagA = "测试甲 " + UUID.randomUUID();
        final String tagB = "测试乙 " + UUID.randomUUID();
        final long firstTag = insertTag(tagA);
        final long secondTag = insertTag(tagB);
        final List<Mistake> seeded = new ArrayList<>();
        final Mistake first = addMistake(0, firstTag, secondTag);
        final Mistake second = addMistake(0, firstTag);
        final Mistake third = addMistake(2, secondTag);
        final Mistake outside = addMistake(0);

        Intent selectionIntent(String mode) {
            return new Intent(context, MistakeSelectActivity.class)
                    .putExtra("mode", mode)
                    .putStringArrayListExtra("tag_names", new ArrayList<>(Arrays.asList(tagA, tagB)));
        }

        long insertTag(String name) {
            ContentValues tag = new ContentValues();
            tag.put("tag_name", name);
            return db.insertOrThrow(DatabaseHelper.TABLE_TAGS, null, tag);
        }

        Mistake addMistake(int type, long... tags) {
            ContentValues question = new ContentValues();
            question.put("question_text", "回归测试题 " + UUID.randomUUID());
            question.put("question_type", type);
            question.put("answer", type == 0 ? "A" : "正确");
            question.put("options", "[\"甲\",\"乙\"]");
            long questionId = db.insertOrThrow(DatabaseHelper.TABLE_QUESTIONS, null, question);
            for (long tagId : tags) {
                ContentValues association = new ContentValues();
                association.put("question_id", questionId);
                association.put("tag_id", tagId);
                db.insertOrThrow(DatabaseHelper.TABLE_QUESTION_TAG, null, association);
            }
            ContentValues mistake = new ContentValues();
            mistake.put("question_id", questionId);
            long id = db.insertOrThrow(DatabaseHelper.TABLE_MISTAKES, null, mistake);
            Mistake row = new Mistake(id, questionId);
            seeded.add(row);
            return row;
        }

        boolean hasMistake(Mistake row) {
            return DatabaseUtils.longForQuery(db, "SELECT COUNT(*) FROM mistakes WHERE _id=?",
                    new String[]{String.valueOf(row.id)}) != 0;
        }

        @Override
        public void close() {
            for (Mistake row : seeded) {
                db.delete(DatabaseHelper.TABLE_MISTAKES, "_id=?", new String[]{String.valueOf(row.id)});
                String[] questionArgs = {String.valueOf(row.questionId)};
                db.delete(DatabaseHelper.TABLE_QUESTION_TAG, "question_id=?", questionArgs);
                db.delete(DatabaseHelper.TABLE_QUESTIONS, "_id=?", questionArgs);
            }
            db.delete(DatabaseHelper.TABLE_TAGS, "_id IN (?,?)",
                    new String[]{String.valueOf(firstTag), String.valueOf(secondTag)});
            helper.close();
        }
    }

    private static class Mistake {
        final long id;
        final long questionId;

        Mistake(long id, long questionId) {
            this.id = id;
            this.questionId = questionId;
        }
    }
}
