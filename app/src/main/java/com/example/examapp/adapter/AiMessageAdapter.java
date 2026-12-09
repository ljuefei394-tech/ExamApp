package com.example.examapp.adapter;

import android.content.Context;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.examapp.R;
import com.example.examapp.model.AiMessage;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class AiMessageAdapter extends RecyclerView.Adapter<AiMessageAdapter.ViewHolder> {
    private static final Pattern REFERENCE_LABELS =
            Pattern.compile("(?m)^(题型：|题目：|选项：|标准答案：|已有解析：|知识点：)");
    private final Context context;
    private final List<AiMessage> messageList;

    /** 保存需要显示的 AI 聊天消息列表。 */
    public AiMessageAdapter(Context context, List<AiMessage> messageList) {
        this.context = context;
        this.messageList = messageList;
    }

    /** 创建单条对话消息的列表行。 */
    @Override
    public ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_ai_message, parent, false);
        return new ViewHolder(view);
    }

    /** 按角色显示正文和引用题目，并在适用时显示评分。 */
    @Override
    public void onBindViewHolder(ViewHolder holder, int position) {
        AiMessage message = messageList.get(position);
        boolean user = AiMessage.ROLE_USER.equals(message.getRole());
        holder.roleText.setText(user ? "我" : "AI 助教");
        holder.contentText.setText(message.getContent());

        float density = context.getResources().getDisplayMetrics().density;
        LinearLayout.LayoutParams bubbleParams =
                (LinearLayout.LayoutParams) holder.bubbleContainer.getLayoutParams();
        if (user) {
            holder.rootContainer.setGravity(Gravity.END);
            holder.bubbleContainer.setBackgroundResource(R.drawable.bg_paper_bubble_user);
            int onPrimary = ContextCompat.getColor(context, R.color.paper_on_primary);
            holder.roleText.setTextColor(onPrimary);
            holder.contentText.setTextColor(onPrimary);
            bubbleParams.setMarginStart((int) (44 * density));
            bubbleParams.setMarginEnd(0);
        } else {
            holder.rootContainer.setGravity(Gravity.START);
            holder.bubbleContainer.setBackgroundResource(R.drawable.bg_paper_bubble_ai);
            holder.roleText.setTextColor(ContextCompat.getColor(context, R.color.paper_ai));
            holder.contentText.setTextColor(ContextCompat.getColor(context, R.color.paper_text_primary));
            bubbleParams.setMarginStart(0);
            bubbleParams.setMarginEnd((int) (32 * density));
        }
        holder.bubbleContainer.setLayoutParams(bubbleParams);

        List<String> references = message.getQuestionReferences();
        holder.referencesLayout.removeAllViews();
        holder.referencesLayout.setVisibility(references.isEmpty() ? View.GONE : View.VISIBLE);
        LayoutInflater inflater = LayoutInflater.from(context);
        for (String reference : references) {
            TextView card = (TextView) inflater.inflate(R.layout.item_ai_reference, holder.referencesLayout, false);
            SpannableString text = new SpannableString(reference.trim());
            Matcher labels = REFERENCE_LABELS.matcher(text);
            while (labels.find()) {
                text.setSpan(new StyleSpan(Typeface.BOLD), labels.start(), labels.end(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            card.setText(text);
            holder.referencesLayout.addView(card);
        }

        if (!user && message.getScore() >= 0) {
            String result = message.getIsCorrect() == 1 ? "正确" : "错误";
            holder.scoreText.setText("AI评分：" + message.getScore() + "分（" + result + "）");
            holder.scoreText.setVisibility(View.VISIBLE);
        } else {
            holder.scoreText.setVisibility(View.GONE);
        }
    }

    /** 返回可以显示的消息条数。 */
    @Override
    public int getItemCount() {
        return messageList.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        LinearLayout rootContainer;
        LinearLayout bubbleContainer;
        TextView roleText;
        TextView scoreText;
        TextView contentText;
        LinearLayout referencesLayout;

        /** 缓存消息内容、评分和引用容器，供复用列表行使用。 */
        ViewHolder(View itemView) {
            super(itemView);
            rootContainer = itemView.findViewById(R.id.message_root_container);
            bubbleContainer = itemView.findViewById(R.id.message_bubble_container);
            roleText = itemView.findViewById(R.id.role_text);
            scoreText = itemView.findViewById(R.id.score_text);
            contentText = itemView.findViewById(R.id.content_text);
            referencesLayout = itemView.findViewById(R.id.message_references);
        }
    }
}
