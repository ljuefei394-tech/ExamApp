package com.example.examapp.battle;

import static com.example.examapp.battle.GoEasyConfig.appkey;
import static com.example.examapp.battle.GoEasyConfig.host;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.method.ScrollingMovementMethod;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.examapp.R;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.model.Question;
import com.example.examapp.model.User;
import com.example.examapp.utils.Constants;

import org.json.JSONArray;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import io.goeasy.ConnectEventListener;
import io.goeasy.GResult;
import io.goeasy.GoEasy;
import io.goeasy.GoEasyEventListener;
import io.goeasy.pubsub.GPubSub;
import io.goeasy.pubsub.PubSubMessage;
import io.goeasy.pubsub.SubscribeEventListener;

// ... existing code ...


public class BattleActivity extends AppCompatActivity {

    private static final String TAG = "QuizBattle";
    private static final String PREFS_NAME = "quiz_prefs";
    private static final String KEY_USER_ID = "user_id";
    private static final String KEY_USERNAME = "username";

    private DatabaseHelper dbHelper;
    private User currentUser;
    private SharedPreferences prefs;

    // 大厅UI
    private TextView tvStatus, tvMessages;
    private Button btnCreateRoom, btnJoinRoom, btnStartGame, btnViewHistory;
    private EditText etRoomId, etQuestionCount;
    private LinearLayout layoutGame, layoutLobby, layoutHistory;
    // 题型选择
    private LinearLayout layoutTypeSelect, layoutQuestionCount;
    private CheckBox cbTypeSingle, cbTypeMulti, cbTypeJudge;

    // 游戏UI
    private TextView tvQuestion, tvQuestionType, tvScore, tvTimer, tvOpponentScore;
    private LinearLayout optionsContainer;
    private Button btnSubmit;

    private String currentRoomId;
    private boolean isHost = false;
    private List<Question> questionList = new ArrayList<>();
    private List<Integer> selectedQuestionIds = new ArrayList<>();
    private int currentQuestionIndex = 0;
    private long questionStartTime;
    private static final int QUESTION_TIME_LIMIT = 10000;

    private ScoringEngine.PlayerScore myScore = new ScoringEngine.PlayerScore();
    private Map<String, ScoringEngine.PlayerScore> opponentScore = new HashMap<>();
    private Map<String, Integer> opponentPlayerIdMap = new HashMap<>();

    private long battleRecordId;
    private boolean gameInProgress = false;
    private Handler timerHandler = new Handler(Looper.getMainLooper());
    private Runnable timerRunnable;

    private boolean hasAnsweredCurrentQuestion = false;
    private boolean opponentAnsweredCurrent = false;
    private Handler autoNextHandler = new Handler(Looper.getMainLooper());
    private Runnable autoNextRunnable;

    // 当前显示的选项视图列表（用于提交时获取答案）
    private List<View> currentOptionViews = new ArrayList<>();

    private boolean goEasyConnected = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.battle);

        dbHelper = new DatabaseHelper(this);
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        initViews();
        checkUserLogin();
        initGoEasy();
    }

    private void initViews() {
        tvStatus = findViewById(R.id.tv_status);
        tvQuestion = findViewById(R.id.tv_question);
        tvQuestionType = findViewById(R.id.tv_question_type);
        tvScore = findViewById(R.id.tv_score);
        tvOpponentScore = findViewById(R.id.tv_opponent_score);
        tvTimer = findViewById(R.id.tv_timer);
        tvMessages = findViewById(R.id.message_list);
        optionsContainer = findViewById(R.id.options_container);

        btnCreateRoom = findViewById(R.id.btn_create_room);
        btnJoinRoom = findViewById(R.id.btn_join_room);
        btnStartGame = findViewById(R.id.btn_start_game);
        btnSubmit = findViewById(R.id.btn_submit);
        btnViewHistory = findViewById(R.id.btn_view_history);
        etRoomId = findViewById(R.id.et_room_id);
        etQuestionCount = findViewById(R.id.et_question_count);
        layoutGame = findViewById(R.id.layout_game);
        layoutLobby = findViewById(R.id.layout_lobby);
        layoutHistory = findViewById(R.id.layout_history);
        layoutTypeSelect = findViewById(R.id.layout_type_select);
        layoutQuestionCount = findViewById(R.id.layout_question_count);
        cbTypeSingle = findViewById(R.id.cb_type_single);
        cbTypeMulti = findViewById(R.id.cb_type_multi);
        cbTypeJudge = findViewById(R.id.cb_type_judge);

        if (tvMessages != null) {
            tvMessages.setMovementMethod(new ScrollingMovementMethod());
        }

        btnCreateRoom.setOnClickListener(v -> createRoom());
        btnJoinRoom.setOnClickListener(v -> joinRoom());
        btnStartGame.setOnClickListener(v -> startGame());
        btnSubmit.setOnClickListener(v -> submitAnswer());
        btnViewHistory.setOnClickListener(v -> showHistory());
    }

    private void checkUserLogin() {
        int userId = prefs.getInt(KEY_USER_ID, -1);
        String username = prefs.getString(KEY_USERNAME, null);

        if (userId == -1 || username == null) {
            showUsernameDialog();
        } else {
            currentUser = new User(userId, username, 0);
            updateStatus("欢迎回来，" + username);
        }
    }

    private void showUsernameDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        LayoutInflater inflater = getLayoutInflater();
        View dialogView = inflater.inflate(R.layout.dialog_username, null);
        builder.setView(dialogView);

        EditText etUsername = dialogView.findViewById(R.id.et_username);

        builder.setTitle("首次使用")
                .setPositiveButton("确定", (dialog, which) -> {
                    String username = etUsername.getText().toString().trim();
                    if (username.isEmpty()) {
                        Toast.makeText(this, "请输入用户名", Toast.LENGTH_SHORT).show();
                        showUsernameDialog();
                        return;
                    }

                    Cursor cursor = dbHelper.getUserByUsername(username);
                    if (cursor != null && cursor.moveToFirst()) {
                        int id = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_USER_ID));
                        currentUser = new User(id, username, 0);
                        saveUserInfo(id, username);
                        updateStatus("欢迎回来，" + username);
                        cursor.close();
                    } else {
                        long id = dbHelper.insertUser(username);
                        if (id != -1) {
                            currentUser = new User((int) id, username, 0);
                            saveUserInfo((int) id, username);
                            updateStatus("注册成功，" + username);
                        }
                    }
                })
                .setCancelable(false)
                .show();
    }

    private void saveUserInfo(int userId, String username) {
        prefs.edit()
                .putInt(KEY_USER_ID, userId)
                .putString(KEY_USERNAME, username)
                .apply();
    }

    private void initGoEasy() {
        try {
            GoEasy.init(host, appkey, this.getApplicationContext());
            connectGoEasy();
        } catch (Exception e) {
            Log.e(TAG, "GoEasy初始化失败: ", e);
            appendMessage("GoEasy初始化失败，请检查网络配置");
        }
    }

    private void connectGoEasy() {
        try {
            GoEasy.connect(new ConnectEventListener() {
                @Override
                public void onSuccess(GResult data) {
                    goEasyConnected = true;
                    runOnUiThread(() -> {
                        appendMessage("连接成功");
                        subscribeToGlobalChannel();
                    });
                }

                @Override
                public void onFailed(GResult error) {
                    runOnUiThread(() ->
                            appendMessage("连接失败: " + error.getData()));
                }

                @Override
                public void onProgress(int attempts) {
                    Log.i(TAG, "连接进度: " + attempts);
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "GoEasy连接异常: ", e);
            appendMessage("GoEasy连接异常: " + e.getMessage());
        }
    }

    private void subscribeToGlobalChannel() {
        try {
            GPubSub.subscribe("quiz_global", new SubscribeEventListener() {
                @Override
                public void onMessage(PubSubMessage message) {
                    handleGlobalMessage(message.getContent());
                }

                @Override
                public void onSuccess(GResult data) {
                    Log.i(TAG, "全局频道订阅成功");
                }

                @Override
                public void onFailed(GResult error) {
                    Log.e(TAG, "全局频道订阅失败: " + error.getData());
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "订阅全局频道异常: ", e);
        }
    }

    private void subscribeToRoomChannel(String roomId) {
        try {
            GPubSub.subscribe("quiz_room_" + roomId, new SubscribeEventListener() {
                @Override
                public void onMessage(PubSubMessage message) {
                    handleRoomMessage(message.getContent());
                }

                @Override
                public void onSuccess(GResult data) {
                    runOnUiThread(() ->
                            appendMessage("已加入房间频道"));
                }

                @Override
                public void onFailed(GResult error) {
                    runOnUiThread(() ->
                            appendMessage("加入房间频道失败: " + error.getData()));
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "订阅房间频道异常: ", e);
        }
    }

    private void handleGlobalMessage(String json) {
        try {
            MessageProtocol.GameMessage message = MessageProtocol.GameMessage.fromJson(json);
            if (message == null) return;

            switch (message.getType()) {
                case CREATE_ROOM:
                    handleRoomCreated(message);
                    break;
            }
        } catch (Exception e) {
            Log.e(TAG, "处理全局消息失败", e);
        }
    }

    private void handleRoomMessage(String json) {
        try {
            MessageProtocol.GameMessage message = MessageProtocol.GameMessage.fromJson(json);
            if (message == null) return;

            Log.d(TAG, "handleRoomMessage: type=" + message.getType() + ", sender=" + message.getSender());

            runOnUiThread(() -> {
                switch (message.getType()) {
                    case JOIN_ROOM:
                        handlePlayerJoined(message);
                        break;
                    case START_GAME:
                        handleGameStarted(message);
                        break;
                    case NEXT_QUESTION:
                        handleNextQuestion(message);
                        break;
                    case SUBMIT_ANSWER:
                        handleOpponentAnswer(message);
                        break;
                    case ANSWER_RESULT:
                        handleAnswerResult(message);
                        break;
                    case GAME_OVER:
                        handleGameOver(message);
                        break;
                    default:
                        break;
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "处理房间消息失败", e);
        }
    }

    private void createRoom() {
        if (currentUser == null) {
            Toast.makeText(this, "请先登录", Toast.LENGTH_SHORT).show();
            return;
        }

        currentRoomId = generateShortRoomId();
        isHost = true;

        MessageProtocol.RoomData roomData = new MessageProtocol.RoomData(currentRoomId, currentUser.getUsername(), 2);
        MessageProtocol.GameMessage message = new MessageProtocol.GameMessage(
                MessageProtocol.MessageType.CREATE_ROOM,
                "quiz_global",
                currentUser.getUsername(),
                roomData
        );

        publishMessage("quiz_global", message.toJson());
        subscribeToRoomChannel(currentRoomId);

        // 房主显示题型选择和题目数量设置
        layoutTypeSelect.setVisibility(View.VISIBLE);
        layoutQuestionCount.setVisibility(View.VISIBLE);

        updateStatus("房间创建成功，房间号: " + currentRoomId);
        appendMessage("等待其他玩家加入...");

        btnStartGame.setEnabled(false);
        btnStartGame.setVisibility(View.VISIBLE);

        etRoomId.setText(currentRoomId);
    }

    private String generateShortRoomId() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        Random random = new Random();
        StringBuilder sb = new StringBuilder(4);
        for (int i = 0; i < 4; i++) {
            sb.append(chars.charAt(random.nextInt(chars.length())));
        }
        return sb.toString();
    }

    private void joinRoom() {
        if (currentUser == null) {
            Toast.makeText(this, "请先登录", Toast.LENGTH_SHORT).show();
            return;
        }

        String roomId = etRoomId.getText().toString().trim();
        if (roomId.isEmpty()) {
            Toast.makeText(this, "请输入房间号", Toast.LENGTH_SHORT).show();
            return;
        }

        currentRoomId = roomId;
        isHost = false;

        MessageProtocol.GameMessage message = new MessageProtocol.GameMessage(
                MessageProtocol.MessageType.JOIN_ROOM,
                currentRoomId,
                currentUser.getUsername(),
                currentUser.getId()
        );

        publishMessage("quiz_room_" + currentRoomId, message.toJson());
        subscribeToRoomChannel(currentRoomId);

        updateStatus("已加入房间: " + currentRoomId);
        appendMessage("等待房主开始游戏...");
    }

    private void handleRoomCreated(MessageProtocol.GameMessage message) {
        MessageProtocol.RoomData roomData = (MessageProtocol.RoomData) message.getData();
        if (roomData != null) {
            appendMessage("房间创建: " + roomData.getRoomId() + " by " + roomData.getHost());
        }
    }

    private void handlePlayerJoined(MessageProtocol.GameMessage message) {
        String playerName = message.getSender();

        if (playerName != null && currentUser != null && playerName.equals(currentUser.getUsername())) {
            return;
        }

        appendMessage(playerName + " 加入了房间");

        if (isHost) {
            btnStartGame.setEnabled(true);
            updateStatus("可以开始游戏了");

            Object dataObj = message.getData();
            int opponentId = 0;
            if (dataObj instanceof Integer) {
                opponentId = (Integer) dataObj;
            } else if (dataObj instanceof Double) {
                opponentId = ((Double) dataObj).intValue();
            } else if (dataObj instanceof Number) {
                opponentId = ((Number) dataObj).intValue();
            }

            if (opponentId > 0) {
                opponentPlayerIdMap.put(playerName, opponentId);
            }

            if (opponentId > 0 && battleRecordId > 0) {
                try {
                    dbHelper.updateBattleRecordPlayer2(battleRecordId, opponentId);
                    Log.d(TAG, "handlePlayerJoined: 更新player2_id=" + opponentId);
                } catch (Exception e) {
                    Log.e(TAG, "更新player2_id失败: ", e);
                }
            }
        }
    }

    /**
     * 获取选中的题型ID拼接字符串，如 "0,1,2"
     */
    private String getSelectedTypeFilter() {
        StringBuilder sb = new StringBuilder();
        if (cbTypeSingle.isChecked()) {
            sb.append("0,");
        }
        if (cbTypeMulti.isChecked()) {
            sb.append("1,");
        }
        if (cbTypeJudge.isChecked()) {
            sb.append("2,");
        }
        if (sb.length() > 0) {
            sb.setLength(sb.length() - 1); // 去掉末尾逗号
        }
        return sb.toString();
    }
    /**
     * 获取设置的题目数量
     */
    private int getQuestionCount() {
        String countStr = etQuestionCount.getText().toString().trim();
        if (countStr.isEmpty()) {
            return 10; // 默认10题
        }

        try {
            int count = Integer.parseInt(countStr);
            if (count < 1) {
                return 1;
            } else if (count > 20) {
                return 20;
            }
            return count;
        } catch (NumberFormatException e) {
            return 10; // 解析失败时返回默认值
        }
    }
    private void startGame() {
        if (!isHost) {
            Toast.makeText(this, "只有房主可以开始游戏", Toast.LENGTH_SHORT).show();
            return;
        }

        String typeFilter = getSelectedTypeFilter();
        if (typeFilter.isEmpty()) {
            Toast.makeText(this, "请至少选择一种题型", Toast.LENGTH_SHORT).show();
            return;
        }

        int questionCount = getQuestionCount();
        loadQuestions(typeFilter, questionCount);

        if (questionList.isEmpty()) {
            Toast.makeText(this, "没有可用题目，请添加题目后再试", Toast.LENGTH_SHORT).show();
            return;
        }

        selectedQuestionIds.clear();
        for (Question q : questionList) {
            selectedQuestionIds.add((int) q.getId());
        }

        battleRecordId = dbHelper.insertBattleRecord(
                currentRoomId,
                currentUser.getId(),
                0,
                currentUser.getUsername(),
                "",
                questionList.size()
        );

        Log.d(TAG, "startGame: 房主创建对战记录 battleRecordId=" + battleRecordId + ", 题目数量=" + questionList.size());

        MessageProtocol.StartGameData startGameData = new MessageProtocol.StartGameData();
        startGameData.setBattleRecordId(battleRecordId);
        startGameData.setTotalQuestions(questionList.size());
        startGameData.setQuestionIds(selectedQuestionIds);
        startGameData.setHostId(currentUser.getId());
        startGameData.setHostName(currentUser.getUsername());

        MessageProtocol.GameMessage message = new MessageProtocol.GameMessage(
                MessageProtocol.MessageType.START_GAME,
                currentRoomId,
                currentUser.getUsername(),
                startGameData
        );

        publishMessage("quiz_room_" + currentRoomId, message.toJson());

        gameInProgress = true;
        currentQuestionIndex = 0;
        myScore = new ScoringEngine.PlayerScore();
        for (String oppName : opponentPlayerIdMap.keySet()) {
            if (!opponentScore.containsKey(oppName)) {
                opponentScore.put(oppName, new ScoringEngine.PlayerScore());
            }
        }
        hasAnsweredCurrentQuestion = false;

        showGameUI();
        sendNextQuestion();
    }

    private void handleGameStarted(MessageProtocol.GameMessage message) {
        if (gameInProgress) {
            return;
        }

        MessageProtocol.StartGameData startGameData = (MessageProtocol.StartGameData) message.getData();
        if (startGameData == null) {
            appendMessage("游戏开始！");
            return;
        }

        int totalQuestions = startGameData.getTotalQuestions();
        selectedQuestionIds = startGameData.getQuestionIds();
        int hostId = startGameData.getHostId();
        String hostName = startGameData.getHostName();

        if (!isHost && currentUser != null) {
            battleRecordId = dbHelper.insertBattleRecord(
                    message.getRoomId(),
                    hostId > 0 ? hostId : 0,
                    currentUser.getId(),
                    hostName != null ? hostName : "",
                    currentUser.getUsername(),
                    totalQuestions
            );
            Log.d(TAG, "handleGameStarted: 非房主创建本地记录 battleRecordId=" + battleRecordId);
        } else if (isHost) {
            battleRecordId = startGameData.getBattleRecordId();
            Log.d(TAG, "handleGameStarted: 房主使用自己创建的记录 battleRecordId=" + battleRecordId);
        }

        if (hostId > 0 && hostName != null) {
            opponentPlayerIdMap.put(hostName, hostId);
            opponentScore.put(hostName, new ScoringEngine.PlayerScore());
            Log.d(TAG, "handleGameStarted: 保存房主信息 name=" + hostName + ", id=" + hostId);
        }

        appendMessage("游戏开始！共 " + totalQuestions + " 题");

        currentRoomId = message.getRoomId();

        // 非房主加载题目（从selectedQuestionIds）
        if (!isHost) {
            loadQuestionsByIds();
        }

        gameInProgress = true;
        currentQuestionIndex = 0;
        myScore = new ScoringEngine.PlayerScore();
        hasAnsweredCurrentQuestion = false;

        showGameUI();
    }

    /**
     * 从数据库加载题目（房主用），按选定题型过滤
     */
    private void loadQuestions(String typeFilter, int count) {
        questionList.clear();
        Cursor cursor = dbHelper.getRandomQuestions(count, typeFilter);
        if (cursor != null) {
            while (cursor.moveToNext()) {
                Question q = buildQuestionFromCursor(cursor);
                if (q != null) {
                    questionList.add(q);
                }
            }
            cursor.close();
        }
    }

    /**
     * 根据selectedQuestionIds加载题目（非房主用）
     */
    private void loadQuestionsByIds() {
        questionList.clear();
        if (selectedQuestionIds.isEmpty()) return;

        Cursor cursor = dbHelper.getQuestionsByIds(selectedQuestionIds);
        if (cursor != null) {
            while (cursor.moveToNext()) {
                Question q = buildQuestionFromCursor(cursor);
                if (q != null) {
                    questionList.add(q);
                }
            }
            cursor.close();
        }
    }

    /**
     * 从游标构建Question对象（使用现有的DatabaseHelper表结构）
     */
    private Question buildQuestionFromCursor(Cursor cursor) {
        Question q = new Question();
        q.setId(cursor.getLong(cursor.getColumnIndexOrThrow("_id")));
        q.setQuestionText(cursor.getString(cursor.getColumnIndexOrThrow("question_text")));
        q.setQuestionType(cursor.getInt(cursor.getColumnIndexOrThrow("question_type")));
        q.setAnswer(cursor.getString(cursor.getColumnIndexOrThrow("answer")));

        // 解析JSON选项
        String optionsStr = cursor.getString(cursor.getColumnIndexOrThrow("options"));
        if (optionsStr != null) {
            try {
                JSONArray jsonArray = new JSONArray(optionsStr);
                List<String> options = new ArrayList<>();
                for (int i = 0; i < jsonArray.length(); i++) {
                    options.add(jsonArray.getString(i));
                }
                q.setOptions(options);
            } catch (Exception e) {
                Log.e(TAG, "解析选项JSON失败: " + optionsStr, e);
                // 回退：按逗号分割
                String cleaned = optionsStr.replace("[", "").replace("]", "").replace("\"", "");
                String[] parts = cleaned.split(",");
                List<String> options = new ArrayList<>();
                for (String part : parts) {
                    options.add(part.trim());
                }
                q.setOptions(options);
            }
        }

        if (q.getQuestionType() == Constants.TYPE_TRUE_FALSE) {
            // 确保判断题有标准选项
            List<String> tfOptions = new ArrayList<>();
            tfOptions.add("正确");
            tfOptions.add("错误");
            q.setOptions(tfOptions);
        }

        return q;
    }

    private void sendNextQuestion() {
        if (currentQuestionIndex >= questionList.size()) {
            endGame();
            return;
        }

        Question question = questionList.get(currentQuestionIndex);
        if (question == null) {
            currentQuestionIndex++;
            sendNextQuestion();
            return;
        }

        MessageProtocol.QuestionData questionData = new MessageProtocol.QuestionData();
        questionData.setQuestionIndex(currentQuestionIndex);
        questionData.setTotalQuestions(questionList.size());
        questionData.setQuestionId((int) question.getId());
        questionData.setContent(question.getQuestionText());
        questionData.setQuestionType(question.getQuestionType());
        questionData.setOptions(question.getOptions());
        questionData.setCorrectAnswer(question.getAnswer());
        questionData.setStartTime(System.currentTimeMillis());
        questionData.setTimeLimit(QUESTION_TIME_LIMIT);

        MessageProtocol.GameMessage message = new MessageProtocol.GameMessage(
                MessageProtocol.MessageType.NEXT_QUESTION,
                currentRoomId,
                currentUser.getUsername(),
                questionData
        );

        publishMessage("quiz_room_" + currentRoomId, message.toJson());

        Log.d(TAG, "sendNextQuestion: 发送第" + (currentQuestionIndex + 1) + "题, type=" + question.getQuestionType());

        displayQuestion(question);
        questionStartTime = System.currentTimeMillis();
        hasAnsweredCurrentQuestion = false;
        opponentAnsweredCurrent = false;
        startTimer();

        scheduleAutoNextQuestion();
    }

    private void handleNextQuestion(MessageProtocol.GameMessage message) {
        try {
            MessageProtocol.QuestionData questionData = (MessageProtocol.QuestionData) message.getData();
            if (questionData == null) {
                Log.w(TAG, "handleNextQuestion: questionData为null");
                return;
            }

            Log.d(TAG, "handleNextQuestion: 收到第" + (questionData.getQuestionIndex() + 1) + "题");

            currentQuestionIndex = questionData.getQuestionIndex();

            Question question = new Question();
            question.setId(questionData.getQuestionId());
            question.setQuestionText(questionData.getContent());
            question.setQuestionType(questionData.getQuestionType());
            question.setOptions(questionData.getOptions());
            question.setAnswer(questionData.getCorrectAnswer());

            if (currentQuestionIndex < questionList.size()) {
                questionList.set(currentQuestionIndex, question);
            } else {
                questionList.add(question);
            }

            displayQuestion(question);
            questionStartTime = questionData.getStartTime();
            hasAnsweredCurrentQuestion = false;
            opponentAnsweredCurrent = false;

            btnSubmit.setEnabled(true);

            startTimer();
        } catch (Exception e) {
            Log.e(TAG, "handleNextQuestion 异常: ", e);
        }
    }

    /**
     * 根据不同题型动态显示选项
     */
    private void displayQuestion(Question question) {
        tvQuestion.setText("第 " + (currentQuestionIndex + 1) + " 题: " + question.getQuestionText());

        // 设置题型标签
        String typeStr;
        switch (question.getQuestionType()) {
            case Constants.TYPE_SINGLE_CHOICE:
                typeStr = "【单选题】";
                break;
            case Constants.TYPE_MULTI_CHOICE:
                typeStr = "【多选题】";
                break;
            case Constants.TYPE_TRUE_FALSE:
                typeStr = "【判断题】";
                break;
            default:
                typeStr = "【题目】";
        }
        tvQuestionType.setText(typeStr);

        // 清除旧的选项视图
        optionsContainer.removeAllViews();
        currentOptionViews.clear();

        List<String> options = question.getOptions();
        if (options == null || options.isEmpty()) {
            Log.w(TAG, "displayQuestion: 选项列表为空");
            return;
        }

        if (question.getQuestionType() == Constants.TYPE_MULTI_CHOICE) {
            // 多选题 -> 使用CheckBox
            for (int i = 0; i < options.size(); i++) {
                CheckBox checkBox = new CheckBox(this);
                checkBox.setText(options.get(i));
                checkBox.setTextSize(16);
                checkBox.setPadding(40, 10, 10, 10);
                checkBox.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
                optionsContainer.addView(checkBox);
                currentOptionViews.add(checkBox);
            }
        } else {
            // 单选题或判断题 -> 使用RadioGroup + RadioButton
            RadioGroup radioGroup = new RadioGroup(this);
            radioGroup.setOrientation(RadioGroup.VERTICAL);
            radioGroup.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));

            for (int i = 0; i < options.size(); i++) {
                RadioButton radioButton = new RadioButton(this);
                radioButton.setText(options.get(i));
                radioButton.setTextSize(16);
                radioButton.setPadding(40, 10, 10, 10);
                radioButton.setId(View.generateViewId());

                RadioGroup.LayoutParams params = new RadioGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                params.setMargins(0, 0, 0, 5);
                radioGroup.addView(radioButton, params);
                currentOptionViews.add(radioButton);
            }

            optionsContainer.addView(radioGroup);
        }

        updateScoreDisplay();
    }

    private void startTimer() {
        if (timerRunnable != null) {
            timerHandler.removeCallbacks(timerRunnable);
        }

        final long[] timeLeft = {QUESTION_TIME_LIMIT / 1000};

        timerRunnable = new Runnable() {
            @Override
            public void run() {
                if (timeLeft[0] > 0 && gameInProgress) {
                    tvTimer.setText("剩余时间: " + timeLeft[0] + "秒");
                    timeLeft[0]--;
                    timerHandler.postDelayed(this, 1000);
                } else if (timeLeft[0] <= 0) {
                    tvTimer.setText("时间到！");
                    if (!hasAnsweredCurrentQuestion) {
                        autoSubmit();
                    }
                }
            }
        };

        timerHandler.post(timerRunnable);
    }

    /**
     * 获取用户当前选中的答案
     */
    private String getSelectedAnswer() {
        // 判断optionsContainer里放的是RadioGroup还是CheckBox列表
        View firstChild = optionsContainer.getChildAt(0);
        if (firstChild == null) return "";

        if (firstChild instanceof RadioGroup) {
            // 单选/判断题：找选中的RadioButton
            RadioGroup radioGroup = (RadioGroup) firstChild;
            int checkedId = radioGroup.getCheckedRadioButtonId();
            if (checkedId == -1) return "";
            RadioButton checkedBtn = findViewById(checkedId);
            // 注意：动态创建的RadioButton不能用findViewById跨层级找到
            // 改用遍历
            for (int i = 0; i < radioGroup.getChildCount(); i++) {
                View child = radioGroup.getChildAt(i);
                if (child instanceof RadioButton && child.getId() == checkedId) {
                    return ((RadioButton) child).getText().toString();
                }
            }
            // 如果没找到（理论上不会），使用备用方案
            RadioButton checkedRb = findViewById(checkedId);
            return checkedRb != null ? checkedRb.getText().toString() : "";
        } else {
            // 多选题：遍历所有CheckBox
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < optionsContainer.getChildCount(); i++) {
                View child = optionsContainer.getChildAt(i);
                if (child instanceof CheckBox) {
                    CheckBox cb = (CheckBox) child;
                    if (cb.isChecked()) {
                        if (sb.length() > 0) sb.append(",");
                        sb.append(cb.getText().toString());
                    }
                }
            }
            return sb.toString();
        }
    }

    private void submitAnswer() {
        if (!gameInProgress || currentUser == null) {
            Log.w(TAG, "submitAnswer: 游戏未进行或用户未登录");
            return;
        }

        if (hasAnsweredCurrentQuestion) {
            Toast.makeText(this, "你已经提交过答案了", Toast.LENGTH_SHORT).show();
            return;
        }

        if (currentQuestionIndex >= questionList.size()) {
            Log.w(TAG, "submitAnswer: 题目列表为空或索引越界");
            return;
        }

        String selectedAnswer = getSelectedAnswer();
        if (selectedAnswer.isEmpty()) {
            Toast.makeText(this, "请选择一个答案", Toast.LENGTH_SHORT).show();
            return;
        }

        long answerTime = System.currentTimeMillis();
        long timeCost = answerTime - questionStartTime;
        if (timeCost < 0) timeCost = 0;

        Question currentQuestion = questionList.get(currentQuestionIndex);
        if (currentQuestion == null) {
            Log.e(TAG, "submitAnswer: 当前题目对象为null");
            Toast.makeText(this, "题目数据异常", Toast.LENGTH_SHORT).show();
            return;
        }

        // 判题
        boolean isCorrect = checkAnswer(selectedAnswer, currentQuestion.getAnswer(), currentQuestion.getQuestionType());
        int calculatedScore = ScoringEngine.calculateScore(isCorrect, timeCost, QUESTION_TIME_LIMIT);

        if (isCorrect) {
            myScore.correctCount++;
            myScore.totalScore += calculatedScore;
        } else {
            // 答错时记录错题
            recordMistake(currentQuestion.getId());
        }
        myScore.totalAnswered++;
        myScore.totalTimeCost += timeCost;

        Log.d(TAG, "submitAnswer: 判题结果 - 正确答案=" + currentQuestion.getAnswer() +
                ", 我的答案=" + selectedAnswer + ", isCorrect=" + isCorrect +
                ", 得分=" + calculatedScore);

        appendMessage("你选择了 " + selectedAnswer +
                (isCorrect ? " ✓ +" + calculatedScore + "分" : " ✗ +0分") +
                " (" + (timeCost / 1000) + "秒)");
        updateScoreDisplay();

        if (battleRecordId > 0) {
            try {
                dbHelper.insertBattleDetail(
                        battleRecordId,
                        (int) currentQuestion.getId(),
                        currentUser.getId(),
                        selectedAnswer,
                        isCorrect,
                        timeCost
                );
            } catch (Exception e) {
                Log.e(TAG, "保存答题详情失败: ", e);
            }
        }

        MessageProtocol.AnswerData answerData = new MessageProtocol.AnswerData();
        answerData.setPlayerName(currentUser.getUsername());
        answerData.setPlayerId(currentUser.getId());
        answerData.setQuestionId((int) currentQuestion.getId());
        answerData.setSelectedAnswer(selectedAnswer);
        answerData.setAnswerTime(answerTime);
        answerData.setTimeCost(timeCost);
        answerData.setCorrect(isCorrect);
        answerData.setScore(calculatedScore);
        answerData.setTotalScore(myScore.totalScore);
        answerData.setCorrectCount(myScore.correctCount);
        answerData.setTotalAnswered(myScore.totalAnswered);

        MessageProtocol.GameMessage message = new MessageProtocol.GameMessage(
                MessageProtocol.MessageType.SUBMIT_ANSWER,
                currentRoomId,
                currentUser.getUsername(),
                answerData
        );

        publishMessage("quiz_room_" + currentRoomId, message.toJson());

        hasAnsweredCurrentQuestion = true;
        btnSubmit.setEnabled(false);
        disableOptions();

        if (timerRunnable != null) {
            timerHandler.removeCallbacks(timerRunnable);
        }

        if (isHost) {
            checkAllAnsweredAndProceed();
        } else {
            checkGameEndForNonHost();
        }
    }

    /**
     * 禁用所有选项控件
     */
    private void disableOptions() {
        View firstChild = optionsContainer.getChildAt(0);
        if (firstChild instanceof RadioGroup) {
            RadioGroup rg = (RadioGroup) firstChild;
            for (int i = 0; i < rg.getChildCount(); i++) {
                rg.getChildAt(i).setEnabled(false);
            }
        } else {
            for (int i = 0; i < optionsContainer.getChildCount(); i++) {
                optionsContainer.getChildAt(i).setEnabled(false);
            }
        }
    }

    /**
     * 判题逻辑，支持三种题型
     */
    private boolean checkAnswer(String userAnswer, String correctAnswer, int questionType) {
        if (userAnswer == null || userAnswer.isEmpty() || correctAnswer == null) {
            return false;
        }

        if (questionType == Constants.TYPE_SINGLE_CHOICE || questionType == Constants.TYPE_TRUE_FALSE) {
            // 单选题/判断题：精确匹配
            return userAnswer.trim().equals(correctAnswer.trim());
        } else if (questionType == Constants.TYPE_MULTI_CHOICE) {
            // 多选题：比较选项集合（无序）
            String[] userParts = userAnswer.split(",");
            String[] correctParts = correctAnswer.split(",");

            if (userParts.length != correctParts.length) {
                return false;
            }

            java.util.Set<String> userSet = new java.util.HashSet<>();
            for (String part : userParts) {
                userSet.add(part.trim());
            }

            for (String part : correctParts) {
                if (!userSet.contains(part.trim())) {
                    return false;
                }
            }
            return true;
        }

        return false;
    }

    private void autoSubmit() {
        if (!gameInProgress || hasAnsweredCurrentQuestion) {
            return;
        }

        Question currentQuestion = questionList.get(currentQuestionIndex);
        if (currentQuestion == null) {
            return;
        }

        long timeCost = QUESTION_TIME_LIMIT;

        myScore.totalAnswered++;
        myScore.totalTimeCost += timeCost;

        // 超时未作答也记录为错题
        recordMistake(currentQuestion.getId());

        Log.d(TAG, "autoSubmit: 超时未作答");

        if (battleRecordId > 0 && currentUser != null) {
            try {
                dbHelper.insertBattleDetail(
                        battleRecordId,
                        (int) currentQuestion.getId(),
                        currentUser.getId(),
                        "",
                        false,
                        timeCost
                );
            } catch (Exception e) {
                Log.e(TAG, "保存超时答题详情失败: ", e);
            }
        }

        MessageProtocol.AnswerData answerData = new MessageProtocol.AnswerData();
        answerData.setPlayerName(currentUser.getUsername());
        answerData.setPlayerId(currentUser.getId());
        answerData.setQuestionId((int) currentQuestion.getId());
        answerData.setSelectedAnswer("");
        answerData.setAnswerTime(System.currentTimeMillis());
        answerData.setTimeCost(QUESTION_TIME_LIMIT);
        answerData.setCorrect(false);
        answerData.setScore(0);
        answerData.setTotalScore(myScore.totalScore);
        answerData.setCorrectCount(myScore.correctCount);
        answerData.setTotalAnswered(myScore.totalAnswered);

        MessageProtocol.GameMessage message = new MessageProtocol.GameMessage(
                MessageProtocol.MessageType.SUBMIT_ANSWER,
                currentRoomId,
                currentUser.getUsername(),
                answerData
        );

        publishMessage("quiz_room_" + currentRoomId, message.toJson());

        appendMessage("时间到，未作答");
        hasAnsweredCurrentQuestion = true;
        btnSubmit.setEnabled(false);
        disableOptions();
        updateScoreDisplay();

        if (isHost) {
            checkAllAnsweredAndProceed();
        } else {
            checkGameEndForNonHost();
        }
    }
    private void recordMistake(long questionId) {
        if (currentUser == null || questionId <= 0) {
            return;
        }

        try {
            SQLiteDatabase db = dbHelper.getWritableDatabase();

            // 检查是否已在错题表中
            Cursor cursor = db.query(DatabaseHelper.TABLE_MISTAKES,
                    new String[]{"_id", "mistake_count"},
                    "question_id=?",
                    new String[]{String.valueOf(questionId)},
                    null, null, null);

            if (cursor.moveToFirst()) {
                // 已存在，增加错误次数
                int count = cursor.getInt(cursor.getColumnIndexOrThrow("mistake_count"));
                ContentValues values = new ContentValues();
                values.put("mistake_count", count + 1);
                values.put("last_mistake_time", System.currentTimeMillis());
                db.update(DatabaseHelper.TABLE_MISTAKES, values,
                        "question_id=?",
                        new String[]{String.valueOf(questionId)});

                Log.d(TAG, "recordMistake: 更新错题次数 questionId=" + questionId +
                        ", 新次数=" + (count + 1));
            } else {
                // 不存在，新增错题记录
                ContentValues values = new ContentValues();
                values.put("question_id", questionId);
                values.put("mistake_count", 1);
                values.put("last_mistake_time", System.currentTimeMillis());
                db.insert(DatabaseHelper.TABLE_MISTAKES, null, values);

                Log.d(TAG, "recordMistake: 新增错题记录 questionId=" + questionId);
            }

            cursor.close();
            db.close();
        } catch (Exception e) {
            Log.e(TAG, "recordMistake: 记录错题失败", e);
        }
    }
    private void checkGameEndForNonHost() {
        if (isHost || !gameInProgress) {
            return;
        }

        if (currentQuestionIndex >= questionList.size() - 1) {
            Log.d(TAG, "checkGameEndForNonHost: 非房主已完成所有题目，等待房主发送结束消息");
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (gameInProgress && !isHost) {
                    Log.w(TAG, "checkGameEndForNonHost: 超时未收到GAME_OVER，主动保存并结束");

                    if (battleRecordId > 0) {
                        try {
                            String opponentName = "对手";
                            int opponentId = 0;
                            if (!opponentScore.isEmpty()) {
                                opponentName = opponentScore.keySet().iterator().next();
                                Integer id = opponentPlayerIdMap.get(opponentName);
                                opponentId = (id != null) ? id : 0;
                            }

                            int winnerId = 0;
                            ScoringEngine.PlayerScore opponent = opponentScore.isEmpty() ?
                                    new ScoringEngine.PlayerScore() : opponentScore.values().iterator().next();
                            String winner = ScoringEngine.determineWinner(myScore, opponent);
                            if (winner.equals("player1")) {
                                winnerId = opponentId;
                            } else if (winner.equals("player2")) {
                                winnerId = currentUser != null ? currentUser.getId() : 0;
                            }

                            dbHelper.updateBattleResult(
                                    battleRecordId,
                                    winnerId,
                                    opponent.totalScore,
                                    myScore.totalScore,
                                    opponent.getAccuracy(),
                                    myScore.getAccuracy(),
                                    opponentName,
                                    currentUser != null ? currentUser.getUsername() : ""
                            );
                        } catch (Exception e) {
                            Log.e(TAG, "非房主主动保存结果失败: ", e);
                        }
                    }

                    gameInProgress = false;
                    showGameOverDialog("player2", myScore, new ScoringEngine.PlayerScore(), "对手");
                }
            }, 5000);
        }
    }

    private void handleOpponentAnswer(MessageProtocol.GameMessage message) {
        try {
            Object dataObj = message.getData();
            if (dataObj == null || currentUser == null) {
                Log.w(TAG, "handleOpponentAnswer: data或currentUser为null");
                return;
            }

            MessageProtocol.AnswerData answerData;
            if (dataObj instanceof MessageProtocol.AnswerData) {
                answerData = (MessageProtocol.AnswerData) dataObj;
            } else if (dataObj instanceof com.google.gson.JsonObject) {
                try {
                    com.google.gson.Gson gson = new com.google.gson.Gson();
                    answerData = gson.fromJson((com.google.gson.JsonObject) dataObj, MessageProtocol.AnswerData.class);
                } catch (Exception ex) {
                    Log.e(TAG, "handleOpponentAnswer: 手动转换失败: ", ex);
                    return;
                }
            } else {
                Log.e(TAG, "handleOpponentAnswer: 数据类型错误: " + dataObj.getClass().getName());
                return;
            }

            if (answerData == null) {
                Log.w(TAG, "handleOpponentAnswer: answerData解析失败");
                return;
            }

            String senderName = answerData.getPlayerName();
            String myName = currentUser.getUsername();

            if (senderName == null || senderName.isEmpty() || senderName.equals(myName)) {
                return;
            }

            String opponentName = senderName;
            int opponentId = answerData.getPlayerId();
            String opponentAnswer = answerData.getSelectedAnswer();
            if (opponentAnswer == null) opponentAnswer = "";

            opponentPlayerIdMap.put(opponentName, opponentId);

            ScoringEngine.PlayerScore score = new ScoringEngine.PlayerScore();
            score.totalScore = answerData.getTotalScore();
            score.correctCount = answerData.getCorrectCount();
            score.totalAnswered = answerData.getTotalAnswered();
            opponentScore.put(opponentName, score);

            Log.d(TAG, "handleOpponentAnswer: 已存储对手成绩 name=" + opponentName +
                    ", totalScore=" + score.totalScore);

            appendMessage(opponentName + " 选择了 " + opponentAnswer +
                    (answerData.isCorrect() ? " ✓ +" + answerData.getScore() + "分" : " ✗ +0分") +
                    " (当前总分:" + answerData.getTotalScore() + ")");
            updateScoreDisplay();

            if (battleRecordId > 0 && opponentId > 0) {
                try {
                    dbHelper.insertBattleDetail(
                            battleRecordId,
                            answerData.getQuestionId(),
                            opponentId,
                            opponentAnswer,
                            answerData.isCorrect(),
                            answerData.getTimeCost()
                    );

                    if (isHost) {
                        dbHelper.updateBattleRecordPlayer2(battleRecordId, opponentId);
                    }
                } catch (Exception e) {
                    Log.e(TAG, "更新数据库失败: ", e);
                }
            }

            opponentAnsweredCurrent = true;

            if (isHost) {
                checkAllAnsweredAndProceed();
            }
        } catch (Exception e) {
            Log.e(TAG, "handleOpponentAnswer 异常: ", e);
        }
    }

    private void scheduleAutoNextQuestion() {
        if (!isHost) return;

        if (autoNextRunnable != null) {
            autoNextHandler.removeCallbacks(autoNextRunnable);
        }

        autoNextRunnable = () -> {
            if (!gameInProgress || !isHost) return;

            if (!hasAnsweredCurrentQuestion) {
                autoSubmit();
                return;
            }

            if (!gameInProgress) return;

            proceedToNextQuestion();
        };

        autoNextHandler.postDelayed(autoNextRunnable, QUESTION_TIME_LIMIT + 1000);
    }

    private void checkAllAnsweredAndProceed() {
        if (!isHost || !gameInProgress) return;

        if (hasAnsweredCurrentQuestion && opponentAnsweredCurrent) {
            autoNextHandler.removeCallbacks(autoNextRunnable);
            opponentAnsweredCurrent = false;
            proceedToNextQuestion();
        }
    }

    private void proceedToNextQuestion() {
        if (!isHost || !gameInProgress) return;

        currentQuestionIndex++;
        sendNextQuestion();
    }

    private void handleAnswerResult(MessageProtocol.GameMessage message) {
        appendMessage("答题结果: " + message.getData());
    }

    private void endGame() {
        if (!isHost) return;

        gameInProgress = false;

        if (timerRunnable != null) {
            timerHandler.removeCallbacks(timerRunnable);
        }

        if (autoNextRunnable != null) {
            autoNextHandler.removeCallbacks(autoNextRunnable);
        }

        Log.d(TAG, "endGame: myScore=" + myScore.totalScore + ", opponentScore.size=" + opponentScore.size());

        String winner;
        ScoringEngine.PlayerScore opponent = null;
        String opponentName = "对手";
        int opponentId = 0;

        if (!opponentScore.isEmpty()) {
            opponent = opponentScore.values().iterator().next();
            opponentName = opponentScore.keySet().iterator().next();
            Integer id = opponentPlayerIdMap.get(opponentName);
            opponentId = (id != null) ? id : 0;
        }

        if (opponent == null) {
            opponent = new ScoringEngine.PlayerScore();
        }

        winner = ScoringEngine.determineWinner(myScore, opponent);

        int winnerId = 0;
        if (winner.equals("player1")) {
            winnerId = currentUser != null ? currentUser.getId() : 0;
        } else if (winner.equals("player2")) {
            winnerId = opponentId > 0 ? opponentId : -1;
        }

        try {
            if (opponentId > 0 && battleRecordId > 0) {
                dbHelper.updateBattleRecordPlayer2(battleRecordId, opponentId);
            }
        } catch (Exception e) {
            Log.e(TAG, "更新player2_id失败: ", e);
        }

        try {
            dbHelper.updateBattleResult(
                    battleRecordId,
                    winnerId,
                    myScore.totalScore,
                    opponent.totalScore,
                    myScore.getAccuracy(),
                    opponent.getAccuracy(),
                    currentUser != null ? currentUser.getUsername() : "",
                    opponentName
            );
            Log.d(TAG, "endGame: 更新对战结果成功 battleRecordId=" + battleRecordId + ", winnerId=" + winnerId);
        } catch (Exception e) {
            Log.e(TAG, "更新对战结果失败: ", e);
        }

        MessageProtocol.ScoreData player1ScoreData = myScore.toScoreData(
                currentUser != null ? currentUser.getUsername() : "玩家1",
                currentUser != null ? currentUser.getId() : 0
        );
        MessageProtocol.ScoreData player2ScoreData = opponent.toScoreData(opponentName, opponentId);

        MessageProtocol.GameOverData gameOverData = new MessageProtocol.GameOverData();
        gameOverData.setWinner(winner);
        gameOverData.setPlayer1Score(player1ScoreData);
        gameOverData.setPlayer2Score(player2ScoreData);
        gameOverData.setDuration(System.currentTimeMillis() - questionStartTime);

        MessageProtocol.GameMessage message = new MessageProtocol.GameMessage(
                MessageProtocol.MessageType.GAME_OVER,
                currentRoomId,
                currentUser != null ? currentUser.getUsername() : "系统",
                gameOverData
        );

        publishMessage("quiz_room_" + currentRoomId, message.toJson());

        showGameOverDialog(winner, myScore, opponent, opponentName);
    }

    private void handleGameOver(MessageProtocol.GameMessage message) {
        // 房主主动结束游戏时已显示过弹窗，忽略自己发送的消息
        if (isHost && !gameInProgress) {
            Log.d(TAG, "handleGameOver: 房主已处理过游戏结束，忽略回环消息");
            return;
        }

        gameInProgress = false;

        if (timerRunnable != null) {
            timerHandler.removeCallbacks(timerRunnable);
        }

        if (autoNextRunnable != null) {
            autoNextHandler.removeCallbacks(autoNextRunnable);
        }

        MessageProtocol.GameOverData gameOverData = (MessageProtocol.GameOverData) message.getData();
        if (gameOverData != null) {
            if (!isHost && battleRecordId > 0 && gameOverData.getPlayer1Score() != null && gameOverData.getPlayer2Score() != null) {
                try {
                    int winnerId = 0;
                    if (gameOverData.getWinner().equals("player1")) {
                        winnerId = gameOverData.getPlayer1Score().getPlayerId();
                    } else if (gameOverData.getWinner().equals("player2")) {
                        winnerId = gameOverData.getPlayer2Score().getPlayerId();
                    }

                    dbHelper.updateBattleResult(
                            battleRecordId,
                            winnerId,
                            gameOverData.getPlayer1Score().getCurrentScore(),
                            gameOverData.getPlayer2Score().getCurrentScore(),
                            gameOverData.getPlayer1Score().getAccuracy(),
                            gameOverData.getPlayer2Score().getAccuracy(),
                            gameOverData.getPlayer1Score().getPlayerName(),
                            gameOverData.getPlayer2Score().getPlayerName()
                    );
                    Log.d(TAG, "handleGameOver: 非房主更新对战结果成功 battleRecordId=" + battleRecordId);
                } catch (Exception e) {
                    Log.e(TAG, "非房主更新对战结果失败: ", e);
                }
            }

            if (isHost) {
                showGameOverDialogWithScoreData(gameOverData.getWinner(), gameOverData.getPlayer1Score(), gameOverData.getPlayer2Score(), true);
            } else {
                showGameOverDialogWithScoreData(gameOverData.getWinner(), gameOverData.getPlayer1Score(), gameOverData.getPlayer2Score(), false);
            }
        } else {
            showGameOverDialog("player1", myScore, new ScoringEngine.PlayerScore(), "对手");
        }
    }


    private void showGameOverDialog(String winner, ScoringEngine.PlayerScore player1, ScoringEngine.PlayerScore player2, String opponentName) {
        String resultText;
        if (winner.equals("player1")) {
            resultText = "恭喜你获胜！";
        } else if (winner.equals("player2")) {
            resultText = "很遗憾，你输了";
        } else {
            resultText = "平局！";
        }

        new AlertDialog.Builder(this)
                .setTitle("游戏结束")
                .setMessage(resultText + "\n\n你的得分: " + player1.totalScore +
                        "\n准确率: " + String.format("%.1f", player1.getAccuracy()) + "%" +
                        "\n答对: " + player1.correctCount + "/" + player1.totalAnswered +
                        "\n\n" + opponentName + " 得分: " + player2.totalScore +
                        "\n准确率: " + String.format("%.1f", player2.getAccuracy()) + "%" +
                        "\n答对: " + player2.correctCount + "/" + player2.totalAnswered)
                .setPositiveButton("查看历史", (dialog, which) -> showHistory())
                .setNegativeButton("返回大厅", (dialog, which) -> backToLobby())
                .show();
    }

    private void showGameOverDialogWithScoreData(String winner, MessageProtocol.ScoreData player1, MessageProtocol.ScoreData player2, boolean isHostPlayer) {
        String resultText;
        if (isHostPlayer) {
            if (winner.equals("player1")) {
                resultText = "恭喜你获胜！";
            } else if (winner.equals("player2")) {
                resultText = "很遗憾，你输了";
            } else {
                resultText = "平局！";
            }
        } else {
            if (winner.equals("player2")) {
                resultText = "恭喜你获胜！";
            } else if (winner.equals("player1")) {
                resultText = "很遗憾，你输了";
            } else {
                resultText = "平局！";
            }
        }

        StringBuilder message = new StringBuilder(resultText);

        if (player1 != null) {
            String label = isHostPlayer ? "你" : player1.getPlayerName();
            message.append("\n\n").append(label).append(": ")
                    .append("\n得分: ").append(player1.getCurrentScore())
                    .append("\n准确率: ").append(String.format("%.1f", player1.getAccuracy()))
                    .append("%")
                    .append("\n答对: ").append(player1.getCorrectCount())
                    .append("/").append(player1.getTotalAnswered());
        }

        if (player2 != null) {
            String label = isHostPlayer ? player2.getPlayerName() : "你";
            message.append("\n\n").append(label).append(": ")
                    .append("\n得分: ").append(player2.getCurrentScore())
                    .append("\n准确率: ").append(String.format("%.1f", player2.getAccuracy()))
                    .append("%")
                    .append("\n答对: ").append(player2.getCorrectCount())
                    .append("/").append(player2.getTotalAnswered());
        }

        new AlertDialog.Builder(this)
                .setTitle("游戏结束")
                .setMessage(message.toString())
                .setPositiveButton("查看历史", (dialog, which) -> showHistory())
                .setNegativeButton("返回大厅", (dialog, which) -> backToLobby())
                .show();
    }

    private void showGameUI() {
        runOnUiThread(() -> {
            layoutLobby.setVisibility(View.GONE);
            layoutGame.setVisibility(View.VISIBLE);
            layoutHistory.setVisibility(View.GONE);
        });
    }

    private void backToLobby() {
        runOnUiThread(() -> {
            layoutLobby.setVisibility(View.VISIBLE);
            layoutGame.setVisibility(View.GONE);
            layoutHistory.setVisibility(View.GONE);
            updateStatus("准备就绪");
        });
    }

    private void showHistory() {
        if (currentUser == null) return;

        Cursor cursor = dbHelper.getBattleRecordsByUserId(currentUser.getId());

        StringBuilder history = new StringBuilder("=== 对战历史 ===\n\n");

        if (cursor != null && cursor.getCount() > 0) {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

            while (cursor.moveToNext()) {
                long startTime = cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_START_TIME));
                String date = startTime > 1000000000000L ? sdf.format(new Date(startTime)) : "未知时间";

                String player1Name = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_PLAYER1_NAME));
                String player2Name = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_PLAYER2_NAME));

                int player1Id = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_PLAYER1_ID));
                int player2Id = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_PLAYER2_ID));

                if (player1Name == null || player1Name.isEmpty()) {
                    player1Name = "玩家" + player1Id;
                }
                if (player2Name == null || player2Name.isEmpty()) {
                    player2Name = player2Id > 0 ? "玩家" + player2Id : "对手";
                }

                int player1Score = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_PLAYER1_SCORE));
                int player2Score = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_PLAYER2_SCORE));
                double player1Accuracy = cursor.getDouble(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_PLAYER1_ACCURACY));
                double player2Accuracy = cursor.getDouble(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_PLAYER2_ACCURACY));

                int winnerId = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_WINNER_ID));

                String winnerName;
                if (winnerId == 0) {
                    winnerName = "平局";
                } else if (winnerId == player1Id) {
                    winnerName = player1Name + "赢";
                } else if (winnerId == player2Id) {
                    winnerName = player2Name + "赢";
                } else {
                    winnerName = "未知";
                }

                history.append("时间: ").append(date).append("\n")
                        .append(player1Name).append(" vs ").append(player2Name).append("\n")
                        .append("结果: ").append(winnerName).append("\n")
                        .append("得分: ").append(player1Score).append(" vs ").append(player2Score).append("\n")
                        .append("准确率: ").append(String.format("%.1f", player1Accuracy)).append("% vs ")
                        .append(String.format("%.1f", player2Accuracy)).append("%\n")
                        .append("-------------------\n\n");
            }
        } else {
            history.append("暂无对战记录");
        }

        if (cursor != null) cursor.close();

        new AlertDialog.Builder(this)
                .setTitle("对战历史")
                .setMessage(history.toString())
                .setPositiveButton("关闭", null)
                .show();
    }

    private void updateStatus(String status) {
        runOnUiThread(() -> {
            if (tvStatus != null) {
                tvStatus.setText(status);
            }
        });
    }

    private void updateScoreDisplay() {
        runOnUiThread(() -> {
            if (tvScore != null) {
                String myScoreText = "我: " + myScore.totalScore + "分\n准确率: " + String.format("%.1f", myScore.getAccuracy()) + "%";
                tvScore.setText(myScoreText);
            }

            if (tvOpponentScore != null) {
                String myName = currentUser != null ? currentUser.getUsername() : "";

                ScoringEngine.PlayerScore oppScore = null;
                String oppName = null;

                for (Map.Entry<String, ScoringEngine.PlayerScore> entry : opponentScore.entrySet()) {
                    String entryName = entry.getKey();
                    if (entryName != null && !entryName.equals(myName)) {
                        oppName = entryName;
                        oppScore = entry.getValue();
                        break;
                    }
                }

                if (oppScore == null && !opponentScore.isEmpty()) {
                    for (Map.Entry<String, ScoringEngine.PlayerScore> entry : opponentScore.entrySet()) {
                        oppName = entry.getKey();
                        oppScore = entry.getValue();
                        break;
                    }
                }

                if (oppScore != null && oppName != null) {
                    String oppScoreText = oppName + ": " + oppScore.totalScore + "分\n准确率: " +
                            String.format("%.1f", oppScore.getAccuracy()) + "%";
                    tvOpponentScore.setText(oppScoreText);
                } else {
                    tvOpponentScore.setText("对手: 等待中...\n准确率: --");
                }
            }
        });
    }

    private void appendMessage(String message) {
        runOnUiThread(() -> {
            if (tvMessages != null) {
                @SuppressLint("SimpleDateFormat")
                SimpleDateFormat sdf = new SimpleDateFormat("HH:mm:ss");
                String time = sdf.format(new Date());
                tvMessages.append(time + " " + message + "\n");
            }
        });
    }

    private void publishMessage(String channel, String content) {
        try {
            GPubSub.publish(channel, content, new GoEasyEventListener() {
                @Override
                public void onSuccess(GResult gResult) {
                    Log.i(TAG, "消息发送成功");
                }

                @Override
                public void onFailed(GResult error) {
                    Log.e(TAG, "消息发送失败: " + error.getData());
                    runOnUiThread(() ->
                            appendMessage("消息发送失败: " + error.getData()));
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "publishMessage异常: ", e);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (timerRunnable != null) {
            timerHandler.removeCallbacks(timerRunnable);
        }
        if (autoNextRunnable != null) {
            autoNextHandler.removeCallbacks(autoNextRunnable);
        }
    }
}
