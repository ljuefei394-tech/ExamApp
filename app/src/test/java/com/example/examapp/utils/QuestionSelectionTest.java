package com.example.examapp.utils;

import com.example.examapp.model.Question;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class QuestionSelectionTest {
    private Question question(int id, int type) {
        Question question = new Question();
        question.setId(id);
        question.setQuestionType(type);
        return question;
    }

    @Test public void quotasInSequentialModeKeepOverallIdOrder() {
        Question judge = question(1, 2);
        Question single = question(2, 0);
        Question multi = question(3, 1);
        Question extraJudge = question(4, 2);

        List<Question> selected = QuestionSelection.selectByType(
                Arrays.asList(judge, single, multi, extraJudge), new int[]{1, 0, 1}, false);
        assertEquals(Arrays.asList(judge, single), selected);
    }

    @Test public void randomQuotasExcludeUnrequestedTypesAndPreventDuplicates() {
        Question single = question(1, 0);
        Question firstJudge = question(2, 2);
        Question secondJudge = question(3, 2);
        Question multi = question(4, 1);

        List<Question> selected = QuestionSelection.selectByType(
                Arrays.asList(single, firstJudge, secondJudge, multi), new int[]{1, 0, 1}, true);
        assertEquals(2, selected.size());
        assertTrue(selected.contains(single));
        assertTrue(selected.contains(firstJudge) ^ selected.contains(secondJudge));
    }
}
