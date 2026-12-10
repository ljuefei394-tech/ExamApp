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

/**
 * 对战页面负责协调整个房间的生命周期，也负责将本局状态同步到两个客户端。
 * 房主从本机选题、推进计时、判分和结算；加入方显示房主题目并提交答案，按房主回执更新结果。
 * 消息字段见 {@link MessageProtocol}，计分规则见 {@link ScoringEngine}，历史界面由 BattleHistoryViewController 管理。
 */
public class BattleActivity extends AppCompatActivity {

    private static final String TAG = "QuizBattle";
    private static final String PREFS_NAME = "quiz_prefs";
    private static final String KEY_USER_ID = "user_id";
    private static final String KEY_USERNAME = "username";
    private static final String ROOM_CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final long ROOM_REQUEST_TIMEOUT_MS = 15000L;
    private static final String JOIN_TIMEOUT_REASON = "join_timeout";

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
    private View layoutTags;
    private Button leaveRoomButton;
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
    private boolean roomEntered;
    private boolean peerReady;
    private int roundNumber;
    private AlertDialog gameOverDialog;
    private BattleHistoryViewController historyController;
    private Runnable retrySettlement;
    private boolean awaitingSettlement;

    /** 初始化对战页、当前本机玩家以及 GoEasy 连接。 */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.battle);

        dbHelper = new DatabaseHelper(this);
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        initViews();
        checkUserLogin();
        updateRoomActions();
        initGoEasy();
    }

    /** 绑定大厅、出题设置、答题区和历史区，注册对战操作。 */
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
        historyController = new BattleHistoryViewController(
                this, findViewById(R.id.layout_history), dbHelper, this::hideHistory);

        View backBtn = findViewById(R.id.battle_back_button);
        if (backBtn != null) {
            backBtn.setOnClickListener(v -> onBackPressed());
        }
        View gameBackBtn = findViewById(R.id.battle_game_back_button);
        if (gameBackBtn != null) {
            gameBackBtn.setOnClickListener(v -> onBackPressed());
        }
    }

    /** 从本机偏好恢复对战玩家，缺少用户信息时提示填写用户名。 */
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

    /** 让用户选择或创建本机对战用户名，再继续初始化。 */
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

    /** 把当前对战用户 ID 和用户名持久化供下次进入。 */
    private void saveUserInfo(int userId, String username) {
        prefs.edit()
                .putInt(KEY_USER_ID, userId)
                .putString(KEY_USERNAME, username)
                .apply();
    }

    /** 读取构建时注入的联机配置，校验可用后请求连接。 */
    private void initGoEasy() {
        try {
            if (appkey == null || appkey.trim().isEmpty()) {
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

    /** 连接 GoEasy，并将 SDK 的连接结果同步到主线程。 */
    private void connectGoEasy() {
        try {
            GoEasy.connect(new ConnectEventListener() {
                /** 连接成功时启用可用的房间操作并更新日志。 */
                @Override
                public void onSuccess(GResult data) {
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        goEasyConnected = true;
                        updateRoomActions();
                        appendMessage("连接成功");

                    });
                }

                /** 连接失败时恢复禁用状态，提示错误并记录原因。 */
                @Override
                public void onFailed(GResult error) {
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        goEasyConnected = false;
                        updateRoomActions();
                        if (currentRoomId == null) updateStatus("联机服务连接失败");
                        appendMessage("连接失败: " + error.getData());
                    });
                }

                /** 接收 SDK 的连接重试进度通知。 */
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

    /** 把 SDK 回调切回主线程，用入房时的会话标识过滤已经离开的房间回调。 */
    private void subscribeToRoomChannel(String roomId) {
        String joiningSession = session;
        GPubSub.subscribe("quiz_room_" + roomId, new SubscribeEventListener() {
            /** 仅处理与当前订阅会话相符的消息，交给房间消息分发。 */
            @Override public void onMessage(PubSubMessage incoming) {
                runOnUiThread(() -> {
                    if (joiningSession.equals(session) && !isFinishing() && !isDestroyed())
                        handleRoomMessage(incoming.getContent());
                });
            }
            /** 将频道订阅成功交给房主或加入方的后续握手。 */
            @Override public void onSuccess(GResult result) {
                runOnUiThread(() -> onRoomSubscribed(joiningSession, roomId));
            }
            /** 当前订阅失败时返回大厅并提示重试。 */
            @Override public void onFailed(GResult error) {
                runOnUiThread(() -> {
                    if (joiningSession.equals(session)) backToLobby("房间连接失败，请重试");
                });
            }
        });
    }

    /** 房主订阅成功即可等待玩家；加入方还要经过 JOIN_ACK / PLAYER_READY 握手。 */
    private void onRoomSubscribed(String joiningSession, String roomId) {
        if (!joiningSession.equals(session) || roomEntered || isFinishing() || isDestroyed()) return;
        if (isHost) {
            roomHandler.removeCallbacksAndMessages(null);
            roomEntered = true;
            setupBattleTags();
            layoutTypeSelect.setVisibility(View.VISIBLE);
            layoutQuestionCount.setVisibility(View.VISIBLE);
            layoutTags.setVisibility(View.VISIBLE);
            btnStartGame.setVisibility(View.VISIBLE);
            etRoomId.setText(roomId);
            updateRoomActions();
            updateStatus("房间 " + roomId + " · 等待玩家加入");
            appendRoomLog(currentUser.getUsername() + " 创建了房间");
        } else {
            updateStatus("房间 " + roomId + " · 等待房主响应（最长 15 秒）");
            send(MessageProtocol.MessageType.JOIN_ROOM, currentUser.getUsername(), null);
        }
    }

    /** 包装房间、目标和局号等消息字段，再发布到房间频道。 */
    private void send(MessageProtocol.MessageType type, Object data, String target) {
        MessageProtocol.GameMessage message = new MessageProtocol.GameMessage(type, currentRoomId, session, data);
        message.setTarget(target);
        if (type.usesRound()) message.setRoundNumber(roundNumber);
        publishMessage(currentRoomId, message.toJson());
    }

    /**
     * 先处理尚未绑定对手的入房握手。JOIN_ROOM 发往频道，其他消息还需匹配目标会话。
     * 握手完成后只接受对手消息。开局由加入方校验递增的局号，其余局内消息要求局号一致。
     */
    private void handleRoomMessage(String json) {
        try {
            // 先核对房间和发送方，忽略自己发出的消息。
            MessageProtocol.GameMessage message = MessageProtocol.GameMessage.fromJson(json);
            if (message == null || session == null) return;

            String sender = message.getSender();
            if (sender == null || session.equals(sender) || !currentRoomId.equals(message.getRoomId())) return;
            // 房主先处理进房申请，此时申请者还不一定是当前对手。
            if (message.getType() == MessageProtocol.MessageType.JOIN_ROOM && isHost) {
                if (!roomEntered) onRoomSubscribed(session, currentRoomId);
                String joiningName = (String) message.getData();
                if (peer != null && !peer.equals(sender)) {
                    send(MessageProtocol.MessageType.JOIN_REJECT, "", sender);
                    appendRoomLog(joiningName + " 请求加入，房间已满");
                } else {
                    peer = sender;
                    peerName = joiningName;
                    if (!peerReady) {
                        roomHandler.removeCallbacksAndMessages(null);
                        roomHandler.postDelayed(() -> {
                            send(MessageProtocol.MessageType.LEAVE_ROOM, JOIN_TIMEOUT_REASON, peer);
                            appendRoomLog(peerName + " 加入超时，等待其他玩家");
                            peer = peerName = null;
                            updateStatus("等待玩家加入，房间号 " + currentRoomId);
                        }, ROOM_REQUEST_TIMEOUT_MS);
                    }
                    send(MessageProtocol.MessageType.JOIN_ACK, currentUser.getUsername(), peer);
                }
                return;
            }
            // 定向回复必须发给本机会话，加入方收到同意后回复就绪。
            if (!session.equals(message.getTarget())) return;
            if (message.getType() == MessageProtocol.MessageType.JOIN_ACK && !isHost && peer == null) {
                peer = sender;
                peerName = (String) message.getData();
                roomHandler.removeCallbacksAndMessages(null);
                roomEntered = true;
                send(MessageProtocol.MessageType.PLAYER_READY, "", peer);
                updateRoomActions();
                updateStatus("已加入房间 " + currentRoomId + " · 等待房主开始");
                appendRoomLog(currentUser.getUsername() + " 加入了房间，房主为 " + peerName);
                return;
            }
            if (message.getType() == MessageProtocol.MessageType.JOIN_REJECT && !isHost && peer == null) {
                backToLobby("房间已满");
                return;
            }
            // 握手之后只处理对手发来的消息，局内消息还须匹配当前局。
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
                        appendRoomLog(peerName + " 加入了房间");
                    }
                    break;
                case LEAVE_ROOM:
                    if (isHost) {
                        boolean interrupted = gameInProgress;
                        appendRoomLog(peerName + (peerReady ? " 退出了房间" : " 取消了加入"));
                        peer = peerName = null;
                        peerReady = false;
                        resetRound();
                        if (interrupted) showRoomUI();
                        updateStatus(interrupted ? "对方已退出，本局未结算" : "等待玩家加入，房间号 " + currentRoomId);
                    } else {
                        String closingHost = peerName;
                        peer = null;
                        backToLobby(JOIN_TIMEOUT_REASON.equals(message.getData())
                                ? "加入握手超时，请重新加入"
                                : "房主 " + closingHost + " 已退出，房间已关闭");
                    }
                    break;
                case START_GAME:
                    if (!isHost) handleGameStarted(message);
                    break;
                case NEXT_QUESTION:
                    if (!isHost && gameInProgress) handleNextQuestion(message);
                    break;
                case SUBMIT_ANSWER:
                    if (isHost && gameInProgress) handleOpponentAnswer(message);
                    break;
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

    /** 检查本机玩家信息，生成房间号并进入房主流程。 */
    private void createRoom() {
        if (currentUser == null) {
            Toast.makeText(this, "请先登录", Toast.LENGTH_SHORT).show();
            return;
        }

        enterRoom(true, generateShortRoomId());
    }

    /** 从易辨认的字母和数字中生成短房间号。 */
    private String generateShortRoomId() {
        Random random = new Random();
        StringBuilder sb = new StringBuilder(4);
        for (int i = 0; i < 4; i++) {
            sb.append(ROOM_CODE_CHARS.charAt(random.nextInt(ROOM_CODE_CHARS.length())));
        }
        return sb.toString();
    }

    /** 规范化并检查输入的房间号，再以加入方身份发起握手。 */
    private void joinRoom() {
        if (currentUser == null) {
            Toast.makeText(this, "请先登录", Toast.LENGTH_SHORT).show();
            return;
        }

        String roomId = etRoomId.getText().toString().trim().toUpperCase(java.util.Locale.ROOT);
        if (!roomId.matches("[" + ROOM_CODE_CHARS + "]{4}")) {
            etRoomId.setError(getString(R.string.battle_invalid_room_code));
            return;
        }

        enterRoom(false, roomId);
    }

    /** 每次建房或入房生成独立会话标识，并为订阅或等待房主回执设置超时。 */
    private void enterRoom(boolean hostRole, String roomId) {
        if (!goEasyConnected) {
            Toast.makeText(this, "请先连接联机服务", Toast.LENGTH_SHORT).show();
            return;
        }
        if (currentRoomId != null) return;
        currentRoomId = roomId;
        session = java.util.UUID.randomUUID().toString();
        isHost = hostRole;
        etRoomId.setError(null);
        updateRoomActions();
        btnStartGame.setEnabled(false);
        updateStatus((hostRole ? "正在创建房间 " : "正在加入房间 ") + roomId);
        appendRoomLog(currentUser.getUsername() + (hostRole ? " 请求创建房间" : " 请求加入房间"));
        roomHandler.postDelayed(() -> backToLobby(hostRole
                ? "创建房间超时，请重试"
                : "未收到房主响应，加房超时。请核对房间号或确认房主在线"), ROOM_REQUEST_TIMEOUT_MS);
        try {
            subscribeToRoomChannel(roomId);
        } catch (RuntimeException error) {
            Log.w(TAG, "无法订阅房间", error);
            backToLobby("房间连接失败，请重试");
        }
    }

    /** 由连接、房间和入房状态统一刷新大厅操作按钮。 */
    private void updateRoomActions() {
        boolean hasRoom = currentRoomId != null;
        boolean hosting = hasRoom && isHost;
        boolean joining = hasRoom && !isHost;
        updateRoomAction(btnCreateRoom, hosting
                        ? (roomEntered ? R.string.battle_room_created : R.string.battle_room_creating)
                        : R.string.battle_create_room,
                hosting, R.color.paper_battle, R.color.paper_on_battle);
        updateRoomAction(btnJoinRoom, joining
                        ? (roomEntered ? R.string.battle_room_joined : R.string.battle_room_joining)
                        : R.string.battle_join_room,
                joining, R.color.primary_color, R.color.paper_on_primary);
        leaveRoomButton.setVisibility(hasRoom ? View.VISIBLE : View.GONE);
        leaveRoomButton.setText(roomEntered ? R.string.battle_leave_room
                : isHost ? R.string.battle_cancel_create : R.string.battle_cancel_join);
    }

    /** 按当前操作是否激活更新指定按钮的标签、可用状态和颜色。 */
    private void updateRoomAction(Button button, int label, boolean active, int accent, int accentText) {
        boolean enabled = goEasyConnected && currentRoomId == null;
        int disabledColor = active
                ? (roomEntered ? R.color.paper_success_soft : R.color.paper_warning_soft)
                : R.color.paper_border;
        button.setEnabled(enabled);
        button.setText(label);
        button.setBackgroundTintList(ContextCompat.getColorStateList(this, enabled ? accent : disabledColor));
        button.setTextColor(ContextCompat.getColor(this, enabled ? accentText
                : active ? R.color.paper_text_primary : R.color.paper_text_secondary));
    }

    /** 载入房主可选标签并绑定选择变化后的题量统计。 */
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

    /** 把标签选择转换为抽题查询使用的标签 ID 条件。 */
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
    /**
     * 房主校验对手就绪状态和出题设置，再生成本局题目及开局消息。
     * 本机历史记录写入成功后才递增局号，随后发送首题并启动倒计时。
     */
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

        // 按当前标签统计可用题量，再决定按总量抽题还是按题型配额抽题。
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

        // 先建立本机对战记录，后续答题明细用此 ID 关联。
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

        // 开局消息附上首题和题目 ID 顺序，后续题面由房主逐题发送。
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

    /**
     * 加入方验证局号、题量和首题后建立本局状态。
     * 先保存本地历史记录，再按房主传入的 ID 顺序逐题填充内容。
     */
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
            backToLobby("无法保存对战记录");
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

    /** 处理到达末题或有效题目的情况，由房主发题并开始计时。 */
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
        beginQuestion(question);
        scheduleAutoNextQuestion();
    }

    /** 题目消息携带房主的题目内容和选项，标准答案留在房主端用于判分。 */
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

    /** 提取下一题消息的数据并在加入方加载该题。 */
    private void handleNextQuestion(MessageProtocol.GameMessage message) {
        receiveQuestion((MessageProtocol.QuestionData) message.getData());
    }

    /** 按开局题目 ID 列表核验位置和身份，忽略重复或更早的题目消息。 */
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

            beginQuestion(question);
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

    /** 显示新题，记录开始时间，清理上一题的提交状态并启动倒计时。 */
    private void beginQuestion(Question question) {
        displayQuestion(question);
        questionStartTime = android.os.SystemClock.elapsedRealtime();
        setAnswerSubmitted(false);
        opponentAnsweredCurrent = false;
        startTimer();
    }

    /** 重置本题倒计时任务并启动定期刷新。 */
    private void startTimer() {
        if (timerRunnable != null) {
            timerHandler.removeCallbacks(timerRunnable);
        }

        timerRunnable = new Runnable() {
            /** 按照单调时钟更新剩余时间，到期时走自动提交。 */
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

    /** 手动提交前确认状态和已选择的答案，记录本题用时。 */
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

    /** 让提交按钮状态、文字和颜色与是否已提交保持一致。 */
    private void setAnswerSubmitted(boolean submitted) {
        hasAnsweredCurrentQuestion = submitted;
        btnSubmit.setEnabled(!submitted);
        btnSubmit.setText(submitted ? R.string.battle_answer_submitted : R.string.battle_submit_answer);
        btnSubmit.setBackgroundTintList(ContextCompat.getColorStateList(this,
                submitted ? R.color.paper_success_soft : R.color.paper_battle));
        btnSubmit.setTextColor(ContextCompat.getColor(this,
                submitted ? R.color.paper_text_primary : R.color.paper_on_battle));
    }

    /**
     * 保存本题作答和用时，停止计时并锁定输入。
     * 房主在本机判分，加入方把答题数据交给房主并等待回执。
     */
    private void finishAnswer(String answer, long elapsed) {
        setAnswerSubmitted(true);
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

    /** 房主统一判分，将耗时限制在本题时限内，并把累计结果写回复用于同步。 */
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
        data.setPlayerId(local ? 1 : 2); // 协议座位号，1 为房主，2 为加入方。
        saveDetail(data, local);
        if (local) hostReceipt = data;
        else guestReceipt = data;
        updateScoreDisplay();
    }

    /** 保存逐题明细；本机答错且题目身份符合规则时同步记录错题。 */
    private void saveDetail(MessageProtocol.AnswerData data, boolean local) {
        dbHelper.insertBattleDetail(battleRecordId, data.getQuestionId(), local ? currentUser.getId() : REMOTE_SEAT,
                data.getSelectedAnswer(), data.isCorrect(), data.getTimeCost());
        if (local && !data.isCorrect() && (isHost || matchesLocalQuestion(data))) recordMistake(data.getQuestionId());
    }

    /** 两端的 SQLite ID 独立分配，加入方写错题前还要比对本地题型、题干和选项。 */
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

    /** 超时后以当前选择自动完成提交，同时防止重复提交。 */
    private void autoSubmit() {
        if (!gameInProgress || hasAnsweredCurrentQuestion) {
            return;
        }

        finishAnswer("", QUESTION_TIME_LIMIT);
    }

    /** 新增或累加本机匹配题目的错题记录。 */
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
    /** 在加入方等待房主同步时设置超时退出。 */
    private void armPeerTimeout() {
        roomHandler.removeCallbacksAndMessages(null);
        roomHandler.postDelayed(() -> backToLobby("房主同步超时，本局未结算"), QUESTION_TIME_LIMIT + ROOM_REQUEST_TIMEOUT_MS);
    }

    /** 房主核验加入方提交的题号和题目 ID，排除重复作答后计分。 */
    private void handleOpponentAnswer(MessageProtocol.GameMessage message) {
        MessageProtocol.AnswerData data = (MessageProtocol.AnswerData) message.getData();
        if (opponentAnsweredCurrent || data == null || data.questionIndex != currentQuestionIndex
                || data.getQuestionId() != questionList.get(currentQuestionIndex).getId()) return;
        opponentAnsweredCurrent = true;
        grade(data, opponentScore, false);
        checkAllAnsweredAndProceed();
    }

    /** 房主在本题超时时补记未答，再统一推进；双方均已提交时可提前推进。 */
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

    /** 双方均已完成作答时取消自动推进任务并进入下一步。 */
    private void checkAllAnsweredAndProceed() {
        if (!isHost || !gameInProgress) return;

        if (hasAnsweredCurrentQuestion && opponentAnsweredCurrent) {
            autoNextHandler.removeCallbacks(autoNextRunnable);
            opponentAnsweredCurrent = false;
            proceedToNextQuestion();
        }
    }

    /** 准备并发送本题两个座位的回执，然后递增题号并推进。 */
    private void proceedToNextQuestion() {
        if (!isHost || !gameInProgress) return;

        send(MessageProtocol.MessageType.ANSWER_RESULT, hostReceipt, peer);
        send(MessageProtocol.MessageType.ANSWER_RESULT, guestReceipt, peer);
        currentQuestionIndex++;
        sendNextQuestion();
    }

    /** 将收到的判分数据交给回执处理，更新加入方明细和比分。 */
    private void handleAnswerResult(MessageProtocol.GameMessage message) {
        applyReceipt((MessageProtocol.AnswerData) message.getData());
    }

    /**
     * 加入方应用房主的判分回执，更新比分并保存逐题明细。
     * 结算消息也可能附带同一份回执，需避免重复保存。
     */
    private void applyReceipt(MessageProtocol.AnswerData data) {
        // 核对题目位置及对应的题目 ID，忽略空回执和不匹配的记录。
        if (data == null || data.questionIndex < 0 || data.questionIndex >= selectedQuestionIds.size()
                || data.getQuestionId() != selectedQuestionIds.get(data.questionIndex)) return;

        // 协议座位 2 是加入方自己。每题按双方座位分别去重，防止明细重复入库。
        boolean local = data.getPlayerId() == 2;
        if (!receipts.add(2 * data.questionIndex + (local ? 1 : 0))) return;

        // 按累计已答数更新比分，避免较早的回执覆盖较新的结果。
        ScoringEngine.PlayerScore score = local ? myScore : opponentScore;
        if (data.getTotalAnswered() >= score.totalAnswered) {
            score.totalAnswered = data.getTotalAnswered();
            score.totalScore = data.getTotalScore();
            score.correctCount = data.getCorrectCount();
        }

        // 首次收到的回执即使迟到，也要补存该题明细，再刷新比分显示。
        saveDetail(data, local);
        updateScoreDisplay();
    }

    /** 房主停止本局任务、保存最终成绩并向加入方发起结算确认。 */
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

    /** 重发结算消息直到收到确认或达到次数上限；等待期间保留当前局号。 */
    private void awaitSettlement(MessageProtocol.GameOverData result) {
        awaitingSettlement = true;
        int completedRound = roundNumber;
        updateStatus("等待对方确认第 " + completedRound + " 局结算");
        retrySettlement = new Runnable() {
            private int attempts;

            /** 在仍等待同一局确认时重发结算消息，达到上限后提示超时。 */
            @Override public void run() {
                if (!awaitingSettlement || roundNumber != completedRound || peer == null) return;
                send(MessageProtocol.MessageType.GAME_OVER, result, peer);
                if (++attempts < 6) roomHandler.postDelayed(this, 3000);
                else updateStatus("对方结算确认超时，可退出房间");
            }
        };
        retrySettlement.run();
    }

    /** 清除等待结算状态并移除重发任务。 */
    private void stopSettlementRetry() {
        awaitingSettlement = false;
        if (retrySettlement != null) {
            roomHandler.removeCallbacks(retrySettlement);
            retrySettlement = null;
        }
    }

    /** 加入方补齐最后一题回执、落库最终成绩并回复结算确认。 */
    private void handleGameOver(MessageProtocol.GameMessage message) {
        MessageProtocol.GameOverData result = (MessageProtocol.GameOverData) message.getData();
        if (result == null || result.getPlayer1Score() == null || result.getPlayer2Score() == null) return;
        String winner = result.getWinner();
        if (!"player1".equals(winner) && !"player2".equals(winner) && !"draw".equals(winner)) return;

        // 先补录可能漏收的回执，已保存的作答会被回执去重规则跳过。
        applyReceipt(result.hostReceipt);
        applyReceipt(result.guestReceipt);
        MessageProtocol.ScoreData hostScore = result.getPlayer1Score();
        MessageProtocol.ScoreData guestScore = result.getPlayer2Score();
        // 把房主发来的胜方座位转换成本机历史记录里的胜方 ID。
        int winnerId = winner.equals("draw") ? 0 : winner.equals("player1") ? REMOTE_SEAT : currentUser.getId();
        dbHelper.updateBattleResult(battleRecordId, winnerId, hostScore.getCurrentScore(), guestScore.getCurrentScore(),
                hostScore.getAccuracy(), guestScore.getAccuracy(), hostScore.getPlayerName(), guestScore.getPlayerName());
        // 结果落库后停止本局计时，并向房主确认已结算。
        gameInProgress = false;
        roomHandler.removeCallbacksAndMessages(null);
        timerHandler.removeCallbacksAndMessages(null);
        send(MessageProtocol.MessageType.GAME_OVER_ACK, null, peer);
        showGameOverDialogWithScoreData(winner, hostScore, guestScore, false);
    }

    /**
     * 按照本机是房主还是加入方，调整双方分数和胜负在结果弹窗中的呈现。
     * 关闭结果弹窗会返回房间准备区，开局仍受对手和结算状态约束。
     */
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

    /** 从答题区切回房间等待或准备界面。 */
    private void showRoomUI() {
        if (historyController != null) historyController.hide();
        layoutGame.setVisibility(View.GONE);
        layoutLobby.setVisibility(View.VISIBLE);
        btnStartGame.setText(roundNumber > 0 ? "开始下一局" : "开始游戏");
    }

    /** 关闭仍打开的本局结果等弹窗。 */
    private void dismissRoundDialogs() {
        if (gameOverDialog != null) gameOverDialog.dismiss();
        gameOverDialog = null;
        if (historyController != null) historyController.dismissDialogs();
    }

    /** 关闭上一局的弹窗和历史面板，显示当前答题区域。 */
    private void showGameUI() {
        dismissRoundDialogs();
        runOnUiThread(() -> {
            if (historyController != null) historyController.hide();
            layoutLobby.setVisibility(View.GONE);
            layoutGame.setVisibility(View.VISIBLE);
        });
    }

    /** 退出当前频道并清除会话身份，随后重置本局并关闭该局的弹窗。 */
    private void releaseRoom() {
        if (currentRoomId != null) {
            if (peer != null)
                send(MessageProtocol.MessageType.LEAVE_ROOM, "", peer);
            try {
                GPubSub.unsubscribe("quiz_room_" + currentRoomId, transportListener);
            } catch (RuntimeException error) {
                Log.w(TAG, "无法退订房间", error);
            }
        }
        session = peer = peerName = currentRoomId = null;
        peerReady = isHost = roomEntered = false;
        roundNumber = 0;
        resetRound();
        dismissRoundDialogs();
    }

    /** 清除单局计时器、比分和回执。房间身份由 releaseRoom 另行清理。 */
    private void resetRound() {
        stopSettlementRetry();
        timerHandler.removeCallbacksAndMessages(null);
        roomHandler.removeCallbacksAndMessages(null);
        autoNextHandler.removeCallbacksAndMessages(null);
        myScore = new ScoringEngine.PlayerScore();
        opponentScore = new ScoringEngine.PlayerScore();
        receipts.clear();
        hostReceipt = guestReceipt = null;
        setAnswerSubmitted(false);
        opponentAnsweredCurrent = false;
        battleRecordId = 0;
        gameInProgress = false;
        btnStartGame.setEnabled(isHost && peerReady);
    }

    /** 优先从历史返回，再处理退房，最后交给系统返回。 */
    @Override public void onBackPressed() {
        if (historyController != null && historyController.isShowing()) {
            hideHistory();
        } else if (currentRoomId != null) {
            backToLobby();
        } else {
            super.onBackPressed();
        }
    }

    /** 生成与退房角色和入房进度匹配的退出提示。 */
    private void backToLobby() {
        if (currentRoomId == null) {
            backToLobby("准备就绪");
            return;
        }
        String action = roomEntered
                ? (isHost ? " 退出，房间已关闭" : " 退出了房间")
                : (isHost ? " 取消了创建" : " 取消了加入");
        backToLobby(currentUser.getUsername() + action);
    }

    /** 释放房间和本局状态，恢复大厅控件，并保留退出原因。 */
    private void backToLobby(String status) {
        String closedRoomId = currentRoomId;
        if (closedRoomId != null) appendRoomLog(status);
        releaseRoom();
        updateRoomActions();
        btnStartGame.setVisibility(View.GONE);
        layoutTypeSelect.setVisibility(View.GONE);
        layoutQuestionCount.setVisibility(View.GONE);
        layoutTags.setVisibility(View.GONE);
        btnStartGame.setText("开始游戏");
        runOnUiThread(() -> {
            if (historyController != null) historyController.hide();
            layoutLobby.setVisibility(View.VISIBLE);
            layoutGame.setVisibility(View.GONE);
            updateStatus(closedRoomId == null ? status : "房间 " + closedRoomId + " · " + status);
        });
    }

    /** 打开本机对战历史并切换可见区域。 */
    private void showHistory() {
        if (currentUser == null) {
            Toast.makeText(this, "请先设置用户名", Toast.LENGTH_SHORT).show();
            return;
        }
        layoutLobby.setVisibility(View.GONE);
        historyController.show(currentUser);
    }

    /** 关闭历史列表并恢复原对战页面区域。 */
    private void hideHistory() {
        if (historyController != null) historyController.hide();
        if (!gameInProgress) {
            layoutLobby.setVisibility(View.VISIBLE);
        }
    }

    /** 更新大厅或答题区显示的房间和当前状态提示。 */
    private void updateStatus(String status) {
        runOnUiThread(() -> {
            if (tvStatus != null) {
                tvStatus.setText(status);
            }
        });
    }

    /** 把本机及对手当前累计比分刷新到答题页面。 */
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

    /** 为本条日志加上当前房间号，方便识别所属会话。 */
    private void appendRoomLog(String message) {
        appendMessage("[" + currentRoomId + "] " + message);
    }

    /** 追加带时间的状态日志，并在布局完成后滚动到最新内容。 */
    private void appendMessage(String message) {
        runOnUiThread(() -> {
            if (tvMessages != null) {
                @SuppressLint("SimpleDateFormat")
                SimpleDateFormat sdf = new SimpleDateFormat("HH:mm:ss");
                String time = sdf.format(new Date());
                tvMessages.append(time + " " + message + "\n");
                tvMessages.post(() -> {
                    int visibleHeight = tvMessages.getHeight() - tvMessages.getTotalPaddingTop()
                            - tvMessages.getTotalPaddingBottom();
                    if (visibleHeight > 0 && tvMessages.getLayout() != null) {
                        tvMessages.scrollTo(0, Math.max(0, tvMessages.getLayout().getHeight() - visibleHeight));
                    }
                });
            }
        });
    }

    /** 通过 GoEasy 发布指定房间的序列化消息，记录发送结果。 */
    private void publishMessage(String roomId, String content) {
        try {
            GPubSub.publish("quiz_room_" + roomId, content, new GoEasyEventListener() {
                /** 记录 SDK 已接受发布的回调结果。 */
                @Override
                public void onSuccess(GResult gResult) {
                    Log.i(TAG, "消息发送成功");
                }

                /** 记录发布失败原因并在对应房间的日志中提示。 */
                @Override
                public void onFailed(GResult error) {
                    Log.e(TAG, "消息发送失败: " + error.getData());
                    appendMessage("[" + roomId + "] 消息发送失败: " + error.getData());
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "publishMessage异常: ", e);
        }
    }

    /** 页面销毁时释放房间和历史弹窗，清理页面资源。 */
    @Override
    protected void onDestroy() {
        releaseRoom();
        if (appkey != null && !appkey.trim().isEmpty()) GoEasy.disconnect(transportListener);
        super.onDestroy();
    }

    private static final GoEasyEventListener transportListener = new GoEasyEventListener() {
        /** 接收退订成功通知，回调本身无需再更新页面状态。 */
        @Override public void onSuccess(GResult result) {}
        /** 接收退订失败通知，回调本身无需再更新页面状态。 */
        @Override public void onFailed(GResult error) { Log.w(TAG, "联机清理失败: " + error.getData()); }
    };
}
