package com.example.examapp.utils;

import com.example.examapp.model.Question;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class QuestionSelection {
    private QuestionSelection() {}

    /** The candidates arrive sorted by ID. A single pass preserves that order when requested. */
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
