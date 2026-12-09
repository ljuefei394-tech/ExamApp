package com.example.examapp.importer;

import java.util.ArrayList;
import java.util.List;

/**
 * 题目导入解析结果，封装合法题目、异常提示与默认目标标签。
 */
public class ImportParseResult {
    private List<ImportedQuestion> questions = new ArrayList<>();
    private List<String> errors = new ArrayList<>();
    private String defaultTagName;
    private String detectedFormat = "";

    /** 返回通过解析校验、可进入预览的题目列表。 */
    public List<ImportedQuestion> getQuestions() {
        return questions;
    }

    /** 设置通过解析校验、可进入预览的题目列表。 */
    public void setQuestions(List<ImportedQuestion> questions) {
        this.questions = questions == null ? new ArrayList<ImportedQuestion>() : questions;
    }

    /** 返回解析和逐题校验产生的错误说明。 */
    public List<String> getErrors() {
        return errors;
    }

    /** 设置解析和逐题校验产生的错误说明。 */
    public void setErrors(List<String> errors) {
        this.errors = errors == null ? new ArrayList<String>() : errors;
    }

    /** 追加一个通过校验的非空题目。 */
    public void addQuestion(ImportedQuestion question) {
        if (question != null) {
            questions.add(question);
        }
    }

    /** 修整并追加一条非空错误描述。 */
    public void addError(String error) {
        if (error != null && !error.trim().isEmpty()) {
            errors.add(error.trim());
        }
    }

    /** 返回自动选择目标标签时使用的默认名称。 */
    public String getDefaultTagName() {
        return defaultTagName;
    }

    /** 保存修整后的默认标签，空值和「全部」使用无默认标签。 */
    public void setDefaultTagName(String defaultTagName) {
        if (defaultTagName == null || defaultTagName.trim().isEmpty() || "全部".equals(defaultTagName.trim())) {
            this.defaultTagName = null;
        } else {
            this.defaultTagName = defaultTagName.trim();
        }
    }

    /** 返回已识别的输入格式标签。 */
    public String getDetectedFormat() {
        return detectedFormat;
    }

    /** 设置已识别的输入格式标签。 */
    public void setDetectedFormat(String detectedFormat) {
        this.detectedFormat = detectedFormat == null ? "" : detectedFormat;
    }

    /** 按 0 到 4 的题型编号统计有效题量。 */
    public int[] getTypeCounts() {
        int[] counts = new int[5];
        for (ImportedQuestion question : questions) {
            int type = question.getQuestionType();
            if (type >= 0 && type < counts.length) {
                counts[type]++;
            }
        }
        return counts;
    }
}
