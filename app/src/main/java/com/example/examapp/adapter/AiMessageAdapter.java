package com.example.examapp.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import com.example.examapp.R;
import com.example.examapp.model.AiMessage;

import java.util.List;

public class AiMessageAdapter extends RecyclerView.Adapter<AiMessageAdapter.ViewHolder> {
    private final Context context;
    private final List<AiMessage> messageList;

    public AiMessageAdapter(Context context, List<AiMessage> messageList) {
        this.context = context;
        this.messageList = messageList;
    }

    @Override
    public ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_ai_message, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(ViewHolder holder, int position) {
        AiMessage message = messageList.get(position);
        boolean user = AiMessage.ROLE_USER.equals(message.getRole());
        holder.roleText.setText(user ? "我" : "AI");
        holder.contentText.setText(message.getContent());

        if (!user && message.getScore() >= 0) {
            String result = message.getIsCorrect() == 1 ? "正确" : "错误";
            holder.scoreText.setText("AI评分：" + message.getScore() + "分（" + result + "）");
            holder.scoreText.setVisibility(View.VISIBLE);
        } else {
            holder.scoreText.setVisibility(View.GONE);
        }
    }

    @Override
    public int getItemCount() {
        return messageList.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView roleText;
        TextView scoreText;
        TextView contentText;

        ViewHolder(View itemView) {
            super(itemView);
            roleText = itemView.findViewById(R.id.role_text);
            scoreText = itemView.findViewById(R.id.score_text);
            contentText = itemView.findViewById(R.id.content_text);
        }
    }
}
