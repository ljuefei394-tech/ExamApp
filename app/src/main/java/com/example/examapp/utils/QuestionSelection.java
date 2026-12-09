package com.example.examapp.utils;

import com.example.examapp.model.Question;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 从普通练习的候选题中按题型配额抽取题目。 */
public final class QuestionSelection {
    /** 限制直接构造，抽题由静态方法执行。 */
    private QuestionSelection() {
    }

    /**
     * counts 的下标为题型编号。顺序模式保留输入顺序，随机模式先打乱副本再抽取。
     * 候选题不足时结果可能少于配额总和，调用方据此决定是否要求重新设置。
     */
    public static List<Question> selectByType(List<Question> candidates, int[] counts, boolean random) {
        List<Question> ordered = candidates;
        if (random) {
            ordered = new ArrayList<>(candidates);
            Collections.shuffle(ordered);
        }
        int[] remaining = counts.clone();
        List<Question> selected = new ArrayList<>();
        for (Question question : ordered) {
            int type = question.getQuestionType();
            if (type >= 0 && type < remaining.length && remaining[type] > 0) {
                selected.add(question);
                remaining[type]--;
            }
        }
        if (random) Collections.shuffle(selected);
        return selected;
    }
}
