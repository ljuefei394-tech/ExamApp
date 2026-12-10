package com.example.examapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.UiAutomation;
import android.content.ContentValues;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.example.examapp.activity.AiChatActivity;
import com.example.examapp.activity.MistakeDetailActivity;
import com.example.examapp.ai.AiPromptBuilder;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.model.AiMessage;

import org.json.JSONArray;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

@RunWith(AndroidJUnit4.class)
public class AiChatRegressionTest {
    /** 验证旧库升级保留历史，并能在一条消息中保存多道题的引用快照。 */
    @Test
    public void upgradingPreservesHistoryAndStoresMultipleQuestionSnapshots() throws Exception {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File file = File.createTempFile("examapp-history-", ".db", app.getCacheDir());
        Context isolatedDatabase = new ContextWrapper(app) {
            /** 把迁移测试使用的数据库文件映射到独立的临时路径。 */
            @Override
            public File getDatabasePath(String name) {
                return file;
            }
        };

        try {
            try (SQLiteDatabase old = SQLiteDatabase.openOrCreateDatabase(file, null)) {
                old.execSQL("CREATE TABLE ai_sessions (_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "source TEXT NOT NULL, question_id INTEGER DEFAULT -1, title TEXT NOT NULL, "
                        + "create_time INTEGER, update_time INTEGER)");
                old.execSQL("CREATE TABLE ai_messages (_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "session_id INTEGER NOT NULL, role TEXT NOT NULL, content TEXT NOT NULL, "
                        + "score INTEGER DEFAULT -1, is_correct INTEGER DEFAULT -1, create_time INTEGER)");
                old.execSQL("INSERT INTO ai_sessions (_id, source, title) VALUES (1, 'home', '旧会话')");
                old.execSQL("INSERT INTO ai_messages (session_id, role, content) VALUES (1, 'user', '旧提问')");
                old.setVersion(3);
            }

            try (DatabaseHelper db = new DatabaseHelper(isolatedDatabase)) {
                assertEquals("旧会话", db.getAiSession(1).getTitle());
                List<AiMessage> oldMessages = db.getAiMessagesList(1);
                assertEquals("旧提问", oldMessages.get(0).getContent());
                assertTrue(oldMessages.get(0).getQuestionReferences().isEmpty());

                AiMessage message = new AiMessage();
                message.setRole(AiMessage.ROLE_USER);
                message.setContent("比较这两题");
                message.setQuestionReferences(Arrays.asList("题目 A\n标准答案：甲", "题目 B\n标准答案：乙"));
                long sessionId = db.createAiSessionWithMessage("比较题目", message);
                assertTrue(sessionId > 0);
                List<AiMessage> history = db.getAiMessagesList(sessionId);
                assertEquals(message.getQuestionReferences(), history.get(0).getQuestionReferences());

                JSONArray request = AiPromptBuilder.buildAskMessages(null, history, "继续", 25);
                assertEquals("user", request.getJSONObject(1).getString("role"));
                assertTrue(request.getJSONObject(1).getString("content").contains("题目 A\n标准答案：甲"));
                assertTrue(request.getJSONObject(1).getString("content").contains("题目 B\n标准答案：乙"));
                assertEquals("继续", request.getJSONObject(2).getString("content"));
                assertEquals(2, AiPromptBuilder.buildAskMessages(null, history, "继续", 0).length());

                assertTrue(db.renameAiSession(sessionId, "新标题"));
                assertEquals("新标题", db.getAiSession(sessionId).getTitle());
                assertTrue(db.deleteAiSession(sessionId));
                assertEquals(-1, db.insertAiMessage(sessionId, AiMessage.ROLE_ASSISTANT, "迟到的回复", null, null));
                assertTrue(db.getAiMessagesList(sessionId).isEmpty());
                assertEquals("旧提问", db.getAiMessagesList(1).get(0).getContent());
            }
        } finally {
            SQLiteDatabase.deleteDatabase(file);
        }
    }

    /** 验证选题后保持草稿，打开历史再返回时仍处于原会话。 */
    @Test
    public void selectingQuestionsKeepsDraftAndHistoryReturnsToSameChat() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        UiAutomation ui = uiAutomation();
        try (DatabaseHelper db = new DatabaseHelper(context)) {
            AiMessage seed = new AiMessage();
            seed.setRole(AiMessage.ROLE_USER);
            seed.setContent("历史消息回归测试");
            seed.setQuestionReferences(Arrays.asList("题目：引用题干\n标准答案：示例答案"));
            long sessionId = db.createAiSessionWithMessage("会话回归测试", seed);
            assertTrue(sessionId > 0);
            try (ActivityScenario<AiChatActivity> scenario = ActivityScenario.launch(AiChatActivity.class)) {
                int sessionCount = db.getAiSessionsList().size();
                setText(findId(ui, "question_input"), "保留此草稿");
                String javaQuestion = "Java中，哪个关键字用于定义类";
                searchForQuestion(ui, javaQuestion);
                click(findId(ui, "preview_question_button"));
                findId(ui, "question_detail_title");
                findId(ui, "answer_text");
                assertNull(find(ui.getRootInActiveWindow(), viewId("edit_button")));
                assertNull(find(ui.getRootInActiveWindow(), viewId("delete_button")));
                click(findId(ui, "back_button"));
                click(await(ui, viewId("question_text").and(node -> text(node).startsWith(javaQuestion))));
                String politicsQuestion = "习近平新时代中国特色社会主义思想创立的时代背景";
                searchForQuestion(ui, politicsQuestion);
                click(await(ui, viewId("question_text").and(node -> text(node).startsWith(politicsQuestion))));
                assertEquals("保留此草稿", text(findId(ui, "question_input")));
                scenario.onActivity(activity -> {
                    android.widget.LinearLayout row = activity.findViewById(R.id.draft_reference_row);
                    assertEquals(2, row.getChildCount());
                    android.widget.LinearLayout reference = (android.widget.LinearLayout) row.getChildAt(0);
                    reference.getChildAt(1).performClick();
                    assertEquals(1, row.getChildCount());
                });
                assertEquals(sessionCount, db.getAiSessionsList().size());

                click(findId(ui, "history_button"));
                click(findId(ui, "session_title_text"));
                click(await(ui, node -> text(node).equals("放弃草稿")));
                await(ui, node -> text(node).equals("历史消息回归测试"));
                await(ui, node -> text(node).equals("题目：引用题干\n标准答案：示例答案"));
                for (int i = 0; i < 2; i++) {
                    click(findId(ui, "history_button"));
                    click(findId(ui, "session_title_text"));
                }
                click(findId(ui, "new_session_button"));
                await(ui, viewId("chat_title").and(node -> text(node).equals("新会话")));
                assertNull(find(ui.getRootInActiveWindow(), node -> text(node).equals("历史消息回归测试")));
                assertEquals(androidx.lifecycle.Lifecycle.State.RESUMED, scenario.getState());
            } finally {
                db.deleteAiSession(sessionId);
            }
        }
    }

    /** 验证打开错题 AI 答疑仅生成一条待发送的题目引用。 */
    @Test
    public void mistakeDetailOpensChatWithAnUnsentQuestionReference() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        UiAutomation ui = uiAutomation();
        try (DatabaseHelper db = new DatabaseHelper(context)) {
            long questionId = db.findQuestions("Java中，哪个关键字用于定义类",
                    Collections.emptyList(), Collections.singletonList(0)).get(0).getId();
            SQLiteDatabase sqlite = db.getWritableDatabase();
            ContentValues record = new ContentValues();
            record.put("question_id", questionId);
            long mistakeId = sqlite.insertOrThrow(DatabaseHelper.TABLE_MISTAKES, null, record);
            int sessionCount = db.getAiSessionsList().size();
            Intent intent = new Intent(context, MistakeDetailActivity.class)
                    .putExtra("mistake_id", mistakeId)
                    .putExtra("question_id", questionId);
            try (ActivityScenario<MistakeDetailActivity> scenario = ActivityScenario.launch(intent)) {
                click(findId(ui, "ai_help_button"));
                assertEquals("新会话", text(findId(ui, "chat_title")));
                await(ui, node -> text(node).startsWith("引用 · Java中，哪个关键字用于定义类"));
                findId(ui, "send_button");
                assertEquals(sessionCount, db.getAiSessionsList().size());
                click(findId(ui, "back_button"));
                findId(ui, "ai_help_button");
                assertEquals(androidx.lifecycle.Lifecycle.State.RESUMED, scenario.getState());
            } finally {
                sqlite.delete(DatabaseHelper.TABLE_MISTAKES, "_id=?", new String[]{String.valueOf(mistakeId)});
            }
        }
    }

    /** 验证选题弹窗默认可浏览，并能组合题型、标签和关键词。 */
    @Test
    public void questionPickerBrowsesWithoutKeywordAndCombinesFilters() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        UiAutomation ui = uiAutomation();
        try (DatabaseHelper db = new DatabaseHelper(context)) {
            SQLiteDatabase sqlite = db.getWritableDatabase();
            String tagAName = "筛选甲 " + UUID.randomUUID().toString().substring(0, 8);
            String tagBName = "筛选乙 " + UUID.randomUUID().toString().substring(0, 8);
            long tagA = insertTag(sqlite, tagAName);
            long tagB = insertTag(sqlite, tagBName);
            String firstText = tagAName + " 单选";
            long first = insertQuestion(sqlite, firstText, 0, tagA, tagB);
            long second = insertQuestion(sqlite, tagBName + " 判断", 2, tagA);
            String outsideText = tagBName + " 单选";
            long outside = insertQuestion(sqlite, outsideText, 0, tagB);
            try (ActivityScenario<AiChatActivity> scenario = ActivityScenario.launch(AiChatActivity.class)) {
                click(findId(ui, "select_question_button"));
                await(ui, viewId("question_text").and(node -> text(node).equals(outsideText)));

                click(findId(ui, "ai_tag_filter"));
                click(await(ui, node -> text(node).equals(tagAName)));
                click(await(ui, node -> text(node).equals(tagBName)));
                click(await(ui, node -> text(node).equals("确认")));
                await(ui, viewId("ai_tag_filter").and(node -> text(node).contains("已选 2 个")));
                await(ui, viewId("result_count_text").and(node -> text(node).contains("3 道题")));
                click(await(ui, node -> text(node).equals("单选题")));
                await(ui, viewId("result_count_text").and(node -> text(node).contains("2 道题")));
                click(await(ui, node -> text(node).equals("判断题")));
                await(ui, viewId("result_count_text").and(node -> text(node).contains("3 道题")));
                click(await(ui, node -> text(node).equals("单选题")));
                await(ui, viewId("result_count_text").and(node -> text(node).contains("1 道题")));
                click(await(ui, node -> text(node).equals("全部题型")));
                await(ui, viewId("result_count_text").and(node -> text(node).contains("3 道题")));

                click(findId(ui, "ai_tag_filter"));
                click(await(ui, node -> text(node).equals(tagBName) && node.isChecked()));
                await(ui, node -> text(node).equals(tagBName) && !node.isChecked());
                click(await(ui, node -> text(node).equals("确认")));
                assertTrue(text(findId(ui, "ai_tag_filter")), text(findId(ui, "ai_tag_filter")).contains(tagAName));
                click(await(ui, node -> text(node).equals("单选题")));
                await(ui, viewId("result_count_text").and(node -> text(node).contains("1 道题")));
                await(ui, viewId("question_text").and(node -> text(node).equals(firstText)));

                setText(findId(ui, "search_input"), "无匹配关键词");
                click(findId(ui, "search_button"));
                await(ui, viewId("result_count_text").and(node -> text(node).equals("未找到相关题目")));
                setText(findId(ui, "search_input"), "");
                click(findId(ui, "search_button"));
                await(ui, viewId("result_count_text").and(node -> text(node).contains("1 道题")));
                click(await(ui, viewId("question_text").and(node -> text(node).equals(firstText))));
                await(ui, node -> text(node).equals("引用 · " + firstText));
            } finally {
                for (long id : new long[]{first, second, outside}) {
                    String[] args = {String.valueOf(id)};
                    sqlite.delete(DatabaseHelper.TABLE_QUESTION_TAG, "question_id=?", args);
                    sqlite.delete(DatabaseHelper.TABLE_QUESTIONS, "_id=?", args);
                }
                sqlite.delete(DatabaseHelper.TABLE_TAGS, "_id IN (?,?)",
                        new String[]{String.valueOf(tagA), String.valueOf(tagB)});
            }
        }
    }

    /** 为测试题库插入一条标签并返回 ID。 */
    private static long insertTag(SQLiteDatabase db, String name) {
        ContentValues tag = new ContentValues();
        tag.put("tag_name", name);
        return db.insertOrThrow(DatabaseHelper.TABLE_TAGS, null, tag);
    }

    /** 为选题测试插入指定题型的题目，并写入其标签关系。 */
    private static long insertQuestion(SQLiteDatabase db, String text, int type, long... tagIds) {
        ContentValues question = new ContentValues();
        question.put("question_text", text);
        question.put("question_type", type);
        question.put("answer", "A");
        long questionId = db.insertOrThrow(DatabaseHelper.TABLE_QUESTIONS, null, question);
        for (long tagId : tagIds) {
            ContentValues relation = new ContentValues();
            relation.put("question_id", questionId);
            relation.put("tag_id", tagId);
            db.insertOrThrow(DatabaseHelper.TABLE_QUESTION_TAG, null, relation);
        }
        return questionId;
    }

    /** 获取用于读取控件树和执行操作的设备自动化对象。 */
    private static UiAutomation uiAutomation() {
        UiAutomation ui = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        AccessibilityServiceInfo info = ui.getServiceInfo();
        info.flags |= AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
        ui.setServiceInfo(info);
        return ui;
    }

    /** 在选题界面输入关键词并提交搜索。 */
    private void searchForQuestion(UiAutomation ui, String query) {
        click(findId(ui, "select_question_button"));
        setText(findId(ui, "search_input"), query);
        click(findId(ui, "search_button"));
    }

    /** 用无障碍动作设置指定输入框的文字。 */
    private static void setText(AccessibilityNodeInfo node, String value) {
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value);
        assertTrue(node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args));
    }

    /** 对指定无障碍节点执行点击操作。 */
    private static void click(AccessibilityNodeInfo node) {
        while (node != null && !node.isClickable()) {
            node = node.getParent();
        }
        assertNotNull("Missing clickable view", node);
        assertTrue(node.performAction(AccessibilityNodeInfo.ACTION_CLICK));
    }

    /** 从节点读取可供断言的显示文字。 */
    private static String text(AccessibilityNodeInfo node) {
        return node.getText() == null ? "" : node.getText().toString();
    }

    /** 构造按资源 ID 匹配控件的查找条件。 */
    private static Predicate<AccessibilityNodeInfo> viewId(String id) {
        return node -> node.getViewIdResourceName() != null && node.getViewIdResourceName().endsWith(":id/" + id);
    }

    /** 等待并查找具有指定资源 ID 的控件。 */
    private static AccessibilityNodeInfo findId(UiAutomation ui, String id) {
        return await(ui, viewId(id));
    }

    /** 轮询当前界面控件树，等待符合条件的元素出现。 */
    private static AccessibilityNodeInfo await(UiAutomation ui, Predicate<AccessibilityNodeInfo> predicate) {
        long deadline = SystemClock.uptimeMillis() + 5000;
        do {
            AccessibilityNodeInfo found = find(ui.getRootInActiveWindow(), predicate);
            if (found != null) {
                return found;
            }
            SystemClock.sleep(100);
        } while (SystemClock.uptimeMillis() < deadline);
        throw new AssertionError("Expected visible view in active window");
    }

    /** 递归从当前节点及其子节点中查找匹配项。 */
    private static AccessibilityNodeInfo find(AccessibilityNodeInfo node, Predicate<AccessibilityNodeInfo> predicate) {
        if (node == null || node.isVisibleToUser() && predicate.test(node)) {
            return node;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = find(node.getChild(i), predicate);
            if (found != null) {
                return found;
            }
        }
        return null;
    }
}
