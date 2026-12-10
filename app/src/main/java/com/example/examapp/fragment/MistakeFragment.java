package com.example.examapp.fragment;

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.examapp.R;
import com.example.examapp.adapter.MistakeAdapter;
import com.example.examapp.adapter.TagAdapter;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.model.MistakeRecord;
import com.example.examapp.model.Question;
import com.example.examapp.model.Tag;
import com.example.examapp.activity.MistakeDetailActivity;
import com.example.examapp.activity.MistakeSelectActivity;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import java.util.ArrayList;
import java.util.List;

public class MistakeFragment extends Fragment {

    private RecyclerView mistakeRecyclerView;
    private RecyclerView tagRecyclerView;
    private Button practiceMistakeButton;
    private Button deleteMistakeButton;
    private TextView emptyText;
    private TextView mistakeSummaryBadge;

    private MistakeAdapter mistakeAdapter;
    private TagAdapter tagAdapter;
    private DatabaseHelper dbHelper;
    private List<MistakeRecord> mistakeList;
    private List<Tag> allTags;
    private List<Tag> selectedTags;
    private List<String> tagNames;
    
    private BroadcastReceiver dataChangedReceiver;

    /** 创建错题集页面，初始化筛选和错题列表。 */
    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_mistake, container, false);

        initViews(view);
        initData();
        loadTags();
        loadMistakes();
        setupListeners();
        registerDataChangedReceiver();

        return view;
    }
    
    /** 注册标签信息变化监听，保持可选筛选标签与题库一致。 */
    private void registerDataChangedReceiver() {
        dataChangedReceiver = new BroadcastReceiver() {
            /** 收到标签变化通知后刷新标签和当前错题结果。 */
            @Override
            public void onReceive(Context context, Intent intent) {
                if ("TAG_DATA_CHANGED".equals(intent.getAction())) {
                    loadTags();
                    loadMistakes();
                }
            }
        };
        
        IntentFilter filter = new IntentFilter("TAG_DATA_CHANGED");
        requireContext().registerReceiver(dataChangedReceiver, filter);
    }

    /** 销毁错题集视图时注销该页面的广播监听。 */
    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (dataChangedReceiver != null && getContext() != null) {
            getContext().unregisterReceiver(dataChangedReceiver);
        }
    }

    /** 绑定标签筛选、错题列表及复练和删除入口。 */
    private void initViews(View view) {
        tagRecyclerView = view.findViewById(R.id.tag_recycler_view);
        mistakeRecyclerView = view.findViewById(R.id.mistake_recycler_view);
        practiceMistakeButton = view.findViewById(R.id.practice_mistake_button);
        deleteMistakeButton = view.findViewById(R.id.delete_mistake_button);
        emptyText = view.findViewById(R.id.empty_text);
        mistakeSummaryBadge = view.findViewById(R.id.mistake_summary_badge);
    }

    /** 创建数据库与列表适配器，配置点击错题的详情跳转。 */
    private void initData() {
        dbHelper = new DatabaseHelper(requireContext());
        mistakeList = new ArrayList<>();
        allTags = new ArrayList<>();
        selectedTags = new ArrayList<>();
        tagNames = new ArrayList<>();

        mistakeAdapter = new MistakeAdapter(requireContext(), mistakeList, mistake -> {
            Intent intent = new Intent(requireContext(), MistakeDetailActivity.class);
            intent.putExtra("mistake_id", mistake.getId());
            intent.putExtra("question_id", mistake.getQuestionId());
            startActivity(intent);
        });

        mistakeRecyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        mistakeRecyclerView.setAdapter(mistakeAdapter);

        tagAdapter = new TagAdapter(requireContext(), allTags, false, tag -> {
            if (selectedTags.contains(tag)) {
                selectedTags.remove(tag);
            } else {
                selectedTags.add(tag);
            }
            tagAdapter.setSelectedTags(selectedTags);
            loadMistakes();
        });

        GridLayoutManager gridLayoutManager = new GridLayoutManager(requireContext(), 3);
        tagRecyclerView.setLayoutManager(gridLayoutManager);
        tagRecyclerView.setAdapter(tagAdapter);
    }

    /** 绑定复练、批量删除和筛选交互。 */
    private void setupListeners() {
        practiceMistakeButton.setOnClickListener(v -> {
            if (mistakeList.isEmpty()) {
                Toast.makeText(getContext(), "当前没有可练习的错题", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent intent = new Intent(getContext(), MistakeSelectActivity.class);
            intent.putExtra("mode", "practice");
            // 只有选中了标签时才传递，否则传递null显示全部错题
            if (!selectedTags.isEmpty()) {
                List<String> selectedTagNames = new ArrayList<>();
                for (Tag tag : selectedTags) {
                    selectedTagNames.add(tag.getTagName());
                }
                intent.putStringArrayListExtra("tag_names", new ArrayList<>(selectedTagNames));
            } else {
                intent.putStringArrayListExtra("tag_names", null);
            }
            startActivity(intent);
        });

        deleteMistakeButton.setOnClickListener(v -> {
            if (mistakeList.isEmpty()) {
                Toast.makeText(getContext(), "当前没有可删除的错题", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent intent = new Intent(getContext(), MistakeSelectActivity.class);
            intent.putExtra("mode", "delete");
            // 只有选中了标签时才传递，否则传递null显示全部错题
            if (!selectedTags.isEmpty()) {
                List<String> selectedTagNames = new ArrayList<>();
                for (Tag tag : selectedTags) {
                    selectedTagNames.add(tag.getTagName());
                }
                intent.putStringArrayListExtra("tag_names", new ArrayList<>(selectedTagNames));
            } else {
                intent.putStringArrayListExtra("tag_names", null);
            }
            startActivity(intent);
        });
    }

    /**
     * 公共方法，供外部调用刷新数据
     */
    public void refreshData() {
        loadTags();
        loadMistakes();
    }

    /** 读取错题模块可用的标签，更新筛选入口。 */
    private void loadTags() {
        Log.d("MistakeFragment", "=== 开始加载标签 ===");
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        Cursor cursor = db.query(DatabaseHelper.TABLE_TAGS,
                new String[]{"_id", "tag_name"},
                null, null, null, null, "create_time DESC");

        allTags.clear();
        selectedTags.clear();
        tagNames.clear();

        while (cursor.moveToNext()) {
            String tagName = cursor.getString(1);
            if ("全部".equals(tagName)) {
                continue;
            }
            
            long tagId = cursor.getLong(0);
            
            Cursor mistakeCountCursor = db.rawQuery(
                    "SELECT COUNT(DISTINCT m._id) FROM " + DatabaseHelper.TABLE_MISTAKES + " m " +
                    "INNER JOIN " + DatabaseHelper.TABLE_QUESTIONS + " q ON m.question_id = q._id " +
                    "INNER JOIN " + DatabaseHelper.TABLE_QUESTION_TAG + " qt ON q._id = qt.question_id " +
                    "WHERE qt.tag_id=?",
                    new String[]{String.valueOf(tagId)});
            
            int mistakeCount = 0;
            if (mistakeCountCursor.moveToFirst()) {
                mistakeCount = mistakeCountCursor.getInt(0);
            }
            mistakeCountCursor.close();
            
            Tag tag = new Tag();
            tag.setId(tagId);
            tag.setTagName(tagName);
            tag.setQuestionCount(mistakeCount);
            allTags.add(tag);
        }
        cursor.close();
        db.close();

        Log.d("MistakeFragment", "标签总数: " + allTags.size());

        tagAdapter.notifyDataSetChanged();
        Log.d("MistakeFragment", "=== 标签加载完成 ===");
    }

    /** 按当前标签查询错题和关联题目，并刷新空状态。 */
    private void loadMistakes() {
        if (getContext() == null) return;

        SQLiteDatabase db = dbHelper.getReadableDatabase();
        StringBuilder query = new StringBuilder();
        query.append("SELECT m._id, m.question_id, m.mistake_count, m.last_mistake_time, ")
                .append("q.question_text, q.question_type, q.options, q.answer, q.explanation, ")
                .append("q.knowledge_point, q.image_path ")
                .append("FROM ").append(DatabaseHelper.TABLE_MISTAKES).append(" m ")
                .append("INNER JOIN ").append(DatabaseHelper.TABLE_QUESTIONS).append(" q ")
                .append("ON m.question_id = q._id ");

        if (!selectedTags.isEmpty()) {
            query.append("INNER JOIN ").append(DatabaseHelper.TABLE_QUESTION_TAG).append(" qt ")
                    .append("ON q._id = qt.question_id ")
                    .append("WHERE qt.tag_id IN (");
            for (int i = 0; i < selectedTags.size(); i++) {
                if (i > 0) query.append(",");
                query.append(selectedTags.get(i).getId());
            }
            query.append(")");
        }
        
        query.append(" ORDER BY m.last_mistake_time DESC");

        Cursor cursor = db.rawQuery(query.toString(), null);
        mistakeList.clear();

        while (cursor.moveToNext()) {
            MistakeRecord record = new MistakeRecord();
            record.setId(cursor.getLong(0));
            record.setQuestionId(cursor.getLong(1));
            record.setMistakeCount(cursor.getInt(2));
            record.setLastMistakeTime(cursor.getLong(3));

            Question question = new Question();
            question.setId(cursor.getLong(1));
            question.setQuestionText(cursor.getString(4));
            question.setQuestionType(cursor.getInt(5));
            question.setAnswer(cursor.getString(7));
            question.setExplanation(cursor.getString(8));

            record.setQuestion(question);
            mistakeList.add(record);
        }
        cursor.close();
        db.close();

        if (mistakeAdapter != null) {
            mistakeAdapter.notifyDataSetChanged();
        }
        if (mistakeSummaryBadge != null) {
            mistakeSummaryBadge.setText("共 " + mistakeList.size() + " 道待复习");
        }

        if (mistakeList.isEmpty()) {
            if (emptyText != null) {
                if (selectedTags.isEmpty()) {
                    emptyText.setText("暂无错题记录\n快去刷题吧！");
                } else {
                    emptyText.setText("所选标签下无错题记录");
                }
                emptyText.setVisibility(View.VISIBLE);
            }
            if (mistakeRecyclerView != null) {
                mistakeRecyclerView.setVisibility(View.GONE);
            }
        } else {
            if (emptyText != null) emptyText.setVisibility(View.GONE);
            if (mistakeRecyclerView != null) {
                mistakeRecyclerView.setVisibility(View.VISIBLE);
            }
        }
    }

    /** 回到错题集时重新载入数据，以呈现其他页面的处理结果。 */
    @Override
    public void onResume() {
        super.onResume();
        loadTags();
        loadMistakes();
    }
}