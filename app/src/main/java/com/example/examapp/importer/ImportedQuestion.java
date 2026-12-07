package com.example.examapp.importer;

import java.util.ArrayList;
import java.util.List;

/**
 * 导入预览阶段的题目数据模型，包含解析结果与导入勾选状态。
 */
public class ImportedQuestion {
    private String questionText = "";
    private int questionType;
    private List<String> options = new ArrayList<>();
    private String answer = "";
    private String explanation = "";
    private String knowledgePoint = "";
    private String sourceTagName;
    private boolean selected = true;
    private boolean duplicate = false;
    private List<String> warnings = new ArrayList<>();

    public String getQuestionText() {
        return questionText;
    }

    public void setQuestionText(String questionText) {
        this.questionText = questionText == null ? "" : questionText;
    }

    public int getQuestionType() {
        return questionType;
    }

    public void setQuestionType(int questionType) {
        this.questionType = questionType;
    }

    public List<String> getOptions() {
        return options;
    }

    public void setOptions(List<String> options) {
        this.options = options == null ? new ArrayList<String>() : new ArrayList<>(options);
    }

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer == null ? "" : answer;
    }

    public String getExplanation() {
        return explanation;
    }

    public void setExplanation(String explanation) {
        this.explanation = explanation == null ? "" : explanation;
    }

    public String getKnowledgePoint() {
        return knowledgePoint;
    }

    public void setKnowledgePoint(String knowledgePoint) {
        this.knowledgePoint = knowledgePoint == null ? "" : knowledgePoint;
    }

    public String getSourceTagName() {
        return sourceTagName;
    }

    public void setSourceTagName(String sourceTagName) {
        if (sourceTagName == null || sourceTagName.trim().isEmpty() || "全部".equals(sourceTagName.trim())) {
            this.sourceTagName = null;
        } else {
            this.sourceTagName = sourceTagName.trim();
        }
    }

    public boolean isSelected() {
        return selected;
    }

    public void setSelected(boolean selected) {
        this.selected = selected;
    }

    public boolean isDuplicate() {
        return duplicate;
    }

    public void setDuplicate(boolean duplicate) {
        this.duplicate = duplicate;
    }

    public List<String> getWarnings() {
        return warnings;
    }

    public void setWarnings(List<String> warnings) {
        this.warnings = warnings == null ? new ArrayList<String>() : new ArrayList<>(warnings);
    }

    public void addWarning(String warning) {
        if (warning != null && !warning.trim().isEmpty()) {
            warnings.add(warning.trim());
        }
    }

    public String getTypeString() {
        switch (questionType) {
            case 0:
                return "单选题";
            case 1:
                return "多选题";
            case 2:
                return "判断题";
            case 3:
                return "填空题";
            case 4:
                return "问答题";
            default:
                return "未知题型";
        }
    }
}
