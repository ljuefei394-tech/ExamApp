package com.example.examapp.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.example.examapp.R;
import com.example.examapp.model.Tag;
import java.util.ArrayList;
import java.util.List;

public class TagAdapter extends RecyclerView.Adapter<TagAdapter.ViewHolder> {

    private Context context;
    private List<Tag> tagList;
    private boolean isPracticeMode;
    private OnTagClickListener listener;
    private OnTagLongClickListener longClickListener;
    private boolean isSelectionMode = false;
    private List<Tag> selectedTags = new ArrayList<>();
    private boolean showQuestionCount = true;
    private boolean showTopIndicator = false;

    public interface OnTagClickListener {
        void onTagClick(Tag tag);
    }

    public interface OnTagLongClickListener {
        boolean onTagLongClick(Tag tag);
    }

    public TagAdapter(Context context, List<Tag> tagList, boolean isPracticeMode, OnTagClickListener listener) {
        this.context = context;
        this.tagList = tagList;
        this.isPracticeMode = isPracticeMode;
        this.listener = listener;
    }

    public void setOnItemLongClickListener(OnTagLongClickListener listener) {
        this.longClickListener = listener;
    }

    public void setSelectionMode(boolean selectionMode) {
        isSelectionMode = selectionMode;
        if (!selectionMode) {
            selectedTags.clear();
        }
        notifyDataSetChanged();
    }

    public void setSelectedTags(List<Tag> selectedTags) {
        this.selectedTags = selectedTags != null ? selectedTags : new ArrayList<>();
        notifyDataSetChanged();
    }



    public void setShowTopIndicator(boolean show) {
        showTopIndicator = show;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_tag, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Tag tag = tagList.get(position);
        holder.tagNameText.setText(tag.getTagName());

        if (isPracticeMode || !showQuestionCount) {
            holder.questionCountText.setVisibility(View.GONE);
        } else {
            holder.questionCountText.setVisibility(View.VISIBLE);
            holder.questionCountText.setText(tag.getQuestionCount() + "题");
        }

        // 设置选中状态背景
        boolean isSelected = selectedTags.contains(tag);

        if (isSelected) {
            holder.itemView.setBackgroundResource(R.drawable.tag_selected_bg);
            holder.tagNameText.setTextColor(ContextCompat.getColor(context, android.R.color.white));
            if (holder.questionCountText.getVisibility() == View.VISIBLE) {
                holder.questionCountText.setTextColor(ContextCompat.getColor(context, android.R.color.white));
            }
        } else if (showTopIndicator && (tag.isTop() || "全部".equals(tag.getTagName()))) {
            // 只在题库页面显示置顶标签的橙色背景，"全部"标签也使用橙色背景
            holder.itemView.setBackgroundResource(R.drawable.tag_top_bg);
            holder.tagNameText.setTextColor(ContextCompat.getColor(context, android.R.color.white));
            if (holder.questionCountText.getVisibility() == View.VISIBLE) {
                holder.questionCountText.setTextColor(ContextCompat.getColor(context, android.R.color.white));
            }
        } else {
            holder.itemView.setBackgroundResource(R.drawable.tag_normal_bg);
            holder.tagNameText.setTextColor(ContextCompat.getColor(context, android.R.color.black));
            if (holder.questionCountText.getVisibility() == View.VISIBLE) {
                holder.questionCountText.setTextColor(ContextCompat.getColor(context, android.R.color.darker_gray));
            }
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onTagClick(tag);
            }
        });

        holder.itemView.setOnLongClickListener(v -> {
            if (!isPracticeMode && longClickListener != null && !isSelectionMode) {
                return longClickListener.onTagLongClick(tag);
            }
            return false;
        });
    }

    @Override
    public int getItemCount() {
        return tagList.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tagNameText;
        TextView questionCountText;

        ViewHolder(View itemView) {
            super(itemView);
            tagNameText = itemView.findViewById(R.id.tag_name);
            questionCountText = itemView.findViewById(R.id.question_count);
        }
    }
}