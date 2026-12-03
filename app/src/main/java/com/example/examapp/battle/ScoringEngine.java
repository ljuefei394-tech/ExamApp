package com.example.examapp.battle;

import com.example.examapp.utils.Constants;
import java.util.List;

public class ScoringEngine {

    private static final int BASE_SCORE = 100;
    private static final int TIME_BONUS_MULTIPLIER = 50;
    private static final int MAX_TIME_BONUS = 50;

    public static class PlayerScore {
        public int totalScore = 0;
        public int correctCount = 0;
        public int totalAnswered = 0;
        public long totalTimeCost = 0;

        public void recordAnswer(boolean correct, long elapsed, int limit) {
            totalTimeCost += elapsed;
            totalAnswered++;
            if (correct) correctCount++;
            totalScore += calculateScore(correct, elapsed, limit);
        }

        public double getAccuracy() {
            return totalAnswered > 0 ? (double) correctCount / totalAnswered * 100 : 0;
        }

        public MessageProtocol.ScoreData toScoreData(String playerName, int playerId) {
            MessageProtocol.ScoreData data = new MessageProtocol.ScoreData();
            data.setPlayerName(playerName);
            data.setPlayerId(playerId);
            data.setCurrentScore(totalScore);
            data.setCorrectCount(correctCount);
            data.setTotalAnswered(totalAnswered);
            data.setAccuracy(getAccuracy());
            return data;
        }
    }

    static boolean checkAnswer(String userAnswer, String correctAnswer, int questionType, List<String> options) {
        if (userAnswer == null || userAnswer.isEmpty() || correctAnswer == null) {
            return false;
        }

        if (questionType == Constants.TYPE_SINGLE_CHOICE || questionType == Constants.TYPE_TRUE_FALSE) {
            // 单选题/判断题：精确匹配
            return userAnswer.trim().equals(correctAnswer.trim());
        } else if (questionType == Constants.TYPE_MULTI_CHOICE) {
            // 多选题：比较选项集合（无序）
            java.util.Set<String> chosen = new java.util.HashSet<>();
            for (String index : userAnswer.split(",")) {
                try {
                    int i = Integer.parseInt(index);
                    if (i < 0 || i >= options.size() || !chosen.add(options.get(i).trim())) return false;
                } catch (NumberFormatException ex) {
                    return false;
                }
            }
            String remaining = correctAnswer.trim();
            while (!remaining.isEmpty()) {
                String match = null;
                for (String option : options) {
                    String label = option.trim();
                    if (label.isEmpty() || !remaining.startsWith(label)) continue;
                    String tail = remaining.substring(label.length()).trim();
                    if ((tail.isEmpty() || tail.startsWith(",") || tail.startsWith("，"))
                            && (match == null || label.length() > match.length())) match = label;
                }
                if (match == null || !chosen.remove(match)) return false;
                remaining = remaining.substring(match.length()).trim();
                if (!remaining.isEmpty()) remaining = remaining.substring(1).trim();
            }
            return chosen.isEmpty();
        }

        return false;
    }

    public static int calculateScore(boolean isCorrect, long timeCost, int timeLimit) {
        if (!isCorrect) {
            return 0;
        }

        int baseScore = BASE_SCORE;

        double timeRatio = 1.0 - ((double) timeCost / timeLimit);
        if (timeRatio < 0) timeRatio = 0;
        if (timeRatio > 1) timeRatio = 1;

        int timeBonus = (int) (timeRatio * MAX_TIME_BONUS);

        return baseScore + timeBonus;
    }

    public static String determineWinner(PlayerScore player1, PlayerScore player2) {
        if (player1.totalScore > player2.totalScore) {
            return "player1";
        } else if (player2.totalScore > player1.totalScore) {
            return "player2";
        } else {
            if (player1.totalTimeCost < player2.totalTimeCost) {
                return "player1";
            } else if (player2.totalTimeCost < player1.totalTimeCost) {
                return "player2";
            } else {
                return "draw";
            }
        }
    }
}
