package com.example.examapp.activity;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.examapp.R;
import com.example.examapp.adapter.AiMessageAdapter;
import com.example.examapp.ai.AiPromptBuilder;
import com.example.examapp.ai.DeepSeekClient;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.model.AiMessage;
import com.example.examapp.model.AiSession;
import com.example.examapp.model.Question;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 首页 AI 聊天页面。管理当前会话、未发送草稿及引用题目，并把已发送内容放进本地会话历史。
 * 正在进行的请求由 ChatRequest 保存，Activity 重建后可以继续观察结果。
 */
public class AiChatActivity extends AppCompatActivity {
    static final String EXTRA_DRAFT_QUESTION_ID = "draft_question_id";
    private static final long NO_SESSION = -1L;
    private static final String STATE_SESSION_ID = "session_id";
    private static final String STATE_DRAFT_QUESTIONS = "draft_questions";

    private final List<AiMessage> chatMessages = new ArrayList<>();
    private final List<Question> draftQuestions = new ArrayList<>();
    private long currentSessionId = NO_SESSION;
    private final ActivityResultLauncher<Intent> historyLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                refreshSession();
                Intent selection = result.getData();
                if (result.getResultCode() != RESULT_OK || selection == null) {
                    return;
                }
                long sessionId = selection.getLongExtra(AiHistoryActivity.EXTRA_SESSION_ID, currentSessionId);
                if (sessionId != currentSessionId) {
                    confirmDiscardDraft(() -> switchSession(sessionId));
                }
            });

    private TextView titleText;
    private TextView statusText;
    private EditText questionInput;
    private HorizontalScrollView draftReferences;
    private LinearLayout draftReferenceRow;
    private Button sendButton;
    private Button historyButton;
    private Button newSessionButton;
    private Button selectQuestionButton;
    private RecyclerView chatRecyclerView;
    private AiMessageAdapter messageAdapter;
    private AiQuestionPickerDialog questionPicker;
    private DatabaseHelper dbHelper;
    private ChatRequest request;
    private OnBackPressedCallback busyBack;

    /** 初始化会话、草稿区和请求状态观察，恢复重建前的页面状态。 */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ai_chat);
        dbHelper = new DatabaseHelper(getApplicationContext());
        request = new ViewModelProvider(this).get(ChatRequest.class);

        titleText = findViewById(R.id.chat_title);
        statusText = findViewById(R.id.ai_status_text);
        questionInput = findViewById(R.id.question_input);
        draftReferences = findViewById(R.id.draft_references);
        draftReferenceRow = findViewById(R.id.draft_reference_row);
        sendButton = findViewById(R.id.send_button);
        historyButton = findViewById(R.id.history_button);
        newSessionButton = findViewById(R.id.new_session_button);
        selectQuestionButton = findViewById(R.id.select_question_button);
        chatRecyclerView = findViewById(R.id.chat_recycler_view);
        messageAdapter = new AiMessageAdapter(this, chatMessages);
        chatRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        chatRecyclerView.setAdapter(messageAdapter);

        busyBack = new OnBackPressedCallback(false) {
            /** 请求进行中处理返回动作，避免误退出当前问答。 */
            @Override
            public void handleOnBackPressed() {
                Toast.makeText(AiChatActivity.this, "AI 正在回答，请稍等", Toast.LENGTH_SHORT).show();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, busyBack);
        findViewById(R.id.back_button).setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        findViewById(R.id.settings_button).setOnClickListener(v -> startActivity(new Intent(this, AiSettingsActivity.class)));
        historyButton.setOnClickListener(v -> historyLauncher.launch(new Intent(this, AiHistoryActivity.class)));
        newSessionButton.setOnClickListener(v -> confirmDiscardDraft(() -> switchSession(NO_SESSION)));
        questionPicker = new AiQuestionPickerDialog(this, dbHelper, this::addDraftQuestion);
        selectQuestionButton.setOnClickListener(v -> questionPicker.show());
        sendButton.setOnClickListener(v -> sendQuestion());

        if (savedInstanceState != null) {
            currentSessionId = savedInstanceState.getLong(STATE_SESSION_ID, NO_SESSION);
            long[] draftIds = savedInstanceState.getLongArray(STATE_DRAFT_QUESTIONS);
            if (draftIds != null) {
                for (long id : draftIds) {
                    Question question = dbHelper.getQuestionById(id);
                    if (question != null) {
                        draftQuestions.add(question);
                    }
                }
            }
        } else if (getIntent().hasExtra(EXTRA_DRAFT_QUESTION_ID)) {
            long questionId = getIntent().getLongExtra(EXTRA_DRAFT_QUESTION_ID, -1L);
            Question question = dbHelper.getQuestionById(questionId);
            if (question != null) {
                draftQuestions.add(question);
            } else {
                Toast.makeText(this, R.string.ai_reference_missing, Toast.LENGTH_SHORT).show();
            }
        }
        renderDraftReferences();
        refreshSession();
        request.status.observe(this, status -> {
            if (status != null) {
                refreshSession();
            }
            renderRequestStatus();
        });
    }

    /** 页面重新可见时刷新密钥和请求状态的提示。 */
    @Override
    protected void onResume() {
        super.onResume();
        renderRequestStatus();
    }

    /** 销毁聊天页面时关闭选题弹窗。 */
    @Override
    protected void onDestroy() {
        questionPicker.dismiss();
        super.onDestroy();
    }

    /** 保存当前会话 ID、草稿题目及需要恢复的输入状态。 */
    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putLong(STATE_SESSION_ID, currentSessionId);
        long[] questionIds = new long[draftQuestions.size()];
        for (int i = 0; i < draftQuestions.size(); i++) {
            questionIds[i] = draftQuestions.get(i).getId();
        }
        outState.putLongArray(STATE_DRAFT_QUESTIONS, questionIds);
    }

    /** 将所选题目加入未发送草稿，并避免同题重复引用。 */
    private void addDraftQuestion(Question question) {
        for (Question existing : draftQuestions) {
            if (existing.getId() == question.getId()) {
                Toast.makeText(this, "这道题已引用", Toast.LENGTH_SHORT).show();
                return;
            }
        }
        draftQuestions.add(question);
        renderDraftReferences();
        draftReferences.post(() -> draftReferences.smoothScrollTo(draftReferenceRow.getWidth(), 0));
    }

    /** 把当前草稿题目显示为引用条目，并绑定移除或预览操作。 */
    private void renderDraftReferences() {
        draftReferenceRow.removeAllViews();
        draftReferences.setVisibility(draftQuestions.isEmpty() ? View.GONE : View.VISIBLE);
        float density = getResources().getDisplayMetrics().density;
        int chipMarginEnd = (int) (8 * density);
        int aiTextColor = ContextCompat.getColor(this, R.color.paper_ai);
        for (Question question : draftQuestions) {
            LinearLayout chip = new LinearLayout(this);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setBackgroundResource(R.drawable.bg_paper_pill_ai);
            LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            chipParams.setMarginEnd(chipMarginEnd);
            chip.setLayoutParams(chipParams);

            Button preview = new Button(this, null, android.R.attr.borderlessButtonStyle);
            preview.setText(getString(R.string.ai_draft_reference, question.getQuestionText()));
            preview.setTextColor(aiTextColor);
            preview.setTextSize(12);
            preview.setAllCaps(false);
            preview.setMinHeight(0);
            preview.setMinimumHeight(0);
            preview.setPadding((int) (12 * density), (int) (6 * density), (int) (4 * density), (int) (6 * density));
            preview.setMaxWidth((int) (220 * density));
            preview.setSingleLine(true);
            preview.setEllipsize(TextUtils.TruncateAt.END);
            preview.setOnClickListener(v -> questionPicker.preview(question));

            Button remove = new Button(this, null, android.R.attr.borderlessButtonStyle);
            remove.setText("×");
            remove.setTextColor(aiTextColor);
            remove.setTextSize(14);
            remove.setContentDescription(getString(R.string.ai_remove_reference, question.getQuestionText()));
            remove.setMinWidth(0);
            remove.setMinimumWidth(0);
            remove.setMinHeight(0);
            remove.setMinimumHeight(0);
            remove.setPadding((int) (6 * density), (int) (6 * density), (int) (10 * density), (int) (6 * density));
            remove.setOnClickListener(v -> {
                draftQuestions.remove(question);
                renderDraftReferences();
            });
            chip.addView(preview);
            chip.addView(remove);
            draftReferenceRow.addView(chip);
        }
    }

    /** 把引用题目转成消息快照并先保存，再清空草稿。历史列表在保存本次消息前截取。 */
    private void sendQuestion() {
        // 先确认当前可发送。正在等待回复、草稿为空或缺少密钥时均不发请求。
        if (request.status.getValue() == null) {
            return;
        }
        String text = questionInput.getText().toString().trim();
        if (text.isEmpty() && draftQuestions.isEmpty()) {
            questionInput.setError("请输入提问或引用题目");
            return;
        }
        if (!DeepSeekClient.hasApiKey(this)) {
            startActivity(new Intent(this, AiSettingsActivity.class));
            return;
        }

        // 保存发送时的题目文字快照，历史引用随本条消息保存。
        List<String> references = new ArrayList<>();
        for (Question question : draftQuestions) {
            references.add(AiPromptBuilder.buildQuestionContext(question, null));
        }
        AiMessage message = new AiMessage();
        message.setRole(AiMessage.ROLE_USER);
        message.setContent(text.isEmpty() ? "请讲解引用的题目。" : text);
        message.setQuestionReferences(references);

        // 先取旧消息，再保存本次提问，避免同一条提问重复进入请求。
        List<AiMessage> history = new ArrayList<>(chatMessages);
        if (currentSessionId == NO_SESSION) {
            String title = text.isEmpty() ? draftQuestions.get(0).getQuestionText() : text;
            currentSessionId = dbHelper.createAiSessionWithMessage(title, message);
            if (currentSessionId == NO_SESSION) {
                showSaveFailure();
                return;
            }
        } else if (dbHelper.insertAiMessage(currentSessionId, message) == -1) {
            showSaveFailure();
            return;
        }
        // 本地保存成功后才清空草稿并发起异步问答。
        clearDraft();
        refreshSession();
        request.send(getApplicationContext(), dbHelper, currentSessionId, history, message);
    }

    /** 提示会话或消息写入失败，保留草稿供重试。 */
    private void showSaveFailure() {
        Toast.makeText(this, "消息保存失败，请重试", Toast.LENGTH_SHORT).show();
    }

    /** 当草稿包含未提交内容时，等待确认后再执行切换操作。 */
    private void confirmDiscardDraft(Runnable action) {
        if (draftQuestions.isEmpty() && questionInput.getText().toString().trim().isEmpty()) {
            action.run();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("放弃当前草稿？")
                .setMessage("未发送的提问和题目引用将被清空。")
                .setNegativeButton("继续编辑", null)
                .setPositiveButton("放弃草稿", (dialog, which) -> action.run())
                .show();
    }

    /** 清空已处理的输入文字和题目引用，并重新渲染草稿区。 */
    private void clearDraft() {
        draftQuestions.clear();
        questionInput.setText("");
        renderDraftReferences();
    }

    /** 切换到用户选择的会话并重新加载其消息。 */
    private void switchSession(long sessionId) {
        clearDraft();
        currentSessionId = sessionId;
        request.status.setValue("");
    }

    /** 读取当前会话消息，补齐旧引用显示并刷新聊天列表。 */
    private void refreshSession() {
        AiSession session = currentSessionId == NO_SESSION ? null : dbHelper.getAiSession(currentSessionId);
        if (session == null) {
            currentSessionId = NO_SESSION;
        }
        titleText.setText(session == null ? "新会话" : session.getTitle());
        chatMessages.clear();
        if (session != null) {
            chatMessages.addAll(dbHelper.getAiMessagesList(currentSessionId));
            restoreLegacyReference(session);
        }
        messageAdapter.notifyDataSetChanged();
        if (!chatMessages.isEmpty()) {
            chatRecyclerView.scrollToPosition(chatMessages.size() - 1);
        }
    }

    /** 兼容只保存题目 ID 的旧会话，从现有题库补充首条消息的显示内容。 */
    private void restoreLegacyReference(AiSession session) {
        if (session.getQuestionId() <= 0 || chatMessages.isEmpty()) {
            return;
        }
        AiMessage firstMessage = chatMessages.get(0);
        if (!AiMessage.ROLE_USER.equals(firstMessage.getRole()) || !firstMessage.getQuestionReferences().isEmpty()) {
            return;
        }
        Question question = dbHelper.getQuestionById(session.getQuestionId());
        if (question != null) {
            // Older sessions only stored a question ID. Show the current bank entry as a legacy reference.
            firstMessage.setQuestionReferences(Collections.singletonList(
                    "旧会话关联题目（来自当前题库）\n" + AiPromptBuilder.buildQuestionContext(question, null)));
        }
    }

    /** 根据请求状态刷新按钮可用性和等待、失败或密钥提示。 */
    private void renderRequestStatus() {
        String status = request.status.getValue();
        boolean waiting = status == null;
        busyBack.setEnabled(waiting);
        sendButton.setEnabled(!waiting);
        newSessionButton.setEnabled(!waiting);
        historyButton.setEnabled(!waiting);
        selectQuestionButton.setEnabled(!waiting);
        if (waiting) {
            statusText.setText("AI 正在回答…");
        } else if (!status.isEmpty()) {
            statusText.setText(status);
        } else {
            statusText.setText(DeepSeekClient.hasApiKey(this) ? "" : "请先在设置中配置 DeepSeek API Key");
        }
    }

    /** null 表示请求中，空字符串表示空闲或成功，其他内容为失败提示。 */
    public static class ChatRequest extends ViewModel {
        private final MutableLiveData<String> status = new MutableLiveData<>("");

        /** 启动异步问答，绑定发起时的会话和历史以便回包写入。 */
        private void send(Context context, DatabaseHelper dbHelper, long sessionId,
                          List<AiMessage> history, AiMessage message) {
            status.setValue(null);
            DeepSeekClient.getInstance().askQuestion(context, null, history,
                    AiPromptBuilder.buildMessageContent(message), new DeepSeekClient.Callback<String>() {
                        /** 将助手回复写入当前请求对应的会话，并通知页面刷新。 */
                        @Override
                        public void onSuccess(String result) {
                            long id = dbHelper.insertAiMessage(sessionId, AiMessage.ROLE_ASSISTANT, result, null, null);
                            status.setValue(id == -1 ? "回复保存失败" : "");
                        }

                        /** 通过可观察状态公布请求失败信息，恢复页面的发送入口。 */
                        @Override
                        public void onError(String error) {
                            status.setValue("AI 请求失败：" + error);
                        }
                    });
        }
    }
}
