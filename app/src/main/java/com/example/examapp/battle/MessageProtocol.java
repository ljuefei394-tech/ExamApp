package com.example.examapp.battle;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.List;

public class MessageProtocol {
    private static final Gson gson = new Gson();

    public enum MessageType {
        CREATE_ROOM, JOIN_ROOM, START_GAME, NEXT_QUESTION, SUBMIT_ANSWER,
        ANSWER_RESULT, GAME_OVER, CHAT_MESSAGE, PLAYER_READY, QUESTION_SELECT
    }

    public static class GameMessage {
        private String type;
        private String roomId;
        private String sender;
        private Object data;
        private long timestamp;

        public GameMessage() {
            this.timestamp = System.currentTimeMillis();
        }

        public GameMessage(MessageType type, String roomId, String sender, Object data) {
            this.type = type.name();
            this.roomId = roomId;
            this.sender = sender;
            this.data = data;
            this.timestamp = System.currentTimeMillis();
        }

        public String toJson() {
            return gson.toJson(this);
        }

        public static GameMessage fromJson(String json) {
            JsonObject jsonObject = gson.fromJson(json, JsonObject.class);
            GameMessage message = new GameMessage();
            
            if (jsonObject.has("type") && !jsonObject.get("type").isJsonNull()) {
                message.type = jsonObject.get("type").getAsString();
            }
            if (jsonObject.has("roomId") && !jsonObject.get("roomId").isJsonNull()) {
                message.roomId = jsonObject.get("roomId").getAsString();
            }
            if (jsonObject.has("sender") && !jsonObject.get("sender").isJsonNull()) {
                message.sender = jsonObject.get("sender").getAsString();
            }
            if (jsonObject.has("timestamp") && !jsonObject.get("timestamp").isJsonNull()) {
                message.timestamp = jsonObject.get("timestamp").getAsLong();
            }
            
            if (jsonObject.has("data") && !jsonObject.get("data").isJsonNull()) {
                JsonElement dataElement = jsonObject.get("data");
                
                if (message.type != null) {
                    switch (MessageType.valueOf(message.type)) {
                        case CREATE_ROOM:
                            message.data = gson.fromJson(dataElement, RoomData.class);
                            break;
                        case START_GAME:
                            message.data = gson.fromJson(dataElement, StartGameData.class);
                            break;
                        case NEXT_QUESTION:
                            message.data = gson.fromJson(dataElement, QuestionData.class);
                            break;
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

        public MessageType getType() { 
            return type != null ? MessageType.valueOf(type) : null; 
        }

        public String getRoomId() { return roomId; }

        public String getSender() { return sender; }

        public Object getData() { return data; }

    }

    public static class RoomData {
        private String roomId;
        private String host;

        private int maxPlayers;
        private int currentPlayers;

        public RoomData() {}

        public RoomData(String roomId, String host, int maxPlayers) {
            this.roomId = roomId;
            this.host = host;
            this.maxPlayers = maxPlayers;
            this.currentPlayers = 1;
        }

        public String getRoomId() { return roomId; }

        public String getHost() { return host; }

    }

    public static class StartGameData {
        private long battleRecordId;
        private int totalQuestions;
        private List<Integer> questionIds;
        private int hostId;
        private String hostName;

        public StartGameData() {}

        public long getBattleRecordId() { return battleRecordId; }
        public void setBattleRecordId(long battleRecordId) { this.battleRecordId = battleRecordId; }
        public int getTotalQuestions() { return totalQuestions; }
        public void setTotalQuestions(int totalQuestions) { this.totalQuestions = totalQuestions; }
        public List<Integer> getQuestionIds() { return questionIds; }
        public void setQuestionIds(List<Integer> questionIds) { this.questionIds = questionIds; }
        public int getHostId() { return hostId; }
        public void setHostId(int hostId) { this.hostId = hostId; }
        public String getHostName() { return hostName; }
        public void setHostName(String hostName) { this.hostName = hostName; }
    }

    public static class QuestionData {
        private int questionIndex;
        private int totalQuestions;
        private int questionId;
        private String content;
        private int questionType; // 0:单选 1:多选 2:判断
        private java.util.List<String> options; // 选项列表
        private String correctAnswer;
        private long startTime;
        private int timeLimit;

        public QuestionData() {}

        public int getQuestionIndex() { return questionIndex; }
        public void setQuestionIndex(int questionIndex) { this.questionIndex = questionIndex; }

        public void setTotalQuestions(int totalQuestions) { this.totalQuestions = totalQuestions; }
        public int getQuestionId() { return questionId; }
        public void setQuestionId(int questionId) { this.questionId = questionId; }
        public String getContent() { return content; }
        public void setContent(String content) { this.content = content; }
        public int getQuestionType() { return questionType; }
        public void setQuestionType(int questionType) { this.questionType = questionType; }
        public java.util.List<String> getOptions() { return options; }
        public void setOptions(java.util.List<String> options) { this.options = options; }
        public String getCorrectAnswer() { return correctAnswer; }
        public void setCorrectAnswer(String correctAnswer) { this.correctAnswer = correctAnswer; }
        public long getStartTime() { return startTime; }
        public void setStartTime(long startTime) { this.startTime = startTime; }

        public void setTimeLimit(int timeLimit) { this.timeLimit = timeLimit; }
    }

    public static class AnswerData {
        private String playerName;
        private int playerId;
        private int questionId;
        private String selectedAnswer;
        private long answerTime;
        private long timeCost;
        private boolean isCorrect;
        private int score;
        private int totalScore;
        private int correctCount;
        private int totalAnswered;

        public AnswerData() {}

        public String getPlayerName() { return playerName; }
        public void setPlayerName(String playerName) { this.playerName = playerName; }
        public int getPlayerId() { return playerId; }
        public void setPlayerId(int playerId) { this.playerId = playerId; }
        public int getQuestionId() { return questionId; }
        public void setQuestionId(int questionId) { this.questionId = questionId; }
        public String getSelectedAnswer() { return selectedAnswer; }
        public void setSelectedAnswer(String selectedAnswer) { this.selectedAnswer = selectedAnswer; }

        public void setAnswerTime(long answerTime) { this.answerTime = answerTime; }
        public long getTimeCost() { return timeCost; }
        public void setTimeCost(long timeCost) { this.timeCost = timeCost; }
        public boolean isCorrect() { return isCorrect; }
        public void setCorrect(boolean correct) { isCorrect = correct; }
        public int getScore() { return score; }
        public void setScore(int score) { this.score = score; }
        public int getTotalScore() { return totalScore; }
        public void setTotalScore(int totalScore) { this.totalScore = totalScore; }
        public int getCorrectCount() { return correctCount; }
        public void setCorrectCount(int correctCount) { this.correctCount = correctCount; }
        public int getTotalAnswered() { return totalAnswered; }
        public void setTotalAnswered(int totalAnswered) { this.totalAnswered = totalAnswered; }
    }

    public static class ScoreData {
        private String playerName;
        private int playerId;
        private int currentScore;
        private int correctCount;
        private int totalAnswered;
        private double accuracy;

        public ScoreData() {}

        public String getPlayerName() { return playerName; }
        public void setPlayerName(String playerName) { this.playerName = playerName; }
        public int getPlayerId() { return playerId; }
        public void setPlayerId(int playerId) { this.playerId = playerId; }
        public int getCurrentScore() { return currentScore; }
        public void setCurrentScore(int currentScore) { this.currentScore = currentScore; }
        public int getCorrectCount() { return correctCount; }
        public void setCorrectCount(int correctCount) { this.correctCount = correctCount; }
        public int getTotalAnswered() { return totalAnswered; }
        public void setTotalAnswered(int totalAnswered) { this.totalAnswered = totalAnswered; }
        public double getAccuracy() { return accuracy; }
        public void setAccuracy(double accuracy) { this.accuracy = accuracy; }
    }

    public static class GameOverData {
        private String winner;

        private ScoreData player1Score;
        private ScoreData player2Score;
        private long duration;

        public GameOverData() {}

        public String getWinner() { return winner; }
        public void setWinner(String winner) { this.winner = winner; }


        public ScoreData getPlayer1Score() { return player1Score; }
        public void setPlayer1Score(ScoreData player1Score) { this.player1Score = player1Score; }
        public ScoreData getPlayer2Score() { return player2Score; }
        public void setPlayer2Score(ScoreData player2Score) { this.player2Score = player2Score; }

        public void setDuration(long duration) { this.duration = duration; }
    }
}
