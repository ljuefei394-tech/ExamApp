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

    public List<ImportedQuestion> getQuestions() {
        return questions;
    }

    public void setQuestions(List<ImportedQuestion> questions) {
        this.questions = questions == null ? new ArrayList<ImportedQuestion>() : questions;
    }

    public List<String> getErrors() {
        return errors;
    }

    public void setErrors(List<String> errors) {
        this.errors = errors == null ? new ArrayList<String>() : errors;
    }

    public void addQuestion(ImportedQuestion question) {
        if (question != null) {
            questions.add(question);
        }
    }

    public void addError(String error) {
        if (error != null && !error.trim().isEmpty()) {
            errors.add(error.trim());
        }
    }

    public String getDefaultTagName() {
        return defaultTagName;
    }

    public void setDefaultTagName(String defaultTagName) {
        if (defaultTagName == null || defaultTagName.trim().isEmpty() || "全部".equals(defaultTagName.trim())) {
            this.defaultTagName = null;
        } else {
            this.defaultTagName = defaultTagName.trim();
        }
    }

    public String getDetectedFormat() {
        return detectedFormat;
    }

    public void setDetectedFormat(String detectedFormat) {
        this.detectedFormat = detectedFormat == null ? "" : detectedFormat;
    }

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
