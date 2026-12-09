package com.example.examapp.fragment;

import android.app.Activity;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.examapp.R;
import com.example.examapp.activity.ImportQuestionsActivity;
import com.example.examapp.adapter.TagAdapter;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.importer.QuestionBankUriWriter;
import com.example.examapp.model.Tag;
import com.example.examapp.activity.TagQuestionsActivity;
import com.example.examapp.activity.AddQuestionActivity;
import com.example.examapp.activity.AddTagActivity;
import com.example.examapp.activity.SearchActivity;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import android.content.Intent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.content.ContentValues;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 题库首页，负责标签分组、标签批量操作和题库导入导出的页面入口。 */
public class LibraryFragment extends Fragment {

    private RecyclerView topTagRecyclerView;
    private RecyclerView tagRecyclerView;
    private TextView topTagsLabel;
    private TextView allTagsLabel;
    private Button addTagButton;
    private Button importQuestionsButton;
    private Button exportQuestionsButton;
    private ImageView searchButton;
    private View searchBarContainer;
    private FloatingActionButton addQuestionButton;

    private TagAdapter topTagAdapter;
    private TagAdapter tagAdapter;
    private DatabaseHelper dbHelper;
    private List<Tag> topTagList;
    private List<Tag> normalTagList;
    private boolean isSelectionMode = false;
    private List<Tag> selectedTags = new ArrayList<>();

    private BroadcastReceiver dataChangedReceiver;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private long pendingExportTagId = -1;
    private String pendingExportTagName;

    private final ActivityResultLauncher<Intent> importLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == Activity.RESULT_OK) {
                    loadTags();
                }
            });

    private final ActivityResultLauncher<String> exportDocumentLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("application/json"), uri -> {
                if (uri != null) {
                    performExport(uri);
                }
            });

    /** 在题库标签页恢复上次的导出选择等已保存状态。 */
    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            pendingExportTagId = state.getLong("export_tag_id", -1);
            pendingExportTagName = state.getString("export_tag_name");
        }
    }

    /** 记录待处理的导出范围，供系统文件选择返回时恢复。 */
    @Override
    public void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putLong("export_tag_id", pendingExportTagId);
        state.putString("export_tag_name", pendingExportTagName);
    }

    /** 创建标签列表及题库操作区，绑定观察和点击行为。 */
    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_library, container, false);

        initViews(view);
        initData();
        setupListeners();
        loadTags();
        registerDataChangedReceiver();

        return view;
    }
    
    /** 为页面注册题目和标签数据变化广播。 */
    private void registerDataChangedReceiver() {
        dataChangedReceiver = new BroadcastReceiver() {
            /** 收到外部题库变动时重新计算标签和题量。 */
            @Override
            public void onReceive(Context context, Intent intent) {
                if ("TAG_DATA_CHANGED".equals(intent.getAction())) {
                    loadTags();
                }
            }
        };
        
        IntentFilter filter = new IntentFilter("TAG_DATA_CHANGED");
        requireContext().registerReceiver(dataChangedReceiver, filter);
    }

    /** 注销页面广播接收器，释放与当前视图关联的状态。 */
    @Override
    public void onDestroyView() {
        super.onDestroyView();
        // 注销广播接收器
        if (dataChangedReceiver != null && getContext() != null) {
            getContext().unregisterReceiver(dataChangedReceiver);
        }
    }

    /** 释放该 Fragment 持有的数据资源并停止后台导出任务队列。 */
    @Override
    public void onDestroy() {
        super.onDestroy();
        ioExecutor.shutdownNow();
    }

    /** 绑定置顶和普通标签列表、批量操作区以及导入导出入口。 */
    private void initViews(View view) {
        topTagRecyclerView = view.findViewById(R.id.top_tag_recycler_view);
        tagRecyclerView = view.findViewById(R.id.tag_recycler_view);
        topTagsLabel = view.findViewById(R.id.top_tags_label);
        allTagsLabel = view.findViewById(R.id.all_tags_label);
        addTagButton = view.findViewById(R.id.add_tag_button);
        importQuestionsButton = view.findViewById(R.id.import_questions_button);
        exportQuestionsButton = view.findViewById(R.id.export_questions_button);
        searchButton = view.findViewById(R.id.search_button);
        searchBarContainer = view.findViewById(R.id.search_bar_container);
        addQuestionButton = view.findViewById(R.id.add_question_button);
    }

    /** 初始化数据库、标签适配器及标签打开和长按选择行为。 */
    private void initData() {
        dbHelper = new DatabaseHelper(requireContext());
        topTagList = new ArrayList<>();
        normalTagList = new ArrayList<>();

        topTagAdapter = new TagAdapter(requireContext(), topTagList, false, tag -> {
            if (isSelectionMode) {
                if (selectedTags.contains(tag)) {
                    selectedTags.remove(tag);
                } else {
                    selectedTags.add(tag);
                }
                topTagAdapter.setSelectedTags(selectedTags);
                tagAdapter.setSelectedTags(selectedTags);
            } else {
                Intent intent = new Intent(getContext(), TagQuestionsActivity.class);
                intent.putExtra("tag_id", tag.getId());
                intent.putExtra("tag_name", tag.getTagName());
                startActivity(intent);
            }
        });

        topTagAdapter.setOnItemLongClickListener(tag -> {
            if (!isSelectionMode) {
                isSelectionMode = true;
                selectedTags.clear();
                selectedTags.add(tag);
                topTagAdapter.setSelectionMode(true);
                tagAdapter.setSelectionMode(true);
                topTagAdapter.setSelectedTags(selectedTags);
                tagAdapter.setSelectedTags(selectedTags);
                showSelectionActionBar();
            }
            return true;
        });

        topTagAdapter.setShowTopIndicator(true);

        tagAdapter = new TagAdapter(requireContext(), normalTagList, false, tag -> {
            if (isSelectionMode) {
                if (selectedTags.contains(tag)) {
                    selectedTags.remove(tag);
                } else {
                    selectedTags.add(tag);
                }
                topTagAdapter.setSelectedTags(selectedTags);
                tagAdapter.setSelectedTags(selectedTags);
            } else {
                Intent intent = new Intent(getContext(), TagQuestionsActivity.class);
                intent.putExtra("tag_id", tag.getId());
                intent.putExtra("tag_name", tag.getTagName());
                startActivity(intent);
            }
        });

        tagAdapter.setOnItemLongClickListener(tag -> {
            if (!isSelectionMode) {
                isSelectionMode = true;
                selectedTags.clear();
                selectedTags.add(tag);
                topTagAdapter.setSelectionMode(true);
                tagAdapter.setSelectionMode(true);
                topTagAdapter.setSelectedTags(selectedTags);
                tagAdapter.setSelectedTags(selectedTags);
                showSelectionActionBar();
            }
            return true;
        });

        tagAdapter.setShowTopIndicator(true);

        GridLayoutManager topLayoutManager = new GridLayoutManager(getContext(), 2);
        topTagRecyclerView.setLayoutManager(topLayoutManager);
        topTagRecyclerView.setAdapter(topTagAdapter);

        GridLayoutManager layoutManager = new GridLayoutManager(getContext(), 2);
        tagRecyclerView.setLayoutManager(layoutManager);
        tagRecyclerView.setAdapter(tagAdapter);
    }

    /** 连接搜索、录题、导入、导出和标签批量操作。 */
    private void setupListeners() {
        addTagButton.setOnClickListener(v -> {
            Intent intent = new Intent(getContext(), AddTagActivity.class);
            startActivityForResult(intent, 100);
        });

        importQuestionsButton.setOnClickListener(v -> {
            if (getContext() != null) {
                importLauncher.launch(new Intent(getContext(), ImportQuestionsActivity.class));
            }
        });

        exportQuestionsButton.setOnClickListener(v -> showExportDialog());

        View.OnClickListener searchClickListener = v -> {
            Intent intent = new Intent(getContext(), SearchActivity.class);
            intent.putExtra("mode", "global");
            startActivity(intent);
        };
        searchButton.setOnClickListener(searchClickListener);
        if (searchBarContainer != null) {
            searchBarContainer.setOnClickListener(searchClickListener);
        }

        addQuestionButton.setOnClickListener(v -> {
            try {
                android.util.Log.d("LibraryFragment", "添加题目按钮被点击");
                if (getContext() == null) {
                    android.util.Log.e("LibraryFragment", "Context为空");
                    return;
                }
                android.util.Log.d("LibraryFragment", "准备启动AddQuestionActivity");
                Intent intent = new Intent(getContext(), AddQuestionActivity.class);
                android.util.Log.d("LibraryFragment", "Intent创建成功");
                startActivityForResult(intent, 101);
                android.util.Log.d("LibraryFragment", "startActivityForResult调用成功");
            } catch (Exception e) {
                android.util.Log.e("LibraryFragment", "启动Activity失败", e);
                e.printStackTrace();
                Toast.makeText(getContext(), "打开添加题目页面失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    /** 让用户选择导出单个标签或完整题库，并发起保存文档请求。 */
    private void showExportDialog() {
        if (getContext() == null) {
            return;
        }
        List<Tag> exportTags = dbHelper.getQuestionTags();
        List<String> labels = new ArrayList<>();
        labels.add("全部题库（按标签分组导出）");
        for (Tag tag : exportTags) {
            labels.add(tag.getTagName());
        }

        new AlertDialog.Builder(requireContext())
                .setTitle("选择要导出的 JSON 题库")
                .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                    if (which == 0) {
                        pendingExportTagId = -1;
                        pendingExportTagName = "全部";
                        exportDocumentLauncher.launch("exam_bank_all.json");
                    } else {
                        Tag chosen = exportTags.get(which - 1);
                        pendingExportTagId = chosen.getId();
                        pendingExportTagName = chosen.getTagName();
                        String safeName = chosen.getTagName().replaceAll("[\\\\/:*?\"<>|\\s]+", "_");
                        exportDocumentLauncher.launch("exam_bank_" + safeName + ".json");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** 在后台读取选定范围并导出为题库 JSON，写入系统文档选择器指定的 URI。 */
    private void performExport(Uri uri) {
        Context context = getContext();
        if (context == null) {
            return;
        }
        final Context appContext = context.getApplicationContext();
        final long tagId = pendingExportTagId;
        final String tagName = pendingExportTagName;
        pendingExportTagName = null;
        if (tagName == null || (tagId <= 0 && !"全部".equals(tagName))) {
            Toast.makeText(context, "请重新选择导出范围", Toast.LENGTH_SHORT).show();
            return;
        }

        ioExecutor.execute(() -> {
            try {
                int count = QuestionBankUriWriter.exportToUri(appContext, dbHelper, tagId, tagName, uri);
                if (getActivity() != null && isAdded()) {
                    getActivity().runOnUiThread(() ->
                            Toast.makeText(getContext(), "已导出 " + count + " 道题目", Toast.LENGTH_SHORT).show());
                }
            } catch (Exception e) {
                Log.e("LibraryFragment", "导出题库失败", e);
                if (getActivity() != null && isAdded()) {
                    getActivity().runOnUiThread(() ->
                            Toast.makeText(getContext(), "导出失败：" + e.getMessage(), Toast.LENGTH_LONG).show());
                }
            }
        });
    }

    /** 根据当前标签选中状态显示批量操作工具栏。 */
    private void showSelectionActionBar() {
        AlertDialog.Builder builder = new AlertDialog.Builder(getContext());
        builder.setTitle("选择操作");

        String[] actions;
        if (selectedTags.size() == 1) {
            actions = new String[]{"编辑标签", "置顶/取消置顶", "删除标签", "取消选择"};
        } else {
            actions = new String[]{"置顶/取消置顶", "删除标签", "取消选择"};
        }

        builder.setItems(actions, (dialog, which) -> {
            if (selectedTags.size() == 1 && which == 0) {
                editTag(selectedTags.get(0));
            } else if ((selectedTags.size() == 1 && which == 1) || (selectedTags.size() > 1 && which == 0)) {
                toggleTopForTags();
            } else if ((selectedTags.size() == 1 && which == 2) || (selectedTags.size() > 1 && which == 1)) {
                deleteSelectedTags();
            } else {
                exitSelectionMode();
            }
        });

        builder.setOnCancelListener(dialog -> exitSelectionMode());
        builder.show();
    }

    /** 让用户修改指定标签名称，并在成功后刷新两组标签。 */
    private void editTag(Tag tag) {
        if ("全部".equals(tag.getTagName())) {
            Toast.makeText(getContext(), "不能编辑'全部'标签", Toast.LENGTH_SHORT).show();
            exitSelectionMode();
            return;
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(getContext());
        builder.setTitle("编辑标签");

        final EditText input = new EditText(getContext());
        input.setText(tag.getTagName());
        builder.setView(input);

        builder.setPositiveButton("保存", (dialog, which) -> {
            String newName = input.getText().toString().trim();
            if (newName.isEmpty()) {
                Toast.makeText(getContext(), "标签名不能为空", Toast.LENGTH_SHORT).show();
                return;
            }

            SQLiteDatabase db = dbHelper.getWritableDatabase();
            ContentValues values = new ContentValues();
            values.put("tag_name", newName);
            db.update(DatabaseHelper.TABLE_TAGS, values, "_id=?", new String[]{String.valueOf(tag.getId())});
            db.close();

            Toast.makeText(getContext(), "编辑成功", Toast.LENGTH_SHORT).show();
            loadTags();
            exitSelectionMode();
            
            // 发送广播通知其他页面标签数据已改变
            Context context = getContext();
            if (context != null) {
                Intent intent = new Intent("TAG_DATA_CHANGED");
                context.sendBroadcast(intent);
            }
        });

        builder.setNegativeButton("取消", (dialog, which) -> exitSelectionMode());
        builder.show();
    }

    /** 对选中的标签切换置顶状态并更新列表。 */
    private void toggleTopForTags() {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        for (Tag tag : selectedTags) {
            if ("全部".equals(tag.getTagName())) {
                continue;
            }

            Cursor cursor = db.query(DatabaseHelper.TABLE_TAGS, new String[]{"is_top"},
                    "_id=?", new String[]{String.valueOf(tag.getId())}, null, null, null);
            int currentTop = 0;
            if (cursor.moveToFirst()) {
                currentTop = cursor.getInt(0);
            }
            cursor.close();

            ContentValues values = new ContentValues();
            values.put("is_top", currentTop == 1 ? 0 : 1);
            db.update(DatabaseHelper.TABLE_TAGS, values, "_id=?", new String[]{String.valueOf(tag.getId())});
        }
        db.close();

        Toast.makeText(getContext(), "操作成功", Toast.LENGTH_SHORT).show();
        loadTags();
        exitSelectionMode();
    }

    /** 确认并删除选中标签及其关联题目、错题和标签关系。 */
    private void deleteSelectedTags() {
        StringBuilder message = new StringBuilder("确定要删除选中的 " + selectedTags.size() + " 个标签吗？\n");
        message.append("警告：删除标签会同时删除该标签下的所有题目！此操作不可恢复。");
        
        for (Tag tag : selectedTags) {
            if ("全部".equals(tag.getTagName())) {
                Toast.makeText(getContext(), "'全部'标签不能删除", Toast.LENGTH_SHORT).show();
                exitSelectionMode();
                return;
            }
        }

        new AlertDialog.Builder(requireContext())
                .setTitle("确认删除")
                .setMessage(message.toString())
                .setPositiveButton("确定", (dialog, which) -> {
                    SQLiteDatabase db = dbHelper.getWritableDatabase();
                    db.beginTransaction();
                    
                    try {
                        for (Tag tag : selectedTags) {
                            if ("全部".equals(tag.getTagName())) {
                                continue;
                            }
                            
                            long tagId = tag.getId();
                            
                            // 1. 先查询该标签关联的所有题目ID
                            Cursor cursor = db.query(DatabaseHelper.TABLE_QUESTION_TAG,
                                    new String[]{"question_id"},
                                    "tag_id=?",
                                    new String[]{String.valueOf(tagId)},
                                    null, null, null);
                            
                            List<Long> questionIdsToDelete = new ArrayList<>();
                            while (cursor.moveToNext()) {
                                questionIdsToDelete.add(cursor.getLong(0));
                            }
                            cursor.close();
                            
                            // 显式删除错题和题目的全部标签关系，再删除题目。多标签题目也会一并删除。
                            for (Long questionId : questionIdsToDelete) {
                                // 删除错题记录
                                db.delete(DatabaseHelper.TABLE_MISTAKES,
                                        "question_id=?",
                                        new String[]{String.valueOf(questionId)});
                                
                                // 删除题目的所有标签关联
                                db.delete(DatabaseHelper.TABLE_QUESTION_TAG,
                                        "question_id=?",
                                        new String[]{String.valueOf(questionId)});
                                
                                // 删除题目本身
                                db.delete(DatabaseHelper.TABLE_QUESTIONS,
                                        "_id=?",
                                        new String[]{String.valueOf(questionId)});
                            }
                            
                            // 3. 删除标签本身
                            db.delete(DatabaseHelper.TABLE_TAGS,
                                    "_id=?",
                                    new String[]{String.valueOf(tagId)});
                        }
                        
                        db.setTransactionSuccessful();
                        
                    } catch (Exception e) {
                        Context context = getContext();
                        if (context != null) {
                            Toast.makeText(context, "删除失败：" + e.getMessage(), Toast.LENGTH_SHORT).show();
                        }
                        Log.e("LibraryFragment", "删除标签失败", e);
                    } finally {
                        db.endTransaction();
                        // 不要关闭数据库，让SQLiteOpenHelper管理
                    }
                    
                    // 事务结束后再发送广播和刷新
                    Context context = getContext();
                    if (context != null) {
                        Toast.makeText(context, "删除成功", Toast.LENGTH_SHORT).show();
                        
                        // 发送广播通知所有Fragment标签数据已改变
                        Intent intent = new Intent("TAG_DATA_CHANGED");
                        context.sendBroadcast(intent);
                    }
                    
                    // 刷新当前页面
                    loadTags();
                    exitSelectionMode();
                })
                .setNegativeButton("取消", (dialog, which) -> exitSelectionMode())
                .show();
    }

    /** 清除当前勾选并恢复普通浏览模式。 */
    private void exitSelectionMode() {
        isSelectionMode = false;
        selectedTags.clear();
        topTagAdapter.setSelectionMode(false);
        tagAdapter.setSelectionMode(false);
        topTagAdapter.setSelectedTags(new ArrayList<>());
        tagAdapter.setSelectedTags(new ArrayList<>());
    }

    /**
     * 公共方法，供外部调用刷新标签
     */
    public void loadTags() {
        Log.d("LibraryFragment", "=== 开始加载标签 ===");
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        
        topTagList.clear();
        normalTagList.clear();

        Cursor cursor = db.query(DatabaseHelper.TABLE_TAGS,
                new String[]{"_id", "tag_name", "is_top"},
                null, null, null, null, "is_top DESC, create_time DESC");

        Tag allTag = null;
        List<Tag> topTags = new ArrayList<>();
        List<Tag> normalTags = new ArrayList<>();

        while (cursor.moveToNext()) {
            Tag tag = new Tag();
            tag.setId(cursor.getLong(0));
            tag.setTagName(cursor.getString(1));
            tag.setTop(cursor.getInt(2) == 1);

            int questionCount;
            if ("全部".equals(tag.getTagName())) {
                // "全部"标签：查询所有题目数量
                Cursor countCursor = db.rawQuery(
                        "SELECT COUNT(*) FROM " + DatabaseHelper.TABLE_QUESTIONS, null);
                if (countCursor.moveToFirst()) {
                    questionCount = countCursor.getInt(0);
                } else {
                    questionCount = 0;
                }
                countCursor.close();
                allTag = tag;
            } else {
                // 其他标签：查询该标签下的题目数量
                Cursor countCursor = db.rawQuery(
                        "SELECT COUNT(*) FROM " + DatabaseHelper.TABLE_QUESTION_TAG + " WHERE tag_id=?",
                        new String[]{String.valueOf(tag.getId())});
                if (countCursor.moveToFirst()) {
                    questionCount = countCursor.getInt(0);
                } else {
                    questionCount = 0;
                }
                countCursor.close();
                
                if (tag.isTop()) {
                    topTags.add(tag);
                } else {
                    normalTags.add(tag);
                }
            }
            tag.setQuestionCount(questionCount);
        }
        cursor.close();

        // "全部"标签始终放在置顶列表最前面
        if (allTag != null) {
            topTagList.add(allTag);
        }
        
        topTagList.addAll(topTags);
        
        normalTagList.addAll(normalTags);

        db.close();

        Log.d("LibraryFragment", "置顶标签数量: " + topTagList.size());
        Log.d("LibraryFragment", "普通标签数量: " + normalTagList.size());

        updateAdapters();
        Log.d("LibraryFragment", "=== 标签加载完成 ===");
    }

    /** 向适配器同步置顶及普通标签数据并刷新可见列表。 */
    private void updateAdapters() {
        topTagAdapter.notifyDataSetChanged();
        tagAdapter.notifyDataSetChanged();

        if (topTagList.isEmpty()) {
            topTagRecyclerView.setVisibility(View.GONE);
            topTagsLabel.setVisibility(View.GONE);
        } else {
            topTagRecyclerView.setVisibility(View.VISIBLE);
            topTagsLabel.setVisibility(View.VISIBLE);
        }

        if (normalTagList.isEmpty()) {
            tagRecyclerView.setVisibility(View.GONE);
            allTagsLabel.setVisibility(View.GONE);
        } else {
            tagRecyclerView.setVisibility(View.VISIBLE);
            allTagsLabel.setVisibility(View.VISIBLE);
        }
    }

    /** 当录题或标签页面返回成功结果时刷新题库。 */
    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if ((requestCode == 100 || requestCode == 101) && resultCode == -1) {
            loadTags();
        }
    }

    /** 返回题库标签页时重新载入标签及题量。 */
    @Override
    public void onResume() {
        super.onResume();
        loadTags();
        exitSelectionMode();
    }
}