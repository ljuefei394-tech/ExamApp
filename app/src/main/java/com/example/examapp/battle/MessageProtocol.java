package com.example.examapp.battle;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.List;

/**
 * 定义 GoEasy 房间频道中的 JSON 消息。外层保存房间、发送方、目标和局号，data 随消息类型变化。
 * Gson 直接读写字段名。修改字段名、消息类型或数据形状时需要核对两端兼容性。
 */
public class MessageProtocol {
    private static final Gson gson = new Gson();

    public enum MessageType {
        JOIN_ROOM, JOIN_ACK, JOIN_REJECT, PLAYER_READY, LEAVE_ROOM, START_GAME,
        NEXT_QUESTION, SUBMIT_ANSWER, ANSWER_RESULT, GAME_OVER, GAME_OVER_ACK;

        /** 房间握手可以发生在开局前，题目、答案及结算需要绑定到具体一局。 */
        boolean usesRound() {
            switch (this) {
                case START_GAME:
                case NEXT_QUESTION:
                case SUBMIT_ANSWER:
                case ANSWER_RESULT:
                case GAME_OVER:
                case GAME_OVER_ACK:
                    return true;
                default:
                    return false;
            }
        }
    }

    public static class GameMessage {
        private String type;
        private String roomId;
        private String sender;
        private String target;
        private Object data;
        private long timestamp;
        private int roundNumber;

        /** 构建待填充的消息外层，同时记录当前时间。 */
        public GameMessage() {
            this.timestamp = System.currentTimeMillis();
        }

        /** 构建可发送的消息外层，记录发送会话、房间、类型和负载。 */
        public GameMessage(MessageType type, String roomId, String sender, Object data) {
            this.type = type.name();
            this.roomId = roomId;
            this.sender = sender;
            this.data = data;
            this.timestamp = System.currentTimeMillis();
        }

        /** 把外层字段及类型对应的负载序列化，供频道发布。 */
        public String toJson() {
            return gson.toJson(this);
        }

        /** 根据外层 type 还原 data 的 Java 类型，供对战页面按消息类型处理。 */
        public static GameMessage fromJson(String json) {
            JsonObject jsonObject = gson.fromJson(json, JsonObject.class);
            GameMessage message = new GameMessage();
            
            if (jsonObject.has("type") && !jsonObject.get("type").isJsonNull()) {
                message.type = jsonObject.get("type").getAsString();
            }
            if (jsonObject.has("roomId") && !jsonObject.get("roomId").isJsonNull()) {
                message.roomId = jsonObject.get("roomId").getAsString();
            }
            if (jsonObject.has("target")) message.target = jsonObject.get("target").getAsString();
            if (jsonObject.has("sender") && !jsonObject.get("sender").isJsonNull()) {
                message.sender = jsonObject.get("sender").getAsString();
            }
            if (jsonObject.has("roundNumber")) message.roundNumber = jsonObject.get("roundNumber").getAsInt();
            if (jsonObject.has("timestamp") && !jsonObject.get("timestamp").isJsonNull()) {
                message.timestamp = jsonObject.get("timestamp").getAsLong();
            }
            
            if (jsonObject.has("data") && !jsonObject.get("data").isJsonNull()) {
                JsonElement dataElement = jsonObject.get("data");
                
                if (message.type != null) {
                    switch (MessageType.valueOf(message.type)) {
                        case START_GAME:
                            message.data = gson.fromJson(dataElement, StartGameData.class);
                            break;
                        case NEXT_QUESTION:
                            message.data = gson.fromJson(dataElement, QuestionData.class);
                            break;
                        case ANSWER_RESULT:
                        case SUBMIT_ANSWER:
                            message.data = gson.fromJson(dataElement, AnswerData.class);
                            break;
                        case GAME_OVER:
                            message.data = gson.fromJson(dataElement, GameOverData.class);
                            break;
                        default:
                            if (dataElement.isJsonPrimitive()) {
                                if (dataElement.getAsJsonPrimitive().isNumber()) {
                                    message.data = dataElement.getAsInt();
                                } else {
                                    message.data = dataElement.getAsString();
                                }
                            } else {
                                message.data = dataElement.toString();
                            }
                            break;
                    }
                }
            }
            
            return message;
        }

        /** 返回协议消息枚举，缺失时为 null。 */
        public MessageType getType() { 
            return type != null ? MessageType.valueOf(type) : null; 
        }

        /** 返回用于频道共享与消息过滤的房间号。 */
        public String getRoomId() { return roomId; }

        /** 设置消息目标会话，定向消息据此识别接收者。 */
        public void setTarget(String target) { this.target = target; }
        /** 返回消息目标会话，定向消息据此识别接收者。 */
        public String getTarget() { return target; }
        /** 返回发送方本次入房使用的会话标识。 */
        public String getSender() { return sender; }

        /** 返回与本条局内消息绑定的局号。 */
        public int getRoundNumber() { return roundNumber; }
        /** 设置与本条局内消息绑定的局号。 */
        public void setRoundNumber(int roundNumber) { this.roundNumber = roundNumber; }

        /** 检查收到的局号是否匹配大于零的当前局号。 */
        boolean isForRound(int round) {
            return round > 0 && roundNumber == round;
        }

        /** 返回按消息类型解析后的负载。 */
        public Object getData() { return data; }

    }

    /** 开局给出题目 ID 顺序和首题快照，后续逐题通过 NEXT_QUESTION 发送。 */
    public static class StartGameData {
        public QuestionData firstQuestion;
        private int totalQuestions;
        private List<Integer> questionIds;

        /** 创建可填入首题和有序题目 ID 的开局负载。 */
        public StartGameData() {}

        /** 返回房主计划发送的本局题量。 */
        public int getTotalQuestions() { return totalQuestions; }
        /** 设置房主计划发送的本局题量。 */
        public void setTotalQuestions(int totalQuestions) { this.totalQuestions = totalQuestions; }
        /** 返回房主抽题后的有序题目 ID。 */
        public List<Integer> getQuestionIds() { return questionIds; }
        /** 设置房主抽题后的有序题目 ID。 */
        public void setQuestionIds(List<Integer> questionIds) { this.questionIds = questionIds; }
    }

    public static class QuestionData {
        private int questionIndex;
        private int questionId;
        private String content;
        private int questionType; // 0:单选 1:多选 2:判断
        private java.util.List<String> options; // 选项列表

        /** 创建可逐字段填充的题目传输对象。 */
        public QuestionData() {}

        /** 返回该题在本局中的零基位置。 */
        public int getQuestionIndex() { return questionIndex; }
        /** 设置该题在本局中的零基位置。 */
        public void setQuestionIndex(int questionIndex) { this.questionIndex = questionIndex; }

        /** 返回房主题库中的题目 ID。 */
        public int getQuestionId() { return questionId; }
        /** 设置房主题库中的题目 ID。 */
        public void setQuestionId(int questionId) { this.questionId = questionId; }
        /** 返回房主发送的题干文字。 */
        public String getContent() { return content; }
        /** 设置房主发送的题干文字。 */
        public void setContent(String content) { this.content = content; }
        /** 返回单选、多选或判断的协议编号。 */
        public int getQuestionType() { return questionType; }
        /** 设置单选、多选或判断的协议编号。 */
        public void setQuestionType(int questionType) { this.questionType = questionType; }
        /** 返回按房主界面顺序发送的选项文字。 */
        public java.util.List<String> getOptions() { return options; }
        /** 设置按房主界面顺序发送的选项文字。 */
        public void setOptions(java.util.List<String> options) { this.options = options; }

    }

    /** 提交和判分回执共用此结构。回执会带上房主计算的对错、座位和累计得分。 */
    public static class AnswerData {
        private int playerId;
        private int questionId;
        private String selectedAnswer;
        private long timeCost;
        private boolean isCorrect;
        private int totalScore;
        private int correctCount;
        private int totalAnswered;

        public int questionIndex;
        /** 创建可填充本题作答或房主回执字段的负载。 */
        public AnswerData() {}

        /** 返回判分结果使用的协议座位号，1 为房主、2 为加入方。 */
        public int getPlayerId() { return playerId; }
        /** 设置判分结果使用的协议座位号，1 为房主、2 为加入方。 */
        public void setPlayerId(int playerId) { this.playerId = playerId; }
        /** 返回与答题位置关联的房主题目 ID。 */
        public int getQuestionId() { return questionId; }
        /** 设置与答题位置关联的房主题目 ID。 */
        public void setQuestionId(int questionId) { this.questionId = questionId; }
        /** 返回发送的作答内容，多选使用从 0 开始的选项位置。 */
        public String getSelectedAnswer() { return selectedAnswer; }
        /** 设置发送的作答内容，多选使用从 0 开始的选项位置。 */
        public void setSelectedAnswer(String selectedAnswer) { this.selectedAnswer = selectedAnswer; }

        /** 返回本题作答耗时，以毫秒计。 */
        public long getTimeCost() { return timeCost; }
        /** 设置本题作答耗时，以毫秒计。 */
        public void setTimeCost(long timeCost) { this.timeCost = timeCost; }
        /** 判断房主是否将这条作答判为正确。 */
        public boolean isCorrect() { return isCorrect; }
        /** 记录房主对本题作答的正误判定。 */
        public void setCorrect(boolean correct) { isCorrect = correct; }
        /** 返回回执发出时该玩家累计总分。 */
        public int getTotalScore() { return totalScore; }
        /** 设置回执发出时该玩家累计总分。 */
        public void setTotalScore(int totalScore) { this.totalScore = totalScore; }
        /** 返回回执发出时该玩家累计答对题数。 */
        public int getCorrectCount() { return correctCount; }
        /** 设置回执发出时该玩家累计答对题数。 */
        public void setCorrectCount(int correctCount) { this.correctCount = correctCount; }
        /** 返回回执发出时该玩家累计完成题数。 */
        public int getTotalAnswered() { return totalAnswered; }
        /** 设置回执发出时该玩家累计完成题数。 */
        public void setTotalAnswered(int totalAnswered) { this.totalAnswered = totalAnswered; }
    }

    public static class ScoreData {
        private String playerName;
        private int playerId;
        private int currentScore;
        private int correctCount;
        private int totalAnswered;
        private double accuracy;

        /** 创建待填充的玩家得分快照。 */
        public ScoreData() {}

        /** 返回结算界面显示的玩家名称。 */
        public String getPlayerName() { return playerName; }
        /** 设置结算界面显示的玩家名称。 */
        public void setPlayerName(String playerName) { this.playerName = playerName; }
        /** 返回分数快照所关联的玩家标识。 */
        public int getPlayerId() { return playerId; }
        /** 设置分数快照所关联的玩家标识。 */
        public void setPlayerId(int playerId) { this.playerId = playerId; }
        /** 返回生成快照时所记录的累计分数。 */
        public int getCurrentScore() { return currentScore; }
        /** 设置生成快照时所记录的累计分数。 */
        public void setCurrentScore(int currentScore) { this.currentScore = currentScore; }
        /** 返回生成快照时累计答对数。 */
        public int getCorrectCount() { return correctCount; }
        /** 设置生成快照时累计答对数。 */
        public void setCorrectCount(int correctCount) { this.correctCount = correctCount; }
        /** 返回生成快照时累计已答题数。 */
        public int getTotalAnswered() { return totalAnswered; }
        /** 设置生成快照时累计已答题数。 */
        public void setTotalAnswered(int totalAnswered) { this.totalAnswered = totalAnswered; }
        /** 返回生成快照时的正确率百分比。 */
        public double getAccuracy() { return accuracy; }
        /** 设置生成快照时的正确率百分比。 */
        public void setAccuracy(double accuracy) { this.accuracy = accuracy; }
    }

    public static class GameOverData {
        private String winner;

        private ScoreData player1Score;
        private ScoreData player2Score;
        public AnswerData hostReceipt, guestReceipt;

        /** 创建待填入胜负及双方最终分数的结算负载。 */
        public GameOverData() {}

        /** 返回胜负协议值，player1 或 player2 代表获胜座位，draw 代表平局。 */
        public String getWinner() { return winner; }
        /** 设置胜负协议值，player1 或 player2 代表获胜座位，draw 代表平局。 */
        public void setWinner(String winner) { this.winner = winner; }


        /** 返回房主的最终分数快照。 */
        public ScoreData getPlayer1Score() { return player1Score; }
        /** 设置房主的最终分数快照。 */
        public void setPlayer1Score(ScoreData player1Score) { this.player1Score = player1Score; }
        /** 返回加入方的最终分数快照。 */
        public ScoreData getPlayer2Score() { return player2Score; }
        /** 设置加入方的最终分数快照。 */
        public void setPlayer2Score(ScoreData player2Score) { this.player2Score = player2Score; }


    }
}
