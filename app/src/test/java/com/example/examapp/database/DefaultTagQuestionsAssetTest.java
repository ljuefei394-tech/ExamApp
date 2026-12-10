package com.example.examapp.database;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class DefaultTagQuestionsAssetTest {

    private static final List<String> EXPECTED_TAGS =
            Arrays.asList("Java", "Android", "算法", "数据结构", "习概选择题库");

    private static final Pattern SAMPLE_QUESTION_TEXT_PATTERN =
            Pattern.compile("put\\(\"question_text\",\\s*\"([^\"]+)\"\\)");

    /** 校验内置默认题库的分组、字段、题目数量和答案约束。 */
    @Test
    public void defaultTagQuestionsJsonMatchesSchemaAndConstraints() throws Exception {
        String defaultJson = readAppFile("src/main/assets/default_tag_questions.json");
        assertFalse("UTF-8 BOM should not be present", defaultJson.startsWith("\uFEFF"));

        JsonObject root = JsonParser.parseString(defaultJson).getAsJsonObject();
        JsonArray tagBanks = root.getAsJsonArray("tagBanks");
        assertNotNull("tagBanks must exist", tagBanks);
        assertEquals(EXPECTED_TAGS.size(), tagBanks.size());

        Set<String> existingTexts = loadExistingQuestionTexts();
        Set<String> seenNewTexts = new HashSet<>();
        Set<String> seenTags = new HashSet<>();

        for (JsonElement bankElement : tagBanks) {
            JsonObject bank = bankElement.getAsJsonObject();
            String tagName = bank.get("tagName").getAsString().trim();
            assertFalse("Tag name must not be empty", tagName.isEmpty());
            assertFalse("Tag name must not be 全部", "全部".equals(tagName));
            assertFalse("Tag name must not be numeric", tagName.matches("\\d+"));
            assertTrue("Unexpected tag: " + tagName, EXPECTED_TAGS.contains(tagName));
            assertTrue("Duplicate tag bank: " + tagName, seenTags.add(tagName));

            JsonArray questions = bank.getAsJsonArray("questions");
            assertNotNull("questions must exist for " + tagName, questions);
            assertEquals("Each tag bank must have 25 questions: " + tagName, 25, questions.size());

            Map<Integer, Integer> typeCounts = new HashMap<>();
            for (int t = 0; t <= 4; t++) {
                typeCounts.put(t, 0);
            }

            for (JsonElement qElement : questions) {
                JsonObject q = qElement.getAsJsonObject();
                String questionText = q.get("questionText").getAsString().trim();
                int questionType = q.get("questionType").getAsInt();
                JsonArray options = q.getAsJsonArray("options");
                String answer = q.get("answer").getAsString().trim();
                String explanation = q.get("explanation").getAsString().trim();
                String knowledgePoint = q.get("knowledgePoint").getAsString().trim();

                assertFalse("questionText must be non-empty", questionText.isEmpty());
                assertFalse("answer must be non-empty: " + questionText, answer.isEmpty());
                assertFalse("explanation must be non-empty: " + questionText, explanation.isEmpty());
                assertFalse("knowledgePoint must be non-empty: " + questionText, knowledgePoint.isEmpty());
                assertTrue("Unknown questionType: " + questionType, questionType >= 0 && questionType <= 4);

                assertTrue("Duplicate questionText inside default_tag_questions.json: " + questionText,
                        seenNewTexts.add(questionText));
                assertFalse("questionText duplicates existing question bank/sample: " + questionText,
                        existingTexts.contains(questionText));

                typeCounts.put(questionType, typeCounts.get(questionType) + 1);
                validateByType(tagName, questionText, questionType, options, answer);
            }

            for (int t = 0; t <= 4; t++) {
                assertEquals("Tag " + tagName + " type " + t + " count must be 5",
                        Integer.valueOf(5), typeCounts.get(t));
            }
        }

        assertEquals(new HashSet<>(EXPECTED_TAGS), seenTags);
        assertEquals(125, seenNewTexts.size());
    }

    /** 按单选、多选、判断、填空或问答分别校验选项和答案。 */
    private void validateByType(String tagName, String questionText, int type, JsonArray options, String answer) {
        assertNotNull("options array missing for " + questionText, options);
        if (type == 0 || type == 1) {
            assertEquals("Choice question must have exactly 4 options (" + tagName + "): " + questionText,
                    4, options.size());
            Set<String> optionSet = new HashSet<>();
            for (JsonElement optEl : options) {
                String opt = optEl.getAsString().trim();
                assertFalse("Option cannot be empty: " + questionText, opt.isEmpty());
                assertFalse("Option contains forbidden punctuation in " + questionText + ": " + opt,
                        opt.contains(",") || opt.contains("，") || opt.contains("[")
                                || opt.contains("]") || opt.contains("\""));
                assertTrue("Duplicate option in " + questionText + ": " + opt, optionSet.add(opt));
            }
            if (type == 0) {
                assertTrue("Single-choice answer must match one option verbatim in " + questionText,
                        optionSet.contains(answer));
            } else {
                String[] parts = answer.split(",");
                assertTrue("Multi-choice must have 2..4 answers in " + questionText,
                        parts.length >= 2 && parts.length <= 4);
                Set<String> answerParts = new HashSet<>();
                for (String part : parts) {
                    assertEquals("Multi-choice answer part has surrounding whitespace in " + questionText,
                            part.trim(), part);
                    assertTrue("Multi-choice answer part missing from options in " + questionText + ": " + part,
                            optionSet.contains(part));
                    assertTrue("Duplicate answer part in " + questionText + ": " + part,
                            answerParts.add(part));
                }
            }
        } else if (type == 2) {
            assertEquals("True/false must have 2 options in " + questionText, 2, options.size());
            assertEquals("正确", options.get(0).getAsString());
            assertEquals("错误", options.get(1).getAsString());
            assertTrue("True/false answer must be 正确 or 错误 in " + questionText,
                    "正确".equals(answer) || "错误".equals(answer));
        } else if (type == 3) {
            assertEquals("Fill-in-blank options must be empty in " + questionText, 0, options.size());
            assertFalse("Fill-in-blank answer must not contain comma in " + questionText,
                    answer.contains(",") || answer.contains("，"));
        } else {
            assertEquals("Essay options must be empty in " + questionText, 0, options.size());
        }
    }

    /** 收集其他内置题库中的题干，以检查默认题库内容是否冲突。 */
    private Set<String> loadExistingQuestionTexts() throws IOException {
        Set<String> existing = new HashSet<>();
        String xiJson = readAppFile("src/main/assets/xi_question_bank.json");
        JsonObject xiRoot = JsonParser.parseString(xiJson).getAsJsonObject();
        for (JsonElement el : xiRoot.getAsJsonArray("questions")) {
            existing.add(el.getAsJsonObject().get("questionText").getAsString().trim());
        }

        String dbHelperSource = readAppFile("src/main/java/com/example/examapp/database/DatabaseHelper.java");
        Matcher matcher = SAMPLE_QUESTION_TEXT_PATTERN.matcher(dbHelperSource);
        while (matcher.find()) {
            existing.add(matcher.group(1).trim());
        }
        return existing;
    }

    /** 以应用模块为根读取测试所需的源码或资源文件。 */
    private String readAppFile(String relativeToApp) throws IOException {
        File direct = new File(relativeToApp);
        File underApp = new File("app", relativeToApp);
        File target = direct.exists() ? direct : underApp;
        assertTrue("Expected file to exist: " + relativeToApp, target.exists());
        return new String(Files.readAllBytes(target.toPath()), StandardCharsets.UTF_8);
    }
}
