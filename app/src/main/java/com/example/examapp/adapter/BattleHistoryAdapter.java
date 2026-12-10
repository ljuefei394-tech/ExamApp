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
import com.example.examapp.model.BattleHistoryRecord;
import com.google.android.material.button.MaterialButton;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class BattleHistoryAdapter extends RecyclerView.Adapter<BattleHistoryAdapter.ViewHolder> {

    public interface OnRecordClickListener {
        /** 通知宿主打开指定对战的历史详情。 */
        void onRecordClick(BattleHistoryRecord record);
    }

    public interface OnDeleteClickListener {
        /** 通知宿主对指定历史记录发起删除确认。 */
        void onDeleteClick(BattleHistoryRecord record);
    }

    private final Context context;
    private final List<BattleHistoryRecord> records;
    private int currentUserId;
    private final OnRecordClickListener recordClickListener;
    private final OnDeleteClickListener deleteClickListener;

    /** 保存对战历史列表和查看、删除操作的回调。 */
    public BattleHistoryAdapter(Context context, List<BattleHistoryRecord> records,
                                int currentUserId,
                                OnRecordClickListener recordClickListener,
                                OnDeleteClickListener deleteClickListener) {
        this.context = context;
        this.records = records;
        this.currentUserId = currentUserId;
        this.recordClickListener = recordClickListener;
        this.deleteClickListener = deleteClickListener;
    }

    /** 设置当前本机用户，以便用其视角显示胜负和比分。 */
    public void setCurrentUserId(int currentUserId) {
        this.currentUserId = currentUserId;
    }

    /** 创建一行对战历史卡片。 */
    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_battle_history, parent, false);
        return new ViewHolder(view);
    }

    /** 填充双方比分、对手、时间和胜负样式，并绑定操作按钮。 */
    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        BattleHistoryRecord record = records.get(position);
        BattleHistoryRecord.Outcome outcome = record.getOutcomeForUser(currentUserId);

        holder.resultBadge.setText(record.getResultBadgeText(currentUserId));
        styleBadge(holder.resultBadge, outcome);

        holder.roomMeta.setText(buildRoomMeta(record));
        holder.battleTime.setText(formatTimestamp(record.getStartTime()));

        holder.myName.setText(record.getMyName(currentUserId));
        holder.myScore.setText(record.getMyScore(currentUserId) + "分");
        holder.myAccuracy.setText(String.format(Locale.US, "准确率 %.1f%%", record.getMyAccuracy(currentUserId)));

        holder.opponentName.setText(record.getOpponentName(currentUserId));
        holder.opponentScore.setText(record.getOpponentScore(currentUserId) + "分");
        holder.opponentAccuracy.setText(String.format(Locale.US, "准确率 %.1f%%", record.getOpponentAccuracy(currentUserId)));

        String durationText = BattleHistoryRecord.formatDuration(record.getDurationSeconds());
        if (durationText.isEmpty()) {
            holder.duration.setVisibility(View.GONE);
        } else {
            holder.duration.setText(durationText);
            holder.duration.setVisibility(View.VISIBLE);
        }

        holder.itemView.setOnClickListener(v -> {
            if (recordClickListener != null) {
                recordClickListener.onRecordClick(record);
            }
        });
        holder.deleteButton.setOnClickListener(v -> {
            if (deleteClickListener != null) {
                deleteClickListener.onDeleteClick(record);
            }
        });
    }

    /** 返回历史列表中可显示的对战记录数。 */
    @Override
    public int getItemCount() {
        return records.size();
    }

    /** 按本机视角的胜负、平局或未知结果应用徽标样式。 */
    private void styleBadge(TextView badge, BattleHistoryRecord.Outcome outcome) {
        int bgRes;
        int colorRes;
        switch (outcome) {
            case WIN:
                bgRes = R.drawable.bg_paper_pill_success;
                colorRes = R.color.paper_success;
                break;
            case LOSS:
                bgRes = R.drawable.bg_paper_pill_battle;
                colorRes = R.color.paper_battle;
                break;
            case DRAW:
                bgRes = R.drawable.bg_paper_pill_warning;
                colorRes = R.color.paper_warning;
                break;
            case UNSETTLED:
            case UNKNOWN:
            default:
                bgRes = R.drawable.bg_paper_pill_primary;
                colorRes = R.color.paper_text_secondary;
                break;
        }
        badge.setBackgroundResource(bgRes);
        badge.setTextColor(ContextCompat.getColor(context, colorRes));
    }

    /** 把房间等元信息转换为历史卡片的摘要文字。 */
    private String buildRoomMeta(BattleHistoryRecord record) {
        StringBuilder meta = new StringBuilder();
        String roomId = record.getRoomId();
        if (roomId != null && !roomId.trim().isEmpty()) {
            meta.append("房间 ").append(roomId.trim());
        } else {
            meta.append("联机对战");
        }
        String role = record.getRoleLabel(currentUserId);
        if (!role.isEmpty()) {
            meta.append(" · ").append(role);
        }
        if (record.getTotalQuestions() > 0) {
            meta.append(" · ").append(record.getTotalQuestions()).append("题");
        }
        return meta.toString();
    }

    /** 将时间戳转换为历史卡片可显示的日期时间。 */
    private static String formatTimestamp(long timestamp) {
        if (timestamp <= 1000000000000L) {
            return "未知时间";
        }
        return new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(new Date(timestamp));
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView resultBadge;
        final TextView roomMeta;
        final TextView battleTime;
        final TextView myName;
        final TextView myScore;
        final TextView myAccuracy;
        final TextView duration;
        final TextView opponentName;
        final TextView opponentScore;
        final TextView opponentAccuracy;
        final MaterialButton deleteButton;

        /** 缓存对战卡片内的双方数据、结果及操作控件。 */
        ViewHolder(@NonNull View itemView) {
            super(itemView);
            resultBadge = itemView.findViewById(R.id.tv_result_badge);
            roomMeta = itemView.findViewById(R.id.tv_room_meta);
            battleTime = itemView.findViewById(R.id.tv_battle_time);
            myName = itemView.findViewById(R.id.tv_my_name);
            myScore = itemView.findViewById(R.id.tv_my_score);
            myAccuracy = itemView.findViewById(R.id.tv_my_accuracy);
            duration = itemView.findViewById(R.id.tv_battle_duration);
            opponentName = itemView.findViewById(R.id.tv_opponent_name);
            opponentScore = itemView.findViewById(R.id.tv_opponent_score);
            opponentAccuracy = itemView.findViewById(R.id.tv_opponent_accuracy);
            deleteButton = itemView.findViewById(R.id.btn_delete_record);
        }
    }
}
