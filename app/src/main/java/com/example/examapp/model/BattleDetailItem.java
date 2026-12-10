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

    /** 为指定题目创建尚未填充双方作答的历史明细。 */
    public BattleDetailItem(int questionId) {
        this.questionId = questionId;
    }

    /** 返回历史明细使用的题目 ID。 */
    public int getQuestionId() { return questionId; }
    /** 设置历史明细使用的题目 ID。 */
    public void setQuestionId(int questionId) { this.questionId = questionId; }

    /** 返回能够在本机查到的题干文字。 */
    public String getQuestionText() { return questionText; }
    /** 设置能够在本机查到的题干文字。 */
    public void setQuestionText(String questionText) { this.questionText = questionText; }

    /** 返回用于还原作答展示的原始题型。 */
    public int getQuestionType() { return questionType; }
    /** 设置用于还原作答展示的原始题型。 */
    public void setQuestionType(int questionType) { this.questionType = questionType; }

    /** 返回用于把选项位置转换为选项文字的列表。 */
    public List<String> getOptions() { return options; }
    /** 设置用于把选项位置转换为选项文字的列表。 */
    public void setOptions(List<String> options) {
        this.options = options != null ? options : new ArrayList<>();
    }

    /** 返回能够查到的题库标准答案。 */
    public String getCorrectAnswer() { return correctAnswer; }
    /** 设置能够查到的题库标准答案。 */
    public void setCorrectAnswer(String correctAnswer) { this.correctAnswer = correctAnswer; }

    /** 判断本机玩家是否已有本题答题明细。 */
    public boolean hasMyDetail() { return hasMyDetail; }
    /** 设置本机答题明细是否存在。 */
    public void setHasMyDetail(boolean hasMyDetail) { this.hasMyDetail = hasMyDetail; }

    /** 返回本机玩家的原始作答表示。 */
    public String getMySelectedAnswer() { return mySelectedAnswer; }
    /** 设置本机玩家的原始作答表示。 */
    public void setMySelectedAnswer(String mySelectedAnswer) { this.mySelectedAnswer = mySelectedAnswer; }

    /** 判断本机玩家本题是否答对。 */
    public boolean isMyCorrect() { return myCorrect; }
    /** 写入本机玩家本题的对错结果。 */
    public void setMyCorrect(boolean myCorrect) { this.myCorrect = myCorrect; }

    /** 返回本机作答耗时，以毫秒计。 */
    public long getMyTimeCost() { return myTimeCost; }
    /** 设置本机作答耗时，以毫秒计。 */
    public void setMyTimeCost(long myTimeCost) { this.myTimeCost = myTimeCost; }

    /** 判断对手是否已有本题答题明细。 */
    public boolean hasOpponentDetail() { return hasOpponentDetail; }
    /** 设置对手答题明细是否存在。 */
    public void setHasOpponentDetail(boolean hasOpponentDetail) { this.hasOpponentDetail = hasOpponentDetail; }

    /** 返回对手的原始作答表示。 */
    public String getOpponentSelectedAnswer() { return opponentSelectedAnswer; }
    /** 设置对手的原始作答表示。 */
    public void setOpponentSelectedAnswer(String opponentSelectedAnswer) {
        this.opponentSelectedAnswer = opponentSelectedAnswer;
    }

    /** 判断对手本题是否答对。 */
    public boolean isOpponentCorrect() { return opponentCorrect; }
    /** 写入对手本题的对错结果。 */
    public void setOpponentCorrect(boolean opponentCorrect) { this.opponentCorrect = opponentCorrect; }

    /** 返回对手作答耗时，以毫秒计。 */
    public long getOpponentTimeCost() { return opponentTimeCost; }
    /** 设置对手作答耗时，以毫秒计。 */
    public void setOpponentTimeCost(long opponentTimeCost) { this.opponentTimeCost = opponentTimeCost; }

    /** 把历史原始答案转换为可显示文本，多选位置尽量还原成选项文字。 */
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

    /** 把毫秒耗时转换为秒数显示，负值从零开始处理。 */
    public static String formatTimeCost(long timeCostMs) {
        long clamped = Math.max(0L, timeCostMs);
        return String.format(Locale.US, "%.1f秒", clamped / 1000.0);
    }
}
