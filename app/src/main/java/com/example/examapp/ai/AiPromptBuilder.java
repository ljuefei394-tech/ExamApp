package com.example.examapp.ai;

import com.example.examapp.model.AiMessage;
import com.example.examapp.model.Question;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

public class AiPromptBuilder {
    private AiPromptBuilder() {
    }

    public static String systemPrompt() {
        return "你是学习和刷题讲解助手。若用户绑定了题目，必须基于题目、选项、标准答案和已有解析回答，不要擅自修改标准答案。"
                + "若没有绑定题目，就直接回答用户的学习问题。回答使用中文，尽量简洁、清楚，适合学生复习。";
    }

    private static String conversationPrompt() {
        return "你是学习和刷题讲解助手。结合当前提问和对话历史回答。"
                + "讲解引用的题目时，以题干、选项、标准答案和已有解析为依据，并按用户要求提供提示或解释。"
                + "回答使用中文，尽量简洁、清楚，适合学生复习。";
    }

    public static String buildScorePrompt(Question question, String userAnswer) {
        return "请对下面客观题进行 AI 判分，并只返回 json 对象，不要返回 Markdown，不要加代码块。\n"
                + "json 字段必须包含：score(0-100整数)、is_correct(boolean)、analysis(中文解析)、suggestion(学习建议)。\n"
                + "判分必须以标准答案为准；如果用户答案与标准答案等价，is_correct 为 true，否则为 false。\n\n"
                + buildQuestionContext(question, userAnswer);
    }

    public static JSONArray buildAskMessages(Question question, List<AiMessage> history,
                                            String userQuestion, int historyLimit) throws Exception {
        JSONArray messages = new JSONArray();
        messages.put(message("system", question == null ? conversationPrompt() : systemPrompt()));
        if (question != null) {
            messages.put(message("user", "下面是本次问答绑定的题目信息，请后续回答都围绕它：\n" + buildQuestionContext(question, null)));
        }

        if (history != null) {
            int start = Math.max(0, history.size() - historyLimit);
            for (int i = start; i < history.size(); i++) {
                AiMessage item = history.get(i);
                if (item.getContent() == null || item.getContent().trim().isEmpty()) {
                    continue;
                }
                String role = AiMessage.ROLE_USER.equals(item.getRole()) ? "user" : "assistant";
                messages.put(message(role, buildMessageContent(item)));
            }
        }

        messages.put(message("user", userQuestion));
        return messages;
    }

    public static String buildMessageContent(AiMessage message) {
        StringBuilder content = new StringBuilder();
        List<String> references = message.getQuestionReferences();
        for (int i = 0; i < references.size(); i++) {
            content.append("【引用题目 ").append(i + 1).append("】\n")
                    .append(references.get(i).trim()).append("\n\n");
        }
        return content.append(message.getContent()).toString();
    }

    public static JSONArray buildScoreMessages(Question question, String userAnswer) throws Exception {
        JSONArray messages = new JSONArray();
        messages.put(message("system", systemPrompt()));
        messages.put(message("user", buildScorePrompt(question, userAnswer)));
        return messages;
    }

    public static JSONArray buildImportParseMessages(String rawText) throws Exception {
        String importSystemPrompt = "你是题库结构化整理助手。请从用户提供的原始文本中提取所有有效题目，并只返回一个严格的 json 对象，不要输出 Markdown 代码块或任何额外解释。\n"
                + "返回格式必须是：{\"questions\":[{\"questionText\":\"题干\",\"questionType\":0,\"options\":[\"选项1\",\"选项2\"],\"answer\":\"答案\",\"explanation\":\"解析\",\"knowledgePoint\":\"知识点\"}]}\n"
                + "规则：\n"
                + "1) questionType 为整数：0=单选题，1=多选题，2=判断题，3=填空题，4=问答题。\n"
                + "2) 单选题/多选题的 options 数组中不要保留 A./B./1. 等选项序号前缀；单选题 answer 必须等于 options 中的某一项完整文本；多选题 answer 为多个正确选项完整文本用英文逗号 , 连接。\n"
                + "3) 判断题 options 固定为 [\"正确\",\"错误\"]，answer 固定为 \"正确\" 或 \"错误\"。\n"
                + "4) 填空题与问答题 options 固定为空数组 []，answer 为标准答案。\n"
                + "5) 缺少题干或没有明确答案的无意义杂文本请跳过，绝对不要凭空编造原文中没有的题目；若原文没有解析或知识点，对应字段填空字符串 \"\"。";

        JSONArray messages = new JSONArray();
        messages.put(message("system", importSystemPrompt));
        messages.put(message("user", "请将下面这段文本整理为标准题库 json：\n\n" + safe(rawText)));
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
