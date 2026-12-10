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
        /** 将标签点击交给宿主，宿主决定打开题库还是切换选择。 */
        void onTagClick(Tag tag);
    }

    public interface OnTagLongClickListener {
        /** 将长按标签交给宿主，并返回事件是否已处理。 */
        boolean onTagLongClick(Tag tag);
    }

    /** 保存标签数据、显示模式和点击回调。 */
    public TagAdapter(Context context, List<Tag> tagList, boolean isPracticeMode, OnTagClickListener listener) {
        this.context = context;
        this.tagList = tagList;
        this.isPracticeMode = isPracticeMode;
        this.listener = listener;
    }

    /** 设置由宿主提供的长按处理逻辑。 */
    public void setOnItemLongClickListener(OnTagLongClickListener listener) {
        this.longClickListener = listener;
    }

    /** 设置标签项是否显示批量选择状态。 */
    public void setSelectionMode(boolean selectionMode) {
        isSelectionMode = selectionMode;
        if (!selectionMode) {
            selectedTags.clear();
        }
        notifyDataSetChanged();
    }

    /** 更新适配器显示的当前勾选标签集合。 */
    public void setSelectedTags(List<Tag> selectedTags) {
        this.selectedTags = selectedTags != null ? selectedTags : new ArrayList<>();
        notifyDataSetChanged();
    }

    /** 设置是否显示置顶标记。 */
    public void setShowTopIndicator(boolean show) {
        showTopIndicator = show;
        notifyDataSetChanged();
    }

    /** 创建适用于标签列表的可复用行。 */
    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_tag, parent, false);
        return new ViewHolder(view);
    }

    /** 根据标签、选择模式和置顶配置绑定该行样式、题量与点击。 */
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

        boolean isSelected = selectedTags.contains(tag);

        if (isSelected) {
            holder.itemView.setBackgroundResource(R.drawable.tag_selected_bg);
            int selectedTextColor = ContextCompat.getColor(context, R.color.paper_on_primary);
            holder.tagNameText.setTextColor(selectedTextColor);
            if (holder.questionCountText.getVisibility() == View.VISIBLE) {
                holder.questionCountText.setTextColor(selectedTextColor);
            }
        } else if (showTopIndicator && (tag.isTop() || "全部".equals(tag.getTagName()))) {
            holder.itemView.setBackgroundResource(R.drawable.tag_top_bg);
            holder.tagNameText.setTextColor(ContextCompat.getColor(context, R.color.paper_warning));
            if (holder.questionCountText.getVisibility() == View.VISIBLE) {
                holder.questionCountText.setTextColor(ContextCompat.getColor(context, R.color.paper_text_secondary));
            }
        } else {
            holder.itemView.setBackgroundResource(R.drawable.tag_normal_bg);
            holder.tagNameText.setTextColor(ContextCompat.getColor(context, R.color.paper_text_primary));
            if (holder.questionCountText.getVisibility() == View.VISIBLE) {
                holder.questionCountText.setTextColor(ContextCompat.getColor(context, R.color.paper_text_secondary));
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

    /** 返回要渲染的标签数量。 */
    @Override
    public int getItemCount() {
        return tagList.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tagNameText;
        TextView questionCountText;

        /** 缓存标签文字和状态相关视图。 */
        ViewHolder(View itemView) {
            super(itemView);
            tagNameText = itemView.findViewById(R.id.tag_name);
            questionCountText = itemView.findViewById(R.id.question_count);
        }
    }
}
