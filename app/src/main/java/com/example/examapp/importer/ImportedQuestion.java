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

    /** 返回准备写入题库的题干。 */
    public String getQuestionText() {
        return questionText;
    }

    /** 设置准备写入题库的题干。 */
    public void setQuestionText(String questionText) {
        this.questionText = questionText == null ? "" : questionText;
    }

    /** 返回解析出或推断出的题型编号。 */
    public int getQuestionType() {
        return questionType;
    }

    /** 设置解析出或推断出的题型编号。 */
    public void setQuestionType(int questionType) {
        this.questionType = questionType;
    }

    /** 返回经过清理的有序选项文字。 */
    public List<String> getOptions() {
        return options;
    }

    /** 复制选项列表，缺省时使用可编辑的空列表。 */
    public void setOptions(List<String> options) {
        this.options = options == null ? new ArrayList<String>() : new ArrayList<>(options);
    }

    /** 返回解析并归一后的标准答案。 */
    public String getAnswer() {
        return answer;
    }

    /** 设置解析并归一后的标准答案。 */
    public void setAnswer(String answer) {
        this.answer = answer == null ? "" : answer;
    }

    /** 返回解析得到的题解文字，缺少时为空。 */
    public String getExplanation() {
        return explanation;
    }

    /** 设置解析得到的题解文字，缺少时为空。 */
    public void setExplanation(String explanation) {
        this.explanation = explanation == null ? "" : explanation;
    }

    /** 返回导入源提供的知识点，缺少时为空。 */
    public String getKnowledgePoint() {
        return knowledgePoint;
    }

    /** 设置导入源提供的知识点，缺少时为空。 */
    public void setKnowledgePoint(String knowledgePoint) {
        this.knowledgePoint = knowledgePoint == null ? "" : knowledgePoint;
    }

    /** 返回此题自身提供的标签，空值表示交给批次规则决定。 */
    public String getSourceTagName() {
        return sourceTagName;
    }

    /** 保存修整后的来源标签，将空值和「全部」视为无来源标签。 */
    public void setSourceTagName(String sourceTagName) {
        if (sourceTagName == null || sourceTagName.trim().isEmpty() || "全部".equals(sourceTagName.trim())) {
            this.sourceTagName = null;
        } else {
            this.sourceTagName = sourceTagName.trim();
        }
    }

    /** 判断该候选题是否已勾选并会参与确认导入。 */
    public boolean isSelected() {
        return selected;
    }

    /** 设置该候选题是否参与确认导入。 */
    public void setSelected(boolean selected) {
        this.selected = selected;
    }

    /** 判断预览是否标记该题为疑似重复。 */
    public boolean isDuplicate() {
        return duplicate;
    }

    /** 设置预览用的疑似重复标记，实际落库再次核验。 */
    public void setDuplicate(boolean duplicate) {
        this.duplicate = duplicate;
    }

    /** 返回预览需要展示的非阻塞提示。 */
    public List<String> getWarnings() {
        return warnings;
    }

    /** 复制当前预览提示列表，缺省时使用空列表。 */
    public void setWarnings(List<String> warnings) {
        this.warnings = warnings == null ? new ArrayList<String>() : new ArrayList<>(warnings);
    }

    /** 修整并追加一条非空的预览提示。 */
    public void addWarning(String warning) {
        if (warning != null && !warning.trim().isEmpty()) {
            warnings.add(warning.trim());
        }
    }

    /** 把导入题的题型编号转换为预览文案。 */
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
