package com.example.examapp.model;

public class AiScoreResult {
    private int score;
    private boolean correct;
    private String analysis;
    private String suggestion;
    private String rawContent;

    /** 返回模型返回的 0 到 100 分评分。 */
    public int getScore() {
        return score;
    }

    /** 设置模型返回的 0 到 100 分评分。 */
    public void setScore(int score) {
        this.score = score;
    }

    /** 返回模型对作答正确与否的判定。 */
    public boolean isCorrect() {
        return correct;
    }

    /** 写入模型对作答正确与否的判定。 */
    public void setCorrect(boolean correct) {
        this.correct = correct;
    }

    /** 返回模型给出的题目解析。 */
    public String getAnalysis() {
        return analysis;
    }

    /** 设置模型给出的题目解析。 */
    public void setAnalysis(String analysis) {
        this.analysis = analysis;
    }

    /** 返回模型给出的后续学习建议。 */
    public String getSuggestion() {
        return suggestion;
    }

    /** 设置模型给出的后续学习建议。 */
    public void setSuggestion(String suggestion) {
        this.suggestion = suggestion;
    }

    /** 返回接口返回的原始模型文本。 */
    public String getRawContent() {
        return rawContent;
    }

    /** 设置接口返回的原始模型文本。 */
    public void setRawContent(String rawContent) {
        this.rawContent = rawContent;
    }

    /** 把评分、解析和建议组织成练习反馈可显示的文本。 */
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
