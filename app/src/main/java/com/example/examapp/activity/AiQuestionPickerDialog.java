package com.example.examapp.activity;

import android.app.Dialog;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.examapp.R;
import com.example.examapp.adapter.QuestionAdapter;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.model.Question;
import com.example.examapp.model.Tag;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

class AiQuestionPickerDialog extends Dialog {
    interface OnQuestionSelected {
        /** 把已选题目返回给调用页面，用于加入聊天草稿。 */
        void onQuestionSelected(Question question);
    }

    private final DatabaseHelper dbHelper;
    private final OnQuestionSelected listener;
    private final Map<Long, String> selectedTags = new LinkedHashMap<>();
    private final Set<Integer> selectedTypes = new HashSet<>();
    private Button tagFilter;
    private LinearLayout typeFilterBar;
    private EditText searchInput;
    private TextView resultStatus;
    private RecyclerView resultList;
    private QuestionAdapter adapter;
    private AlertDialog tagDialog;
    private Dialog detailDialog;
    private final List<Question> results = new ArrayList<>();

    /** 记录宿主与选题回调，准备从本地题库加载可引用题目。 */
    AiQuestionPickerDialog(Context context, DatabaseHelper dbHelper, OnQuestionSelected listener) {
        super(context, R.style.Theme_ExamAPP);
        this.dbHelper = dbHelper;
        this.listener = listener;
    }

    /** 构建包含搜索、题型和标签筛选的选题弹窗。 */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_search);
        getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);

        searchInput = findViewById(R.id.search_input);
        TextView title = findViewById(R.id.search_title);
        title.setText(R.string.ai_pick_question);
        resultStatus = findViewById(R.id.result_count_text);
        resultList = findViewById(R.id.result_recycler_view);
        resultList.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new QuestionAdapter(getContext(), results, question -> {
            listener.onQuestionSelected(question);
            dismiss();
        }, this::preview);
        resultList.setAdapter(adapter);
        setupFilters();
        findViewById(R.id.back_button).setOnClickListener(v -> dismiss());
        findViewById(R.id.search_button).setOnClickListener(v -> search());
        searchInput.setOnEditorActionListener((v, action, event) -> {
            if (action == EditorInfo.IME_ACTION_SEARCH) {
                search();
                return true;
            }
            return false;
        });
        applyFilters();
    }

    /** 为关键词、题型和标签控件绑定筛选操作。 */
    private void setupFilters() {
        findViewById(R.id.ai_question_filters).setVisibility(View.VISIBLE);
        tagFilter = findViewById(R.id.ai_tag_filter);
        updateTagButton();
        tagFilter.setOnClickListener(v -> showTagFilter());
        typeFilterBar = findViewById(R.id.ai_type_filter_bar);

        int[] labels = {R.string.all_types, R.string.single_choice, R.string.multi_choice,
                R.string.true_false, R.string.question_type_fill_blank, R.string.question_type_essay};
        float density = getContext().getResources().getDisplayMetrics().density;
        int spacing = getContext().getResources().getDimensionPixelSize(R.dimen.spacing_small);
        int padH = (int) (14 * density);
        int padV = (int) (6 * density);
        for (int i = 0; i < labels.length; i++) {
            int type = i - 1;
            Button button = new Button(getContext());
            ViewCompat.setBackgroundTintList(button, null);
            button.setText(labels[i]);
            button.setTextSize(13);
            button.setAllCaps(false);
            button.setSingleLine(true);
            button.setMinHeight(0);
            button.setMinimumHeight((int) (36 * density));
            button.setMinWidth(0);
            button.setMinimumWidth(0);
            button.setPadding(padH, padV, padH, padV);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            params.setMarginEnd(spacing);
            typeFilterBar.addView(button, params);
            button.setOnClickListener(v -> {
                if (type == -1) {
                    selectedTypes.clear();
                } else if (!selectedTypes.add(type)) {
                    selectedTypes.remove(type);
                }
                updateTypeButtons();
                applyFilters();
            });
        }
        updateTypeButtons();
    }

    /** 按当前题型集合刷新各筛选按钮的选中表现。 */
    private void updateTypeButtons() {
        int selectedColor = ContextCompat.getColor(getContext(), R.color.paper_on_primary);
        int normalColor = ContextCompat.getColor(getContext(), R.color.paper_text_primary);
        for (int i = 0; i < typeFilterBar.getChildCount(); i++) {
            Button button = (Button) typeFilterBar.getChildAt(i);
            boolean selected = i == 0 ? selectedTypes.isEmpty() : selectedTypes.contains(i - 1);
            button.setSelected(selected);
            ViewCompat.setBackgroundTintList(button, null);
            button.setBackgroundResource(selected ? R.drawable.tag_selected_bg : R.drawable.tag_normal_bg);
            button.setTextColor(selected ? selectedColor : normalColor);
        }
    }

    /** 展示标签多选弹窗，并在确认后更新筛选条件。 */
    private void showTagFilter() {
        List<Tag> tags = dbHelper.getQuestionTags();
        String[] names = new String[tags.size()];
        boolean[] checked = new boolean[tags.size()];
        for (int i = 0; i < tags.size(); i++) {
            Tag tag = tags.get(i);
            names[i] = tag.getTagName();
            checked[i] = selectedTags.containsKey(tag.getId());
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getContext())
                .setTitle(R.string.ai_picker_choose_tags)
                .setNegativeButton(R.string.cancel, null)
                .setNeutralButton(R.string.clear, (dialog, which) -> {
                    selectedTags.clear();
                    updateTagButton();
                    applyFilters();
                })
                .setPositiveButton(R.string.confirm, (dialog, which) -> {
                    selectedTags.clear();
                    for (int i = 0; i < tags.size(); i++) {
                        if (checked[i]) {
                            selectedTags.put(tags.get(i).getId(), names[i]);
                        }
                    }
                    updateTagButton();
                    applyFilters();
                });
        if (tags.isEmpty()) {
            builder.setMessage(R.string.ai_picker_no_tags);
        } else {
            builder.setMultiChoiceItems(names, checked, (dialog, index, isChecked) -> checked[index] = isChecked);
        }
        tagDialog = builder.show();
        tagDialog.setOnDismissListener(dialog -> {
            if (tagDialog == dialog) {
                tagDialog = null;
            }
        });
    }

    /** 根据已选标签更新入口按钮文字。 */
    private void updateTagButton() {
        String label;
        if (selectedTags.isEmpty()) {
            label = getContext().getString(R.string.ai_picker_all_tags);
        } else if (selectedTags.size() == 1) {
            label = selectedTags.values().iterator().next();
        } else {
            label = getContext().getString(R.string.ai_picker_tag_count, selectedTags.size());
        }
        tagFilter.setText(getContext().getString(R.string.ai_picker_tag_filter, label));
    }

    /** 把关键词、标签和题型交给题库查询并更新结果。 */
    private void applyFilters() {
        String keyword = searchInput.getText().toString();
        results.clear();
        results.addAll(dbHelper.findQuestions(keyword, selectedTags.keySet(), selectedTypes));
        adapter.notifyDataSetChanged();
        if (!results.isEmpty()) {
            resultList.scrollToPosition(0);
        }
        resultStatus.setText(results.isEmpty() ? getContext().getString(R.string.ai_picker_no_results)
                : getContext().getString(R.string.ai_picker_results, results.size()));
    }

    /** 提交搜索后应用筛选，收起软键盘并清除输入焦点。 */
    private void search() {
        applyFilters();
        InputMethodManager keyboard = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (keyboard != null) {
            keyboard.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
        }
        searchInput.clearFocus();
    }

    /** 打开所选题的只读详情，方便在引用前检查内容。 */
    void preview(Question question) {
        Dialog details = new Dialog(getContext(), R.style.Theme_ExamAPP);
        detailDialog = details;
        details.setOnDismissListener(dialog -> {
            if (detailDialog == dialog) {
                detailDialog = null;
            }
        });
        details.setContentView(R.layout.activity_question_detail);
        details.findViewById(R.id.back_button).setOnClickListener(v -> details.dismiss());
        details.findViewById(R.id.edit_button).setVisibility(View.GONE);
        details.findViewById(R.id.delete_button).setVisibility(View.GONE);
        TextView title = details.findViewById(R.id.question_detail_title);
        title.setText(R.string.ai_question_reference);
        QuestionDetailViews.bind(details.getWindow().getDecorView(), question);
        details.show();
        details.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
    }

    /** 关闭弹窗并释放由选题弹窗持有的资源。 */
    @Override
    public void dismiss() {
        if (tagDialog != null) {
            tagDialog.dismiss();
        }
        if (detailDialog != null) {
            detailDialog.dismiss();
        }
        super.dismiss();
    }
}
