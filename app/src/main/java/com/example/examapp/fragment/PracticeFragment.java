package com.example.examapp.fragment;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.examapp.R;
import com.example.examapp.activity.AiChatActivity;
import com.example.examapp.activity.PracticeSettingActivity;
import com.example.examapp.adapter.TagAdapter;
import com.example.examapp.battle.BattleActivity;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.model.Tag;
import com.example.examapp.utils.ThemeManager;

import java.util.ArrayList;
import java.util.List;

public class PracticeFragment extends Fragment {

    private RecyclerView tagRecyclerView;
    private Button practiceButton;
    private View battleButton;
    private View aiButton;
    private View themeToggleButton;
    private ImageView themeToggleIcon;
    private TextView themeToggleText;
    private TextView totalCountText;
    private TextView statTotalQuestions;
    private TextView statMistakeCount;
    private TextView statTagCount;

    private TagAdapter tagAdapter;
    private DatabaseHelper dbHelper;
    private List<Tag> allTags;
    private List<Tag> selectedTags;
    private int currentTotalCount;

    private BroadcastReceiver dataChangedReceiver;

    /** 创建练习首页，初始化标签、题量及练习入口。 */
    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_practice, container, false);

        initViews(view);
        initData();
        setupListeners();
        updateThemeToggleUi();
        loadTags();
        updateTotalCount();
        registerDataChangedReceiver();

        return view;
    }

    /** 为标签数据变化广播注册页面级监听。 */
    private void registerDataChangedReceiver() {
        dataChangedReceiver = new BroadcastReceiver() {
            /** 收到题库数据变动通知后刷新标签和可练习题数。 */
            @Override
            public void onReceive(Context context, Intent intent) {
                if ("TAG_DATA_CHANGED".equals(intent.getAction())) {
                    loadTags();
                    updateTotalCount();
                }
            }
        };

        IntentFilter filter = new IntentFilter("TAG_DATA_CHANGED");
        requireContext().registerReceiver(dataChangedReceiver, filter);
    }

    /** 销毁视图时注销练习页的广播监听。 */
    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (dataChangedReceiver != null && getContext() != null) {
            getContext().unregisterReceiver(dataChangedReceiver);
        }
    }

    /** 绑定题量、标签、开始练习、AI 和联机入口。 */
    private void initViews(View view) {
        tagRecyclerView = view.findViewById(R.id.tag_recycler_view);
        practiceButton = view.findViewById(R.id.practice_button);
        battleButton = view.findViewById(R.id.battle_button);
        aiButton = view.findViewById(R.id.ai_button);
        themeToggleButton = view.findViewById(R.id.theme_toggle_button);
        themeToggleIcon = view.findViewById(R.id.theme_toggle_icon);
        themeToggleText = view.findViewById(R.id.theme_toggle_text);
        totalCountText = view.findViewById(R.id.total_count_text);
        statTotalQuestions = view.findViewById(R.id.stat_total_questions);
        statMistakeCount = view.findViewById(R.id.stat_mistake_count);
        statTagCount = view.findViewById(R.id.stat_tag_count);
    }

    /** 初始化数据帮助对象和标签显示适配器。 */
    private void initData() {
        dbHelper = new DatabaseHelper(requireContext());
        allTags = new ArrayList<>();
        selectedTags = new ArrayList<>();

        tagAdapter = new TagAdapter(requireContext(), allTags, true, tag -> {
            handleNormalTagClick(tag);
            tagAdapter.setSelectedTags(selectedTags);
            updateTotalCount();
        });

        GridLayoutManager gridLayoutManager = new GridLayoutManager(requireContext(), 3);
        tagRecyclerView.setLayoutManager(gridLayoutManager);
        tagRecyclerView.setAdapter(tagAdapter);
    }

    /** 更新普通标签的多选状态，再重新统计题量。 */
    private void handleNormalTagClick(Tag tag) {
        if (selectedTags.contains(tag)) {
            selectedTags.remove(tag);
        } else {
            selectedTags.add(tag);
        }
    }

    /** 把筛选的标签 ID 加入目标页面需要的 Intent 参数。 */
    private void putSelectedTags(Intent intent) {
        // 如果没有选中任何标签，表示选择全部题目
        if (selectedTags.isEmpty()) {
            intent.putExtra("selected_tags", "");
        } else {
            StringBuilder tagIds = new StringBuilder();
            for (int i = 0; i < selectedTags.size(); i++) {
                if (i > 0) {
                    tagIds.append(",");
                }
                tagIds.append(selectedTags.get(i).getId());
            }
            intent.putExtra("selected_tags", tagIds.toString());
        }
    }

    /** 将首页按钮连接到练习设置、对战、AI 问答和主题切换。 */
    private void setupListeners() {
        if (themeToggleButton != null) {
            themeToggleButton.setOnClickListener(v -> ThemeManager.toggleDarkMode(requireContext()));
        }

        practiceButton.setOnClickListener(v -> {
            if (currentTotalCount == 0) {
                Toast.makeText(getContext(), "当前没有题目可练习", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent intent = new Intent(getContext(), PracticeSettingActivity.class);

            putSelectedTags(intent);
            intent.putExtra("total_count", currentTotalCount);
            startActivity(intent);
            selectedTags.clear();
        });

        battleButton.setOnClickListener(v -> {
            try {
                if (getContext() == null) {
                    Toast.makeText(requireContext(), "无法启动，请重试", Toast.LENGTH_SHORT).show();
                    return;
                }
                Intent intent = new Intent(getContext(), BattleActivity.class);
                putSelectedTags(intent);
                startActivity(intent);
            } catch (Exception e) {
                Log.e("PracticeFragment", "启动BattleActivity失败", e);
                Toast.makeText(requireContext(), "启动对战失败: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });

        aiButton.setOnClickListener(v -> {
            Intent intent = new Intent(getContext(), AiChatActivity.class);
            startActivity(intent);
        });
    }

    /** 根据应用当前主题刷新切换按钮的图标和提示。 */
    private void updateThemeToggleUi() {
        if (getContext() == null || themeToggleIcon == null || themeToggleText == null) {
            return;
        }
        boolean dark = ThemeManager.isDarkMode(requireContext());
        themeToggleIcon.setImageResource(dark ? R.drawable.ic_sun : R.drawable.ic_moon);
        themeToggleIcon.setColorFilter(ContextCompat.getColor(
                requireContext(), dark ? R.color.paper_warning : R.color.primary_color));
        themeToggleText.setText(dark ? R.string.theme_toggle_to_light : R.string.theme_toggle_to_dark);
    }

    /** 读取置顶及普通标签，重新建立可选的练习范围。 */
    private void loadTags() {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        Cursor cursor = db.query(DatabaseHelper.TABLE_TAGS,
                new String[]{"_id", "tag_name", "is_top"},
                null, null, null, null, "is_top DESC, create_time DESC");

        allTags.clear();
        while (cursor.moveToNext()) {
            String tagName = cursor.getString(1);
            // 跳过"全部"标签，不在首页显示
            if ("全部".equals(tagName)) {
                continue;
            }

            Tag tag = new Tag();
            tag.setId(cursor.getLong(0));
            tag.setTagName(tagName);
            tag.setTop(cursor.getInt(2) == 1);
            allTags.add(tag);
        }
        cursor.close();
        db.close();

        java.util.Set<Long> selectedIds = new java.util.HashSet<>();
        for (Tag tag : selectedTags) selectedIds.add(tag.getId());
        selectedTags.clear();
        for (Tag tag : allTags) {
            if (selectedIds.contains(tag.getId())) selectedTags.add(tag);
        }

        if (tagAdapter != null) {
            tagAdapter.setSelectedTags(selectedTags);
        }
    }

    /** 统计当前标签并集里的可练题目数量并更新首页。 */
    private void updateTotalCount() {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        String query;

        // 如果没有选中任何标签，查询所有题目
        if (selectedTags.isEmpty()) {
            query = "SELECT COUNT(*) FROM " + DatabaseHelper.TABLE_QUESTIONS;
        } else {
            StringBuilder tagIds = new StringBuilder();
            for (int i = 0; i < selectedTags.size(); i++) {
                if (i > 0) tagIds.append(",");
                tagIds.append(selectedTags.get(i).getId());
            }
            query = "SELECT COUNT(DISTINCT q._id) FROM " + DatabaseHelper.TABLE_QUESTIONS + " q " +
                    "INNER JOIN " + DatabaseHelper.TABLE_QUESTION_TAG + " qt ON q._id = qt.question_id " +
                    "WHERE qt.tag_id IN (" + tagIds.toString() + ")";
        }

        Cursor cursor = db.rawQuery(query, null);
        currentTotalCount = 0;
        if (cursor.moveToFirst()) {
            currentTotalCount = cursor.getInt(0);
        }
        cursor.close();

        long totalAllQuestions = DatabaseUtils.queryNumEntries(db, DatabaseHelper.TABLE_QUESTIONS);
        long totalMistakes = DatabaseUtils.queryNumEntries(db, DatabaseHelper.TABLE_MISTAKES);
        db.close();

        totalCountText.setText("当前题库共 " + currentTotalCount + " 道题目");
        if (statTotalQuestions != null) {
            statTotalQuestions.setText(String.valueOf(totalAllQuestions));
        }
        if (statMistakeCount != null) {
            statMistakeCount.setText(String.valueOf(totalMistakes));
        }
        if (statTagCount != null) {
            statTagCount.setText(String.valueOf(allTags.size()));
        }
    }

    /** 回到首页时同步可用题量和主题按钮状态。 */
    @Override
    public void onResume() {
        super.onResume();
        updateThemeToggleUi();
        loadTags();
        updateTotalCount();
    }
}
