package com.example.examapp.activity;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.example.examapp.R;
import com.example.examapp.model.Question;

final class QuestionDetailViews {
    /** 限制直接构造，详情内容由静态绑定方法填充。 */
    private QuestionDetailViews() {
    }

    /** 将题干、选项、答案和解析绑定到题库或 AI 引用的共用详情视图。 */
    static void bind(View root, Question question) {
        TextView type = root.findViewById(R.id.type_text);
        TextView stem = root.findViewById(R.id.question_text);
        TextView answer = root.findViewById(R.id.answer_text);
        TextView explanation = root.findViewById(R.id.explanation_text);
        TextView knowledge = root.findViewById(R.id.knowledge_point_text);
        LinearLayout options = root.findViewById(R.id.options_container);

        type.setText(question.getTypeString());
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
            float density = root.getResources().getDisplayMetrics().density;
            int padH = (int) (12 * density);
            int padV = (int) (10 * density);
            int marginB = (int) (8 * density);
            int textColor = ContextCompat.getColor(root.getContext(), R.color.paper_text_primary);
            for (int i = 0; i < question.getOptions().size(); i++) {
                TextView option = new TextView(root.getContext());
                option.setText((char) ('A' + i) + ". " + question.getOptions().get(i));
                option.setBackgroundResource(R.drawable.bg_paper_card_soft);
                option.setTextColor(textColor);
                option.setPadding(padH, padV, padH, padV);
                option.setTextSize(14);
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
                params.setMargins(0, 0, 0, marginB);
                option.setLayoutParams(params);
                options.addView(option);
            }
        }
        options.setVisibility(options.getChildCount() == 0 ? View.GONE : View.VISIBLE);
    }
}
