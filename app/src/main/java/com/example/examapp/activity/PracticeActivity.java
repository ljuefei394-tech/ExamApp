package com.example.examapp.activity;

import android.os.Bundle;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.view.View;
import android.content.Intent;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import com.example.examapp.R;
import com.example.examapp.ai.DeepSeekClient;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.model.AiMessage;
import com.example.examapp.model.AiScoreResult;
import com.example.examapp.model.Question;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.example.examapp.utils.QuestionSelection;

public class PracticeActivity extends AppCompatActivity {

    private TextView questionNumberText;
    private TextView questionText;
    private TextView typeText;
    private ImageView practiceBackButton;
    private ProgressBar practiceProgressBar;
    private LinearLayout optionsContainer;
    private CheckBox option1, option2, option3, option4;
    private RadioGroup judgeAnswerGroup;
    private RadioButton judgeTrue, judgeFalse;
    private EditText fillAnswerInput;
    private EditText essayAnswerInput;
    private LinearLayout answerFeedbackContainer;
    private TextView answerResultText;
    private TextView correctAnswerText;
    private TextView explanationText;
    private LinearLayout aiPanel;
    private TextView aiStatusText;
    private TextView aiScoreText;
    private TextView aiAnswerText;
    private Switch aiEnableSwitch;
    private EditText aiQuestionInput;
    private Button aiSendButton;
    private Button aiRetryButton;
    private Button prevButton, nextButton, submitButton;

    private DatabaseHelper dbHelper;
    private DeepSeekClient deepSeekClient;
    private List<Question> questionList;
    private List<String> userAnswers;
    private List<Boolean> isCorrectList;
    private List<Long> aiSessionIds;
    private int currentIndex = 0;
    private int questionCount;
    private List<Integer> questionTypes;
    private boolean isRandom;
    private String selectedTags;
    private String customQuestionIds;
    private boolean isAnswerShown = false;
    private boolean isUpdatingOptionChecks = false;
    private final List<FeedbackState> feedback = new ArrayList<>();
    private boolean renderingAi;

    private static class FeedbackState {
        boolean submitted;
        boolean aiEnabled;
        boolean scoring;
        boolean asking;
        String status;
        String score = "";
        String conversation = "";
        String retry;
        String draft = "";

        void append(String message) {
            conversation = conversation.isEmpty() ? message : conversation + "\n\n" + message;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_practice);

        questionCount = getIntent().getIntExtra("question_count", 10);
        
        // 接收多选题型参数
        String typesStr = getIntent().getStringExtra("question_types");
        questionTypes = new ArrayList<>();
        if (typesStr != null && !typesStr.isEmpty()) {
            String[] typeArray = typesStr.split(",");
            for (String type : typeArray) {
                try {
                    questionTypes.add(Integer.parseInt(type.trim()));
                } catch (NumberFormatException e) {
                    e.printStackTrace();
                }
            }
        } else {
            // 如果没有传递题型，默认全部题型
            questionTypes.add(-1);
        }
        
        isRandom = getIntent().getBooleanExtra("is_random", true);
        selectedTags = getIntent().getStringExtra("selected_tags");
        customQuestionIds = getIntent().getStringExtra("custom_question_ids");

        initViews();
        initData();
        loadQuestions();
        if (isFinishing()) return;

        if (questionList.isEmpty()) {
            Toast.makeText(this, "没有可练习的题目", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        displayCurrentQuestion();
    }

    private void initViews() {
        questionNumberText = findViewById(R.id.question_number);
        questionText = findViewById(R.id.question_text);
        typeText = findViewById(R.id.type_text);
        practiceBackButton = findViewById(R.id.practice_back_button);
        practiceProgressBar = findViewById(R.id.practice_progress_bar);
        if (practiceBackButton != null) {
            practiceBackButton.setOnClickListener(v -> finish());
        }
        optionsContainer = findViewById(R.id.options_container);
        option1 = findViewById(R.id.option1);
        option2 = findViewById(R.id.option2);
        option3 = findViewById(R.id.option3);
        option4 = findViewById(R.id.option4);
        judgeAnswerGroup = findViewById(R.id.judge_answer_group);
        judgeTrue = findViewById(R.id.judge_true);
        judgeFalse = findViewById(R.id.judge_false);
        fillAnswerInput = findViewById(R.id.fill_answer_input);
        essayAnswerInput = findViewById(R.id.essay_answer_input);
        answerFeedbackContainer = findViewById(R.id.answer_feedback_container);
        answerResultText = findViewById(R.id.answer_result_text);
        correctAnswerText = findViewById(R.id.correct_answer_text);
        explanationText = findViewById(R.id.explanation_text);
        aiPanel = findViewById(R.id.ai_panel);
        aiStatusText = findViewById(R.id.ai_status_text);
        aiScoreText = findViewById(R.id.ai_score_text);
        aiAnswerText = findViewById(R.id.ai_answer_text);
        aiEnableSwitch = findViewById(R.id.ai_enable_switch);
        aiQuestionInput = findViewById(R.id.ai_question_input);
        aiSendButton = findViewById(R.id.ai_send_button);
        aiRetryButton = findViewById(R.id.ai_retry_button);
        prevButton = findViewById(R.id.prev_button);
        nextButton = findViewById(R.id.next_button);
        submitButton = findViewById(R.id.submit_button);

        setupOptionListeners();

        prevButton.setOnClickListener(v -> {
            if (!isAnswerShown) saveCurrentAnswer();
            if (currentIndex > 0) {
                rememberDraft();
                currentIndex--;
                displayCurrentQuestion();
            }
        });

        nextButton.setOnClickListener(v -> {
            if (!isAnswerShown) {
                saveCurrentAnswer();
                showAnswerFeedback();
                return;
            }
            if (currentIndex < questionList.size() - 1) {
                rememberDraft();
                currentIndex++;
                displayCurrentQuestion();
            }
        });

        submitButton.setOnClickListener(v -> {
            if (!isAnswerShown) {
                saveCurrentAnswer();
                showAnswerFeedback();
                return;
            }
            calculateResults();
        });

        aiSendButton.setOnClickListener(v -> sendPracticeAiQuestion());
        aiEnableSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (renderingAi || !isAnswerShown) return;
            FeedbackState state = feedback.get(currentIndex);
            state.aiEnabled = isChecked;
            if (!isChecked || state.scoring || state.asking) {
                return;
            }
            Question q = questionList.get(currentIndex);
            if (isObjectiveQuestion(q.getQuestionType())) {
                requestAiScore(currentIndex);
            } else {
                sendPracticeAiQuestion("请解析这道题，并说明正确答案为什么成立。");
            }
        });
        aiRetryButton.setOnClickListener(v -> {
            if (!DeepSeekClient.hasApiKey(this)) {
                startActivity(new Intent(this, AiSettingsActivity.class));
                return;
            }
            Question q = questionList.get(currentIndex);
            if (isObjectiveQuestion(q.getQuestionType())) {
                requestAiScore(currentIndex);
            } else {
                sendPracticeAiQuestion("请解析这道题，并说明正确答案为什么成立。");
            }
        });
    }

    private void setupOptionListeners() {
        CompoundButton.OnCheckedChangeListener optionListener = (buttonView, isChecked) -> {
            if (isUpdatingOptionChecks || !isChecked || questionList == null || questionList.isEmpty()) {
                return;
            }

            Question q = questionList.get(currentIndex);
            if (q.getQuestionType() != 0) {
                return;
            }

            isUpdatingOptionChecks = true;
            for (CheckBox option : getOptionCheckBoxes()) {
                if (option != buttonView) {
                    option.setChecked(false);
                }
            }
            isUpdatingOptionChecks = false;
        };

        option1.setOnCheckedChangeListener(optionListener);
        option2.setOnCheckedChangeListener(optionListener);
        option3.setOnCheckedChangeListener(optionListener);
        option4.setOnCheckedChangeListener(optionListener);
    }

    private void initData() {
        dbHelper = new DatabaseHelper(this);
        deepSeekClient = DeepSeekClient.getInstance();
        questionList = new ArrayList<>();
        userAnswers = new ArrayList<>();
        isCorrectList = new ArrayList<>();
        aiSessionIds = new ArrayList<>();
    }

    private void loadQuestions() {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        StringBuilder query = new StringBuilder();
        query.append("SELECT DISTINCT q._id, q.question_text, q.question_type, q.options, q.answer, q.explanation ")
                .append("FROM ").append(DatabaseHelper.TABLE_QUESTIONS).append(" q ");

        boolean hasWhereClause = false;

        if (customQuestionIds != null && !customQuestionIds.isEmpty()) {
            query.append("WHERE q._id IN (").append(customQuestionIds).append(")");
            hasWhereClause = true;
        } else if (selectedTags != null && !selectedTags.isEmpty()) {
            query.append("INNER JOIN ").append(DatabaseHelper.TABLE_QUESTION_TAG).append(" qt ")
                    .append("ON q._id = qt.question_id ")
                    .append("WHERE qt.tag_id IN (").append(selectedTags).append(")");
            hasWhereClause = true;
        }

        // 处理多选题型筛选
        if (!questionTypes.isEmpty() && !questionTypes.contains(-1)) {
            StringBuilder typeCondition = new StringBuilder();
            for (int i = 0; i < questionTypes.size(); i++) {
                if (i > 0) {
                    typeCondition.append(",");
                }
                typeCondition.append(questionTypes.get(i));
            }
            
            if (hasWhereClause) {
                query.append(" AND q.question_type IN (").append(typeCondition).append(")");
            } else {
                query.append(" WHERE q.question_type IN (").append(typeCondition).append(")");
            }
        }

        query.append(" ORDER BY q._id");

        Cursor cursor = db.rawQuery(query.toString(), null);
        List<Question> allQuestions = new ArrayList<>();
        while (cursor.moveToNext()) {
            Question q = new Question();
            q.setId(cursor.getLong(0));
            q.setQuestionText(cursor.getString(1));
            q.setQuestionType(cursor.getInt(2));
            String optionsStr = cursor.getString(3);
            if (optionsStr != null) {
                optionsStr = optionsStr.replace("[", "").replace("]", "").replace("\"", "");
                String[] opts = optionsStr.split(",");
                List<String> options = new ArrayList<>();
                for (String opt : opts) {
                    options.add(opt.trim());
                }
                q.setOptions(options);
            }
            q.setAnswer(cursor.getString(4));
            q.setExplanation(cursor.getString(5));
            allQuestions.add(q);
        }
        cursor.close();
        db.close();

        int[] typeCounts = getIntent().getIntArrayExtra("type_counts");
        if (customQuestionIds != null && !customQuestionIds.isEmpty()) {
            questionList.addAll(allQuestions);
        } else if (typeCounts != null) {
            questionList.addAll(QuestionSelection.selectByType(allQuestions, typeCounts, isRandom));
            if (questionList.size() != questionCount) {
                questionList.clear();
                Toast.makeText(this, "可用题目已变化，请重新设置题数", Toast.LENGTH_SHORT).show();
                finish();
            }
        } else if (isRandom) {
            Random random = new Random();
            List<Integer> indices = new ArrayList<>();
            for (int i = 0; i < allQuestions.size(); i++) {
                indices.add(i);
            }
            for (int i = 0; i < questionCount && i < allQuestions.size(); i++) {
                int randIndex = random.nextInt(indices.size());
                questionList.add(allQuestions.get(indices.get(randIndex)));
                indices.remove(randIndex);
            }
        } else {
            int count = Math.min(questionCount, allQuestions.size());
            for (int i = 0; i < count; i++) {
                questionList.add(allQuestions.get(i));
            }
        }

        for (int i = 0; i < questionList.size(); i++) {
            userAnswers.add("");
            isCorrectList.add(false);
            aiSessionIds.add(-1L);
            feedback.add(new FeedbackState());
        }
    }

    private void displayCurrentQuestion() {
        Question q = questionList.get(currentIndex);
        isAnswerShown = false;
        setAnswerInputsEnabled(true);
        answerFeedbackContainer.setVisibility(View.GONE);
        aiPanel.setVisibility(View.GONE);
        resetOptionStyles();
        questionNumberText.setText((currentIndex + 1) + " / " + questionList.size());
        if (practiceProgressBar != null) {
            practiceProgressBar.setMax(Math.max(1, questionList.size()));
            practiceProgressBar.setProgress(currentIndex + 1);
        }
        questionText.setText(q.getQuestionText());

        // 隐藏所有输入控件
        option1.setVisibility(View.GONE);
        option2.setVisibility(View.GONE);
        option3.setVisibility(View.GONE);
        option4.setVisibility(View.GONE);
        isUpdatingOptionChecks = true;
        option1.setChecked(false);
        option2.setChecked(false);
        option3.setChecked(false);
        option4.setChecked(false);
        isUpdatingOptionChecks = false;
        judgeAnswerGroup.setVisibility(View.GONE);
        fillAnswerInput.setVisibility(View.GONE);
        essayAnswerInput.setVisibility(View.GONE);

        int questionType = q.getQuestionType();

        String typeString;
        switch (q.getQuestionType()) {
            case 0:
                typeString = "单选题";
                break;
            case 1:
                typeString = "多选题";
                break;
            case 2:
                typeString = "判断题";
                break;
            case 3:
                typeString = "填空题";
                break;
            case 4:
                typeString = "问答题";
                break;
            default:
                typeString = "未知题型";
        }
        typeText.setText(typeString);
        // 根据题型显示对应的输入控件
        if (questionType == 0 || questionType == 1) {
            // 单选题或多选题 - 显示选项
            List<String> options = q.getOptions();
            if (options != null) {
                for (int i = 0; i < options.size() && i < 4; i++) {
                    CheckBox cb = null;
                    switch (i) {
                        case 0: cb = option1; break;
                        case 1: cb = option2; break;
                        case 2: cb = option3; break;
                        case 3: cb = option4; break;
                    }
                    if (cb != null) {
                        cb.setVisibility(View.VISIBLE);
                        cb.setText(options.get(i));
                        cb.setChecked(false);
                    }
                }
            }
            
            // 恢复之前的选择
            String savedAnswer = userAnswers.get(currentIndex);
            if (!savedAnswer.isEmpty()) {
                String[] answers = savedAnswer.split(",");
                boolean restoredSingleAnswer = false;
                isUpdatingOptionChecks = true;
                for (String answer : answers) {
                    String trimmedAnswer = answer.trim();
                    if (questionType == 0 && restoredSingleAnswer) {
                        break;
                    }
                    if (option1.getVisibility() == View.VISIBLE && trimmedAnswer.equals(option1.getText().toString())) {
                        option1.setChecked(true);
                        restoredSingleAnswer = true;
                    }
                    if (option2.getVisibility() == View.VISIBLE && trimmedAnswer.equals(option2.getText().toString())) {
                        option2.setChecked(true);
                        restoredSingleAnswer = true;
                    }
                    if (option3.getVisibility() == View.VISIBLE && trimmedAnswer.equals(option3.getText().toString())) {
                        option3.setChecked(true);
                        restoredSingleAnswer = true;
                    }
                    if (option4.getVisibility() == View.VISIBLE && trimmedAnswer.equals(option4.getText().toString())) {
                        option4.setChecked(true);
                        restoredSingleAnswer = true;
                    }
                }
                isUpdatingOptionChecks = false;
            }
        } else if (questionType == 2) {
            // 判断题 - 显示正确/错误选项
            judgeAnswerGroup.setVisibility(View.VISIBLE);
            judgeAnswerGroup.clearCheck();
            
            // 恢复之前的选择
            String savedAnswer = userAnswers.get(currentIndex);
            if ("正确".equals(savedAnswer)) {
                judgeTrue.setChecked(true);
            } else if ("错误".equals(savedAnswer)) {
                judgeFalse.setChecked(true);
            }
        } else if (questionType == 3) {
            // 填空题 - 显示文本输入框
            fillAnswerInput.setVisibility(View.VISIBLE);
            fillAnswerInput.setText(userAnswers.get(currentIndex));
        } else if (questionType == 4) {
            // 问答题 - 显示文本输入框
            essayAnswerInput.setVisibility(View.VISIBLE);
            essayAnswerInput.setText(userAnswers.get(currentIndex));
        }

        aiQuestionInput.setText(feedback.get(currentIndex).draft);
        if (feedback.get(currentIndex).submitted) showAnswerFeedback();
        else updateNavigationButtons();
    }

    private void rememberDraft() {
        feedback.get(currentIndex).draft = aiQuestionInput.getText().toString();
    }

    private void saveCurrentAnswer() {
        Question q = questionList.get(currentIndex);
        int questionType = q.getQuestionType();
        String answer = "";

        if (questionType == 0 || questionType == 1) {
            // 单选或多选
            if (questionType == 0) {
                for (CheckBox option : getOptionCheckBoxes()) {
                    if (option.getVisibility() == View.VISIBLE && option.isChecked()) {
                        answer = option.getText().toString();
                        break;
                    }
                }
            } else {
                StringBuilder answerBuilder = new StringBuilder();
                for (CheckBox option : getOptionCheckBoxes()) {
                    if (option.getVisibility() == View.VISIBLE && option.isChecked()) {
                        if (answerBuilder.length() > 0) answerBuilder.append(",");
                        answerBuilder.append(option.getText().toString());
                    }
                }
                answer = answerBuilder.toString();
            }
        } else if (questionType == 2) {
            // 判断题
            if (judgeTrue.isChecked()) {
                answer = "正确";
            } else if (judgeFalse.isChecked()) {
                answer = "错误";
            }
        } else if (questionType == 3) {
            // 填空题
            answer = fillAnswerInput.getText().toString().trim();
        } else if (questionType == 4) {
            // 问答题
            answer = essayAnswerInput.getText().toString().trim();
        }

        userAnswers.set(currentIndex, answer);

        boolean isCorrect = checkAnswer(answer, q.getAnswer(), questionType);
        isCorrectList.set(currentIndex, isCorrect);
    }

    private CheckBox[] getOptionCheckBoxes() {
        return new CheckBox[]{option1, option2, option3, option4};
    }

    private void showAnswerFeedback() {
        Question q = questionList.get(currentIndex);
        boolean isObjective = isObjectiveQuestion(q.getQuestionType());
        boolean isCorrect = isCorrectList.get(currentIndex);

        answerResultText.setText(isCorrect ? "\u56de\u7b54\u6b63\u786e" : "\u56de\u7b54\u9519\u8bef");
        updateResultBannerColor(isCorrect);
        correctAnswerText.setText("\u6b63\u786e\u7b54\u6848\uff1a" + safeText(q.getAnswer()));

        String explanation = q.getExplanation();
        if (explanation == null || explanation.trim().isEmpty()) {
            explanationText.setVisibility(View.GONE);
        } else {
            explanationText.setText("\u89e3\u6790\uff1a" + explanation.trim());
            explanationText.setVisibility(View.VISIBLE);
        }

        feedback.get(currentIndex).submitted = true;
        isAnswerShown = true;
        setAnswerInputsEnabled(false);
        applyFeedbackOptionStyles(q);
        answerFeedbackContainer.setVisibility(View.VISIBLE);
        setupAiPanel(isObjective);
        updateNavigationButtons();
    }

    private void resetOptionStyles() {
        for (CheckBox cb : getOptionCheckBoxes()) {
            cb.setBackgroundResource(R.drawable.bg_paper_option_selector);
        }
        judgeTrue.setBackgroundResource(R.drawable.bg_paper_option_selector);
        judgeFalse.setBackgroundResource(R.drawable.bg_paper_option_selector);
    }

    private void applyFeedbackOptionStyles(Question q) {
        int type = q.getQuestionType();
        String answer = safeText(q.getAnswer());
        if (type == 0 || type == 1) {
            java.util.Set<String> correctSet = new java.util.HashSet<>();
            for (String part : answer.replace("，", ",").split(",")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty()) {
                    correctSet.add(trimmed);
                }
            }
            for (CheckBox cb : getOptionCheckBoxes()) {
                if (cb.getVisibility() != View.VISIBLE) {
                    continue;
                }
                String opt = cb.getText().toString().trim();
                if (correctSet.contains(opt)) {
                    cb.setBackgroundResource(R.drawable.bg_paper_option_correct);
                } else if (cb.isChecked()) {
                    cb.setBackgroundResource(R.drawable.bg_paper_option_wrong);
                } else {
                    cb.setBackgroundResource(R.drawable.bg_paper_option_selector);
                }
            }
        } else if (type == 2) {
            String trimmed = answer.trim();
            if ("正确".equals(trimmed)) {
                judgeTrue.setBackgroundResource(R.drawable.bg_paper_option_correct);
                judgeFalse.setBackgroundResource(judgeFalse.isChecked()
                        ? R.drawable.bg_paper_option_wrong
                        : R.drawable.bg_paper_option_selector);
            } else if ("错误".equals(trimmed)) {
                judgeFalse.setBackgroundResource(R.drawable.bg_paper_option_correct);
                judgeTrue.setBackgroundResource(judgeTrue.isChecked()
                        ? R.drawable.bg_paper_option_wrong
                        : R.drawable.bg_paper_option_selector);
            }
        }
    }

    private void updateResultBannerColor(boolean correct) {
        answerResultText.setTextColor(ContextCompat.getColor(
                this, correct ? R.color.paper_success : R.color.paper_battle));
    }

    private void updateNavigationButtons() {
        boolean enabled = !feedback.get(currentIndex).scoring;
        prevButton.setEnabled(enabled && currentIndex > 0);
        nextButton.setVisibility(currentIndex < questionList.size() - 1 ? View.VISIBLE : View.GONE);
        submitButton.setVisibility(currentIndex == questionList.size() - 1 ? View.VISIBLE : View.GONE);
        nextButton.setEnabled(enabled);
        submitButton.setEnabled(enabled);
        nextButton.setText("\u4e0b\u4e00\u9898");
        submitButton.setText(isAnswerShown ? "\u63d0\u4ea4" : "\u67e5\u770b\u7b54\u6848");
    }

    private void setAnswerInputsEnabled(boolean enabled) {
        option1.setEnabled(enabled);
        option2.setEnabled(enabled);
        option3.setEnabled(enabled);
        option4.setEnabled(enabled);
        judgeTrue.setEnabled(enabled);
        judgeFalse.setEnabled(enabled);
        fillAnswerInput.setEnabled(enabled);
        essayAnswerInput.setEnabled(enabled);
    }

    private String safeText(String value) {
        return value == null ? "" : value;
    }

    private void setupAiPanel(boolean objective) {
        FeedbackState state = feedback.get(currentIndex);
        aiPanel.setVisibility(View.VISIBLE);
        aiEnableSwitch.setText(objective ? "启用 AI 评分/解析" : "启用 AI 解析");
        renderingAi = true;
        aiEnableSwitch.setChecked(state.aiEnabled);
        renderingAi = false;
        aiEnableSwitch.setEnabled(!state.scoring && !state.asking);
        aiSendButton.setEnabled(!state.scoring && !state.asking);
        String hint = objective ? "打开开关后，AI 会根据标准答案重新评分并解析" : "打开开关可生成 AI 解析，也可以直接输入问题追问";
        aiStatusText.setText(state.status == null ? hint : state.status);
        aiScoreText.setText(state.score);
        aiScoreText.setVisibility(state.score.isEmpty() ? View.GONE : View.VISIBLE);
        aiAnswerText.setText(state.conversation);
        aiAnswerText.setVisibility(state.conversation.isEmpty() ? View.GONE : View.VISIBLE);
        aiRetryButton.setText(state.retry);
        aiRetryButton.setVisibility(state.retry == null ? View.GONE : View.VISIBLE);
    }

    private void refreshFeedback(int index) {
        if (index == currentIndex) showAnswerFeedback();
    }

    private boolean isObjectiveQuestion(int questionType) {
        return questionType == 0 || questionType == 1 || questionType == 2;
    }

    private void requestAiScore(int questionIndex) {
        Question question = questionList.get(questionIndex);
        String userAnswer = userAnswers.get(questionIndex);
        boolean fallbackCorrect = checkAnswer(userAnswer, question.getAnswer(), question.getQuestionType());

        FeedbackState state = feedback.get(questionIndex);
        if (!DeepSeekClient.hasApiKey(this)) {
            isCorrectList.set(questionIndex, fallbackCorrect);
            state.aiEnabled = false;
            state.status = "未配置 DeepSeek API Key，已按本地标准答案判分";
            state.retry = "配置 Key 后重试";
            refreshFeedback(questionIndex);
            return;
        }

        long sessionId = ensurePracticeAiSession(questionIndex);
        dbHelper.insertAiMessage(sessionId, AiMessage.ROLE_USER,
                "我的答案：" + safeText(userAnswer) + "\n请根据标准答案评分并解析。", null, null);
        state.scoring = true;
        state.aiEnabled = true;
        state.retry = null;
        state.status = "AI 正在根据标准答案评分...";
        refreshFeedback(questionIndex);
        answerResultText.setText("AI 评分中...");
        answerResultText.setTextColor(ContextCompat.getColor(this, R.color.paper_ai));

        deepSeekClient.scoreQuestion(this, question, userAnswer, new DeepSeekClient.Callback<AiScoreResult>() {
            @Override
            public void onSuccess(AiScoreResult result) {
                isCorrectList.set(questionIndex, result.isCorrect());
                dbHelper.insertAiMessage(sessionId, AiMessage.ROLE_ASSISTANT, result.getDisplayText(),
                        result.getScore(), result.isCorrect());
                state.scoring = false;
                state.status = "AI 评分完成";
                state.score = "AI评分：" + result.getScore() + "分（" + (result.isCorrect() ? "正确" : "错误") + "）";
                state.append(result.getDisplayText());
                refreshFeedback(questionIndex);
            }

            @Override
            public void onError(String message) {
                boolean localCorrect = checkAnswer(userAnswer, question.getAnswer(), question.getQuestionType());
                isCorrectList.set(questionIndex, localCorrect);
                String errorText = "AI 请求失败：" + message + "\n已按本地标准答案判分：" + (localCorrect ? "正确" : "错误");
                dbHelper.insertAiMessage(sessionId, AiMessage.ROLE_ASSISTANT, errorText,
                        localCorrect ? 100 : 0, localCorrect);
                state.scoring = false;
                state.aiEnabled = false;
                state.score = "";
                state.append(errorText);
                state.status = errorText;
                state.retry = "重新评分";
                refreshFeedback(questionIndex);
            }
        });
    }

    private void sendPracticeAiQuestion() {
        String question = aiQuestionInput.getText().toString().trim();
        if (question.isEmpty()) {
            Toast.makeText(this, "请输入要问 AI 的问题", Toast.LENGTH_SHORT).show();
            return;
        }
        sendPracticeAiQuestion(question);
        aiQuestionInput.setText("");
    }

    private void sendPracticeAiQuestion(String userQuestion) {
        FeedbackState state = feedback.get(currentIndex);
        if (state.scoring || state.asking) {
            Toast.makeText(this, "AI 正在评分，请稍等", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!DeepSeekClient.hasApiKey(this)) {
            Toast.makeText(this, "请先配置 DeepSeek API Key", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, AiSettingsActivity.class));
            return;
        }

        int questionIndex = currentIndex;
        Question question = questionList.get(questionIndex);
        long sessionId = ensurePracticeAiSession(questionIndex);
        List<AiMessage> history = dbHelper.getAiMessagesList(sessionId);
        dbHelper.insertAiMessage(sessionId, AiMessage.ROLE_USER, userQuestion, null, null);
        state.append("我：" + userQuestion);
        state.asking = true;
        state.status = "AI 正在回答...";
        state.retry = null;
        refreshFeedback(questionIndex);

        deepSeekClient.askQuestion(this, question, history, userQuestion, new DeepSeekClient.Callback<String>() {
            @Override
            public void onSuccess(String result) {
                dbHelper.insertAiMessage(sessionId, AiMessage.ROLE_ASSISTANT, result, null, null);
                state.append("AI：" + result);
                state.status = "";
                state.asking = false;
                refreshFeedback(questionIndex);
            }

            @Override
            public void onError(String message) {
                String errorText = "AI 请求失败：" + message;
                dbHelper.insertAiMessage(sessionId, AiMessage.ROLE_ASSISTANT, errorText, null, null);
                state.append(errorText);
                state.status = errorText;
                state.retry = "重新请求 AI";
                state.asking = false;
                refreshFeedback(questionIndex);
            }
        });
    }

    private long ensurePracticeAiSession(int questionIndex) {
        long sessionId = aiSessionIds.get(questionIndex);
        if (sessionId > 0) {
            return sessionId;
        }
        Question question = questionList.get(questionIndex);
        sessionId = dbHelper.insertAiSession("practice", question.getId(),
                "练习：" + shorten(question.getQuestionText(), 32));
        aiSessionIds.set(questionIndex, sessionId);
        return sessionId;
    }

    private String shorten(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        String text = value.trim().replace("\n", " ");
        return text.length() > maxLength ? text.substring(0, maxLength) + "..." : text;
    }

    private boolean checkAnswer(String userAnswer, String correctAnswer, int questionType) {
        if (userAnswer == null || userAnswer.isEmpty() || correctAnswer == null) {
            return false;
        }
        
        if (questionType == 0 || questionType == 2) {
            // 单选题或判断题 - 精确匹配
            return userAnswer.trim().equals(correctAnswer.trim());
        } else if (questionType == 1) {
            // 多选题 - 比较选项集合
            String normalizedUserAnswer = userAnswer.replace("，", ",");
            String normalizedCorrectAnswer = correctAnswer.replace("，", ",");
            String[] userAnswers = normalizedUserAnswer.split(",");
            String[] correctAnswers = normalizedCorrectAnswer.split(",");

            if (userAnswers.length != correctAnswers.length) {
                return false;
            }

            java.util.Set<String> userSet = new java.util.HashSet<>();
            for (String ans : userAnswers) {
                userSet.add(ans.trim());
            }

            for (String correctAns : correctAnswers) {
                if (!userSet.contains(correctAns.trim())) {
                    return false;
                }
            }

            return true;
        } else if (questionType == 3) {
            // 填空题 - 简单包含检查（可以根据需要改进）
            String normalizedUserAnswer = userAnswer.replace("，", ",");
            String normalizedCorrectAnswer = correctAnswer.replace("，", ",");
            String[] userAnswers = normalizedUserAnswer.split(",");
            String[] correctAnswers = normalizedCorrectAnswer.split(",");
            
            if (userAnswers.length != correctAnswers.length) {
                return false;
            }
            
            for (int i = 0; i < correctAnswers.length; i++) {
                if (!userAnswers[i].trim().equalsIgnoreCase(correctAnswers[i].trim())) {
                    return false;
                }
            }
            return true;
        } else if (questionType == 4) {
            // 问答题 - 只要填写了就算对（或者可以设置为总是返回true让用户自己判断）
            return !userAnswer.trim().isEmpty();
        }
        
        return false;
    }

    private void calculateResults() {
        int correctCount = 0;
        for (Boolean correct : isCorrectList) {
            if (correct) correctCount++;
        }

        // 记录错题
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        for (int i = 0; i < questionList.size(); i++) {
            if (!isCorrectList.get(i)) {
                Question q = questionList.get(i);
                // 检查是否已在错题表中
                Cursor cursor = db.query(DatabaseHelper.TABLE_MISTAKES, new String[]{"_id", "mistake_count"},
                        "question_id=?", new String[]{String.valueOf(q.getId())}, null, null, null);
                if (cursor.moveToFirst()) {
                    int count = cursor.getInt(1);
                    android.content.ContentValues values = new android.content.ContentValues();
                    values.put("mistake_count", count + 1);
                    values.put("last_mistake_time", System.currentTimeMillis());
                    db.update(DatabaseHelper.TABLE_MISTAKES, values, "question_id=?", new String[]{String.valueOf(q.getId())});
                } else {
                    android.content.ContentValues values = new android.content.ContentValues();
                    values.put("question_id", q.getId());
                    values.put("mistake_count", 1);
                    values.put("last_mistake_time", System.currentTimeMillis());
                    db.insert(DatabaseHelper.TABLE_MISTAKES, null, values);
                }
                cursor.close();
            }
        }
        db.close();

        android.content.Intent intent = new android.content.Intent(this, ResultActivity.class);
        intent.putExtra("correct_count", correctCount);
        intent.putExtra("total_count", questionList.size());
        startActivity(intent);
        finish();
    }
}
