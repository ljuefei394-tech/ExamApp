package com.example.examapp.importer;

import com.example.examapp.utils.AnswerOptionMatcher;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 题目导入统一解析引擎：支持 JSON、CSV/TSV、TXT/粘贴文本及 DOCX。
 * 不依赖 Android Framework 或 org.json，便于直接在 JVM 单元测试。
 */
public final class QuestionImportParser {

    private static final Pattern QUESTION_NUMBER_PREFIX = Pattern.compile(
            "^\\s*(?:第\\s*(\\d+)\\s*题\\s*[:：.、．]?\\s*|(\\d+)\\s*[.、．]\\s*|\\((\\d+)\\)\\s*|（(\\d+)）\\s*)");

    private static final Pattern EXPLICIT_TYPE_PREFIX = Pattern.compile(
            "^\\s*[【\\[]\\s*(单选题?|多选题?|判断题?|填空题?|问答题?|简答题?)\\s*[】\\]]\\s*");

    private static final Pattern INLINE_OPTION_MARKER = Pattern.compile(
            "(?:^|\\s)(?:[（(]([A-Ha-h])[）)]|([A-Ha-h])[.、．)）])\\s*");

    private static final Pattern LABELED_FIELD = Pattern.compile(
            "^\\s*(题型|题目类型|类型|正确答案|参考答案|标准答案|答案|答案解析|解析|知识点|标签|分类)\\s*[:：]\\s*(.*)$");

    private static final Pattern TRAILING_INLINE_ANSWER = Pattern.compile(
            "[（(]\\s*([A-Ha-h,\\s、，]{1,12}|正确|错误|对|错|√|×|✓|✗|True|False|T|F)\\s*[）)]\\s*$");

    /** 限制实例化，文件、文本和 JSON 解析统一使用静态入口。 */
    private QuestionImportParser() {
    }

    /** 优先严格解码 UTF-8 并去除 BOM，解码失败时兼容常见的中文文本编码。 */
    public static String decodeText(byte[] rawBytes) {
        if (rawBytes == null || rawBytes.length == 0) {
            return "";
        }
        int offset = 0;
        if (rawBytes.length >= 3
                && (rawBytes[0] & 0xFF) == 0xEF
                && (rawBytes[1] & 0xFF) == 0xBB
                && (rawBytes[2] & 0xFF) == 0xBF) {
            offset = 3;
        }
        int length = rawBytes.length - offset;
        if (length <= 0) {
            return "";
        }

        CharsetDecoder utf8Decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        try {
            CharBuffer decoded = utf8Decoder.decode(ByteBuffer.wrap(rawBytes, offset, length));
            return stripBomChar(decoded.toString());
        } catch (CharacterCodingException e) {
            for (String charsetName : Arrays.asList("GB18030", "GBK")) {
                try {
                    return stripBomChar(new String(rawBytes, offset, length, Charset.forName(charsetName)));
                } catch (Exception ignored) {
                }
            }
            return stripBomChar(new String(rawBytes, offset, length, StandardCharsets.UTF_8));
        }
    }

    /** 文件入口负责解码和分派；DOCX 提取正文后复用 TXT 规则，文件名可提供默认标签。 */
    public static ImportParseResult parseFile(String fileName, byte[] rawBytes) {
        String fallbackTag = deriveTagNameFromFileName(fileName);
        if (rawBytes == null || rawBytes.length == 0) {
            ImportParseResult empty = new ImportParseResult();
            empty.setDefaultTagName(fallbackTag);
            empty.addError("文件内容为空");
            return empty;
        }

        String lowerName = fileName == null ? "" : fileName.trim().toLowerCase(Locale.ROOT);
        if (lowerName.endsWith(".docx") || isZipMagic(rawBytes)) {
            ImportParseResult result = new ImportParseResult();
            result.setDetectedFormat("DOCX");
            result.setDefaultTagName(fallbackTag);
            try {
                String extracted = DocxTextExtractor.extractText(rawBytes);
                if (extracted.trim().isEmpty()) {
                    result.addError("DOCX 文件未包含可识别的文本内容");
                    return result;
                }
                ImportParseResult parsed = parsePlainText(extracted, fallbackTag);
                parsed.setDetectedFormat("DOCX");
                if (parsed.getDefaultTagName() == null) {
                    parsed.setDefaultTagName(fallbackTag);
                }
                return parsed;
            } catch (Exception e) {
                result.addError("读取 DOCX 失败：" + e.getMessage());
                return result;
            }
        }

        String text = decodeText(rawBytes);
        if (lowerName.endsWith(".json")) {
            return parseJson(text, fallbackTag);
        }
        if (lowerName.endsWith(".csv") || lowerName.endsWith(".tsv")) {
            return parseCsv(text, fallbackTag);
        }
        return parseText(text, fallbackTag);
    }

    /** 解析粘贴或无文件名的文本，使用默认格式识别。 */
    public static ImportParseResult parseText(String rawText) {
        return parseText(rawText, null);
    }

    /** 识别文本内容为 JSON、分隔列文本或普通文本，并透传默认标签。 */
    public static ImportParseResult parseText(String rawText, String fallbackTagName) {
        String text = stripBomChar(rawText == null ? "" : rawText).trim();
        if (text.isEmpty()) {
            ImportParseResult empty = new ImportParseResult();
            empty.setDefaultTagName(fallbackTagName);
            empty.addError("输入内容为空");
            return empty;
        }
        if (text.startsWith("{") || text.startsWith("[")) {
            return parseJson(text, fallbackTagName);
        }
        if (looksLikeCsv(text)) {
            return parseCsv(text, fallbackTagName);
        }
        return parsePlainText(text, fallbackTagName);
    }

    /** 读取题目数组、单题对象和按标签分组的题库，并将各条目送到同一套校验。 */
    public static ImportParseResult parseJson(String jsonText, String fallbackTagName) {
        ImportParseResult result = new ImportParseResult();
        result.setDetectedFormat("JSON");
        result.setDefaultTagName(fallbackTagName);

        String trimmed = stripBomChar(jsonText == null ? "" : jsonText).trim();
        if (trimmed.isEmpty()) {
            result.addError("JSON 内容为空");
            return result;
        }

        // 先解析整体 JSON，并识别根节点是题目数组还是对象。
        JsonElement root;
        try {
            root = JsonParser.parseString(trimmed);
        } catch (Exception e) {
            result.addError("JSON 格式解析失败：" + e.getMessage());
            return result;
        }

        if (root.isJsonArray()) {
            parseJsonQuestionArray(root.getAsJsonArray(), null, result, "数组");
            return result;
        }

        if (!root.isJsonObject()) {
            result.addError("JSON 根节点必须是对象或题目数组");
            return result;
        }

        JsonObject rootObj = root.getAsJsonObject();
        String topTag = sanitizeTagName(optString(rootObj, "tagName", "tag_name", "tag", "标签"));
        if (topTag != null) {
            result.setDefaultTagName(topTag);
        }

        // 整库导出文件按标签分组，各组题目分别继承自己的标签。
        boolean handledAnyArray = false;
        if (rootObj.has("tagBanks") && rootObj.get("tagBanks").isJsonArray()) {
            result.setDefaultTagName(topTag);
            handledAnyArray = true;
            JsonArray banks = rootObj.getAsJsonArray("tagBanks");
            for (int b = 0; b < banks.size(); b++) {
                JsonElement bankEl = banks.get(b);
                if (!bankEl.isJsonObject()) {
                    result.addError("tagBanks 第 " + (b + 1) + " 项格式无效");
                    continue;
                }
                JsonObject bank = bankEl.getAsJsonObject();
                String bankTag = sanitizeTagName(optString(bank, "tagName", "tag_name", "tag", "标签"));
                JsonArray questions = bank.has("questions") && bank.get("questions").isJsonArray()
                        ? bank.getAsJsonArray("questions")
                        : null;
                if (questions == null) {
                    result.addError("标签「" + (bankTag == null ? "#" + (b + 1) : bankTag) + "」缺少 questions 数组");
                    continue;
                }
                parseJsonQuestionArray(questions, bankTag, result,
                        bankTag == null ? "tagBanks[" + b + "]" : bankTag);
            }
        }

        // 顶层数组可以与分组并存；两种数组都没有时，再尝试按单题对象读取。
        JsonArray questionsArray = optArray(rootObj, "questions", "items", "list", "题目");
        if (questionsArray != null) {
            handledAnyArray = true;
            parseJsonQuestionArray(questionsArray, topTag, result,
                    topTag != null ? topTag : "questions");
        }

        if (!handledAnyArray) {
            if (hasAnyKey(rootObj, "questionText", "question_text", "question", "stem", "题干", "题目")) {
                parseSingleJsonQuestion(rootObj, topTag, result, "第 1 题");
            } else {
                result.addError("未在 JSON 中找到 questions 或 tagBanks 数组");
            }
        }
        return result;
    }

    /** 逐条解析数组里的题目，继承标签并保留条目位置用于报错。 */
    private static void parseJsonQuestionArray(JsonArray array, String inheritedTag,
                                               ImportParseResult result, String scopeLabel) {
        for (int i = 0; i < array.size(); i++) {
            String label = scopeLabel + " 第 " + (i + 1) + " 题";
            JsonElement element = array.get(i);
            if (!element.isJsonObject()) {
                result.addError(label + "：不是有效的 JSON 对象");
                continue;
            }
            parseSingleJsonQuestion(element.getAsJsonObject(), inheritedTag, result, label);
        }
    }

    /** 从单个 JSON 题目兼容字段别名，提取原始字段并进行统一校验。 */
    private static void parseSingleJsonQuestion(JsonObject obj, String inheritedTag,
                                                ImportParseResult result, String label) {
        String stem = optString(obj, "questionText", "question_text", "question", "stem", "title", "content", "题干", "题目");
        int type = -1;
        if (hasAnyKey(obj, "questionType", "question_type", "type", "题型")) {
            type = parseQuestionTypeElement(optElement(obj, "questionType", "question_type", "type", "题型"));
            if (type == -2) {
                result.addError(label + "：无法识别的题型值");
                return;
            }
        }

        List<String> options = extractJsonOptions(obj);
        String answer = extractJsonAnswer(obj);
        String explanation = optString(obj, "explanation", "analysis", "解析", "答案解析");
        String knowledgePoint = optString(obj, "knowledgePoint", "knowledge_point", "knowledge", "知识点");
        String itemTag = sanitizeTagName(optString(obj, "tagName", "tag_name", "tag", "标签", "分类"));
        if (itemTag == null) {
            itemTag = inheritedTag;
        }

        normalizeAndAdd(stem, type, options, answer, explanation, knowledgePoint, itemTag, result, label);
    }

    /**
     * 先识别分隔符和表头，再将每条有效记录的列映射为题目字段。
     * 逐题调用统一校验规则，并用行号标记无法解析的记录。
     */
    public static ImportParseResult parseCsv(String csvText, String fallbackTagName) {
        ImportParseResult result = new ImportParseResult();
        result.setDetectedFormat("CSV");
        result.setDefaultTagName(fallbackTagName);

        String text = stripBomChar(csvText == null ? "" : csvText);
        if (text.trim().isEmpty()) {
            result.addError("CSV 内容为空");
            return result;
        }

        // 先识别分隔符和表头，把不同列名映射到题干、答案等字段。
        char delimiter = detectCsvDelimiter(text);
        List<List<String>> rows = parseDelimitedRows(text, delimiter);
        int headerRowIdx = -1;
        for (int i = 0; i < rows.size(); i++) {
            if (!isRowEmpty(rows.get(i))) {
                headerRowIdx = i;
                break;
            }
        }
        if (headerRowIdx == -1) {
            result.addError("CSV 文件中没有有效表头");
            return result;
        }

        List<String> header = rows.get(headerRowIdx);
        Map<String, Integer> colMap = mapCsvHeader(header);
        if (!colMap.containsKey("STEM") || !colMap.containsKey("ANSWER")) {
            result.addError("CSV 缺少必需的表头列（需至少包含「题干」与「答案」列）");
            return result;
        }

        // 逐行提取题干和题型。某行无法识别时记录行号，其余行继续解析。
        Set<String> observedTags = new LinkedHashSet<>();
        for (int r = headerRowIdx + 1; r < rows.size(); r++) {
            List<String> row = rows.get(r);
            if (isRowEmpty(row)) {
                continue;
            }
            String rowLabel = "第 " + (r + 1) + " 行";
            String stem = cellAt(row, colMap.get("STEM"));
            String answer = cellAt(row, colMap.get("ANSWER"));
            String typeRaw = cellAt(row, colMap.get("TYPE"));
            int type = -1;
            if (!typeRaw.isEmpty()) {
                type = parseTypeString(typeRaw);
                if (type == -2) {
                    result.addError(rowLabel + "：无法识别的题型「" + typeRaw + "」");
                    continue;
                }
            }

            // 兼容单列选项列表和 A 到 H 分列，收集后交给统一校验。
            List<String> options = new ArrayList<>();
            String listCell = cellAt(row, colMap.get("OPTIONS_LIST"));
            if (!listCell.isEmpty()) {
                options.addAll(splitStringOptions(listCell));
            }
            for (char letter = 'A'; letter <= 'H'; letter++) {
                String opt = cellAt(row, colMap.get("OPTION_" + letter));
                if (!opt.isEmpty()) {
                    options.add(opt);
                }
            }

            String explanation = cellAt(row, colMap.get("EXPLANATION"));
            String knowledge = cellAt(row, colMap.get("KNOWLEDGE"));
            String tagName = sanitizeTagName(cellAt(row, colMap.get("TAG")));
            if (tagName != null) {
                observedTags.add(tagName);
            }

            normalizeAndAdd(stem, type, options, answer, explanation, knowledge, tagName, result, rowLabel);
        }

        if (result.getDefaultTagName() == null && observedTags.size() == 1) {
            result.setDefaultTagName(observedTags.iterator().next());
        }
        return result;
    }

    /** 将普通文本分成题块、提取字段并逐题收集有效题和错误。 */
    public static ImportParseResult parsePlainText(String text, String fallbackTagName) {
        ImportParseResult result = new ImportParseResult();
        result.setDetectedFormat("TXT");
        result.setDefaultTagName(fallbackTagName);

        String normalized = stripBomChar(text == null ? "" : text)
                .replace("\r\n", "\n")
                .replace('\r', '\n');
        if (normalized.trim().isEmpty()) {
            result.addError("文本内容为空");
            return result;
        }

        List<List<String>> blocks = splitTextBlocks(normalized);
        Set<String> observedTags = new LinkedHashSet<>();
        for (int i = 0; i < blocks.size(); i++) {
            String label = "第 " + (i + 1) + " 题";
            ParsedTextBlock block = parseTextBlock(blocks.get(i));
            if (block.stem.isEmpty()) {
                result.addError(label + "：题干为空");
                continue;
            }
            if (block.typeError != null) {
                result.addError(label + "：" + block.typeError);
                continue;
            }
            if (block.tagName != null) {
                observedTags.add(block.tagName);
            }
            normalizeAndAdd(block.stem, block.type, block.options, block.answer,
                    block.explanation, block.knowledgePoint, block.tagName, result, label);
        }

        if (result.getDefaultTagName() == null && observedTags.size() == 1) {
            result.setDefaultTagName(observedTags.iterator().next());
        }
        return result;
    }

    private enum TextSection {
        STEM, OPTIONS, ANSWER, EXPLANATION, KNOWLEDGE, TAG
    }

    private static class ParsedTextBlock {
        String stem = "";
        int type = -1;
        String typeError;
        final List<String> options = new ArrayList<>();
        String answer = "";
        String explanation = "";
        String knowledgePoint = "";
        String tagName;
    }

    /** 先按题号、字段和分隔线定位候选题块，再由 parseTextBlock 识别各字段。 */
    private static List<List<String>> splitTextBlocks(String normalizedText) {
        String[] lines = normalizedText.split("\n", -1);
        List<List<String>> blocks = new ArrayList<>();
        List<String> current = new ArrayList<>();

        boolean hasNonMetadataContent = false;
        boolean hasOptionsOrAnswer = false;
        boolean inAnswerSection = false;
        int currentExplicitType = -1;
        int lastQuestionNumber = -1;
        boolean sawBlankLine = false;

        for (String rawLine : lines) {
            String trimmed = rawLine.trim();
            if (trimmed.isEmpty()) {
                sawBlankLine = true;
                continue;
            }

            if (isSeparatorLine(trimmed)) {
                if (!current.isEmpty()) {
                    blocks.add(current);
                    current = new ArrayList<>();
                    hasNonMetadataContent = false;
                    hasOptionsOrAnswer = false;
                    inAnswerSection = false;
                    currentExplicitType = -1;
                }
                sawBlankLine = false;
                continue;
            }

            boolean startsStrongType = EXPLICIT_TYPE_PREFIX.matcher(trimmed).find();
            HeaderMatch headerMatch = matchQuestionHeader(trimmed);
            boolean isLabeled = LABELED_FIELD.matcher(trimmed).find();
            boolean isOption = !isLabeled && !extractOptionsFromLine(trimmed).isEmpty();

            boolean shouldStartNewBlock = false;
            if (!current.isEmpty() && hasNonMetadataContent && hasOptionsOrAnswer) {
                if (sawBlankLine && !isLabeled && !isOption) {
                    shouldStartNewBlock = true;
                } else if (headerMatch.matched && !isOption) {
                    boolean strongOrSequential = headerMatch.strongTypeOrChineseHeader
                            || startsStrongType
                            || lastQuestionNumber == -1
                            || headerMatch.number == lastQuestionNumber + 1;
                    // 若当前正处于问答题多行答案中，避免把答案里的 "1. ..." 误拆为新题
                    if (!(inAnswerSection && currentExplicitType == 4 && !strongOrSequential)
                            && (strongOrSequential || !inAnswerSection)) {
                        shouldStartNewBlock = true;
                    }
                } else if (startsStrongType && !isOption) {
                    shouldStartNewBlock = true;
                }
            }

            if (shouldStartNewBlock) {
                blocks.add(current);
                current = new ArrayList<>();
                hasNonMetadataContent = false;
                hasOptionsOrAnswer = false;
                inAnswerSection = false;
                currentExplicitType = -1;
            }

            current.add(rawLine);
            sawBlankLine = false;

            if (current.size() == 1) {
                if (headerMatch.matched && headerMatch.number > 0) {
                    lastQuestionNumber = headerMatch.number;
                }
                String afterNumber = trimmed;
                Matcher numCheck = QUESTION_NUMBER_PREFIX.matcher(trimmed);
                if (numCheck.find()) {
                    afterNumber = trimmed.substring(numCheck.end()).trim();
                }
                Matcher tm = EXPLICIT_TYPE_PREFIX.matcher(afterNumber);
                if (tm.find()) {
                    currentExplicitType = parseTypeString(tm.group(1));
                }
            }

            Matcher labeledMatcher = LABELED_FIELD.matcher(trimmed);
            if (labeledMatcher.find()) {
                String key = labeledMatcher.group(1);
                if ("题型".equals(key) || "题目类型".equals(key) || "类型".equals(key)) {
                    currentExplicitType = parseTypeString(labeledMatcher.group(2));
                    inAnswerSection = false;
                } else if (key.contains("答案")) {
                    hasOptionsOrAnswer = true;
                    inAnswerSection = true;
                } else {
                    inAnswerSection = false;
                }
            } else if (isOption) {
                hasOptionsOrAnswer = true;
                inAnswerSection = false;
            } else {
                hasNonMetadataContent = true;
                if (TRAILING_INLINE_ANSWER.matcher(trimmed).find()) {
                    hasOptionsOrAnswer = true;
                }
            }
        }

        if (!current.isEmpty()) {
            blocks.add(current);
        }
        return blocks;
    }

    /**
     * 按当前文本区域区分题干、选项、答案、解析、知识点和标签。
     * 遇到字段头或行内答案时切换解析状态，最终交给统一校验。
     */
    private static ParsedTextBlock parseTextBlock(List<String> lines) {
        ParsedTextBlock block = new ParsedTextBlock();
        StringBuilder stemBuilder = new StringBuilder();
        StringBuilder answerBuilder = new StringBuilder();
        StringBuilder explanationBuilder = new StringBuilder();
        TextSection section = TextSection.STEM;

        for (int i = 0; i < lines.size(); i++) {
            String trimmed = lines.get(i).trim();
            if (trimmed.isEmpty()) {
                continue;
            }

            if (i == 0) {
                for (int pass = 0; pass < 2; pass++) {
                    Matcher numMatcher = QUESTION_NUMBER_PREFIX.matcher(trimmed);
                    if (numMatcher.find()) {
                        trimmed = trimmed.substring(numMatcher.end()).trim();
                    }
                    Matcher typeMatcher = EXPLICIT_TYPE_PREFIX.matcher(trimmed);
                    if (typeMatcher.find()) {
                        int parsedType = parseTypeString(typeMatcher.group(1));
                        if (parsedType >= 0) {
                            block.type = parsedType;
                        }
                        trimmed = trimmed.substring(typeMatcher.end()).trim();
                    }
                }
            }

            Matcher labeled = LABELED_FIELD.matcher(trimmed);
            if (labeled.find()) {
                String label = labeled.group(1);
                String value = labeled.group(2).trim();
                if ("题型".equals(label) || "题目类型".equals(label) || "类型".equals(label)) {
                    int parsedType = parseTypeString(value);
                    if (parsedType == -2) {
                        block.typeError = "无法识别的题型「" + value + "」";
                    } else {
                        block.type = parsedType;
                    }
                    section = TextSection.STEM;
                } else if (label.contains("答案")) {
                    if (!value.isEmpty()) {
                        if (answerBuilder.length() > 0) {
                            answerBuilder.append('\n');
                        }
                        answerBuilder.append(value);
                    }
                    section = TextSection.ANSWER;
                } else if (label.contains("解析")) {
                    if (!value.isEmpty()) {
                        if (explanationBuilder.length() > 0) {
                            explanationBuilder.append('\n');
                        }
                        explanationBuilder.append(value);
                    }
                    section = TextSection.EXPLANATION;
                } else if ("知识点".equals(label)) {
                    block.knowledgePoint = value;
                    section = TextSection.KNOWLEDGE;
                } else if ("标签".equals(label) || "分类".equals(label)) {
                    block.tagName = sanitizeTagName(value);
                    section = TextSection.TAG;
                }
                continue;
            }

            List<String> lineOptions = (section == TextSection.STEM || section == TextSection.OPTIONS)
                    ? extractOptionsFromLine(trimmed)
                    : Collections.<String>emptyList();
            if (!lineOptions.isEmpty()) {
                block.options.addAll(lineOptions);
                section = TextSection.OPTIONS;
                continue;
            }

            switch (section) {
                case ANSWER:
                    if (answerBuilder.length() > 0) {
                        answerBuilder.append('\n');
                    }
                    answerBuilder.append(trimmed);
                    break;
                case EXPLANATION:
                    if (explanationBuilder.length() > 0) {
                        explanationBuilder.append('\n');
                    }
                    explanationBuilder.append(trimmed);
                    break;
                case KNOWLEDGE:
                    if (block.knowledgePoint.isEmpty()) {
                        block.knowledgePoint = trimmed;
                    } else {
                        block.knowledgePoint += " " + trimmed;
                    }
                    break;
                case OPTIONS:
                    if (!block.options.isEmpty()) {
                        int lastIdx = block.options.size() - 1;
                        block.options.set(lastIdx, block.options.get(lastIdx) + " " + trimmed);
                    }
                    break;
                default:
                    if (stemBuilder.length() > 0) {
                        stemBuilder.append('\n');
                    }
                    stemBuilder.append(trimmed);
                    break;
            }
        }

        String stem = stemBuilder.toString().trim();
        String answer = answerBuilder.toString().trim();
        if (answer.isEmpty() && !stem.isEmpty()) {
            Matcher inlineAnswer = TRAILING_INLINE_ANSWER.matcher(stem);
            if (inlineAnswer.find()) {
                String candidate = inlineAnswer.group(1).trim();
                if (!candidate.isEmpty()) {
                    answer = candidate;
                    stem = stem.substring(0, inlineAnswer.start()).trim() + "（）";
                }
            }
        }

        block.stem = stem;
        block.answer = answer;
        block.explanation = explanationBuilder.toString().trim();
        return block;
    }

    /** 从带编号的同一行提取选项文字。 */
    private static List<String> extractOptionsFromLine(String line) {
        if (line == null || line.trim().isEmpty()) {
            return Collections.emptyList();
        }
        Matcher matcher = INLINE_OPTION_MARKER.matcher(line);
        List<int[]> matches = new ArrayList<>();
        List<Character> letters = new ArrayList<>();
        while (matcher.find()) {
            String letterStr = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
            if (letterStr == null || letterStr.isEmpty()) {
                continue;
            }
            char ch = Character.toUpperCase(letterStr.charAt(0));
            if (matches.isEmpty() && matcher.start() != 0) {
                return Collections.emptyList();
            }
            matches.add(new int[]{matcher.start(), matcher.end()});
            letters.add(ch);
        }

        if (matches.isEmpty()) {
            return Collections.emptyList();
        }

        if (matches.size() == 1) {
            String optionText = line.substring(matches.get(0)[1]).trim();
            return optionText.isEmpty() ? Collections.<String>emptyList() : Collections.singletonList(optionText);
        }

        // 若一行出现多个选项（如 A. 甲 B. 乙），校验字母大致呈递增或至少从相邻选项开始，避免误拆正文中恰好出现的字母缩略语
        if (letters.get(0) > 'E') {
            String singleOption = line.substring(matches.get(0)[1]).trim();
            return singleOption.isEmpty() ? Collections.<String>emptyList() : Collections.singletonList(singleOption);
        }

        List<String> extracted = new ArrayList<>();
        for (int i = 0; i < matches.size(); i++) {
            int start = matches.get(i)[1];
            int end = (i + 1 < matches.size()) ? matches.get(i + 1)[0] : line.length();
            String value = line.substring(start, end).trim();
            if (!value.isEmpty()) {
                extracted.add(value);
            }
        }
        return extracted;
    }

    /**
     * 各导入格式共用的落库前校验。没有明确题型时尝试推断，歧义和非法答案记入该条目的错误。
     * 单选和多选可接收选项字母，输出保留选项文字。判断题统一为「正确」或「错误」。
     */
    private static void normalizeAndAdd(String rawStem, int rawType, List<String> rawOptions,
                                        String rawAnswer, String rawExplanation,
                                        String rawKnowledgePoint, String rawTagName,
                                        ImportParseResult result, String label) {
        String stem = rawStem == null ? "" : rawStem.trim();
        String answer = rawAnswer == null ? "" : rawAnswer.trim();
        if (stem.isEmpty()) {
            result.addError(label + "：题干不能为空");
            return;
        }
        if (answer.isEmpty()) {
            result.addError(label + "（" + abbreviate(stem) + "）：缺少答案");
            return;
        }

        // 清理选项，缺少显式题型时再从题干、选项和答案推断。
        List<String> options = cleanOptions(rawOptions);
        int resolvedType = rawType;
        if (resolvedType == -1) {
            resolvedType = inferQuestionType(stem, options, answer);
            if (resolvedType == 0 && (answer.contains(",") || answer.contains("，"))
                    && hasOverlappingOptions(options)) {
                result.addError(label + "：答案可解释为单项或多项，请明确题型并检查选项文字");
                return;
            }
        }
        if (resolvedType < 0 || resolvedType > 4) {
            result.addError(label + "（" + abbreviate(stem) + "）：不支持的题型编号 " + resolvedType);
            return;
        }

        ImportedQuestion item = new ImportedQuestion();
        item.setQuestionText(stem);
        item.setQuestionType(resolvedType);
        item.setExplanation(rawExplanation == null ? "" : rawExplanation.trim());
        item.setKnowledgePoint(rawKnowledgePoint == null ? "" : rawKnowledgePoint.trim());
        item.setSourceTagName(rawTagName);

        // 按题型校验和转换答案，例如把选项字母还原成实际选项文字。
        switch (resolvedType) {
            case 0: {
                if (options.size() < 2) {
                    result.addError(label + "（" + abbreviate(stem) + "）：单选题至少需要 2 个选项");
                    return;
                }
                String resolved = resolveSingleChoiceAnswer(answer, options);
                if (resolved == null) {
                    result.addError(label + "（" + abbreviate(stem) + "）：单选题答案「" + answer + "」无法匹配选项");
                    return;
                }
                item.setOptions(options);
                item.setAnswer(resolved);
                break;
            }
            case 1: {
                if (options.size() < 2) {
                    result.addError(label + "（" + abbreviate(stem) + "）：多选题至少需要 2 个选项");
                    return;
                }
                if (hasOverlappingOptions(options)) {
                    result.addError(label + "（" + abbreviate(stem) + "）：多选项文字重复或存在逗号分隔歧义，请调整选项后重新导入");
                    return;
                }
                String resolved = resolveMultiChoiceAnswer(answer, options);
                if (resolved == null) {
                    result.addError(label + "（" + abbreviate(stem) + "）：多选题答案「" + answer + "」无法匹配选项");
                    return;
                }
                item.setOptions(options);
                item.setAnswer(resolved);
                break;
            }
            case 2: {
                String tf = normalizeTrueFalseAnswer(answer);
                if (tf == null) {
                    result.addError(label + "（" + abbreviate(stem) + "）：判断题答案无效「" + answer + "」");
                    return;
                }
                item.setOptions(Arrays.asList("正确", "错误"));
                item.setAnswer(tf);
                break;
            }
            case 3:
            case 4:
                item.setOptions(Collections.<String>emptyList());
                item.setAnswer(answer);
                break;
            default:
                break;
        }

        // 校验通过才进入预览列表，前面的失败分支已记录对应原因。
        result.addQuestion(item);
    }

    /** 在缺少显式题型时，根据选项、答案和题干提示推断题型。 */
    private static int inferQuestionType(String stem, List<String> options, String answer) {
        if ((options.isEmpty() || isTrueFalseOptions(options))
                && normalizeTrueFalseAnswer(answer) != null) {
            return 2;
        }
        if (options.size() >= 2) {
            List<Integer> letterIndices = parseOptionLetters(answer, options.size());
            if (letterIndices != null) {
                return letterIndices.size() > 1 ? 1 : 0;
            }
            List<String> matched = AnswerOptionMatcher.matchStrictOptions(answer, options);
            if (matched != null && matched.size() > 1) {
                return 1;
            }
            return 0;
        }
        if ((stem.contains("___") || stem.contains("____") || stem.contains("（）") || stem.contains("()"))
                && answer.length() <= 40 && !answer.contains("\n")) {
            return 3;
        }
        return 4;
    }

    /** 识别选项是否构成判断题的真与假两类。 */
    private static boolean isTrueFalseOptions(List<String> options) {
        if (options.size() != 2) {
            return false;
        }
        String a = normalizeTrueFalseAnswer(options.get(0));
        String b = normalizeTrueFalseAnswer(options.get(1));
        return a != null && b != null && !a.equals(b);
    }

    /** 优先匹配完整选项文字，其次尝试无歧义的大小写匹配和选项字母。 */
    private static String resolveSingleChoiceAnswer(String answer, List<String> options) {
        String trimmed = answer.trim();
        for (String option : options) {
            if (option.equals(trimmed)) {
                return option;
            }
        }
        String caseInsensitiveMatch = null;
        for (String option : options) {
            if (option.equalsIgnoreCase(trimmed)) {
                if (caseInsensitiveMatch != null) return null;
                caseInsensitiveMatch = option;
            }
        }
        if (caseInsensitiveMatch != null) return caseInsensitiveMatch;
        List<Integer> letters = parseOptionLetters(trimmed, options.size());
        if (letters != null && letters.size() == 1) {
            return options.get(letters.get(0));
        }
        return null;
    }

    /** 检测重复选项，以及含逗号的一个选项可能被解释成多个选项的歧义。 */
    private static boolean hasOverlappingOptions(List<String> options) {
        if (new LinkedHashSet<>(options).size() != options.size()) return true;
        for (String longer : options) {
            for (String shorter : options) {
                if (longer.length() <= shorter.length() || !longer.startsWith(shorter)) continue;
                String tail = longer.substring(shorter.length()).trim();
                if (!tail.startsWith(",") && !tail.startsWith("，")) continue;
                String suffix = tail.substring(1).trim();
                if (suffix.isEmpty()) return true;
                for (String next : options) {
                    if (hasOptionPrefix(suffix, next) || hasOptionPrefix(next, suffix)) return true;
                }
            }
        }
        return false;
    }

    /** 判断是否命中完整选项前缀，并要求在分隔符或文本末端结束。 */
    private static boolean hasOptionPrefix(String text, String option) {
        if (!text.startsWith(option)) return false;
        String rest = text.substring(option.length()).trim();
        return rest.isEmpty() || rest.startsWith(",") || rest.startsWith("，");
    }

    /** 把多选答案解析成合法选项列表，最终统一用英文逗号连接。 */
    private static String resolveMultiChoiceAnswer(String answer, List<String> options) {
        List<String> exactMatched = AnswerOptionMatcher.matchStrictOptions(answer, options);
        if (exactMatched != null && !exactMatched.isEmpty()) {
            return joinComma(exactMatched);
        }
        List<Integer> letters = parseOptionLetters(answer, options.size());
        if (letters != null && !letters.isEmpty()) {
            List<String> resolved = new ArrayList<>();
            for (int index : letters) {
                resolved.add(options.get(index));
            }
            return joinComma(resolved);
        }
        return null;
    }

    /** 将选项字母解析成从零开始的下标，并检查范围。 */
    private static List<Integer> parseOptionLetters(String rawAnswer, int optionCount) {
        if (rawAnswer == null) {
            return null;
        }
        String cleaned = rawAnswer.trim()
                .replace("(", "")
                .replace(")", "")
                .replace("（", "")
                .replace("）", "")
                .replace(",", "")
                .replace("，", "")
                .replace("、", "")
                .replace(";", "")
                .replace("；", "")
                .replaceAll("\\s+", "");
        if (cleaned.isEmpty() || cleaned.length() > optionCount) {
            return null;
        }
        Set<Integer> indices = new LinkedHashSet<>();
        for (int i = 0; i < cleaned.length(); i++) {
            char ch = Character.toUpperCase(cleaned.charAt(i));
            if (ch < 'A' || ch > 'H') {
                return null;
            }
            int idx = ch - 'A';
            if (idx >= optionCount) {
                return null;
            }
            indices.add(idx);
        }
        return indices.isEmpty() ? null : new ArrayList<>(indices);
    }

    /**
     * 将常见的判断题答案别名转换成「正确」或「错误」。
     * 无法识别时返回 null，由导入校验报告错误。
     */
    private static String normalizeTrueFalseAnswer(String rawAnswer) {
        if (rawAnswer == null) {
            return null;
        }
        String token = rawAnswer.trim()
                .replace("(", "")
                .replace(")", "")
                .replace("（", "")
                .replace("）", "")
                .trim()
                .toLowerCase(Locale.ROOT);
        if ("正确".equals(token) || "对".equals(token) || "t".equals(token)
                || "true".equals(token) || "√".equals(token) || "✓".equals(token) || "是".equals(token)) {
            return "正确";
        }
        if ("错误".equals(token) || "错".equals(token) || "f".equals(token)
                || "false".equals(token) || "×".equals(token) || "✗".equals(token) || "否".equals(token)) {
            return "错误";
        }
        return null;
    }

    /** 读取 JSON 中的题型数字或名称，并映射为应用内部编号。 */
    private static int parseQuestionTypeElement(JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return -1;
        }
        if (element.isJsonPrimitive()) {
            if (element.getAsJsonPrimitive().isNumber()) {
                int v = element.getAsInt();
                return (v >= 0 && v <= 4) ? v : -2;
            }
            return parseTypeString(element.getAsString());
        }
        return -2;
    }

    /** 解析文本中的题型别名或编号，以便后续识别和校验。 */
    private static int parseTypeString(String raw) {
        if (raw == null) {
            return -1;
        }
        String t = raw.trim().toLowerCase(Locale.ROOT);
        if (t.isEmpty()) {
            return -1;
        }
        if ("0".equals(t) || t.contains("单选") || "single".equals(t) || "single_choice".equals(t)) {
            return 0;
        }
        if ("1".equals(t) || t.contains("多选") || "multi".equals(t) || "multiple".equals(t) || "multi_choice".equals(t)) {
            return 1;
        }
        if ("2".equals(t) || t.contains("判断") || "judge".equals(t) || "true_false".equals(t) || "boolean".equals(t)) {
            return 2;
        }
        if ("3".equals(t) || t.contains("填空") || "fill".equals(t) || "fill_blank".equals(t)) {
            return 3;
        }
        if ("4".equals(t) || t.contains("问答") || t.contains("简答") || t.contains("主观") || "essay".equals(t)) {
            return 4;
        }
        return -2;
    }

    /** 读取 JSON 题目的数组或文本形式选项，并归一为字符串列表。 */
    private static List<String> extractJsonOptions(JsonObject obj) {
        List<String> options = new ArrayList<>();
        JsonElement optsEl = optElement(obj, "options", "choices", "选项");
        if (optsEl != null && !optsEl.isJsonNull()) {
            if (optsEl.isJsonArray()) {
                for (JsonElement el : optsEl.getAsJsonArray()) {
                    if (el != null && !el.isJsonNull()) {
                        String val = el.getAsString().trim();
                        if (!val.isEmpty()) {
                            options.add(val);
                        }
                    }
                }
            } else if (optsEl.isJsonPrimitive()) {
                options.addAll(splitStringOptions(optsEl.getAsString()));
            }
        }
        if (options.isEmpty()) {
            for (char letter = 'A'; letter <= 'H'; letter++) {
                String opt = optString(obj, "option" + letter, "option_" + letter,
                        String.valueOf(letter), "选项" + letter);
                if (!opt.isEmpty()) {
                    options.add(opt);
                }
            }
        }
        return options;
    }

    /** 读取 JSON 中的答案字段，兼容多项答案数组。 */
    private static String extractJsonAnswer(JsonObject obj) {
        JsonElement ansEl = optElement(obj, "answer", "correctAnswer", "correct_answer", "答案", "正确答案", "参考答案");
        if (ansEl == null || ansEl.isJsonNull()) {
            return "";
        }
        if (ansEl.isJsonArray()) {
            List<String> parts = new ArrayList<>();
            for (JsonElement el : ansEl.getAsJsonArray()) {
                if (el != null && !el.isJsonNull()) {
                    String s = el.getAsString().trim();
                    if (!s.isEmpty()) {
                        parts.add(s);
                    }
                }
            }
            return joinComma(parts);
        }
        return ansEl.getAsString().trim();
    }

    /** 从文本选项字段中识别选项前缀及各种分隔方式。 */
    private static List<String> splitStringOptions(String raw) {
        if (raw == null) {
            return Collections.emptyList();
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || "[]".equals(trimmed)) {
            return Collections.emptyList();
        }
        if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
            try {
                JsonElement el = JsonParser.parseString(trimmed);
                if (el.isJsonArray()) {
                    List<String> list = new ArrayList<>();
                    for (JsonElement item : el.getAsJsonArray()) {
                        if (item != null && !item.isJsonNull() && !item.getAsString().trim().isEmpty()) {
                            list.add(item.getAsString().trim());
                        }
                    }
                    return list;
                }
            } catch (Exception ignored) {
            }
        }

        String[] parts;
        if (trimmed.contains("|")) {
            parts = trimmed.split("\\|");
        } else if (trimmed.contains("\n")) {
            parts = trimmed.split("\n");
        } else if (trimmed.contains("；")) {
            parts = trimmed.split("；");
        } else if (trimmed.contains(";")) {
            parts = trimmed.split(";");
        } else {
            parts = new String[]{trimmed};
        }
        List<String> out = new ArrayList<>();
        for (String part : parts) {
            String s = part.trim();
            if (!s.isEmpty()) {
                out.add(s);
            }
        }
        return out;
    }

    /** 去除空选项和多余空白，保留有意义的选项文字。 */
    private static List<String> cleanOptions(List<String> rawOptions) {
        if (rawOptions == null) {
            return new ArrayList<>();
        }
        List<String> cleaned = new ArrayList<>();
        for (String opt : rawOptions) {
            if (opt == null) {
                continue;
            }
            String s = opt.trim();
            if (!s.isEmpty()) {
                cleaned.add(s);
            }
        }
        return cleaned;
    }

    /** 通过可能的分隔符和表头判断文本是否为 CSV 或 TSV。 */
    private static boolean looksLikeCsv(String text) {
        String[] lines = text.replace("\r\n", "\n").replace('\r', '\n').split("\n");
        String firstLine = "";
        for (String line : lines) {
            if (!line.trim().isEmpty()) {
                firstLine = line.trim();
                break;
            }
        }
        if (firstLine.isEmpty()) {
            return false;
        }
        char delimiter = detectCsvDelimiter(firstLine);
        List<List<String>> parsedHeader = parseDelimitedRows(firstLine, delimiter);
        if (parsedHeader.isEmpty() || parsedHeader.get(0).size() < 2) {
            return false;
        }
        Map<String, Integer> mapped = mapCsvHeader(parsedHeader.get(0));
        return mapped.containsKey("STEM") && mapped.containsKey("ANSWER");
    }

    /** 根据文本中的列分隔情况选择 CSV 或 TSV 的分隔字符。 */
    private static char detectCsvDelimiter(String text) {
        int newline = text.indexOf('\n');
        String firstLine = newline >= 0 ? text.substring(0, newline) : text;
        int commas = 0;
        int tabs = 0;
        boolean inQuotes = false;
        for (int i = 0; i < firstLine.length(); i++) {
            char c = firstLine.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (!inQuotes) {
                if (c == ',') {
                    commas++;
                } else if (c == '\t') {
                    tabs++;
                }
            }
        }
        return (commas == 0 && tabs >= 1) ? '\t' : ',';
    }

    /** 逐字符识别分隔符和引号，保留引号字段内的逗号、换行和成对引号。 */
    private static List<List<String>> parseDelimitedRows(String text, char delimiter) {
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
        List<List<String>> rows = new ArrayList<>();
        List<String> currentRow = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;

        for (int i = 0; i < normalized.length(); i++) {
            char ch = normalized.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < normalized.length() && normalized.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    field.append(ch);
                }
            } else {
                if (ch == '"') {
                    inQuotes = true;
                } else if (ch == delimiter) {
                    currentRow.add(field.toString());
                    field.setLength(0);
                } else if (ch == '\n') {
                    currentRow.add(field.toString());
                    rows.add(currentRow);
                    currentRow = new ArrayList<>();
                    field.setLength(0);
                } else {
                    field.append(ch);
                }
            }
        }
        if (field.length() > 0 || !currentRow.isEmpty()) {
            currentRow.add(field.toString());
            rows.add(currentRow);
        }
        return rows;
    }

    /** 将中文或英文字段名称转换为列位置，保留题干等后续校验所需字段。 */
    private static Map<String, Integer> mapCsvHeader(List<String> header) {
        Map<String, Integer> map = new HashMap<>();
        for (int i = 0; i < header.size(); i++) {
            String raw = header.get(i) == null ? "" : header.get(i).trim();
            String key = raw.toLowerCase(Locale.ROOT)
                    .replace(" ", "")
                    .replace("_", "");
            if (key.isEmpty()) {
                continue;
            }
            if ("题型".equals(key) || "题目类型".equals(key) || "questiontype".equals(key) || "type".equals(key)) {
                map.put("TYPE", i);
            } else if ("题干".equals(key) || "题目".equals(key) || "题目内容".equals(key)
                    || "questiontext".equals(key) || "question".equals(key) || "stem".equals(key)) {
                map.put("STEM", i);
            } else if ("选项".equals(key) || key.startsWith("选项(") || key.startsWith("选项（")
                    || "options".equals(key) || "choices".equals(key)) {
                map.put("OPTIONS_LIST", i);
            } else if ("答案".equals(key) || "正确答案".equals(key) || "参考答案".equals(key)
                    || "answer".equals(key) || "correctanswer".equals(key)) {
                map.put("ANSWER", i);
            } else if ("解析".equals(key) || "答案解析".equals(key) || "explanation".equals(key) || "analysis".equals(key)) {
                map.put("EXPLANATION", i);
            } else if ("知识点".equals(key) || "knowledgepoint".equals(key) || "knowledge".equals(key)) {
                map.put("KNOWLEDGE", i);
            } else if ("标签".equals(key) || "分类".equals(key) || "tag".equals(key) || "tagname".equals(key)) {
                map.put("TAG", i);
            } else {
                for (char letter = 'a'; letter <= 'h'; letter++) {
                    String upper = String.valueOf(Character.toUpperCase(letter));
                    if (("选项" + letter).equals(key) || ("option" + letter).equals(key) || String.valueOf(letter).equals(key)) {
                        map.put("OPTION_" + upper, i);
                        break;
                    }
                }
            }
        }
        return map;
    }

    /** 判断一行是否没有可用于导入的内容。 */
    private static boolean isRowEmpty(List<String> row) {
        if (row == null) {
            return true;
        }
        for (String cell : row) {
            if (cell != null && !cell.trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** 按可用的列索引读取单元格，缺失位置返回空文本。 */
    private static String cellAt(List<String> row, Integer index) {
        if (index == null || index < 0 || index >= row.size()) {
            return "";
        }
        String val = row.get(index);
        return val == null ? "" : val.trim();
    }

    private static class HeaderMatch {
        boolean matched;
        boolean strongTypeOrChineseHeader;
        int number = -1;
    }

    /** 识别普通文本中的题目编号及可能附带的题型提示。 */
    private static HeaderMatch matchQuestionHeader(String line) {
        HeaderMatch hm = new HeaderMatch();
        Matcher m = QUESTION_NUMBER_PREFIX.matcher(line);
        if (m.find()) {
            hm.matched = true;
            String chineseNum = m.group(1);
            hm.strongTypeOrChineseHeader = chineseNum != null;
            for (int g = 1; g <= 4; g++) {
                if (m.group(g) != null) {
                    try {
                        hm.number = Integer.parseInt(m.group(g));
                    } catch (NumberFormatException ignored) {
                    }
                    break;
                }
            }
        }
        return hm;
    }

    /** 辨认文本中单独用来分隔题目的装饰行。 */
    private static boolean isSeparatorLine(String trimmed) {
        return trimmed.length() >= 3 && trimmed.matches("[-_=*—]{3,}");
    }

    /** 检查输入是否具有 ZIP 文件头，辅助识别 DOCX。 */
    private static boolean isZipMagic(byte[] bytes) {
        return bytes.length >= 4
                && bytes[0] == 'P' && bytes[1] == 'K'
                && bytes[2] == 0x03 && bytes[3] == 0x04;
    }

    /** 从文件名去除路径和扩展名后推导默认标签。 */
    private static String deriveTagNameFromFileName(String fileName) {
        if (fileName == null || fileName.trim().isEmpty()) {
            return null;
        }
        String name = fileName.trim();
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        int dot = name.lastIndexOf('.');
        if (dot > 0) {
            name = name.substring(0, dot);
        }
        return sanitizeTagName(name);
    }

    /** 修整标签名称，过滤无效值并限制长度。 */
    private static String sanitizeTagName(String tagName) {
        if (tagName == null) {
            return null;
        }
        String trimmed = tagName.trim();
        if (trimmed.isEmpty() || "全部".equals(trimmed)) {
            return null;
        }
        return trimmed;
    }

    /** 按别名顺序取第一个存在且有值的 JSON 字段。 */
    private static JsonElement optElement(JsonObject obj, String... keys) {
        for (String key : keys) {
            if (obj.has(key) && !obj.get(key).isJsonNull()) {
                return obj.get(key);
            }
        }
        return null;
    }

    /** 按别名读取第一个可用的 JSON 数组字段。 */
    private static JsonArray optArray(JsonObject obj, String... keys) {
        for (String key : keys) {
            if (obj.has(key) && obj.get(key).isJsonArray()) {
                return obj.getAsJsonArray(key);
            }
        }
        return null;
    }

    /** 检查 JSON 对象是否含任一字段别名。 */
    private static boolean hasAnyKey(JsonObject obj, String... keys) {
        for (String key : keys) {
            if (obj.has(key)) {
                return true;
            }
        }
        return false;
    }

    /** 按字段别名读取可转换成文本的 JSON 值。 */
    private static String optString(JsonObject obj, String... keys) {
        JsonElement el = optElement(obj, keys);
        if (el == null || !el.isJsonPrimitive()) {
            return "";
        }
        String val = el.getAsString();
        return val == null ? "" : val.trim();
    }

    /** 移除文本开头的字节顺序标记字符。 */
    private static String stripBomChar(String text) {
        if (text != null && !text.isEmpty() && text.charAt(0) == '\uFEFF') {
            return text.substring(1);
        }
        return text;
    }

    /** 用英文逗号连接列表元素，形成题库答案表示。 */
    private static String joinComma(List<String> items) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(items.get(i));
        }
        return sb.toString();
    }

    /** 缩短过长的题干以便在导入错误提示中定位。 */
    private static String abbreviate(String text) {
        String singleLine = text.replace("\n", " ").trim();
        return singleLine.length() > 16 ? singleLine.substring(0, 16) + "..." : singleLine;
    }
}
