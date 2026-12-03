package com.example.examapp.activity;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.examapp.R;
import com.example.examapp.model.Question;

final class QuestionDetailViews {
    private QuestionDetailViews() {
    }

    static void bind(View root, Question question) {
        TextView type = root.findViewById(R.id.type_text);
        TextView stem = root.findViewById(R.id.question_text);
        TextView answer = root.findViewById(R.id.answer_text);
        TextView explanation = root.findViewById(R.id.explanation_text);
        TextView knowledge = root.findViewById(R.id.knowledge_point_text);
        LinearLayout options = root.findViewById(R.id.options_container);

        type.setText("【" + question.getTypeString() + "】");
        stem.setText(question.getQuestionText());
        answer.setText(root.getResources().getString(R.string.correct_answer) + "：" + question.getAnswer());
        String explanationText = question.getExplanation();
        explanation.setText(explanationText == null || explanationText.isEmpty()
                ? "暂无解析"
                : root.getResources().getString(R.string.explanation) + "：" + explanationText);
        String knowledgeText = question.getKnowledgePoint();
        boolean hasKnowledge = knowledgeText != null && !knowledgeText.isEmpty();
        knowledge.setVisibility(hasKnowledge ? View.VISIBLE : View.GONE);
        if (hasKnowledge) {
            knowledge.setText(root.getResources().getString(R.string.knowledge_point) + "：" + knowledgeText);
        }

        options.removeAllViews();
        if (question.getOptions() != null) {
            int padding = root.getResources().getDimensionPixelSize(R.dimen.padding_small);
            for (int i = 0; i < question.getOptions().size(); i++) {
                TextView option = new TextView(root.getContext());
                option.setText((char) ('A' + i) + ". " + question.getOptions().get(i));
                option.setPadding(padding, padding, padding, padding);
                option.setTextSize(14);
                options.addView(option);
            }
        }
        options.setVisibility(options.getChildCount() == 0 ? View.GONE : View.VISIBLE);
    }
}
