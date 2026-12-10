package com.example.examapp.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import com.example.examapp.R;
import com.example.examapp.model.Question;
import java.util.List;

public class QuestionAdapter extends RecyclerView.Adapter<QuestionAdapter.ViewHolder> {

    private final Context context;
    private final List<Question> questionList;
    private final OnQuestionClickListener listener;
    private final OnQuestionClickListener previewListener;

    public interface OnQuestionClickListener {
        /** 将被点击的题目传给页面处理。 */
        void onQuestionClick(Question question);
    }

    /** 构建只有主点击操作的题目列表适配器。 */
    public QuestionAdapter(Context context, List<Question> questionList, OnQuestionClickListener listener) {
        this(context, questionList, listener, null);
    }

    /** 构建题目列表，并按需启用独立的预览点击。 */
    public QuestionAdapter(Context context, List<Question> questionList, OnQuestionClickListener listener,
                           OnQuestionClickListener previewListener) {
        this.context = context;
        this.questionList = questionList;
        this.listener = listener;
        this.previewListener = previewListener;
    }

    /** 创建题目列表行。 */
    @Override
    public ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_question, parent, false);
        return new ViewHolder(view);
    }

    /** 显示当前题型和题干，按入口配置分别绑定主点击及预览。 */
    @Override
    public void onBindViewHolder(ViewHolder holder, int position) {
        Question question = questionList.get(position);
        holder.questionText.setText(question.getQuestionText());
        holder.typeText.setText(question.getTypeString());

        if (previewListener == null) {
            String content = question.getQuestionText();
            if (content.length() > 50) {
                content = content.substring(0, 50) + "...";
            }
            holder.contentText.setText(content);
        } else {
            holder.contentText.setVisibility(View.GONE);
            holder.previewButton.setVisibility(View.VISIBLE);
            holder.previewButton.setOnClickListener(v -> previewListener.onQuestionClick(question));
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onQuestionClick(question);
            }
        });
    }

    /** 返回待显示的题目数量。 */
    @Override
    public int getItemCount() {
        return questionList.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView questionText;
        TextView typeText;
        TextView contentText;
        Button previewButton;

        /** 缓存题型、题干及可选预览控件。 */
        ViewHolder(View itemView) {
            super(itemView);
            questionText = itemView.findViewById(R.id.question_text);
            typeText = itemView.findViewById(R.id.type_text);
            contentText = itemView.findViewById(R.id.content_text);
            previewButton = itemView.findViewById(R.id.preview_question_button);
        }
    }
}
