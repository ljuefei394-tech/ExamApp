package com.example.examapp.battle;

import static com.example.examapp.battle.GoEasyConfig.appkey;
import static com.example.examapp.battle.GoEasyConfig.host;

import android.annotation.SuppressLint;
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

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.widget.CompoundButtonCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.examapp.R;
import com.example.examapp.adapter.TagAdapter;
import com.example.examapp.model.Tag;
import com.example.examapp.utils.QuestionCountFields;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.model.Question;
import com.example.examapp.model.User;
import com.example.examapp.utils.Constants;

import org.json.JSONArray;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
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
    private View layoutGame, layoutLobby;
    // 题型选择
    private LinearLayout layoutTypeSelect, layoutQuestionCount;
    private CheckBox cbTypeSingle, cbTypeMulti, cbTypeJudge;
    private View layoutTags, leaveRoomButton;
    private QuestionCountFields countFields;
    private final List<Tag> selectedTags = new ArrayList<>();
    private TagAdapter tagAdapter;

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
    private ScoringEngine.PlayerScore opponentScore = new ScoringEngine.PlayerScore();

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

    // The remote seat is local to this record. SQLite account ids are positive.
    private static final int REMOTE_SEAT = -1;
    private String session, peer, peerName;
    private final Handler roomHandler = new Handler(Looper.getMainLooper());
    private final java.util.Set<Integer> receipts = new java.util.HashSet<>();
    private MessageProtocol.AnswerData hostReceipt, guestReceipt;
    private boolean goEasyConnected = false;
    private boolean peerReady;
    private int roundNumber;
    private AlertDialog gameOverDialog, historyDialog;
    private Runnable retrySettlement;
    private boolean awaitingSettlement;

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
        layoutTypeSelect = findViewById(R.id.layout_type_select);
        layoutQuestionCount = findViewById(R.id.layout_question_count);
        cbTypeSingle = findViewById(R.id.cb_type_single);
        cbTypeMulti = findViewById(R.id.cb_type_multi);
        cbTypeJudge = findViewById(R.id.cb_type_judge);
        layoutTags = findViewById(R.id.layout_battle_tags);
        leaveRoomButton = findViewById(R.id.btn_leave_room);
        leaveRoomButton.setOnClickListener(v -> backToLobby());
        countFields = new QuestionCountFields(this, etQuestionCount, "按总题数随机抽取，最多 20 道",
                cbTypeSingle, cbTypeMulti, cbTypeJudge);

        if (tvMessages != null) {
            tvMessages.setMovementMethod(new ScrollingMovementMethod());
        }

        btnCreateRoom.setOnClickListener(v -> createRoom());
        btnJoinRoom.setOnClickListener(v -> joinRoom());
        btnStartGame.setOnClickListener(v -> startGame());
        btnSubmit.setOnClickListener(v -> submitAnswer());
        btnViewHistory.setOnClickListener(v -> showHistory());

        View backBtn = findViewById(R.id.battle_back_button);
        if (backBtn != null) {
            backBtn.setOnClickListener(v -> onBackPressed());
        }
        View gameBackBtn = findViewById(R.id.battle_game_back_button);
        if (gameBackBtn != null) {
            gameBackBtn.setOnClickListener(v -> onBackPressed());
        }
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

                    try (Cursor cursor = dbHelper.getUserByUsername(username)) {
                        if (cursor != null && cursor.moveToFirst()) {
                            int id = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_USER_ID));
                            currentUser = new User(id, username, 0);
                            saveUserInfo(id, username);
                            updateStatus("欢迎回来，" + username);
                        } else {
                            long id = dbHelper.insertUser(username);
                            if (id != -1) {
                                currentUser = new User((int) id, username, 0);
                                saveUserInfo((int) id, username);
                                updateStatus("注册成功，" + username);
                            }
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
            if (appkey == null || appkey.trim().isEmpty()) {
                btnCreateRoom.setEnabled(false);
                btnJoinRoom.setEnabled(false);
                appendMessage("请配置 GOEASY_APPKEY 后重新构建");
                updateStatus("联机未配置，请配置 GOEASY_APPKEY 后重新构建");
                return;
            }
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
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        goEasyConnected = true;
                        appendMessage("连接成功");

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

    private void subscribeToRoomChannel(String roomId) {
        String joiningSession = session;
        GPubSub.subscribe("quiz_room_" + roomId, new SubscribeEventListener() {
            @Override public void onMessage(PubSubMessage incoming) {
                runOnUiThread(() -> {
                    if (joiningSession.equals(session) && !isFinishing() && !isDestroyed())
                        handleRoomMessage(incoming.getContent());
                });
            }
            @Override public void onSuccess(GResult result) {
                runOnUiThread(() -> {
                    if (!joiningSession.equals(session)) return;
                    if (isHost) updateStatus("等待玩家加入，房间号 " + roomId);
                    else send(MessageProtocol.MessageType.JOIN_ROOM, currentUser.getUsername(), null);
                });
            }
            @Override public void onFailed(GResult error) {
                runOnUiThread(() -> {
                    if (joiningSession.equals(session)) leaveWithStatus("房间订阅失败");
                });
            }
        });
    }

    private void send(MessageProtocol.MessageType type, Object data, String target) {
        MessageProtocol.GameMessage message = new MessageProtocol.GameMessage(type, currentRoomId, session, data);
        message.setTarget(target);
        if (type.usesRound()) message.setRoundNumber(roundNumber);
        publishMessage("quiz_room_" + currentRoomId, message.toJson());
    }

    private void handleRoomMessage(String json) {
        try {
            MessageProtocol.GameMessage message = MessageProtocol.GameMessage.fromJson(json);
            if (message == null) return;

            String sender = message.getSender();
            if (sender == null || session.equals(sender) || !currentRoomId.equals(message.getRoomId())) return;
            if (message.getType() == MessageProtocol.MessageType.JOIN_ROOM && isHost) {
                if (peer != null && !peer.equals(sender)) {
                    send(MessageProtocol.MessageType.JOIN_REJECT, "", sender);
                } else {
                    peer = sender;
                    peerName = (String) message.getData();
                    if (!peerReady) {
                        roomHandler.removeCallbacksAndMessages(null);
                        roomHandler.postDelayed(() -> {
                            send(MessageProtocol.MessageType.LEAVE_ROOM, "", peer);
                            peer = peerName = null;
                            updateStatus("等待玩家加入，房间号 " + currentRoomId);
                        }, 15000);
                    }
                    send(MessageProtocol.MessageType.JOIN_ACK, currentUser.getUsername(), peer);
                }
                return;
            }
            if (!session.equals(message.getTarget())) return;
            if (message.getType() == MessageProtocol.MessageType.JOIN_ACK && !isHost && peer == null) {
                peer = sender;
                peerName = (String) message.getData();
                roomHandler.removeCallbacksAndMessages(null);
                send(MessageProtocol.MessageType.PLAYER_READY, "", peer);
                updateStatus("已加入房间 " + currentRoomId);
                return;
            }
            if (message.getType() == MessageProtocol.MessageType.JOIN_REJECT && !isHost && peer == null) {
                leaveWithStatus("房间已满");
                return;
            }
            if (!sender.equals(peer)) return;
            MessageProtocol.MessageType type = message.getType();
            if (type == null || (type.usesRound() && type != MessageProtocol.MessageType.START_GAME
                    && !message.isForRound(roundNumber))) return;
            switch (type) {
                case PLAYER_READY:
                    if (isHost && !peerReady) {
                        peerReady = true;
                        roomHandler.removeCallbacksAndMessages(null);
                        btnStartGame.setEnabled(true);
                        updateStatus(peerName + " 已加入，可以开始");
                    }
                    break;
                case LEAVE_ROOM:
                    if (isHost) {
                        boolean interrupted = gameInProgress;
                        peer = peerName = null;
                        peerReady = false;
                        resetRound();
                        if (interrupted) showRoomUI();
                        updateStatus(interrupted ? "对方已退出，本局未结算" : "等待玩家加入，房间号 " + currentRoomId);
                    } else {
                        peer = null;
                        leaveWithStatus("房主已退出房间");
                    }
                    break;
                case START_GAME: if (!isHost) handleGameStarted(message); break;
                case NEXT_QUESTION: if (!isHost && gameInProgress) handleNextQuestion(message); break;
                case SUBMIT_ANSWER: if (isHost && gameInProgress) handleOpponentAnswer(message); break;
                case ANSWER_RESULT:
                    if (!isHost && battleRecordId > 0) handleAnswerResult(message);
                    break;
                case GAME_OVER:
                    if (!isHost && gameInProgress) handleGameOver(message);
                    else if (!isHost && battleRecordId > 0) send(MessageProtocol.MessageType.GAME_OVER_ACK, null, peer);
                    break;
                case GAME_OVER_ACK:
                    if (isHost && awaitingSettlement) {
                        stopSettlementRetry();
                        btnStartGame.setEnabled(true);
                        updateStatus("房间 " + currentRoomId + "，可以开始下一局");
                    }
                    break;
                default: break;
            }

        } catch (Exception e) {
            Log.e(TAG, "处理房间消息失败", e);
        }
    }

    private void createRoom() {
        if (currentUser == null) {
            Toast.makeText(this, "请先登录", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!enterRoom(true, generateShortRoomId())) return;

        setupBattleTags();
        // 房主显示题型选择和题目数量设置
        layoutTypeSelect.setVisibility(View.VISIBLE);
        layoutQuestionCount.setVisibility(View.VISIBLE);
        layoutTags.setVisibility(View.VISIBLE);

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

        enterRoom(false, roomId.toUpperCase(java.util.Locale.ROOT));
    }

    private boolean enterRoom(boolean hostRole, String roomId) {
        if (!goEasyConnected) {
            Toast.makeText(this, "请先连接联机服务", Toast.LENGTH_SHORT).show();
            return false;
        }
        currentRoomId = roomId;
        session = java.util.UUID.randomUUID().toString();
        isHost = hostRole;
        btnCreateRoom.setEnabled(false);
        btnJoinRoom.setEnabled(false);
        leaveRoomButton.setVisibility(View.VISIBLE);
        updateStatus("正在连接房间 " + roomId);
        if (!isHost) roomHandler.postDelayed(() -> leaveWithStatus("房主未响应，请核对房间号"), 15000);
        subscribeToRoomChannel(roomId);
        return true;
    }

    private void setupBattleTags() {
        List<Tag> tags = dbHelper.getSelectableTags();
        String initial = getIntent().getStringExtra("selected_tags");
        List<String> preselected = initial == null ? Collections.emptyList()
                : java.util.Arrays.asList(initial.split(","));
        selectedTags.clear();
        for (Tag tag : tags) {
            if (preselected.contains(String.valueOf(tag.getId()))) selectedTags.add(tag);
        }

        RecyclerView list = findViewById(R.id.battle_tags);
        list.setLayoutManager(new GridLayoutManager(this, 3));
        tagAdapter = new TagAdapter(this, tags, true, tag -> {
            if (!selectedTags.remove(tag)) selectedTags.add(tag);
            tagAdapter.setSelectedTags(selectedTags);
            countFields.setAvailable(dbHelper.getQuestionCountsByType(selectedTagFilter()));
        });
        tagAdapter.setSelectedTags(selectedTags);
        list.setAdapter(tagAdapter);
        countFields.setAvailable(dbHelper.getQuestionCountsByType(selectedTagFilter()));
    }

    private String selectedTagFilter() {
        List<String> ids = new ArrayList<>();
        for (Tag tag : selectedTags) ids.add(String.valueOf(tag.getId()));
        return android.text.TextUtils.join(",", ids);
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
        if (!isHost || gameInProgress || peer == null || !peerReady || awaitingSettlement) {
            Toast.makeText(this, "只有房主可以开始游戏", Toast.LENGTH_SHORT).show();
            return;
        }

        String typeFilter = getSelectedTypeFilter();
        if (typeFilter.isEmpty()) {
            Toast.makeText(this, "请至少选择一种题型", Toast.LENGTH_SHORT).show();
            return;
        }

        int[] typeCounts;
        String tags = selectedTagFilter();
        countFields.setAvailable(dbHelper.getQuestionCountsByType(tags));
        try {
            typeCounts = countFields.validatedCounts(20);
        } catch (IllegalArgumentException ex) {
            Toast.makeText(this, ex.getMessage(), Toast.LENGTH_SHORT).show();
            return;
        }
        questionList.clear();
        if (typeCounts == null) {
            loadQuestions(typeFilter, getQuestionCount(), tags);
        } else {
            for (int type = 0; type < typeCounts.length; type++) {
                if (typeCounts[type] > 0) loadQuestions(String.valueOf(type), typeCounts[type], tags);
            }
            if (questionList.size() != QuestionCountFields.sum(typeCounts)) {
                Toast.makeText(this, "可用题目已变化，请重新设置题数", Toast.LENGTH_SHORT).show();
                return;
            }
            Collections.shuffle(questionList);
        }
        resetRound();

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
                REMOTE_SEAT,
                currentUser.getUsername(),
                peerName,
                questionList.size()
        );

        if (battleRecordId <= 0) {
            Toast.makeText(this, "无法保存对战记录，请重试", Toast.LENGTH_SHORT).show();
            return;
        }
        roundNumber++;
        btnStartGame.setEnabled(false);

        MessageProtocol.StartGameData startGameData = new MessageProtocol.StartGameData();
        startGameData.firstQuestion = questionData(0);

        startGameData.setTotalQuestions(questionList.size());
        startGameData.setQuestionIds(selectedQuestionIds);

        send(MessageProtocol.MessageType.START_GAME, startGameData, peer);
        gameInProgress = true;
        currentQuestionIndex = 0;
        showGameUI();
        sendNextQuestion();
    }

    private void handleGameStarted(MessageProtocol.GameMessage message) {
        if (gameInProgress || message.getRoundNumber() <= roundNumber) {
            return;
        }

        MessageProtocol.StartGameData startGameData = (MessageProtocol.StartGameData) message.getData();
        if (startGameData == null) return;

        int totalQuestions = startGameData.getTotalQuestions();
        if (totalQuestions < 1 || totalQuestions > 20 || startGameData.getQuestionIds() == null
                || startGameData.getQuestionIds().size() != totalQuestions || startGameData.firstQuestion == null
                || startGameData.firstQuestion.getQuestionIndex() != 0) return;
        resetRound();
        roundNumber = message.getRoundNumber();
        selectedQuestionIds = startGameData.getQuestionIds();
        battleRecordId = dbHelper.insertBattleRecord(currentRoomId, REMOTE_SEAT, currentUser.getId(),
                peerName, currentUser.getUsername(), totalQuestions);
        if (battleRecordId <= 0) {
            leaveWithStatus("无法保存对战记录");
            return;
        }
        questionList = new ArrayList<>(Collections.nCopies(totalQuestions, null));
        gameInProgress = true;
        currentQuestionIndex = -1;
        showGameUI();
        receiveQuestion(startGameData.firstQuestion);
    }

    /**
     * 从数据库加载题目（房主用），按选定题型过滤
     */
    private void loadQuestions(String typeFilter, int count, String tags) {
        try (Cursor cursor = dbHelper.getRandomQuestions(count, typeFilter, tags)) {
            while (cursor.moveToNext()) questionList.add(buildQuestionFromCursor(cursor));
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

        if (currentQuestionIndex > 0) send(MessageProtocol.MessageType.NEXT_QUESTION, questionData(currentQuestionIndex), peer);
        btnSubmit.setEnabled(true);
        displayQuestion(question);
        questionStartTime = android.os.SystemClock.elapsedRealtime();
        hasAnsweredCurrentQuestion = false;
        opponentAnsweredCurrent = false;
        startTimer();

        scheduleAutoNextQuestion();
    }

    private MessageProtocol.QuestionData questionData(int index) {
        Question question = questionList.get(index);
        MessageProtocol.QuestionData questionData = new MessageProtocol.QuestionData();
        questionData.setQuestionIndex(index);
        questionData.setQuestionId((int) question.getId());
        questionData.setContent(question.getQuestionText());
        questionData.setQuestionType(question.getQuestionType());
        questionData.setOptions(question.getOptions());
        return questionData;
    }

    private void handleNextQuestion(MessageProtocol.GameMessage message) {
        receiveQuestion((MessageProtocol.QuestionData) message.getData());
    }

    private void receiveQuestion(MessageProtocol.QuestionData questionData) {
        try {
            if (questionData == null || questionData.getQuestionIndex() <= currentQuestionIndex
                    || questionData.getQuestionIndex() >= questionList.size()
                    || questionData.getQuestionId() != selectedQuestionIds.get(questionData.getQuestionIndex())) return;
            armPeerTimeout();
            Log.d(TAG, "handleNextQuestion: 收到第" + (questionData.getQuestionIndex() + 1) + "题");

            currentQuestionIndex = questionData.getQuestionIndex();

            Question question = new Question();
            question.setId(questionData.getQuestionId());
            question.setQuestionText(questionData.getContent());
            question.setQuestionType(questionData.getQuestionType());
            question.setOptions(questionData.getOptions());

            questionList.set(currentQuestionIndex, question);

            displayQuestion(question);
            questionStartTime = android.os.SystemClock.elapsedRealtime();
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
                typeStr = "单选题";
                break;
            case Constants.TYPE_MULTI_CHOICE:
                typeStr = "多选题";
                break;
            case Constants.TYPE_TRUE_FALSE:
                typeStr = "判断题";
                break;
            default:
                typeStr = "题目";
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

        float density = getResources().getDisplayMetrics().density;
        int padH = (int) (14 * density);
        int padV = (int) (14 * density);
        int marginB = (int) (10 * density);
        int optionTextColor = ContextCompat.getColor(this, R.color.paper_text_primary);
        android.content.res.ColorStateList tintList =
                ContextCompat.getColorStateList(this, R.color.primary_color);

        if (question.getQuestionType() == Constants.TYPE_MULTI_CHOICE) {
            // 多选题 -> 使用CheckBox
            for (int i = 0; i < options.size(); i++) {
                CheckBox checkBox = new CheckBox(this);
                checkBox.setText(options.get(i));
                checkBox.setTextSize(15);
                checkBox.setTextColor(optionTextColor);
                checkBox.setBackgroundResource(R.drawable.bg_paper_option_selector);
                CompoundButtonCompat.setButtonTintList(checkBox, tintList);
                checkBox.setPadding(padH, padV, padH, padV);
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                params.setMargins(0, 0, 0, marginB);
                checkBox.setLayoutParams(params);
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
                radioButton.setTextSize(15);
                radioButton.setTextColor(optionTextColor);
                radioButton.setBackgroundResource(R.drawable.bg_paper_option_selector);
                CompoundButtonCompat.setButtonTintList(radioButton, tintList);
                radioButton.setPadding(padH, padV, padH, padV);
                radioButton.setId(View.generateViewId());

                RadioGroup.LayoutParams params = new RadioGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                params.setMargins(0, 0, 0, marginB);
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

        timerRunnable = new Runnable() {
            @Override
            public void run() {
                if (!gameInProgress) return;
                long remaining = QUESTION_TIME_LIMIT - (android.os.SystemClock.elapsedRealtime() - questionStartTime);
                if (remaining > 0) {
                    tvTimer.setText("剩余时间: " + ((remaining + 999) / 1000) + "秒");
                    timerHandler.postDelayed(this, Math.min(1000, remaining));
                } else {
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
                        sb.append(i);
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

        if (currentQuestionIndex < 0 || currentQuestionIndex >= questionList.size()) {
            Log.w(TAG, "submitAnswer: 题目列表为空或索引越界");
            return;
        }

        String selectedAnswer = getSelectedAnswer();
        if (selectedAnswer.isEmpty()) {
            Toast.makeText(this, "请选择一个答案", Toast.LENGTH_SHORT).show();
            return;
        }

        long elapsed = android.os.SystemClock.elapsedRealtime() - questionStartTime;
        if (elapsed >= QUESTION_TIME_LIMIT) autoSubmit();
        else finishAnswer(selectedAnswer, elapsed);
    }

    private void finishAnswer(String answer, long elapsed) {
        hasAnsweredCurrentQuestion = true;
        btnSubmit.setEnabled(false);
        disableOptions();
        timerHandler.removeCallbacks(timerRunnable);
        Question q = questionList.get(currentQuestionIndex);
        MessageProtocol.AnswerData data = new MessageProtocol.AnswerData();
        data.questionIndex = currentQuestionIndex;
        data.setQuestionId((int) q.getId());
        data.setSelectedAnswer(answer);
        data.setTimeCost(elapsed);
        if (isHost) {
            grade(data, myScore, true);
            checkAllAnsweredAndProceed();
        } else {
            send(MessageProtocol.MessageType.SUBMIT_ANSWER, data, peer);
        }
    }

    private void grade(MessageProtocol.AnswerData data, ScoringEngine.PlayerScore score, boolean local) {
        Question q = questionList.get(currentQuestionIndex);
        boolean correct = ScoringEngine.checkAnswer(data.getSelectedAnswer(), q.getAnswer(), q.getQuestionType(), q.getOptions());
        long elapsed = Math.max(0, Math.min(QUESTION_TIME_LIMIT, data.getTimeCost()));
        data.setTimeCost(elapsed);
        data.setCorrect(correct);
        score.recordAnswer(correct, elapsed, QUESTION_TIME_LIMIT);
        data.setTotalScore(score.totalScore);
        data.setTotalAnswered(score.totalAnswered);
        data.setCorrectCount(score.correctCount);
        data.setPlayerId(local ? 1 : 2); // wire role: host or guest
        saveDetail(data, local);
        if (local) hostReceipt = data;
        else guestReceipt = data;
        updateScoreDisplay();
    }

    private void saveDetail(MessageProtocol.AnswerData data, boolean local) {
        dbHelper.insertBattleDetail(battleRecordId, data.getQuestionId(), local ? currentUser.getId() : REMOTE_SEAT,
                data.getSelectedAnswer(), data.isCorrect(), data.getTimeCost());
        if (local && !data.isCorrect() && (isHost || matchesLocalQuestion(data))) recordMistake(data.getQuestionId());
    }

    private boolean matchesLocalQuestion(MessageProtocol.AnswerData data) {
        Question received = questionList.get(data.questionIndex);
        if (received == null) return false;
        try (Cursor cursor = dbHelper.getQuestionsByIds(java.util.Collections.singletonList(data.getQuestionId()))) {
            if (!cursor.moveToFirst()) return false;
            Question local = buildQuestionFromCursor(cursor);
            return local.getQuestionType() == received.getQuestionType()
                    && local.getQuestionText().equals(received.getQuestionText())
                    && local.getOptions().equals(received.getOptions());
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

    private void autoSubmit() {
        if (!gameInProgress || hasAnsweredCurrentQuestion) {
            return;
        }

        finishAnswer("", QUESTION_TIME_LIMIT);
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

        } catch (Exception e) {
            Log.e(TAG, "recordMistake: 记录错题失败", e);
        }
    }
    private void armPeerTimeout() {
        roomHandler.removeCallbacksAndMessages(null);
        roomHandler.postDelayed(() -> leaveWithStatus("房主同步超时，本局未结算"), QUESTION_TIME_LIMIT + 15000);
    }

    private void handleOpponentAnswer(MessageProtocol.GameMessage message) {
        MessageProtocol.AnswerData data = (MessageProtocol.AnswerData) message.getData();
        if (opponentAnsweredCurrent || data == null || data.questionIndex != currentQuestionIndex
                || data.getQuestionId() != questionList.get(currentQuestionIndex).getId()) return;
        opponentAnsweredCurrent = true;
        grade(data, opponentScore, false);
        checkAllAnsweredAndProceed();
    }

    private void scheduleAutoNextQuestion() {
        if (!isHost) return;

        if (autoNextRunnable != null) {
            autoNextHandler.removeCallbacks(autoNextRunnable);
        }

        int scheduledIndex = currentQuestionIndex;
        autoNextRunnable = () -> {
            if (!gameInProgress || !isHost) return;

            if (!hasAnsweredCurrentQuestion) {
                autoSubmit();
            }

            if (!gameInProgress || currentQuestionIndex != scheduledIndex) return;
            if (!opponentAnsweredCurrent) {
                MessageProtocol.AnswerData missed = new MessageProtocol.AnswerData();
                missed.questionIndex = currentQuestionIndex;
                missed.setQuestionId((int) questionList.get(currentQuestionIndex).getId());
                missed.setSelectedAnswer("");
                missed.setTimeCost(QUESTION_TIME_LIMIT);
                grade(missed, opponentScore, false);
            }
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

        send(MessageProtocol.MessageType.ANSWER_RESULT, hostReceipt, peer);
        send(MessageProtocol.MessageType.ANSWER_RESULT, guestReceipt, peer);
        currentQuestionIndex++;
        sendNextQuestion();
    }

    private void handleAnswerResult(MessageProtocol.GameMessage message) {
        applyReceipt((MessageProtocol.AnswerData) message.getData());
    }

    private void applyReceipt(MessageProtocol.AnswerData data) {
        if (data == null || data.questionIndex < 0 || data.questionIndex >= selectedQuestionIds.size()
                || data.getQuestionId() != selectedQuestionIds.get(data.questionIndex)) return;
        boolean local = data.getPlayerId() == 2;
        if (!receipts.add(2 * data.questionIndex + (local ? 1 : 0))) return;
        ScoringEngine.PlayerScore score = local ? myScore : opponentScore;
        if (data.getTotalAnswered() >= score.totalAnswered) {
            score.totalAnswered = data.getTotalAnswered();
            score.totalScore = data.getTotalScore();
            score.correctCount = data.getCorrectCount();
        }
        saveDetail(data, local);
        updateScoreDisplay();
    }

    private void endGame() {
        if (!isHost) return;

        gameInProgress = false;
        roomHandler.removeCallbacksAndMessages(null);

        if (timerRunnable != null) {
            timerHandler.removeCallbacks(timerRunnable);
        }

        if (autoNextRunnable != null) {
            autoNextHandler.removeCallbacks(autoNextRunnable);
        }

        ScoringEngine.PlayerScore opponent = opponentScore;
        String opponentName = peerName;
        String winner = ScoringEngine.determineWinner(myScore, opponent);
        int winnerId = winner.equals("draw") ? 0 : winner.equals("player1") ? currentUser.getId() : REMOTE_SEAT;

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
        MessageProtocol.ScoreData player2ScoreData = opponent.toScoreData(opponentName, REMOTE_SEAT);

        MessageProtocol.GameOverData gameOverData = new MessageProtocol.GameOverData();
        gameOverData.hostReceipt = hostReceipt;
        gameOverData.guestReceipt = guestReceipt;
        gameOverData.setWinner(winner);
        gameOverData.setPlayer1Score(player1ScoreData);
        gameOverData.setPlayer2Score(player2ScoreData);

        awaitSettlement(gameOverData);

        showGameOverDialogWithScoreData(winner, player1ScoreData, player2ScoreData, true);
    }

    private void awaitSettlement(MessageProtocol.GameOverData result) {
        awaitingSettlement = true;
        int completedRound = roundNumber;
        updateStatus("等待对方确认第 " + completedRound + " 局结算");
        retrySettlement = new Runnable() {
            private int attempts;

            @Override public void run() {
                if (!awaitingSettlement || roundNumber != completedRound || peer == null) return;
                send(MessageProtocol.MessageType.GAME_OVER, result, peer);
                if (++attempts < 6) roomHandler.postDelayed(this, 3000);
                else updateStatus("对方结算确认超时，可退出房间");
            }
        };
        retrySettlement.run();
    }

    private void stopSettlementRetry() {
        awaitingSettlement = false;
        if (retrySettlement != null) {
            roomHandler.removeCallbacks(retrySettlement);
            retrySettlement = null;
        }
    }

    private void handleGameOver(MessageProtocol.GameMessage message) {
        MessageProtocol.GameOverData result = (MessageProtocol.GameOverData) message.getData();
        if (result == null || result.getPlayer1Score() == null || result.getPlayer2Score() == null) return;
        String winner = result.getWinner();
        if (!"player1".equals(winner) && !"player2".equals(winner) && !"draw".equals(winner)) return;

        applyReceipt(result.hostReceipt);
        applyReceipt(result.guestReceipt);
        MessageProtocol.ScoreData hostScore = result.getPlayer1Score();
        MessageProtocol.ScoreData guestScore = result.getPlayer2Score();
        int winnerId = winner.equals("draw") ? 0 : winner.equals("player1") ? REMOTE_SEAT : currentUser.getId();
        dbHelper.updateBattleResult(battleRecordId, winnerId, hostScore.getCurrentScore(), guestScore.getCurrentScore(),
                hostScore.getAccuracy(), guestScore.getAccuracy(), hostScore.getPlayerName(), guestScore.getPlayerName());
        gameInProgress = false;
        roomHandler.removeCallbacksAndMessages(null);
        timerHandler.removeCallbacksAndMessages(null);
        send(MessageProtocol.MessageType.GAME_OVER_ACK, null, peer);
        showGameOverDialogWithScoreData(winner, hostScore, guestScore, false);
    }

    private void showGameOverDialogWithScoreData(String winner, MessageProtocol.ScoreData player1, MessageProtocol.ScoreData player2, boolean isHostPlayer) {
        if (isDestroyed() || isFinishing()) return;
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

        gameOverDialog = new AlertDialog.Builder(this)
                .setTitle("游戏结束")
                .setMessage(message.toString())
                .setCancelable(false)
                .setPositiveButton("返回房间", (dialog, which) -> showRoomUI())
                .setNeutralButton("查看历史", (dialog, which) -> { showRoomUI(); showHistory(); })
                .setNegativeButton("退出房间", (dialog, which) -> backToLobby())
                .show();
    }

    private void showRoomUI() {
        layoutGame.setVisibility(View.GONE);
        layoutLobby.setVisibility(View.VISIBLE);
        btnStartGame.setText(roundNumber > 0 ? "开始下一局" : "开始游戏");
    }

    private void dismissRoundDialogs() {
        if (gameOverDialog != null) gameOverDialog.dismiss();
        if (historyDialog != null) historyDialog.dismiss();
        gameOverDialog = historyDialog = null;
    }

    private void showGameUI() {
        dismissRoundDialogs();
        runOnUiThread(() -> {
            layoutLobby.setVisibility(View.GONE);
            layoutGame.setVisibility(View.VISIBLE);
        });
    }

    private void leaveWithStatus(String status) {
        backToLobby();
        updateStatus(status);
    }

    private void releaseRoom() {
        if (currentRoomId != null) {
            if (peer != null)
                send(MessageProtocol.MessageType.LEAVE_ROOM, "", peer);
            GPubSub.unsubscribe("quiz_room_" + currentRoomId, transportListener);
        }
        session = peer = peerName = currentRoomId = null;
        peerReady = isHost = false;
        roundNumber = 0;
        resetRound();
        dismissRoundDialogs();
    }

    private void resetRound() {
        stopSettlementRetry();
        timerHandler.removeCallbacksAndMessages(null);
        roomHandler.removeCallbacksAndMessages(null);
        autoNextHandler.removeCallbacksAndMessages(null);
        myScore = new ScoringEngine.PlayerScore();
        opponentScore = new ScoringEngine.PlayerScore();
        receipts.clear();
        hostReceipt = guestReceipt = null;
        hasAnsweredCurrentQuestion = opponentAnsweredCurrent = false;
        battleRecordId = 0;
        gameInProgress = false;
        btnStartGame.setEnabled(isHost && peerReady);
    }

    @Override public void onBackPressed() {
        if (currentRoomId != null) backToLobby();
        else super.onBackPressed();
    }

    private void backToLobby() {
        releaseRoom();
        btnCreateRoom.setEnabled(true);
        btnJoinRoom.setEnabled(true);
        btnStartGame.setVisibility(View.GONE);
        layoutTypeSelect.setVisibility(View.GONE);
        layoutQuestionCount.setVisibility(View.GONE);
        layoutTags.setVisibility(View.GONE);
        leaveRoomButton.setVisibility(View.GONE);
        btnStartGame.setText("开始游戏");
        runOnUiThread(() -> {
            layoutLobby.setVisibility(View.VISIBLE);
            layoutGame.setVisibility(View.GONE);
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
                if (cursor.isNull(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_WINNER_ID))) {
                    winnerName = "未结算";
                } else if (winnerId == 0) {
                    winnerName = "平局";
                } else if (winnerId == player1Id) {
                    winnerName = player1Id == player2Id ? "历史记录无法区分胜方" : player1Name + (player1Name.equals(player2Name) ? "（房主）赢" : "赢");
                } else if (winnerId == player2Id) {
                    winnerName = player2Name + (player1Name.equals(player2Name) ? "（客方）赢" : "赢");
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

        historyDialog = new AlertDialog.Builder(this)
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
                if (peerName != null) {
                    String oppName = peerName;
                    ScoringEngine.PlayerScore oppScore = opponentScore;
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
        releaseRoom();
        if (appkey != null && !appkey.trim().isEmpty()) GoEasy.disconnect(transportListener);
        super.onDestroy();
    }

    private static final GoEasyEventListener transportListener = new GoEasyEventListener() {
        @Override public void onSuccess(GResult result) {}
        @Override public void onFailed(GResult error) { Log.w(TAG, "联机清理失败: " + error.getData()); }
    };
}
