package com.example.examapp.importer;

import com.example.examapp.model.Question;
import com.example.examapp.utils.AnswerOptionMatcher;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class QuestionImportParserTest {

    /** 验证单选优先匹配完整选项文字，大小写歧义的回退会被拒绝。 */
    @Test
    public void singleChoicePrefersExactCaseAndRejectsAmbiguousFallback() {
        String json = "{\"questionText\":\"case\",\"questionType\":0,\"options\":[\"String\",\"string\"],\"answer\":\"string\"}";
        assertEquals("string", QuestionImportParser.parseText(json).getQuestions().get(0).getAnswer());
        assertEquals(1, QuestionImportParser.parseText(json.replace("\"answer\":\"string\"", "\"answer\":\"STRING\"")).getErrors().size());
    }

    /** 验证含逗号且可产生多种解释的选项会在导入前被拒绝。 */
    @Test
    public void ambiguousCommaOptionsAreRejectedBeforeImport() {
        String json = "{\"questionText\":\"多选\",\"questionType\":1,\"options\":[\"甲\",\"乙\",\"甲,乙\"],\"answer\":\"AB\"}";
        ImportParseResult result = QuestionImportParser.parseText(json);
        assertTrue(result.getQuestions().isEmpty());
        assertTrue(result.getErrors().get(0).contains("歧义"));
    }

    /** 逐一验证内置模板能干净解析出五种题型。 */
    @Test
    public void builtInTemplatesParseCleanlyAcrossAllFiveQuestionTypes() {
        for (String template : Arrays.asList(
                ImportTemplates.JSON_TEMPLATE,
                ImportTemplates.CSV_TEMPLATE,
                ImportTemplates.TXT_TEMPLATE)) {
            ImportParseResult result = QuestionImportParser.parseText(template);
            assertTrue("Unexpected errors: " + result.getErrors(), result.getErrors().isEmpty());
            assertEquals(5, result.getQuestions().size());
            int[] counts = result.getTypeCounts();
            for (int type = 0; type <= 4; type++) {
                assertEquals("Expected 1 question of type " + type, 1, counts[type]);
            }
        }
    }

    /** 验证 JSON 支持标签分组、裸数组、字段别名和字母答案。 */
    @Test
    public void jsonSupportsTagBanksBareArrayAliasesAndLetterAnswers() {
        String tagBanksJson = "{\n"
                + "  \"tagBanks\": [\n"
                + "    {\"tagName\": \"甲标签\", \"questions\": [\n"
                + "      {\"question\": \"单选题干\", \"type\": \"单选\", \"options\": [\"第一项\", \"第二项\", \"第三项\", \"第四项\", \"第五项\"], \"answer\": \"E\"},\n"
                + "      {\"题干\": \"多选题干\", \"题型\": \"多选题\", \"选项\": \"甲|乙|丙|丁\", \"正确答案\": \"A, C\"}\n"
                + "    ]}\n"
                + "  ],\n"
                + "  \"questions\": [\n"
                + "    {\"questionText\": \"无标签填空______\", \"questionType\": 3, \"answer\": \"答案值\"}\n"
                + "  ]\n"
                + "}";
        ImportParseResult result = QuestionImportParser.parseJson(tagBanksJson, "fallback");
        assertTrue("Errors: " + result.getErrors(), result.getErrors().isEmpty());
        assertEquals(3, result.getQuestions().size());

        ImportedQuestion q1 = result.getQuestions().get(0);
        assertEquals(0, q1.getQuestionType());
        assertEquals(5, q1.getOptions().size());
        assertEquals("第五项", q1.getAnswer());
        assertEquals("甲标签", q1.getSourceTagName());

        ImportedQuestion q2 = result.getQuestions().get(1);
        assertEquals(1, q2.getQuestionType());
        assertEquals("甲,丙", q2.getAnswer());
        assertEquals("甲标签", q2.getSourceTagName());

        ImportedQuestion q3 = result.getQuestions().get(2);
        assertEquals(3, q3.getQuestionType());
        assertNull(q3.getSourceTagName());

        String bareArray = "[{\"questionText\":\"判断题干\",\"questionType\":2,\"answer\":\"√\"},"
                + "{\"questionText\":\"缺答案题干\",\"questionType\":0,\"options\":[\"A\",\"B\"]}]";
        ImportParseResult arrayResult = QuestionImportParser.parseJson(bareArray, "数组来源");
        assertEquals(1, arrayResult.getQuestions().size());
        assertEquals("正确", arrayResult.getQuestions().get(0).getAnswer());
        assertEquals("数组来源", arrayResult.getDefaultTagName());
        assertEquals(1, arrayResult.getErrors().size());
    }

    /** 验证 CSV 支持 UTF-8 BOM、GBK、引号逗号、换行字段及五个选项。 */
    @Test
    public void csvSupportsUtf8BomGbkQuotedCommasMultilineAndFiveOptions() throws Exception {
        String csv = "题型,题干,选项A,选项B,选项C,选项D,选项E,答案,解析,知识点,标签\n"
                + "多选题,\"包含,逗号和\n换行的题干\",\"A, 1\",\"B, 2\",C,D,E,\"A,E\",\"详细解析\",知识点1,测试标签\n"
                + "单选题,\"缺少选项测试\",,,,,A,解析,,测试标签\n";
        byte[] gbkBytes = csv.getBytes(Charset.forName("GB18030"));
        ImportParseResult gbkResult = QuestionImportParser.parseFile("测试导入.csv", gbkBytes);
        assertEquals(1, gbkResult.getQuestions().size());
        assertEquals(1, gbkResult.getErrors().size());
        ImportedQuestion q = gbkResult.getQuestions().get(0);
        assertEquals("包含,逗号和\n换行的题干", q.getQuestionText());
        assertEquals(5, q.getOptions().size());
        assertEquals("A, 1,E", q.getAnswer());
        assertEquals("测试标签", q.getSourceTagName());

        byte[] utf8 = csv.getBytes(StandardCharsets.UTF_8);
        byte[] bomUtf8 = new byte[utf8.length + 3];
        bomUtf8[0] = (byte) 0xEF;
        bomUtf8[1] = (byte) 0xBB;
        bomUtf8[2] = (byte) 0xBF;
        System.arraycopy(utf8, 0, bomUtf8, 3, utf8.length);
        ImportParseResult bomResult = QuestionImportParser.parseFile("bom.csv", bomUtf8);
        assertEquals(1, bomResult.getQuestions().size());
        assertEquals("A, 1,E", bomResult.getQuestions().get(0).getAnswer());
    }

    /** 验证普通文本可读取同行答案、多行问答及推断题型。 */
    @Test
    public void plainTextParsesInlineAnswersMultilineEssayAndInferredTypes() {
        String txt = "1. 下面哪个关键字用于定义 Java 类？（ B ）\n"
                + "A. struct\n"
                + "B. class\n"
                + "C. enum\n"
                + "D. record\n\n"
                + "2. 栈是一种先进先出的线性表。（×）\n\n"
                + "3. 冒泡排序的平均时间复杂度是______。\n"
                + "答案：O(n²)\n\n"
                + "4. [问答题] 请简述 TCP 三次握手过程。\n"
                + "答案：1. 客户端发送 SYN 包。\n"
                + "2. 服务端回复 SYN+ACK。\n"
                + "3. 客户端确认 ACK。\n"
                + "解析：确保双方收发能力正常。\n"
                + "知识点：计算机网络\n\n"
                + "5. 以下哪些属于面向对象的特性？\n"
                + "A. 封装  B. 继承  C. 多态  D. 汇编\n"
                + "答案：ABC";

        ImportParseResult result = QuestionImportParser.parseText(txt);
        assertTrue("Unexpected errors: " + result.getErrors(), result.getErrors().isEmpty());
        assertEquals(5, result.getQuestions().size());

        assertEquals(0, result.getQuestions().get(0).getQuestionType());
        assertEquals("class", result.getQuestions().get(0).getAnswer());

        assertEquals(2, result.getQuestions().get(1).getQuestionType());
        assertEquals("错误", result.getQuestions().get(1).getAnswer());

        assertEquals(3, result.getQuestions().get(2).getQuestionType());
        assertEquals("O(n²)", result.getQuestions().get(2).getAnswer());

        assertEquals(4, result.getQuestions().get(3).getQuestionType());
        assertTrue(result.getQuestions().get(3).getAnswer().contains("3. 客户端确认 ACK。"));
        assertEquals("确保双方收发能力正常。", result.getQuestions().get(3).getExplanation());
        assertEquals("计算机网络", result.getQuestions().get(3).getKnowledgePoint());

        assertEquals(1, result.getQuestions().get(4).getQuestionType());
        assertEquals("封装,继承,多态", result.getQuestions().get(4).getAnswer());
    }

    /** 验证从 DOCX 提取段落后能沿普通文本规则解析题目。 */
    @Test
    public void docxExtractorReadsParagraphsAndParsesQuestions() throws Exception {
        String documentXml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">"
                + "<w:body>"
                + "<w:p><w:r><w:t>1. DOCX 中的判断题表述正确吗？</w:t></w:r></w:p>"
                + "<w:p><w:r><w:t>答案：正确</w:t></w:r></w:p>"
                + "<w:p><w:r><w:t>2. DOCX 单选示例</w:t></w:r></w:p>"
                + "<w:p><w:r><w:t>A. 甲</w:t><w:br/><w:t>B. 乙</w:t></w:r></w:p>"
                + "<w:p><w:r><w:t>答案：A</w:t></w:r></w:p>"
                + "</w:body></w:document>";

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(baos)) {
            zip.putNextEntry(new ZipEntry("word/document.xml"));
            zip.write(documentXml.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }

        ImportParseResult result = QuestionImportParser.parseFile("高等数学.docx", baos.toByteArray());
        assertTrue("Errors: " + result.getErrors(), result.getErrors().isEmpty());
        assertEquals("DOCX", result.getDetectedFormat());
        assertEquals("高等数学", result.getDefaultTagName());
        assertEquals(2, result.getQuestions().size());
        assertEquals(2, result.getQuestions().get(0).getQuestionType());
        assertEquals("正确", result.getQuestions().get(0).getAnswer());
        assertEquals(0, result.getQuestions().get(1).getQuestionType());
        assertEquals("甲", result.getQuestions().get(1).getAnswer());
    }

    /** 验证单标签和全部题库的导出 JSON 均可重新导入。 */
    @Test
    public void exporterRoundTripsBothSingleTagAndAllTags() {
        Question q1 = new Question();
        q1.setId(1);
        q1.setQuestionType(1);
        q1.setQuestionText("导出多选题");
        q1.setOptions(Arrays.asList("选项A, 含逗号", "选项B", "选项C, 也含逗号", "选项D", "选项E"));
        q1.setAnswer("选项A, 含逗号,选项C, 也含逗号");
        q1.setExplanation("解析内容");
        q1.setKnowledgePoint("知识点A");

        String singleJson = QuestionBankExporter.exportSingleTag("Java", Collections.singletonList(q1));
        ImportParseResult singleParsed = QuestionImportParser.parseJson(singleJson, null);
        assertTrue("Errors: " + singleParsed.getErrors(), singleParsed.getErrors().isEmpty());
        assertEquals("Java", singleParsed.getDefaultTagName());
        assertEquals(1, singleParsed.getQuestions().size());
        assertEquals(q1.getOptions(), singleParsed.getQuestions().get(0).getOptions());
        assertEquals(q1.getAnswer(), singleParsed.getQuestions().get(0).getAnswer());

        Question q2 = new Question();
        q2.setId(2);
        q2.setQuestionType(3);
        q2.setQuestionText("无标签填空______");
        q2.setOptions(Collections.<String>emptyList());
        q2.setAnswer("42");

        Map<String, List<Question>> banks = new LinkedHashMap<>();
        banks.put("Java", Collections.singletonList(q1));
        String allJson = QuestionBankExporter.exportAllTags(banks, Collections.singletonList(q2));
        ImportParseResult allParsed = QuestionImportParser.parseFile("exam_bank_all.json",
                allJson.getBytes(StandardCharsets.UTF_8));
        assertNull(allParsed.getDefaultTagName());
        assertTrue("Errors: " + allParsed.getErrors(), allParsed.getErrors().isEmpty());
        assertEquals(2, allParsed.getQuestions().size());
        assertEquals("Java", allParsed.getQuestions().get(0).getSourceTagName());
        assertNull(allParsed.getQuestions().get(1).getSourceTagName());
    }

    /** 验证多选匹配兼容选项内逗号和超过四个选项的题目。 */
    @Test
    public void answerOptionMatcherHandlesCommasAndMoreThanFourOptions() {
        List<String> options = Arrays.asList("Alpha, 1", "Beta", "Gamma, 3", "Delta", "Epsilon");
        assertTrue(AnswerOptionMatcher.isMultiChoiceCorrect(
                "Gamma, 3,Alpha, 1,Epsilon",
                "Alpha, 1,Gamma, 3,Epsilon",
                options));
        assertFalse(AnswerOptionMatcher.isMultiChoiceCorrect(
                "Alpha, 1,Beta",
                "Alpha, 1,Gamma, 3",
                options));
    }
}
