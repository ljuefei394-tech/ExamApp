package com.example.examapp.ai;

import com.example.examapp.model.AiMessage;
import com.example.examapp.model.Question;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

public class AiPromptBuilder {
    private static final int MAX_HISTORY_MESSAGES = 8;

    private AiPromptBuilder() {
    }

    public static String systemPrompt() {
        return "你是学习和刷题讲解助手。若用户绑定了题目，必须基于题目、选项、标准答案和已有解析回答，不要擅自修改标准答案。"
                + "若没有绑定题目，就直接回答用户的学习问题。回答使用中文，尽量简洁、清楚，适合学生复习。";
    }

    public static String buildScorePrompt(Question question, String userAnswer) {
        return "请对下面客观题进行 AI 判分，并只返回 json 对象，不要返回 Markdown，不要加代码块。\n"
                + "json 字段必须包含：score(0-100整数)、is_correct(boolean)、analysis(中文解析)、suggestion(学习建议)。\n"
                + "判分必须以标准答案为准；如果用户答案与标准答案等价，is_correct 为 true，否则为 false。\n\n"
                + buildQuestionContext(question, userAnswer);
    }

    public static JSONArray buildAskMessages(Question question, List<AiMessage> history, String userQuestion) throws Exception {
        JSONArray messages = new JSONArray();
        messages.put(message("system", systemPrompt()));
        if (question != null) {
            messages.put(message("user", "下面是本次问答绑定的题目信息，请后续回答都围绕它：\n" + buildQuestionContext(question, null)));
        } else {
            messages.put(message("user", "本次问答没有绑定具体题目，可以直接回答用户的问题。"));
        }

        int start = history == null ? 0 : Math.max(0, history.size() - MAX_HISTORY_MESSAGES);
        if (history != null) {
            for (int i = start; i < history.size(); i++) {
                AiMessage item = history.get(i);
                if (item.getContent() == null || item.getContent().trim().isEmpty()) {
                    continue;
                }
                String role = AiMessage.ROLE_USER.equals(item.getRole()) ? "user" : "assistant";
                messages.put(message(role, item.getContent()));
            }
        }

        messages.put(message("user", userQuestion));
        return messages;
    }

    public static JSONArray buildScoreMessages(Question question, String userAnswer) throws Exception {
        JSONArray messages = new JSONArray();
        messages.put(message("system", systemPrompt()));
        messages.put(message("user", buildScorePrompt(question, userAnswer)));
        return messages;
    }

    public static String buildQuestionContext(Question question, String userAnswer) {
        StringBuilder builder = new StringBuilder();
        builder.append("题型：").append(question.getTypeString()).append("\n");
        builder.append("题目：").append(safe(question.getQuestionText())).append("\n");
        if (question.getOptions() != null && !question.getOptions().isEmpty()) {
            builder.append("选项：\n");
            for (String option : question.getOptions()) {
                builder.append("- ").append(safe(option)).append("\n");
            }
        }
        builder.append("标准答案：").append(safe(question.getAnswer())).append("\n");
        if (userAnswer != null) {
            builder.append("用户答案：").append(safe(userAnswer)).append("\n");
        }
        if (question.getExplanation() != null && !question.getExplanation().trim().isEmpty()) {
            builder.append("已有解析：").append(question.getExplanation().trim()).append("\n");
        }
        if (question.getKnowledgePoint() != null && !question.getKnowledgePoint().trim().isEmpty()) {
            builder.append("知识点：").append(question.getKnowledgePoint().trim()).append("\n");
        }
        return builder.toString();
    }

    private static JSONObject message(String role, String content) throws Exception {
        JSONObject object = new JSONObject();
        object.put("role", role);
        object.put("content", content == null ? "" : content);
        return object;
    }

    private static String safe(String value) {
        return value == null ? "" : value.trim();
    }
}
