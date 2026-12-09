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

        /** 保存历史页已计算好的场次、胜负、最高分、胜率和平均正确率。 */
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

    /** 创建空对战历史对象，供数据库逐字段填充。 */
    public BattleHistoryRecord() {}

    /** 返回本机对战历史记录的主键。 */
    public long getId() { return id; }
    /** 设置本机对战历史记录的主键。 */
    public void setId(long id) { this.id = id; }

    /** 返回开局时使用的房间号。 */
    public String getRoomId() { return roomId; }
    /** 设置开局时使用的房间号。 */
    public void setRoomId(String roomId) { this.roomId = roomId; }

    /** 返回房主在本机记录中的玩家标识。 */
    public int getPlayer1Id() { return player1Id; }
    /** 设置房主在本机记录中的玩家标识。 */
    public void setPlayer1Id(int player1Id) { this.player1Id = player1Id; }

    /** 返回客方在本机记录中的玩家标识。 */
    public int getPlayer2Id() { return player2Id; }
    /** 设置客方在本机记录中的玩家标识。 */
    public void setPlayer2Id(int player2Id) { this.player2Id = player2Id; }

    /** 返回保存时记录的房主显示名。 */
    public String getPlayer1Name() { return player1Name; }
    /** 设置保存时记录的房主显示名。 */
    public void setPlayer1Name(String player1Name) { this.player1Name = player1Name; }

    /** 返回保存时记录的客方显示名。 */
    public String getPlayer2Name() { return player2Name; }
    /** 设置保存时记录的客方显示名。 */
    public void setPlayer2Name(String player2Name) { this.player2Name = player2Name; }

    /** 返回胜方标识，0 表示平局，null 表示未结算。 */
    public Integer getWinnerId() { return winnerId; }
    /** 设置胜方标识，0 表示平局，null 表示未结算。 */
    public void setWinnerId(Integer winnerId) { this.winnerId = winnerId; }

    /** 返回房主的最终总分。 */
    public int getPlayer1Score() { return player1Score; }
    /** 设置房主的最终总分。 */
    public void setPlayer1Score(int player1Score) { this.player1Score = player1Score; }

    /** 返回客方的最终总分。 */
    public int getPlayer2Score() { return player2Score; }
    /** 设置客方的最终总分。 */
    public void setPlayer2Score(int player2Score) { this.player2Score = player2Score; }

    /** 返回房主的答题正确率百分比。 */
    public double getPlayer1Accuracy() { return player1Accuracy; }
    /** 设置房主的答题正确率百分比。 */
    public void setPlayer1Accuracy(double player1Accuracy) { this.player1Accuracy = player1Accuracy; }

    /** 返回客方的答题正确率百分比。 */
    public double getPlayer2Accuracy() { return player2Accuracy; }
    /** 设置客方的答题正确率百分比。 */
    public void setPlayer2Accuracy(double player2Accuracy) { this.player2Accuracy = player2Accuracy; }

    /** 返回本局开始时间。 */
    public long getStartTime() { return startTime; }
    /** 设置本局开始时间。 */
    public void setStartTime(long startTime) { this.startTime = startTime; }

    /** 返回本局结束时间。 */
    public long getEndTime() { return endTime; }
    /** 设置本局结束时间。 */
    public void setEndTime(long endTime) { this.endTime = endTime; }

    /** 返回该局题目总数。 */
    public int getTotalQuestions() { return totalQuestions; }
    /** 设置该局题目总数。 */
    public void setTotalQuestions(int totalQuestions) { this.totalQuestions = totalQuestions; }

    /** 判断旧记录的双方 ID 是否相同，以免误判角色或胜负。 */
    public boolean isAmbiguousLegacyIds() {
        return player1Id == player2Id;
    }

    /** 根据本机用户 ID 判断其是否是这局房主，忽略身份有歧义的旧记录。 */
    public boolean isCurrentUserHost(int currentUserId) {
        return player1Id == currentUserId && !isAmbiguousLegacyIds();
    }

    /** 用本机视角解析胜、负、平、未结算或无法区分。 */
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

    /** 将本机视角的结算状态转换为历史徽标文字。 */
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

    /** 比较本机用户与记录中的房主 ID，供显示视角转换。 */
    private boolean isPlayer1Me(int currentUserId) {
        return player1Id == currentUserId;
    }

    /** 优先显示保存的姓名，缺失时用玩家编号或缺省名称。 */
    private static String displayPlayerName(String rawName, int playerId, String fallback) {
        if (rawName != null && !rawName.trim().isEmpty()) {
            return rawName.trim();
        }
        return playerId > 0 ? "玩家" + playerId : fallback;
    }

    /** 按当前账户视角返回自己的显示名。 */
    public String getMyName(int currentUserId) {
        return isPlayer1Me(currentUserId)
                ? displayPlayerName(player1Name, player1Id, "我")
                : displayPlayerName(player2Name, player2Id, "我");
    }

    /** 按当前账户视角返回对手的显示名。 */
    public String getOpponentName(int currentUserId) {
        return isPlayer1Me(currentUserId)
                ? displayPlayerName(player2Name, player2Id, "对手")
                : displayPlayerName(player1Name, player1Id, "对手");
    }

    /** 把该局两组分数映射为本机玩家的得分。 */
    public int getMyScore(int currentUserId) {
        return isPlayer1Me(currentUserId) ? player1Score : player2Score;
    }

    /** 把该局两组分数映射为对手的得分。 */
    public int getOpponentScore(int currentUserId) {
        return isPlayer1Me(currentUserId) ? player2Score : player1Score;
    }

    /** 按当前本机用户视角读取自己的正确率。 */
    public double getMyAccuracy(int currentUserId) {
        return isPlayer1Me(currentUserId) ? player1Accuracy : player2Accuracy;
    }

    /** 按当前本机用户视角读取对手的正确率。 */
    public double getOpponentAccuracy(int currentUserId) {
        return isPlayer1Me(currentUserId) ? player2Accuracy : player1Accuracy;
    }

    /** 显示本机玩家的房主或客方身份，身份有歧义时返回空文本。 */
    public String getRoleLabel(int currentUserId) {
        if (isAmbiguousLegacyIds()) {
            return "";
        }
        return isCurrentUserHost(currentUserId) ? "房主" : "客方";
    }

    /** 由有效开始、结束时间计算秒数，时间不可用时返回 -1。 */
    public long getDurationSeconds() {
        if (startTime > 1000000000000L && endTime > startTime) {
            return (endTime - startTime) / 1000;
        }
        return -1;
    }

    /** 把有效秒数转换为中文分秒，负值显示为空。 */
    public static String formatDuration(long seconds) {
        if (seconds < 0) {
            return "";
        }
        if (seconds < 60) {
            return seconds + "秒";
        }
        return (seconds / 60) + "分" + (seconds % 60) + "秒";
    }

    /** 从本机玩家视角汇总全部场次，用已结算记录计算胜率、平均正确率和最高分。 */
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

    /** 按本机视角筛选胜、负、平或全量历史，并保持输入次序。 */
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
