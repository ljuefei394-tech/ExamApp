package com.example.examapp.utils;

import android.app.Activity;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;

import com.example.examapp.R;

import java.util.Map;

/** Binds the per-type quantity fields and the overall quantity input. */
public final class QuestionCountFields {
    private static final int[] COUNT_IDS = {
            R.id.type_count_0, R.id.type_count_1, R.id.type_count_2, R.id.type_count_3, R.id.type_count_4
    };

    private final EditText total;
    private final TextView mode;
    private final CheckBox[] types;
    private final EditText[] inputs;
    private final String[] labels;
    private final String manualHint;
    private Map<Integer, Integer> available;
    private String manualTotal;
    private boolean automatic;

    public QuestionCountFields(Activity activity, EditText total, String manualHint, CheckBox... types) {
        this.total = total;
        this.types = types;
        this.manualHint = manualHint;
        mode = activity.findViewById(R.id.type_count_mode);
        inputs = new EditText[types.length];
        labels = new String[types.length];
        for (int i = 0; i < types.length; i++) {
            CheckBox type = types[i];
            EditText input = activity.findViewById(COUNT_IDS[i]);
            inputs[i] = input;
            labels[i] = type.getText().toString();
            input.setContentDescription(labels[i] + "数量");
            input.setEnabled(type.isChecked());
            type.setOnCheckedChangeListener((button, checked) -> {
                input.setEnabled(checked);
                if (!checked) input.setText("");
                refresh();
            });
            input.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    refresh();
                }
                @Override public void afterTextChanged(Editable s) {}
            });
        }
        refresh();
    }

    public void setAvailable(Map<Integer, Integer> available) {
        this.available = available;
        for (int i = 0; i < types.length; i++) {
            types[i].setText(labels[i] + "（" + availableCount(i) + "题）");
            inputs[i].setError(null);
        }
    }

    private int availableCount(int type) {
        Integer count = available.get(type);
        return count == null ? 0 : count;
    }

    public String getManualTotal() {
        return automatic ? manualTotal : total.getText().toString();
    }

    public void restoreManualTotal(String saved) {
        if (automatic) manualTotal = saved;
        else total.setText(saved);
    }

    private void refresh() {
        int[] counts = readCounts();
        if (counts != null) {
            if (!automatic) manualTotal = total.getText().toString();
            automatic = true;
            total.setText(String.valueOf(sum(counts)));
        } else if (automatic) {
            automatic = false;
            total.setText(manualTotal);
        }
        total.setEnabled(!automatic);
        mode.setText(automatic ? "总题数按已填题数合计，留空的题型不抽取" : manualHint);
        for (EditText input : inputs) input.setHint(automatic ? "0题" : "随机");
    }

    private int[] readCounts() {
        int[] counts = new int[inputs.length];
        boolean specified = false;
        for (int i = 0; i < inputs.length; i++) {
            String text = inputs[i].getText().toString().trim();
            if (!types[i].isChecked() || text.isEmpty()) continue;
            specified = true;
            try {
                counts[i] = Integer.parseInt(text);
            } catch (NumberFormatException ex) {
                counts[i] = -1;
            }
        }
        return specified ? counts : null;
    }

    public int[] validatedCounts(int maxTotal) {
        int[] counts = readCounts();
        if (counts == null) return null;
        for (int i = 0; i < counts.length; i++) {
            int limit = availableCount(i);
            if (counts[i] < 0 || counts[i] > limit) {
                inputs[i].setError("请输入 0 到 " + limit + " 之间的题数");
                throw new IllegalArgumentException(labels[i] + "需填写 0 到 " + limit + " 道");
            }
        }
        long sum = sum(counts);
        if (sum < 1 || sum > maxTotal) {
            throw new IllegalArgumentException("分题型合计需为 1 到 " + maxTotal + " 道");
        }
        return counts;
    }

    public static long sum(int[] counts) {
        long sum = 0;
        for (int count : counts) sum += count;
        return sum;
    }
}
