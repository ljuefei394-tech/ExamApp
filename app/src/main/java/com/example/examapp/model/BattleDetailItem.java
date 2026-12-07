package com.example.examapp.model;

import com.example.examapp.utils.Constants;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Per-question review data aggregated from battle_detail and questions for a single match.
 */
public class BattleDetailItem {

    private int questionId;
    private String questionText;
    private int questionType;
    private List<String> options = new ArrayList<>();
    private String correctAnswer;

    private boolean hasMyDetail;
    private String mySelectedAnswer;
    private boolean myCorrect;
    private long myTimeCost;

    private boolean hasOpponentDetail;
    private String opponentSelectedAnswer;
    private boolean opponentCorrect;
    private long opponentTimeCost;

    public BattleDetailItem(int questionId) {
        this.questionId = questionId;
    }

    public int getQuestionId() { return questionId; }
    public void setQuestionId(int questionId) { this.questionId = questionId; }

    public String getQuestionText() { return questionText; }
    public void setQuestionText(String questionText) { this.questionText = questionText; }

    public int getQuestionType() { return questionType; }
    public void setQuestionType(int questionType) { this.questionType = questionType; }

    public List<String> getOptions() { return options; }
    public void setOptions(List<String> options) {
        this.options = options != null ? options : new ArrayList<>();
    }

    public String getCorrectAnswer() { return correctAnswer; }
    public void setCorrectAnswer(String correctAnswer) { this.correctAnswer = correctAnswer; }

    public boolean hasMyDetail() { return hasMyDetail; }
    public void setHasMyDetail(boolean hasMyDetail) { this.hasMyDetail = hasMyDetail; }

    public String getMySelectedAnswer() { return mySelectedAnswer; }
    public void setMySelectedAnswer(String mySelectedAnswer) { this.mySelectedAnswer = mySelectedAnswer; }

    public boolean isMyCorrect() { return myCorrect; }
    public void setMyCorrect(boolean myCorrect) { this.myCorrect = myCorrect; }

    public long getMyTimeCost() { return myTimeCost; }
    public void setMyTimeCost(long myTimeCost) { this.myTimeCost = myTimeCost; }

    public boolean hasOpponentDetail() { return hasOpponentDetail; }
    public void setHasOpponentDetail(boolean hasOpponentDetail) { this.hasOpponentDetail = hasOpponentDetail; }

    public String getOpponentSelectedAnswer() { return opponentSelectedAnswer; }
    public void setOpponentSelectedAnswer(String opponentSelectedAnswer) {
        this.opponentSelectedAnswer = opponentSelectedAnswer;
    }

    public boolean isOpponentCorrect() { return opponentCorrect; }
    public void setOpponentCorrect(boolean opponentCorrect) { this.opponentCorrect = opponentCorrect; }

    public long getOpponentTimeCost() { return opponentTimeCost; }
    public void setOpponentTimeCost(long opponentTimeCost) { this.opponentTimeCost = opponentTimeCost; }

    public static String formatSelectedAnswer(String rawAnswer, int questionType, List<String> options) {
        if (rawAnswer == null || rawAnswer.trim().isEmpty()) {
            return "未作答";
        }
        String trimmed = rawAnswer.trim();
        if (questionType == Constants.TYPE_MULTI_CHOICE && options != null && !options.isEmpty()) {
            String[] parts = trimmed.split(",");
            List<String> decoded = new ArrayList<>();
            boolean allIndices = parts.length > 0;
            for (String part : parts) {
                String token = part.trim();
                if (token.isEmpty()) {
                    allIndices = false;
                    break;
                }
                try {
                    int idx = Integer.parseInt(token);
                    if (idx < 0 || idx >= options.size()) {
                        allIndices = false;
                        break;
                    }
                    decoded.add(options.get(idx));
                } catch (NumberFormatException e) {
                    allIndices = false;
                    break;
                }
            }
            if (allIndices && !decoded.isEmpty()) {
                StringBuilder joined = new StringBuilder();
                for (int i = 0; i < decoded.size(); i++) {
                    if (i > 0) joined.append("、");
                    joined.append(decoded.get(i));
                }
                return joined.toString();
            }
        }
        return trimmed;
    }

    public static String formatTimeCost(long timeCostMs) {
        long clamped = Math.max(0L, timeCostMs);
        return String.format(Locale.US, "%.1f秒", clamped / 1000.0);
    }
}
