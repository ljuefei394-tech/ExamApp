package com.example.examapp.utils;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 题库多选题选项与答案匹配工具，兼容选项文本内部包含逗号或中文逗号的情况。
 */
public final class AnswerOptionMatcher {

    /** 限制直接构造，选项匹配由静态方法提供。 */
    private AnswerOptionMatcher() {
    }

    /**
     * 从答案字符串中提取匹配到的选项文本集合。
     * 先按最长选项前缀贪心匹配，若遇到无法匹配的残留片段再按逗号拆分为兜底。
     */
    public static Set<String> extractMatchedOptions(String answerStr, List<String> options) {
        Set<String> matched = new LinkedHashSet<>();
        if (answerStr == null) {
            return matched;
        }
        String remaining = answerStr.trim();
        if (remaining.isEmpty()) {
            return matched;
        }

        if (options == null || options.isEmpty()) {
            appendSplitTokens(remaining, matched);
            return matched;
        }

        while (!remaining.isEmpty()) {
            String bestMatch = null;
            for (String option : options) {
                if (option == null) {
                    continue;
                }
                String label = option.trim();
                if (label.isEmpty() || !remaining.startsWith(label)) {
                    continue;
                }
                String tail = remaining.substring(label.length()).trim();
                if ((tail.isEmpty() || tail.startsWith(",") || tail.startsWith("，"))
                        && (bestMatch == null || label.length() > bestMatch.length())) {
                    bestMatch = label;
                }
            }

            if (bestMatch == null) {
                int commaIndex = findNextSeparatorIndex(remaining);
                if (commaIndex == -1) {
                    matched.add(remaining);
                    break;
                }
                String head = remaining.substring(0, commaIndex).trim();
                if (!head.isEmpty()) {
                    matched.add(head);
                }
                remaining = remaining.substring(commaIndex + 1).trim();
            } else {
                matched.add(bestMatch);
                remaining = remaining.substring(bestMatch.length()).trim();
                if (!remaining.isEmpty() && (remaining.startsWith(",") || remaining.startsWith("，"))) {
                    remaining = remaining.substring(1).trim();
                }
            }
        }
        return matched;
    }

    /**
     * 严格校验答案是否完全由合法选项组成，并返回有序去重列表；若有任意部分无法对应到 options，返回 null。
     */
    public static List<String> matchStrictOptions(String answerStr, List<String> options) {
        if (answerStr == null || options == null || options.isEmpty()) {
            return null;
        }
        String remaining = answerStr.trim();
        if (remaining.isEmpty()) {
            return null;
        }
        Set<String> validSet = new LinkedHashSet<>();
        for (String option : options) {
            if (option != null && !option.trim().isEmpty()) {
                validSet.add(option.trim());
            }
        }
        Set<String> extracted = extractMatchedOptions(remaining, options);
        if (extracted.isEmpty()) {
            return null;
        }
        for (String item : extracted) {
            if (!validSet.contains(item)) {
                return null;
            }
        }
        return new java.util.ArrayList<>(extracted);
    }

    /** 练习按选项文字集合比较多选答案，作答顺序不影响判定。 */
    public static boolean isMultiChoiceCorrect(String userAnswer, String correctAnswer, List<String> options) {
        List<String> safeOptions = options == null ? Collections.<String>emptyList() : options;
        Set<String> correctSet = extractMatchedOptions(correctAnswer, safeOptions);
        if (correctSet.isEmpty()) {
            return false;
        }
        Set<String> userSet = extractMatchedOptions(userAnswer, safeOptions);
        return correctSet.equals(userSet);
    }

    /** 将无法作为完整选项识别的文字按中英文逗号拆分，忽略空项。 */
    private static void appendSplitTokens(String value, Set<String> out) {
        String[] parts = value.replace("，", ",").split(",");
        for (String part : parts) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                out.add(trimmed);
            }
        }
    }

    /** 返回下一个中英文逗号的位置，没有分隔位置时返回 -1。 */
    private static int findNextSeparatorIndex(String value) {
        int en = value.indexOf(',');
        int zh = value.indexOf('，');
        if (en == -1) {
            return zh;
        }
        if (zh == -1) {
            return en;
        }
        return Math.min(en, zh);
    }
}
