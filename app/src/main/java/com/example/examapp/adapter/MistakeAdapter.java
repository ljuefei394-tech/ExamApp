package com.example.examapp.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import com.example.examapp.R;
import com.example.examapp.model.MistakeRecord;
import java.util.List;

public class MistakeAdapter extends RecyclerView.Adapter<MistakeAdapter.ViewHolder> {

    private Context context;
    private List<MistakeRecord> mistakeList;
    private OnMistakeClickListener listener;

    public interface OnMistakeClickListener {
        void onMistakeClick(MistakeRecord record);
    }

    public MistakeAdapter(Context context, List<MistakeRecord> mistakeList, OnMistakeClickListener listener) {
        this.context = context;
        this.mistakeList = mistakeList;
        this.listener = listener;
    }

    @Override
    public ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_mistake, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(ViewHolder holder, int position) {
        MistakeRecord record = mistakeList.get(position);
        holder.questionText.setText(record.getQuestion().getQuestionText());
        holder.typeText.setText(record.getQuestion().getTypeString());
        holder.mistakeCountText.setText("做错次数: " + record.getMistakeCount());

        String content = record.getQuestion().getQuestionText();
        if (content.length() > 40) {
            content = content.substring(0, 40) + "...";
        }
        holder.contentText.setText(content);

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onMistakeClick(record);
            }
        });
    }

    @Override
    public int getItemCount() {
        return mistakeList.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView questionText;
        TextView typeText;
        TextView mistakeCountText;
        TextView contentText;

        ViewHolder(View itemView) {
            super(itemView);
            questionText = itemView.findViewById(R.id.question_text);
            typeText = itemView.findViewById(R.id.type_text);
            mistakeCountText = itemView.findViewById(R.id.mistake_count);
            contentText = itemView.findViewById(R.id.content_text);
        }
    }
}