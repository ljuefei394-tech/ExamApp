package com.example.examapp.importer;

import com.example.examapp.model.Question;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 将本地题库导出为与本应用 JSON 导入格式完全兼容的 UTF-8 JSON 文本。
 */
public final class QuestionBankExporter {

    private static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .create();

    private QuestionBankExporter() {
    }

    public static String exportSingleTag(String tagName, List<Question> questions) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("tagName", tagName == null || tagName.trim().isEmpty() ? "导出题库" : tagName.trim());
        root.put("questions", serializeQuestions(questions));
        return GSON.toJson(root);
    }

    public static String exportAllTags(Map<String, List<Question>> tagBanks, List<Question> untaggedQuestions) {
        Map<String, Object> root = new LinkedHashMap<>();
        List<Map<String, Object>> bankList = new ArrayList<>();
        if (tagBanks != null) {
            for (Map.Entry<String, List<Question>> entry : tagBanks.entrySet()) {
                if (entry.getKey() == null || entry.getKey().trim().isEmpty() || "全部".equals(entry.getKey().trim())) {
                    continue;
                }
                List<Question> items = entry.getValue();
                if (items == null || items.isEmpty()) {
                    continue;
                }
                Map<String, Object> bank = new LinkedHashMap<>();
                bank.put("tagName", entry.getKey().trim());
                bank.put("questions", serializeQuestions(items));
                bankList.add(bank);
            }
        }
        root.put("tagBanks", bankList);
        if (untaggedQuestions != null && !untaggedQuestions.isEmpty()) {
            root.put("questions", serializeQuestions(untaggedQuestions));
        }
        return GSON.toJson(root);
    }

    private static List<Map<String, Object>> serializeQuestions(List<Question> questions) {
        List<Map<String, Object>> list = new ArrayList<>();
        if (questions == null) {
            return list;
        }
        for (Question q : questions) {
            if (q == null) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("questionText", safe(q.getQuestionText()));
            item.put("questionType", q.getQuestionType());
            item.put("options", q.getOptions() == null ? new ArrayList<String>() : new ArrayList<>(q.getOptions()));
            item.put("answer", safe(q.getAnswer()));
            item.put("explanation", safe(q.getExplanation()));
            item.put("knowledgePoint", safe(q.getKnowledgePoint()));
            list.add(item);
        }
        return list;
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
