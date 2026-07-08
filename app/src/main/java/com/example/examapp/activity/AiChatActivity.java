package com.example.examapp.activity;

import android.content.Intent;
import android.os.Bundle;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.examapp.R;
import com.example.examapp.adapter.AiMessageAdapter;
import com.example.examapp.adapter.QuestionAdapter;
import com.example.examapp.ai.DeepSeekClient;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.model.AiMessage;
import com.example.examapp.model.AiSession;
import com.example.examapp.model.Question;

import java.util.ArrayList;
import java.util.List;

public class AiChatActivity extends AppCompatActivity {
    private static final long NO_SESSION = -1L;

    private ImageView backButton;
    private Button settingsButton;
    private Button historyButton;
    private EditText searchInput;
    private Button searchButton;
    private TextView resultCountText;
    private TextView selectedQuestionText;
    private RecyclerView resultRecyclerView;
    private RecyclerView chatRecyclerView;
    private TextView aiStatusText;
    private EditText questionInput;
    private Button sendButton;

    private DatabaseHelper dbHelper;
    private DeepSeekClient deepSeekClient;
    private List<Question> searchResults;
    private QuestionAdapter questionAdapter;
    private List<AiMessage> chatMessages;
    private AiMessageAdapter messageAdapter;
    private Question selectedQuestion;
    private long currentSessionId = NO_SESSION;
    private boolean requesting = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ai_chat);

        initViews();
        initData();
        setupListeners();

        long sessionId = getIntent().getLongExtra("session_id", NO_SESSION);
        if (sessionId != NO_SESSION) {
            loadSession(sessionId);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateKeyStatus();
    }

    private void initViews() {
        backButton = findViewById(R.id.back_button);
        settingsButton = findViewById(R.id.settings_button);
        historyButton = findViewById(R.id.history_button);
        searchInput = findViewById(R.id.search_input);
        searchButton = findViewById(R.id.search_button);
        resultCountText = findViewById(R.id.result_count_text);
        selectedQuestionText = findViewById(R.id.selected_question_text);
        resultRecyclerView = findViewById(R.id.result_recycler_view);
        chatRecyclerView = findViewById(R.id.chat_recycler_view);
        aiStatusText = findViewById(R.id.ai_status_text);
        questionInput = findViewById(R.id.question_input);
        sendButton = findViewById(R.id.send_button);
    }

    private void initData() {
        dbHelper = new DatabaseHelper(this);
        deepSeekClient = DeepSeekClient.getInstance();
        searchResults = new ArrayList<>();
        chatMessages = new ArrayList<>();

        questionAdapter = new QuestionAdapter(this, searchResults, this::selectQuestion);
        resultRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        resultRecyclerView.setAdapter(questionAdapter);

        messageAdapter = new AiMessageAdapter(this, chatMessages);
        chatRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        chatRecyclerView.setAdapter(messageAdapter);
    }

    private void setupListeners() {
        backButton.setOnClickListener(v -> finish());
        settingsButton.setOnClickListener(v -> startActivity(new Intent(this, AiSettingsActivity.class)));
        historyButton.setOnClickListener(v -> startActivity(new Intent(this, AiHistoryActivity.class)));
        searchButton.setOnClickListener(v -> performSearch());
        sendButton.setOnClickListener(v -> sendManualQuestion());

        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                performSearch();
                return true;
            }
            return false;
        });
    }

    private void performSearch() {
        String keyword = searchInput.getText().toString().trim();
        if (keyword.isEmpty()) {
            Toast.makeText(this, "请输入搜索关键词", Toast.LENGTH_SHORT).show();
            return;
        }

        searchResults.clear();
        searchResults.addAll(dbHelper.searchQuestions(keyword));
        questionAdapter.notifyDataSetChanged();
        resultCountText.setText("找到 " + searchResults.size() + " 条结果");

        if (searchResults.isEmpty()) {
            Toast.makeText(this, "未找到相关题目", Toast.LENGTH_SHORT).show();
        }
    }

    private void selectQuestion(Question question) {
        selectedQuestion = question;
        currentSessionId = NO_SESSION;
        chatMessages.clear();
        messageAdapter.notifyDataSetChanged();
        selectedQuestionText.setText("已选择：" + shorten(question.getQuestionText(), 60));
        questionInput.setText("");
        sendQuestionToAi("请解析这道题，并说明正确答案为什么成立。", true);
    }

    private void sendManualQuestion() {
        String userQuestion = questionInput.getText().toString().trim();
        if (userQuestion.isEmpty()) {
            Toast.makeText(this, "请输入要问 AI 的问题", Toast.LENGTH_SHORT).show();
            return;
        }
        sendQuestionToAi(userQuestion, false);
        questionInput.setText("");
    }

    private void sendQuestionToAi(String userQuestion, boolean autoExplain) {
        if (selectedQuestion == null) {
            selectedQuestionText.setText("通用问答：未绑定题目");
        }
        if (requesting) {
            Toast.makeText(this, "AI 正在回答，请稍等", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!DeepSeekClient.hasApiKey(this)) {
            Toast.makeText(this, "请先配置 DeepSeek API Key", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, AiSettingsActivity.class));
            return;
        }

        long sessionId = ensureSession(userQuestion);
        List<AiMessage> history = new ArrayList<>(chatMessages);
        addMessage(AiMessage.ROLE_USER, userQuestion, -1, -1);
        dbHelper.insertAiMessage(sessionId, AiMessage.ROLE_USER, userQuestion, null, null);
        setRequesting(true, autoExplain ? "AI 正在生成解析..." : "AI 正在回答...");

        deepSeekClient.askQuestion(this, selectedQuestion, history, userQuestion, new DeepSeekClient.Callback<String>() {
            @Override
            public void onSuccess(String result) {
                addMessage(AiMessage.ROLE_ASSISTANT, result, -1, -1);
                dbHelper.insertAiMessage(sessionId, AiMessage.ROLE_ASSISTANT, result, null, null);
                setRequesting(false, "");
            }

            @Override
            public void onError(String message) {
                String errorText = "AI 请求失败：" + message;
                addMessage(AiMessage.ROLE_ASSISTANT, errorText, -1, -1);
                dbHelper.insertAiMessage(sessionId, AiMessage.ROLE_ASSISTANT, errorText, null, null);
                setRequesting(false, errorText);
            }
        });
    }

    private long ensureSession(String firstQuestion) {
        if (currentSessionId != NO_SESSION) {
            return currentSessionId;
        }
        long questionId = selectedQuestion == null ? -1 : selectedQuestion.getId();
        String titleSource = selectedQuestion == null ? firstQuestion : selectedQuestion.getQuestionText();
        currentSessionId = dbHelper.insertAiSession("home", questionId,
                "AI：" + shorten(titleSource, 32));
        return currentSessionId;
    }

    private void loadSession(long sessionId) {
        AiSession session = dbHelper.getAiSession(sessionId);
        if (session == null) {
            Toast.makeText(this, "历史记录不存在", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        currentSessionId = session.getId();
        selectedQuestion = dbHelper.getQuestionById(session.getQuestionId());
        selectedQuestionText.setText(selectedQuestion == null ? "通用问答：" + session.getTitle() : "已选择：" + session.getTitle());
        chatMessages.clear();
        chatMessages.addAll(dbHelper.getAiMessagesList(sessionId));
        messageAdapter.notifyDataSetChanged();
        scrollChatToBottom();
    }

    private void addMessage(String role, String content, int score, int isCorrect) {
        AiMessage message = new AiMessage();
        message.setRole(role);
        message.setContent(content);
        message.setScore(score);
        message.setIsCorrect(isCorrect);
        message.setCreateTime(System.currentTimeMillis());
        chatMessages.add(message);
        messageAdapter.notifyItemInserted(chatMessages.size() - 1);
        scrollChatToBottom();
    }

    private void setRequesting(boolean requesting, String status) {
        this.requesting = requesting;
        sendButton.setEnabled(!requesting);
        searchButton.setEnabled(!requesting);
        aiStatusText.setText(status == null ? "" : status);
    }

    private void updateKeyStatus() {
        if (!DeepSeekClient.hasApiKey(this)) {
            aiStatusText.setText("未配置 DeepSeek API Key，首次使用请先点右上角设置");
        } else if (!requesting && aiStatusText.getText().toString().contains("未配置")) {
            aiStatusText.setText("");
        }
    }

    private void scrollChatToBottom() {
        if (!chatMessages.isEmpty()) {
            chatRecyclerView.scrollToPosition(chatMessages.size() - 1);
        }
    }

    private String shorten(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        String text = value.trim().replace("\n", " ");
        return text.length() > maxLength ? text.substring(0, maxLength) + "..." : text;
    }
}
