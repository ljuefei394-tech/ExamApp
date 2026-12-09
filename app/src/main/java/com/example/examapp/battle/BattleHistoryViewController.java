package com.example.examapp.battle;

import android.app.Activity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.examapp.R;
import com.example.examapp.adapter.BattleHistoryAdapter;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.model.BattleDetailItem;
import com.example.examapp.model.BattleHistoryRecord;
import com.example.examapp.model.User;
import com.google.android.material.button.MaterialButton;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

class BattleHistoryViewController {

    private final Activity activity;
    private final View rootView;
    private final DatabaseHelper dbHelper;
    private final Runnable onClose;

    private final MaterialButton btnClear;
    private final TextView tvStatTotal;
    private final TextView tvStatWinRate;
    private final TextView tvStatBestScore;
    private final TextView filterAll;
    private final TextView filterWin;
    private final TextView filterDraw;
    private final TextView filterLoss;
    private final View layoutEmpty;
    private final TextView tvEmptyTitle;
    private final TextView tvEmptyHint;
    private final RecyclerView rvHistory;

    private final List<BattleHistoryRecord> allRecords = new ArrayList<>();
    private final List<BattleHistoryRecord> visibleRecords = new ArrayList<>();
    private final BattleHistoryAdapter adapter;

    private BattleHistoryRecord.Filter currentFilter = BattleHistoryRecord.Filter.ALL;
    private User currentUser;
    private AlertDialog activeSubDialog;
    private boolean hasOpenedOnce = false;

    /** 绑定历史面板、统计控件和列表，保存当前用户来源及返回操作。 */
    BattleHistoryViewController(Activity activity, View rootView, DatabaseHelper dbHelper, Runnable onClose) {
        this.activity = activity;
        this.rootView = rootView;
        this.dbHelper = dbHelper;
        this.onClose = onClose;

        View backButton = rootView.findViewById(R.id.battle_history_back_button);
        btnClear = rootView.findViewById(R.id.btn_clear_battle_history);
        tvStatTotal = rootView.findViewById(R.id.tv_history_stat_total);
        tvStatWinRate = rootView.findViewById(R.id.tv_history_stat_win_rate);
        tvStatBestScore = rootView.findViewById(R.id.tv_history_stat_best_score);
        filterAll = rootView.findViewById(R.id.filter_history_all);
        filterWin = rootView.findViewById(R.id.filter_history_win);
        filterDraw = rootView.findViewById(R.id.filter_history_draw);
        filterLoss = rootView.findViewById(R.id.filter_history_loss);
        layoutEmpty = rootView.findViewById(R.id.layout_history_empty);
        tvEmptyTitle = rootView.findViewById(R.id.tv_history_empty_title);
        tvEmptyHint = rootView.findViewById(R.id.tv_history_empty_hint);
        rvHistory = rootView.findViewById(R.id.rv_battle_history);

        adapter = new BattleHistoryAdapter(activity, visibleRecords, 0,
                this::showDetailDialog, this::confirmDelete);
        rvHistory.setLayoutManager(new LinearLayoutManager(activity));
        rvHistory.setAdapter(adapter);

        backButton.setOnClickListener(v -> {
            if (this.onClose != null) {
                this.onClose.run();
            }
        });
        btnClear.setOnClickListener(v -> confirmClearAll());

        bindFilterClick(filterAll, BattleHistoryRecord.Filter.ALL);
        bindFilterClick(filterWin, BattleHistoryRecord.Filter.WIN);
        bindFilterClick(filterDraw, BattleHistoryRecord.Filter.DRAW);
        bindFilterClick(filterLoss, BattleHistoryRecord.Filter.LOSS);
    }

    /** 将一个结果筛选按钮和对应的胜负筛选条件关联。 */
    private void bindFilterClick(TextView pill, BattleHistoryRecord.Filter filter) {
        pill.setOnClickListener(v -> {
            if (currentFilter == filter) {
                return;
            }
            currentFilter = filter;
            applyFilter();
            updateFilterPillStyles();
        });
    }

    /** 打开历史面板并重新读取当前玩家的本机对战记录。 */
    void show(User user) {
        if (user == null) {
            return;
        }
        this.currentUser = user;
        adapter.setCurrentUserId(user.getId());
        if (!hasOpenedOnce) {
            currentFilter = BattleHistoryRecord.Filter.ALL;
            hasOpenedOnce = true;
        }
        reload();
        rootView.setVisibility(View.VISIBLE);
    }

    /** 隐藏历史面板并关闭该面板相关的对话框。 */
    void hide() {
        dismissDialogs();
        rootView.setVisibility(View.GONE);
    }

    /** 判断历史面板当前是否显示。 */
    boolean isShowing() {
        return rootView.getVisibility() == View.VISIBLE;
    }

    /** 关闭历史页持有的结果详情和确认对话框。 */
    void dismissDialogs() {
        if (activeSubDialog != null && activeSubDialog.isShowing()) {
            activeSubDialog.dismiss();
        }
        activeSubDialog = null;
    }

    /** 加载当前玩家的历史记录，并根据页面存活状态刷新界面。 */
    private void reload() {
        if (currentUser == null) {
            return;
        }
        int userId = currentUser.getId();
        allRecords.clear();
        allRecords.addAll(dbHelper.getBattleHistoryRecords(userId));

        BattleHistoryRecord.SummaryStats stats = BattleHistoryRecord.computeStats(allRecords, userId);
        tvStatTotal.setText(String.valueOf(stats.totalMatches));
        tvStatWinRate.setText(formatWinRate(stats.winRate));
        tvStatBestScore.setText(String.valueOf(stats.bestScore));

        filterAll.setText("全部 " + stats.totalMatches);
        filterWin.setText("胜利 " + stats.winCount);
        filterDraw.setText("平局 " + stats.drawCount);
        filterLoss.setText("惜败 " + stats.lossCount);

        btnClear.setVisibility(allRecords.isEmpty() ? View.INVISIBLE : View.VISIBLE);

        applyFilter();
        updateFilterPillStyles();
    }

    /** 按当前筛选条件更新历史列表、统计摘要和空状态。 */
    private void applyFilter() {
        if (currentUser == null) {
            return;
        }
        visibleRecords.clear();
        visibleRecords.addAll(BattleHistoryRecord.filterRecords(allRecords, currentUser.getId(), currentFilter));
        adapter.notifyDataSetChanged();

        if (visibleRecords.isEmpty()) {
            rvHistory.setVisibility(View.GONE);
            layoutEmpty.setVisibility(View.VISIBLE);
            if (allRecords.isEmpty()) {
                tvEmptyTitle.setText("暂无对战记录");
                tvEmptyHint.setText("完成一局联机抢答后，战绩与逐题复盘会保存在这里");
            } else {
                tvEmptyTitle.setText("当前筛选下暂无对战记录");
                tvEmptyHint.setText("点击上方筛选标签查看其他对战记录");
            }
        } else {
            rvHistory.setVisibility(View.VISIBLE);
            layoutEmpty.setVisibility(View.GONE);
        }
    }

    /** 刷新每个筛选入口的选中样式。 */
    private void updateFilterPillStyles() {
        styleFilterPill(filterAll, currentFilter == BattleHistoryRecord.Filter.ALL);
        styleFilterPill(filterWin, currentFilter == BattleHistoryRecord.Filter.WIN);
        styleFilterPill(filterDraw, currentFilter == BattleHistoryRecord.Filter.DRAW);
        styleFilterPill(filterLoss, currentFilter == BattleHistoryRecord.Filter.LOSS);
    }

    /** 为指定历史筛选项设置选中或普通状态。 */
    private void styleFilterPill(TextView pill, boolean active) {
        pill.setBackgroundResource(active ? R.drawable.tag_selected_bg : R.drawable.tag_normal_bg);
        pill.setTextColor(ContextCompat.getColor(activity,
                active ? R.color.paper_on_primary : R.color.paper_text_secondary));
    }

    /** 确认后删除所选对战及其明细，然后刷新历史。 */
    private void confirmDelete(BattleHistoryRecord record) {
        if (!isActivityAlive() || currentUser == null) {
            return;
        }
        dismissDialogs();
        String opponentName = record.getOpponentName(currentUser.getId());
        activeSubDialog = new AlertDialog.Builder(activity)
                .setTitle("删除对战记录")
                .setMessage("确定要删除这条与「" + opponentName + "」的对战记录吗？")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", (dialog, which) -> {
                    dbHelper.deleteBattleRecord(record.getId());
                    reload();
                })
                .show();
    }

    /** 确认后清理当前用户的对战历史。 */
    private void confirmClearAll() {
        if (!isActivityAlive() || currentUser == null || allRecords.isEmpty()) {
            return;
        }
        dismissDialogs();
        activeSubDialog = new AlertDialog.Builder(activity)
                .setTitle("清空对战历史")
                .setMessage("确定要清空全部 " + allRecords.size() + " 条对战记录及其逐题复盘吗？此操作不可恢复。")
                .setNegativeButton("取消", null)
                .setPositiveButton("清空", (dialog, which) -> {
                    dbHelper.clearBattleHistory(currentUser.getId());
                    currentFilter = BattleHistoryRecord.Filter.ALL;
                    reload();
                })
                .show();
    }

    /** 查询并显示该局的成绩、对手和逐题答案。 */
    private void showDetailDialog(BattleHistoryRecord record) {
        if (!isActivityAlive() || currentUser == null) {
            return;
        }
        dismissDialogs();

        int userId = currentUser.getId();
        List<BattleDetailItem> items = dbHelper.getBattleDetailItems(record.getId(), userId);

        View dialogView = LayoutInflater.from(activity).inflate(R.layout.dialog_battle_detail, null);
        TextView tvMeta = dialogView.findViewById(R.id.tv_detail_meta);
        TextView tvScoreSummary = dialogView.findViewById(R.id.tv_detail_score_summary);
        TextView tvDetailEmpty = dialogView.findViewById(R.id.tv_detail_empty);
        LinearLayout container = dialogView.findViewById(R.id.detail_items_container);

        tvMeta.setText(buildDetailMeta(record));
        String myName = record.getMyName(userId);
        String opponentName = record.getOpponentName(userId);
        tvScoreSummary.setText(String.format(Locale.US,
                "%s %d分 (%.1f%%) vs %s %d分 (%.1f%%) · %s",
                myName, record.getMyScore(userId), record.getMyAccuracy(userId),
                opponentName, record.getOpponentScore(userId), record.getOpponentAccuracy(userId),
                record.getResultBadgeText(userId)));

        if (items.isEmpty()) {
            tvDetailEmpty.setVisibility(View.VISIBLE);
        } else {
            tvDetailEmpty.setVisibility(View.GONE);
            float density = activity.getResources().getDisplayMetrics().density;
            int pad = (int) (12 * density);
            int marginBottom = (int) (8 * density);
            int marginSmall = (int) (4 * density);
            int marginMedium = (int) (6 * density);

            for (int i = 0; i < items.size(); i++) {
                BattleDetailItem item = items.get(i);
                LinearLayout card = new LinearLayout(activity);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setBackgroundResource(R.drawable.bg_paper_card_soft);
                card.setPadding(pad, pad, pad, pad);
                LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
                cardParams.setMargins(0, 0, 0, marginBottom);
                card.setLayoutParams(cardParams);

                String stem = item.getQuestionText() != null && !item.getQuestionText().trim().isEmpty()
                        ? item.getQuestionText().trim()
                        : "题目 #" + item.getQuestionId() + "（本地题库中已删除或不存在）";
                TextView tvStem = new TextView(activity);
                tvStem.setText("第 " + (i + 1) + " 题 · " + stem);
                tvStem.setTextSize(14);
                tvStem.setTextColor(ContextCompat.getColor(activity, R.color.paper_text_primary));
                tvStem.setTypeface(null, android.graphics.Typeface.BOLD);
                tvStem.setLineSpacing(0f, 1.3f);
                card.addView(tvStem);

                if (item.hasMyDetail()) {
                    TextView tvMyAnswer = new TextView(activity);
                    String myText = "我：" + BattleDetailItem.formatSelectedAnswer(
                            item.getMySelectedAnswer(), item.getQuestionType(), item.getOptions())
                            + (item.isMyCorrect() ? " ✓" : " ✗")
                            + "（" + BattleDetailItem.formatTimeCost(item.getMyTimeCost()) + "）";
                    tvMyAnswer.setText(myText);
                    tvMyAnswer.setTextSize(13);
                    tvMyAnswer.setTextColor(ContextCompat.getColor(activity,
                            item.isMyCorrect() ? R.color.paper_success : R.color.paper_battle));
                    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT);
                    params.setMargins(0, marginMedium, 0, 0);
                    tvMyAnswer.setLayoutParams(params);
                    card.addView(tvMyAnswer);
                }

                if (item.hasOpponentDetail()) {
                    TextView tvOppAnswer = new TextView(activity);
                    String oppText = opponentName + "：" + BattleDetailItem.formatSelectedAnswer(
                            item.getOpponentSelectedAnswer(), item.getQuestionType(), item.getOptions())
                            + (item.isOpponentCorrect() ? " ✓" : " ✗")
                            + "（" + BattleDetailItem.formatTimeCost(item.getOpponentTimeCost()) + "）";
                    tvOppAnswer.setText(oppText);
                    tvOppAnswer.setTextSize(13);
                    tvOppAnswer.setTextColor(ContextCompat.getColor(activity, R.color.paper_text_secondary));
                    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT);
                    params.setMargins(0, marginSmall, 0, 0);
                    tvOppAnswer.setLayoutParams(params);
                    card.addView(tvOppAnswer);
                }

                if (item.getCorrectAnswer() != null && !item.getCorrectAnswer().trim().isEmpty()) {
                    TextView tvCorrect = new TextView(activity);
                    tvCorrect.setText("正确答案：" + item.getCorrectAnswer().trim());
                    tvCorrect.setTextSize(12);
                    tvCorrect.setTextColor(ContextCompat.getColor(activity, R.color.primary_color));
                    tvCorrect.setTypeface(null, android.graphics.Typeface.BOLD);
                    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT);
                    params.setMargins(0, marginSmall, 0, 0);
                    tvCorrect.setLayoutParams(params);
                    card.addView(tvCorrect);
                }

                container.addView(card);
            }
        }

        activeSubDialog = new AlertDialog.Builder(activity)
                .setTitle("对战复盘")
                .setView(dialogView)
                .setPositiveButton("关闭", null)
                .setNeutralButton("删除此记录", (dialog, which) -> confirmDelete(record))
                .show();
    }

    /** 拼出详情页标题下方的房间、时间等摘要。 */
    private String buildDetailMeta(BattleHistoryRecord record) {
        StringBuilder sb = new StringBuilder();
        String roomId = record.getRoomId();
        sb.append(roomId != null && !roomId.trim().isEmpty() ? "房间 " + roomId.trim() : "联机对战");
        if (currentUser != null) {
            String role = record.getRoleLabel(currentUser.getId());
            if (!role.isEmpty()) {
                sb.append(" · ").append(role);
            }
        }
        if (record.getStartTime() > 1000000000000L) {
            String time = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                    .format(new Date(record.getStartTime()));
            sb.append(" · ").append(time);
        }
        String duration = BattleHistoryRecord.formatDuration(record.getDurationSeconds());
        if (!duration.isEmpty()) {
            sb.append(" · 用时 ").append(duration);
        }
        if (record.getTotalQuestions() > 0) {
            sb.append(" · 共 ").append(record.getTotalQuestions()).append(" 题");
        }
        return sb.toString();
    }

    /** 按界面精度格式化胜率百分比。 */
    private static String formatWinRate(double winRate) {
        if (Math.abs(winRate - Math.rint(winRate)) < 0.05) {
            return String.format(Locale.US, "%.0f%%", winRate);
        }
        return String.format(Locale.US, "%.1f%%", winRate);
    }

    /** 检查宿主是否仍可接收异步查询并更新界面。 */
    private boolean isActivityAlive() {
        return !activity.isFinishing() && !activity.isDestroyed();
    }
}
