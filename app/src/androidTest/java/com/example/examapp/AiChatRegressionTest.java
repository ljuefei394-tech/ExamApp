package com.example.examapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.UiAutomation;
import android.content.Context;
import android.content.ContextWrapper;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.example.examapp.activity.AiChatActivity;
import com.example.examapp.ai.AiPromptBuilder;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.model.AiMessage;

import org.json.JSONArray;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

@RunWith(AndroidJUnit4.class)
public class AiChatRegressionTest {
    @Test
    public void upgradingPreservesHistoryAndStoresMultipleQuestionSnapshots() throws Exception {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File file = File.createTempFile("examapp-history-", ".db", app.getCacheDir());
        Context isolatedDatabase = new ContextWrapper(app) {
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

    @Test
    public void selectingQuestionsKeepsDraftAndHistoryReturnsToSameChat() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        UiAutomation ui = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        AccessibilityServiceInfo info = ui.getServiceInfo();
        info.flags |= AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
        ui.setServiceInfo(info);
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

    private void searchForQuestion(UiAutomation ui, String query) {
        click(findId(ui, "select_question_button"));
        setText(findId(ui, "search_input"), query);
        click(findId(ui, "search_button"));
    }

    private static void setText(AccessibilityNodeInfo node, String value) {
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value);
        assertTrue(node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args));
    }

    private static void click(AccessibilityNodeInfo node) {
        while (node != null && !node.isClickable()) {
            node = node.getParent();
        }
        assertNotNull("Missing clickable view", node);
        assertTrue(node.performAction(AccessibilityNodeInfo.ACTION_CLICK));
    }

    private static String text(AccessibilityNodeInfo node) {
        return node.getText() == null ? "" : node.getText().toString();
    }

    private static Predicate<AccessibilityNodeInfo> viewId(String id) {
        return node -> node.getViewIdResourceName() != null && node.getViewIdResourceName().endsWith(":id/" + id);
    }

    private static AccessibilityNodeInfo findId(UiAutomation ui, String id) {
        return await(ui, viewId(id));
    }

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
