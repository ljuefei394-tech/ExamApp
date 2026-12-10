package com.example.examapp.activity;

import android.os.Bundle;
import android.view.LayoutInflater;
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

import com.example.examapp.utils.AnswerOptionMatcher;
import com.example.examapp.utils.QuestionSelection;
import java.util.Set;

/**
 * 处理普通练习和选定错题后的复练。按出题条件加载题目，逐题保存答案、判定和 AI 面板状态。
 * 本地判题先给出反馈，客观题可请求 AI 重新评分，最后用各题的判定生成成绩并记录错题。
 */
public class PracticeActivity extends AppCompatActivity {

    private TextView questionNumberText;
    private TextView questionText;
    private TextView typeText;
    private ImageView practiceBackButton;
    private ProgressBar practiceProgressBar;
    private LinearLayout optionsContainer;
    private final List<CheckBox> optionCheckBoxes = new ArrayList<>();
    private CompoundButton.OnCheckedChangeListener singleChoiceOptionListener;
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
    // 以下三个列表和 feedback 与 questionList 使用相同下标；切题只移动 currentIndex。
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

        /** 把新的问答或评分文字追加到该题的反馈记录。 */
        void append(String message) {
            conversation = conversation.isEmpty() ? message : conversation + "\n\n" + message;
        }
    }

    /** 读取练习设置或复练题目 ID，初始化页面并显示第一题。 */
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

    /** 绑定答题、翻题、结算和 AI 操作所需的控件及监听。 */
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

    /** 将单选题的复选框限制为互斥选择，避免回显时反复触发监听。 */
    private void setupOptionListeners() {
        singleChoiceOptionListener = (buttonView, isChecked) -> {
            if (isUpdatingOptionChecks || !isChecked || questionList == null || questionList.isEmpty()) {
                return;
            }

            Question q = questionList.get(currentIndex);
            if (q.getQuestionType() != 0) {
                return;
            }

            isUpdatingOptionChecks = true;
            for (CheckBox option : optionCheckBoxes) {
                if (option != buttonView) {
                    option.setChecked(false);
                }
            }
            isUpdatingOptionChecks = false;
        };
    }

    /** 创建数据库和 AI 客户端，初始化各题的答题状态容器。 */
    private void initData() {
        dbHelper = new DatabaseHelper(this);
        deepSeekClient = DeepSeekClient.getInstance();
        questionList = new ArrayList<>();
        userAnswers = new ArrayList<>();
        isCorrectList = new ArrayList<>();
        aiSessionIds = new ArrayList<>();
    }

    /**
     * 复练按传入的题目 ID 取题；普通练习按标签和题型筛选，再按配额、随机或顺序选题。
     * 按题型配额练习时会再次核对实际题量，避免题库变化后误用一套题量不足的题目。
     */
    private void loadQuestions() {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        StringBuilder query = new StringBuilder();
        query.append("SELECT DISTINCT q._id, q.question_text, q.question_type, q.options, q.answer, q.explanation ")
                .append("FROM ").append(DatabaseHelper.TABLE_QUESTIONS).append(" q ");

        boolean hasWhereClause = false;

        // 复练优先按传入题目 ID 取题，普通练习才使用选中的标签。
        if (customQuestionIds != null && !customQuestionIds.isEmpty()) {
            query.append("WHERE q._id IN (").append(customQuestionIds).append(")");
            hasWhereClause = true;
        } else if (selectedTags != null && !selectedTags.isEmpty()) {
            query.append("INNER JOIN ").append(DatabaseHelper.TABLE_QUESTION_TAG).append(" qt ")
                    .append("ON q._id = qt.question_id ")
                    .append("WHERE qt.tag_id IN (").append(selectedTags).append(")");
            hasWhereClause = true;
        }

        // 题型筛选可叠加在题目或标签范围上，-1 表示不限题型。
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
            q.setOptions(DatabaseHelper.parseOptions(cursor.getString(3)));
            q.setAnswer(cursor.getString(4));
            q.setExplanation(cursor.getString(5));
            allQuestions.add(q);
        }
        cursor.close();
        db.close();

        // 确定本轮题单。复练保留已选题目，普通练习按配额、随机或顺序取题。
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

        // 为本轮每道题初始化作答和 AI 反馈，列表下标与题单对应。
        for (int i = 0; i < questionList.size(); i++) {
            userAnswers.add("");
            isCorrectList.add(false);
            aiSessionIds.add(-1L);
            feedback.add(new FeedbackState());
        }
    }

    /**
     * 按当前题号显示题干及题型对应的答题控件，并还原已保存的答案。
     * 同时恢复该题的 AI 草稿和提交反馈，避免把上一题的状态带到新题。
     */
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

        // 隐藏并重置所有输入控件
        optionsContainer.setVisibility(View.GONE);
        optionsContainer.removeAllViews();
        optionCheckBoxes.clear();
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
            // 单选题或多选题 - 动态生成选项，支持任意数量选项
            optionsContainer.setVisibility(View.VISIBLE);
            List<String> options = q.getOptions();
            if (options != null && !options.isEmpty()) {
                LayoutInflater inflater = LayoutInflater.from(this);
                int marginBottom = (int) (10 * getResources().getDisplayMetrics().density);
                String savedAnswer = userAnswers.get(currentIndex);
                Set<String> restoredAnswers = AnswerOptionMatcher.extractMatchedOptions(savedAnswer, options);
                boolean restoredSingleAnswer = false;

                isUpdatingOptionChecks = true;
                for (int i = 0; i < options.size(); i++) {
                    String optText = options.get(i);
                    CheckBox cb = (CheckBox) inflater.inflate(R.layout.item_practice_option, optionsContainer, false);
                    cb.setText(optText);
                    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT);
                    params.bottomMargin = (i < options.size() - 1) ? marginBottom : 0;
                    cb.setLayoutParams(params);

                    boolean shouldCheck = restoredAnswers.contains(optText == null ? "" : optText.trim());
                    if (questionType == 0 && restoredSingleAnswer) {
                        shouldCheck = false;
                    }
                    cb.setChecked(shouldCheck);
                    if (shouldCheck) {
                        restoredSingleAnswer = true;
                    }
                    cb.setOnCheckedChangeListener(singleChoiceOptionListener);
                    optionsContainer.addView(cb);
                    optionCheckBoxes.add(cb);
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

    /** 在离开当前题前保存 AI 输入框草稿。 */
    private void rememberDraft() {
        feedback.get(currentIndex).draft = aiQuestionInput.getText().toString();
    }

    /** 将当前控件内容转换为题库答案的比较格式，保存并做一次本地判定。 */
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

        boolean isCorrect = checkAnswer(answer, q.getAnswer(), questionType, q.getOptions());
        isCorrectList.set(currentIndex, isCorrect);
    }

    /** 返回当前题参与作答和样式处理的选项控件。 */
    private List<CheckBox> getOptionCheckBoxes() {
        return optionCheckBoxes;
    }

    /** 展示本题的判定、参考答案和解析，并刷新 AI 面板和导航。 */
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

    /** 清除上一题或上一次作答留下的选项颜色。 */
    private void resetOptionStyles() {
        for (CheckBox cb : getOptionCheckBoxes()) {
            cb.setBackgroundResource(R.drawable.bg_paper_option_selector);
        }
        judgeTrue.setBackgroundResource(R.drawable.bg_paper_option_selector);
        judgeFalse.setBackgroundResource(R.drawable.bg_paper_option_selector);
    }

    /** 按题型和标准答案给正确选项、已选错误项添加反馈样式。 */
    private void applyFeedbackOptionStyles(Question q) {
        int type = q.getQuestionType();
        String answer = safeText(q.getAnswer());
        if (type == 0 || type == 1) {
            java.util.Set<String> correctSet = AnswerOptionMatcher.extractMatchedOptions(answer, q.getOptions());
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

    /** 根据当前判定给答题结果文字设置颜色。 */
    private void updateResultBannerColor(boolean correct) {
        answerResultText.setTextColor(ContextCompat.getColor(
                this, correct ? R.color.paper_success : R.color.paper_battle));
    }

    /** 按当前题位置和评分状态控制上一题、下一题及结算按钮。 */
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

    /** 统一启用或禁用选择题、判断题和文本答案输入。 */
    private void setAnswerInputsEnabled(boolean enabled) {
        for (CheckBox cb : optionCheckBoxes) {
            cb.setEnabled(enabled);
        }
        judgeTrue.setEnabled(enabled);
        judgeFalse.setEnabled(enabled);
        fillAnswerInput.setEnabled(enabled);
        essayAnswerInput.setEnabled(enabled);
    }

    /** 把可空字段转换为可直接显示的文本。 */
    private String safeText(String value) {
        return value == null ? "" : value;
    }

    /** 按题型和本题 AI 状态渲染开关、提示、回复及重试按钮。 */
    private void setupAiPanel(boolean objective) {
        FeedbackState state = feedback.get(currentIndex);
        aiPanel.setVisibility(View.VISIBLE);
        aiEnableSwitch.setText(objective ? "启用 AI 评分/解析" : "启用 AI 解析");
        // 回显开关状态也会触发监听器，用此标记区分回显与用户主动打开开关。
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

    /** 仅当异步结果仍对应屏幕上的题目时刷新反馈。 */
    private void refreshFeedback(int index) {
        if (index == currentIndex) showAnswerFeedback();
    }

    /** 判断题型是否支持客观题的 AI 重新评分。 */
    private boolean isObjectiveQuestion(int questionType) {
        return questionType == 0 || questionType == 1 || questionType == 2;
    }

    /** 客观题 AI 判分可覆盖前面的本地判定，缺少密钥或请求失败时保留本地规则。 */
    private void requestAiScore(int questionIndex) {
        Question question = questionList.get(questionIndex);
        String userAnswer = userAnswers.get(questionIndex);
        // 先计算本地得分判定，未配置密钥时可直接给出反馈。
        boolean fallbackCorrect = checkAnswer(userAnswer, question.getAnswer(), question.getQuestionType(), question.getOptions());

        FeedbackState state = feedback.get(questionIndex);
        if (!DeepSeekClient.hasApiKey(this)) {
            isCorrectList.set(questionIndex, fallbackCorrect);
            state.aiEnabled = false;
            state.status = "未配置 DeepSeek API Key，已按本地标准答案判分";
            state.retry = "配置 Key 后重试";
            refreshFeedback(questionIndex);
            return;
        }

        // 记录本次作答到当前题的会话，再把页面切换到等待评分状态。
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

        // 回包按发起时的题号写回，成功采用 AI 判定，失败保留本地判定。
        deepSeekClient.scoreQuestion(this, question, userAnswer, new DeepSeekClient.Callback<AiScoreResult>() {
            /** 把模型判定写回指定题目及会话，并刷新仍在屏幕上的反馈。 */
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

            /** 请求失败时恢复本地判题，将失败信息和重试入口写入该题状态。 */
            @Override
            public void onError(String message) {
                boolean localCorrect = checkAnswer(userAnswer, question.getAnswer(), question.getQuestionType(), question.getOptions());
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

    /** 读取并校验当前追问文字，交给带参数的发送入口。 */
    private void sendPracticeAiQuestion() {
        String question = aiQuestionInput.getText().toString().trim();
        if (question.isEmpty()) {
            Toast.makeText(this, "请输入要问 AI 的问题", Toast.LENGTH_SHORT).show();
            return;
        }
        sendPracticeAiQuestion(question);
        aiQuestionInput.setText("");
    }

    /** 为发起时的题目保存用户追问和历史，然后发起异步请求。 */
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

        // 回调写回请求发起时的题目和会话；刷新方法只在用户仍停留该题时更新控件。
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
            /** 将回复写进对应题目的会话，并清理该题的等待状态。 */
            @Override
            public void onSuccess(String result) {
                dbHelper.insertAiMessage(sessionId, AiMessage.ROLE_ASSISTANT, result, null, null);
                state.append("AI：" + result);
                state.status = "";
                state.asking = false;
                refreshFeedback(questionIndex);
            }

            /** 保存失败提示和重试状态，结束该题的等待。 */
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

    /** 获取该题已关联的练习会话，首次追问或评分时新建。 */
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

    /** 处理换行并限制标题长度，长文本尾部追加省略号。 */
    private String shorten(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        String text = value.trim().replace("\n", " ");
        return text.length() > maxLength ? text.substring(0, maxLength) + "..." : text;
    }

    /** 按题型比较作答与题库答案；多选比较集合，填空逐空比较。 */
    private boolean checkAnswer(String userAnswer, String correctAnswer, int questionType, List<String> options) {
        if (userAnswer == null || userAnswer.isEmpty() || correctAnswer == null) {
            return false;
        }
        
        if (questionType == 0 || questionType == 2) {
            // 单选题或判断题 - 精确匹配
            return userAnswer.trim().equals(correctAnswer.trim());
        } else if (questionType == 1) {
            // 多选题 - 比较选项集合（兼容含逗号选项文本）
            return AnswerOptionMatcher.isMultiChoiceCorrect(userAnswer, correctAnswer, options);
        } else if (questionType == 3) {
            // 中英文逗号统一为分隔符，空数必须相同，每空按原顺序比较并忽略大小写。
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
            // 现有本地结算把非空问答作答记为正确，这一分支只检查是否作答。
            return !userAnswer.trim().isEmpty();
        }
        
        return false;
    }

    /** 结算读取每题当前的判定，累加错题次数，再把答对数和总题数交给结果页。 */
    private void calculateResults() {
        int correctCount = 0;
        for (Boolean correct : isCorrectList) {
            if (correct) correctCount++;
        }

        // 对本轮答错的题写入错题集，已有记录累加次数。
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        for (int i = 0; i < questionList.size(); i++) {
            if (!isCorrectList.get(i)) {
                Question q = questionList.get(i);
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

        // 将总题数和答对数交给结果页展示。
        android.content.Intent intent = new android.content.Intent(this, ResultActivity.class);
        intent.putExtra("correct_count", correctCount);
        intent.putExtra("total_count", questionList.size());
        startActivity(intent);
        finish();
    }
}
