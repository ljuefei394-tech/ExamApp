package com.example.examapp.battle;

import com.example.examapp.battle.MessageProtocol;

public class ScoringEngine {

    private static final int BASE_SCORE = 100;
    private static final int TIME_BONUS_MULTIPLIER = 50;
    private static final int MAX_TIME_BONUS = 50;

    public static class PlayerScore {
        public int totalScore = 0;
        public int correctCount = 0;
        public int totalAnswered = 0;
        public long totalTimeCost = 0;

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
