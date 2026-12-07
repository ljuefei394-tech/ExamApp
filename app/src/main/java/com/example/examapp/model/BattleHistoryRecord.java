package com.example.examapp.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure-Java representation of a battle_record row along with user-perspective helpers and stats.
 */
public class BattleHistoryRecord {

    public enum Outcome {
        WIN,
        LOSS,
        DRAW,
        UNSETTLED,
        UNKNOWN
    }

    public enum Filter {
        ALL,
        WIN,
        DRAW,
        LOSS
    }

    public static class SummaryStats {
        public final int totalMatches;
        public final int settledMatches;
        public final int winCount;
        public final int lossCount;
        public final int drawCount;
        public final int bestScore;
        public final double winRate;
        public final double avgAccuracy;

        public SummaryStats(int totalMatches, int settledMatches, int winCount, int lossCount,
                            int drawCount, int bestScore, double winRate, double avgAccuracy) {
            this.totalMatches = totalMatches;
            this.settledMatches = settledMatches;
            this.winCount = winCount;
            this.lossCount = lossCount;
            this.drawCount = drawCount;
            this.bestScore = bestScore;
            this.winRate = winRate;
            this.avgAccuracy = avgAccuracy;
        }
    }

    private long id;
    private String roomId;
    private int player1Id;
    private int player2Id;
    private String player1Name;
    private String player2Name;
    private Integer winnerId;
    private int player1Score;
    private int player2Score;
    private double player1Accuracy;
    private double player2Accuracy;
    private long startTime;
    private long endTime;
    private int totalQuestions;

    public BattleHistoryRecord() {}

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }

    public String getRoomId() { return roomId; }
    public void setRoomId(String roomId) { this.roomId = roomId; }

    public int getPlayer1Id() { return player1Id; }
    public void setPlayer1Id(int player1Id) { this.player1Id = player1Id; }

    public int getPlayer2Id() { return player2Id; }
    public void setPlayer2Id(int player2Id) { this.player2Id = player2Id; }

    public String getPlayer1Name() { return player1Name; }
    public void setPlayer1Name(String player1Name) { this.player1Name = player1Name; }

    public String getPlayer2Name() { return player2Name; }
    public void setPlayer2Name(String player2Name) { this.player2Name = player2Name; }

    public Integer getWinnerId() { return winnerId; }
    public void setWinnerId(Integer winnerId) { this.winnerId = winnerId; }

    public int getPlayer1Score() { return player1Score; }
    public void setPlayer1Score(int player1Score) { this.player1Score = player1Score; }

    public int getPlayer2Score() { return player2Score; }
    public void setPlayer2Score(int player2Score) { this.player2Score = player2Score; }

    public double getPlayer1Accuracy() { return player1Accuracy; }
    public void setPlayer1Accuracy(double player1Accuracy) { this.player1Accuracy = player1Accuracy; }

    public double getPlayer2Accuracy() { return player2Accuracy; }
    public void setPlayer2Accuracy(double player2Accuracy) { this.player2Accuracy = player2Accuracy; }

    public long getStartTime() { return startTime; }
    public void setStartTime(long startTime) { this.startTime = startTime; }

    public long getEndTime() { return endTime; }
    public void setEndTime(long endTime) { this.endTime = endTime; }

    public int getTotalQuestions() { return totalQuestions; }
    public void setTotalQuestions(int totalQuestions) { this.totalQuestions = totalQuestions; }

    public boolean isAmbiguousLegacyIds() {
        return player1Id == player2Id;
    }

    public boolean isCurrentUserHost(int currentUserId) {
        return player1Id == currentUserId && !isAmbiguousLegacyIds();
    }

    public Outcome getOutcomeForUser(int currentUserId) {
        if (winnerId == null) {
            return Outcome.UNSETTLED;
        }
        if (winnerId == 0) {
            return Outcome.DRAW;
        }
        if (isAmbiguousLegacyIds()) {
            return Outcome.UNKNOWN;
        }
        if (winnerId == currentUserId) {
            return Outcome.WIN;
        }
        if (winnerId == player1Id || winnerId == player2Id) {
            return Outcome.LOSS;
        }
        return Outcome.UNKNOWN;
    }

    public String getResultBadgeText(int currentUserId) {
        switch (getOutcomeForUser(currentUserId)) {
            case WIN:
                return "胜利";
            case LOSS:
                return "惜败";
            case DRAW:
                return "平局";
            case UNSETTLED:
                return "未结算";
            case UNKNOWN:
            default:
                return "无法区分";
        }
    }

    private boolean isPlayer1Me(int currentUserId) {
        return player1Id == currentUserId;
    }

    private static String displayPlayerName(String rawName, int playerId, String fallback) {
        if (rawName != null && !rawName.trim().isEmpty()) {
            return rawName.trim();
        }
        return playerId > 0 ? "玩家" + playerId : fallback;
    }

    public String getMyName(int currentUserId) {
        return isPlayer1Me(currentUserId)
                ? displayPlayerName(player1Name, player1Id, "我")
                : displayPlayerName(player2Name, player2Id, "我");
    }

    public String getOpponentName(int currentUserId) {
        return isPlayer1Me(currentUserId)
                ? displayPlayerName(player2Name, player2Id, "对手")
                : displayPlayerName(player1Name, player1Id, "对手");
    }

    public int getMyScore(int currentUserId) {
        return isPlayer1Me(currentUserId) ? player1Score : player2Score;
    }

    public int getOpponentScore(int currentUserId) {
        return isPlayer1Me(currentUserId) ? player2Score : player1Score;
    }

    public double getMyAccuracy(int currentUserId) {
        return isPlayer1Me(currentUserId) ? player1Accuracy : player2Accuracy;
    }

    public double getOpponentAccuracy(int currentUserId) {
        return isPlayer1Me(currentUserId) ? player2Accuracy : player1Accuracy;
    }

    public String getRoleLabel(int currentUserId) {
        if (isAmbiguousLegacyIds()) {
            return "";
        }
        return isCurrentUserHost(currentUserId) ? "房主" : "客方";
    }

    public long getDurationSeconds() {
        if (startTime > 1000000000000L && endTime > startTime) {
            return (endTime - startTime) / 1000;
        }
        return -1;
    }

    public static String formatDuration(long seconds) {
        if (seconds < 0) {
            return "";
        }
        if (seconds < 60) {
            return seconds + "秒";
        }
        return (seconds / 60) + "分" + (seconds % 60) + "秒";
    }

    public static SummaryStats computeStats(List<BattleHistoryRecord> records, int currentUserId) {
        if (records == null || records.isEmpty()) {
            return new SummaryStats(0, 0, 0, 0, 0, 0, 0.0, 0.0);
        }
        int totalMatches = records.size();
        int settledMatches = 0;
        int winCount = 0;
        int lossCount = 0;
        int drawCount = 0;
        int bestScore = 0;
        double accuracySum = 0.0;

        for (BattleHistoryRecord record : records) {
            Outcome outcome = record.getOutcomeForUser(currentUserId);
            if (outcome == Outcome.WIN || outcome == Outcome.LOSS || outcome == Outcome.DRAW) {
                settledMatches++;
                if (outcome == Outcome.WIN) {
                    winCount++;
                } else if (outcome == Outcome.LOSS) {
                    lossCount++;
                } else {
                    drawCount++;
                }
                int score = record.getMyScore(currentUserId);
                if (settledMatches == 1 || score > bestScore) {
                    bestScore = score;
                }
                accuracySum += record.getMyAccuracy(currentUserId);
            }
        }

        double winRate = settledMatches > 0 ? (winCount * 100.0 / settledMatches) : 0.0;
        double avgAccuracy = settledMatches > 0 ? (accuracySum / settledMatches) : 0.0;
        return new SummaryStats(totalMatches, settledMatches, winCount, lossCount, drawCount,
                settledMatches > 0 ? bestScore : 0, winRate, avgAccuracy);
    }

    public static List<BattleHistoryRecord> filterRecords(List<BattleHistoryRecord> records,
                                                            int currentUserId, Filter filter) {
        List<BattleHistoryRecord> result = new ArrayList<>();
        if (records == null) {
            return result;
        }
        if (filter == null || filter == Filter.ALL) {
            result.addAll(records);
            return result;
        }
        for (BattleHistoryRecord record : records) {
            Outcome outcome = record.getOutcomeForUser(currentUserId);
            if ((filter == Filter.WIN && outcome == Outcome.WIN)
                    || (filter == Filter.DRAW && outcome == Outcome.DRAW)
                    || (filter == Filter.LOSS && outcome == Outcome.LOSS)) {
                result.add(record);
            }
        }
        return result;
    }
}
