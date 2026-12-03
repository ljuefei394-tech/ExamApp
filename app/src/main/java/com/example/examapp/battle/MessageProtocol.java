package com.example.examapp.battle;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.List;

public class MessageProtocol {
    private static final Gson gson = new Gson();

    public enum MessageType {
        JOIN_ROOM, JOIN_ACK, JOIN_REJECT, PLAYER_READY, LEAVE_ROOM, START_GAME,
        NEXT_QUESTION, SUBMIT_ANSWER, ANSWER_RESULT, GAME_OVER, GAME_OVER_ACK;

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

        public MessageType getType() { 
            return type != null ? MessageType.valueOf(type) : null; 
        }

        public String getRoomId() { return roomId; }

        public void setTarget(String target) { this.target = target; }
        public String getTarget() { return target; }
        public String getSender() { return sender; }

        public int getRoundNumber() { return roundNumber; }
        public void setRoundNumber(int roundNumber) { this.roundNumber = roundNumber; }

        boolean isForRound(int round) {
            return round > 0 && roundNumber == round;
        }

        public Object getData() { return data; }

    }

    public static class StartGameData {
        public QuestionData firstQuestion;
        private int totalQuestions;
        private List<Integer> questionIds;

        public StartGameData() {}

        public int getTotalQuestions() { return totalQuestions; }
        public void setTotalQuestions(int totalQuestions) { this.totalQuestions = totalQuestions; }
        public List<Integer> getQuestionIds() { return questionIds; }
        public void setQuestionIds(List<Integer> questionIds) { this.questionIds = questionIds; }
    }

    public static class QuestionData {
        private int questionIndex;
        private int questionId;
        private String content;
        private int questionType; // 0:单选 1:多选 2:判断
        private java.util.List<String> options; // 选项列表

        public QuestionData() {}

        public int getQuestionIndex() { return questionIndex; }
        public void setQuestionIndex(int questionIndex) { this.questionIndex = questionIndex; }

        public int getQuestionId() { return questionId; }
        public void setQuestionId(int questionId) { this.questionId = questionId; }
        public String getContent() { return content; }
        public void setContent(String content) { this.content = content; }
        public int getQuestionType() { return questionType; }
        public void setQuestionType(int questionType) { this.questionType = questionType; }
        public java.util.List<String> getOptions() { return options; }
        public void setOptions(java.util.List<String> options) { this.options = options; }

    }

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
        public AnswerData() {}

        public int getPlayerId() { return playerId; }
        public void setPlayerId(int playerId) { this.playerId = playerId; }
        public int getQuestionId() { return questionId; }
        public void setQuestionId(int questionId) { this.questionId = questionId; }
        public String getSelectedAnswer() { return selectedAnswer; }
        public void setSelectedAnswer(String selectedAnswer) { this.selectedAnswer = selectedAnswer; }

        public long getTimeCost() { return timeCost; }
        public void setTimeCost(long timeCost) { this.timeCost = timeCost; }
        public boolean isCorrect() { return isCorrect; }
        public void setCorrect(boolean correct) { isCorrect = correct; }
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
        public AnswerData hostReceipt, guestReceipt;

        public GameOverData() {}

        public String getWinner() { return winner; }
        public void setWinner(String winner) { this.winner = winner; }


        public ScoreData getPlayer1Score() { return player1Score; }
        public void setPlayer1Score(ScoreData player1Score) { this.player1Score = player1Score; }
        public ScoreData getPlayer2Score() { return player2Score; }
        public void setPlayer2Score(ScoreData player2Score) { this.player2Score = player2Score; }


    }
}
