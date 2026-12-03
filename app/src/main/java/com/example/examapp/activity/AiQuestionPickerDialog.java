package com.example.examapp.activity;

import android.app.Dialog;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.examapp.R;
import com.example.examapp.adapter.QuestionAdapter;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.model.Question;

import java.util.ArrayList;
import java.util.List;

class AiQuestionPickerDialog extends Dialog {
    interface OnQuestionSelected {
        void onQuestionSelected(Question question);
    }

    private final DatabaseHelper dbHelper;
    private final OnQuestionSelected listener;
    private EditText searchInput;
    private TextView resultStatus;
    private RecyclerView resultList;
    private QuestionAdapter adapter;
    private Dialog detailDialog;
    private final List<Question> results = new ArrayList<>();

    AiQuestionPickerDialog(Context context, DatabaseHelper dbHelper, OnQuestionSelected listener) {
        super(context, android.R.style.Theme_Material_Light_NoActionBar);
        this.dbHelper = dbHelper;
        this.listener = listener;
    }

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
        resultStatus.setText(R.string.ai_picker_hint);
        resultList = findViewById(R.id.result_recycler_view);
        resultList.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new QuestionAdapter(getContext(), results, question -> {
            listener.onQuestionSelected(question);
            dismiss();
        }, this::preview);
        resultList.setAdapter(adapter);
        findViewById(R.id.back_button).setOnClickListener(v -> dismiss());
        findViewById(R.id.search_button).setOnClickListener(v -> search());
        searchInput.setOnEditorActionListener((v, action, event) -> {
            if (action == EditorInfo.IME_ACTION_SEARCH) {
                search();
                return true;
            }
            return false;
        });
    }

    private void search() {
        String keyword = searchInput.getText().toString().trim();
        if (keyword.isEmpty()) {
            searchInput.setError("请输入搜索关键词");
            return;
        }
        results.clear();
        results.addAll(dbHelper.searchQuestions(keyword));
        adapter.notifyDataSetChanged();
        if (!results.isEmpty()) {
            resultList.scrollToPosition(0);
        }
        resultStatus.setText(results.isEmpty() ? getContext().getString(R.string.ai_picker_no_results)
                : getContext().getString(R.string.ai_picker_results, results.size()));

        InputMethodManager keyboard = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (keyboard != null) {
            keyboard.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
        }
        searchInput.clearFocus();
    }

    void preview(Question question) {
        Dialog details = new Dialog(getContext(), android.R.style.Theme_Material_Light_NoActionBar);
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

    @Override
    public void dismiss() {
        if (detailDialog != null) {
            detailDialog.dismiss();
        }
        super.dismiss();
    }
}
