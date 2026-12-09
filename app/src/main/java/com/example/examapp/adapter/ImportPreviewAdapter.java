package com.example.examapp.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.examapp.R;
import com.example.examapp.importer.ImportedQuestion;

import java.util.List;

public class ImportPreviewAdapter extends RecyclerView.Adapter<ImportPreviewAdapter.ViewHolder> {

    public interface OnSelectionChangedListener {
        /** 通知导入页勾选状态发生变化，以更新统计和确认按钮。 */
        void onSelectionChanged();
    }

    public interface OnItemClickListener {
        /** 回调被点击的预览题，由导入页打开详情。 */
        void onItemClick(ImportedQuestion question);
    }

    private final Context context;
    private final List<ImportedQuestion> items;
    private final OnSelectionChangedListener selectionChangedListener;
    private final OnItemClickListener itemClickListener;
    private String defaultDisplayTag;

    /** 保存预览条目及勾选和查看详情的回调。 */
    public ImportPreviewAdapter(Context context,
                                List<ImportedQuestion> items,
                                OnSelectionChangedListener selectionChangedListener,
                                OnItemClickListener itemClickListener) {
        this.context = context;
        this.items = items;
        this.selectionChangedListener = selectionChangedListener;
        this.itemClickListener = itemClickListener;
    }

    /** 保存缺省展示标签，空字符串和「全部」按无标签处理。 */
    public void setDefaultDisplayTag(String defaultDisplayTag) {
        if (defaultDisplayTag == null || defaultDisplayTag.trim().isEmpty() || "全部".equals(defaultDisplayTag.trim())) {
            this.defaultDisplayTag = null;
        } else {
            this.defaultDisplayTag = defaultDisplayTag.trim();
        }
    }

    /** 创建预览题目的列表行和复选框。 */
    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_import_preview, parent, false);
        return new ViewHolder(view);
    }

    /** 重新绑定预览题目、重复标记及复选框，避免复用行时误触发旧监听。 */
    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ImportedQuestion item = items.get(position);
        holder.checkBox.setOnCheckedChangeListener(null);
        holder.checkBox.setChecked(item.isSelected());
        holder.checkBox.setOnCheckedChangeListener((buttonView, isChecked) -> {
            item.setSelected(isChecked);
            if (selectionChangedListener != null) {
                selectionChangedListener.onSelectionChanged();
            }
        });

        holder.typeText.setText(item.getTypeString());
        holder.duplicateBadge.setVisibility(item.isDuplicate() ? View.VISIBLE : View.GONE);

        String tagLabel = item.getSourceTagName() != null ? item.getSourceTagName() : defaultDisplayTag;
        if (tagLabel != null && !tagLabel.isEmpty()) {
            holder.tagBadge.setText(tagLabel);
            holder.tagBadge.setVisibility(View.VISIBLE);
        } else {
            holder.tagBadge.setVisibility(View.GONE);
        }

        holder.questionText.setText(item.getQuestionText());
        String summary;
        if (item.getQuestionType() == 0 || item.getQuestionType() == 1) {
            summary = item.getOptions().size() + " 个选项 · 答案：" + item.getAnswer();
        } else {
            summary = "答案：" + item.getAnswer();
        }
        holder.answerSummaryText.setText(summary);

        holder.itemView.setOnClickListener(v -> {
            if (itemClickListener != null) {
                itemClickListener.onItemClick(item);
            }
        });
    }

    /** 返回当前候选导入题目数。 */
    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final CheckBox checkBox;
        final TextView typeText;
        final TextView duplicateBadge;
        final TextView tagBadge;
        final TextView questionText;
        final TextView answerSummaryText;

        /** 缓存题型、标签、选中状态与题目摘要控件。 */
        ViewHolder(@NonNull View itemView) {
            super(itemView);
            checkBox = itemView.findViewById(R.id.preview_checkbox);
            typeText = itemView.findViewById(R.id.type_text);
            duplicateBadge = itemView.findViewById(R.id.duplicate_badge);
            tagBadge = itemView.findViewById(R.id.tag_badge);
            questionText = itemView.findViewById(R.id.question_text);
            answerSummaryText = itemView.findViewById(R.id.answer_summary_text);
        }
    }
}
