package com.example.examapp.adapter;

import android.content.Context;
import android.graphics.Paint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import com.example.examapp.R;
import com.example.examapp.model.AiSession;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class AiHistoryAdapter extends RecyclerView.Adapter<AiHistoryAdapter.ViewHolder> {
    private final Context context;
    private final List<AiSession> sessionList;
    private final OnSessionClickListener listener;
    private final OnManageSessionListener manageListener;
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA);

    public interface OnSessionClickListener {
        void onSessionClick(AiSession session);
    }

    public interface OnManageSessionListener {
        void onManageSession(View anchor, AiSession session);
    }

    public AiHistoryAdapter(Context context, List<AiSession> sessionList, OnSessionClickListener listener,
                            OnManageSessionListener manageListener) {
        this.context = context;
        this.sessionList = sessionList;
        this.listener = listener;
        this.manageListener = manageListener;
    }

    @Override
    public ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_ai_session, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(ViewHolder holder, int position) {
        AiSession session = sessionList.get(position);
        holder.titleText.setText(session.getTitle());
        holder.sourceText.setText("practice".equals(session.getSource()) ? "刷题问答" : "首页问答");
        holder.timeText.setText(dateFormat.format(new Date(session.getUpdateTime())));
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onSessionClick(session);
            }
        });
        holder.manageButton.setOnClickListener(v -> manageListener.onManageSession(v, session));
    }

    @Override
    public int getItemCount() {
        return sessionList.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView titleText;
        TextView sourceText;
        TextView timeText;
        Button manageButton;

        ViewHolder(View itemView) {
            super(itemView);
            titleText = itemView.findViewById(R.id.session_title_text);
            Paint.FontMetricsInt titleFont = titleText.getPaint().getFontMetricsInt();
            int fontPadding = (titleFont.ascent - titleFont.top) + (titleFont.bottom - titleFont.descent);
            // 为表情等较高的字符预留少量空间。
            int glyphPadding = itemView.getResources().getDimensionPixelSize(R.dimen.spacing_tiny);
            ViewGroup.LayoutParams titleLayout = titleText.getLayoutParams();
            titleLayout.height = titleText.getMaxLines() * titleText.getLineHeight() + fontPadding + glyphPadding;
            titleText.setLayoutParams(titleLayout);
            sourceText = itemView.findViewById(R.id.session_source_text);
            timeText = itemView.findViewById(R.id.session_time_text);
            manageButton = itemView.findViewById(R.id.manage_session_button);
        }
    }
}
