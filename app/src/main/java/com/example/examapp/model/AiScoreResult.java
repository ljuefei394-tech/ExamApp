package com.example.examapp.model;

public class AiScoreResult {
    private int score;
    private boolean correct;
    private String analysis;
    private String suggestion;
    private String rawContent;

    public int getScore() {
        return score;
    }

    public void setScore(int score) {
        this.score = score;
    }

    public boolean isCorrect() {
        return correct;
    }

    public void setCorrect(boolean correct) {
        this.correct = correct;
    }

    public String getAnalysis() {
        return analysis;
    }

    public void setAnalysis(String analysis) {
        this.analysis = analysis;
    }

    public String getSuggestion() {
        return suggestion;
    }

    public void setSuggestion(String suggestion) {
        this.suggestion = suggestion;
    }

    public String getRawContent() {
        return rawContent;
    }

    public void setRawContent(String rawContent) {
        this.rawContent = rawContent;
    }

    public String getDisplayText() {
        StringBuilder builder = new StringBuilder();
        if (analysis != null && !analysis.trim().isEmpty()) {
            builder.append(analysis.trim());
        }
        if (suggestion != null && !suggestion.trim().isEmpty()) {
            if (builder.length() > 0) {
                builder.append("\n\n");
            }
            builder.append("建议：").append(suggestion.trim());
        }
        if (builder.length() == 0 && rawContent != null) {
            builder.append(rawContent.trim());
        }
        return builder.toString();
    }
}
