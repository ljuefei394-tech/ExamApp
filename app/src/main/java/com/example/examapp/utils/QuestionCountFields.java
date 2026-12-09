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
/** 练习与对战共用的题量输入组件，维护手动总量和勾选题型后各题型配额。 */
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

    /** 将题型和可输入配额与手动总量控件绑定，监听输入以更新显示。 */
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
                /** 保留文本监听器的更改前回调，计算放在更改完成后。 */
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                /** 保留文本监听器的更改中回调，计算放在更改完成后。 */
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    refresh();
                }
                /** 用户更改配额后重新计算手动总数和各题型提示。 */
                @Override public void afterTextChanged(Editable s) {}
            });
        }
        refresh();
    }

    /** 更新各题型候选数，供输入提示和范围校验使用。 */
    public void setAvailable(Map<Integer, Integer> available) {
        this.available = available;
        for (int i = 0; i < types.length; i++) {
            types[i].setText(labels[i] + "（" + availableCount(i) + "题）");
            inputs[i].setError(null);
        }
    }

    /** 返回指定题型当前可用的候选题数量。 */
    private int availableCount(int type) {
        Integer count = available.get(type);
        return count == null ? 0 : count;
    }

    /** 返还用户输入的手动总量，供页面重建时存档。 */
    public String getManualTotal() {
        return automatic ? manualTotal : total.getText().toString();
    }

    /** 从页面状态恢复手动总量并更新组件。 */
    public void restoreManualTotal(String saved) {
        if (automatic) manualTotal = saved;
        else total.setText(saved);
    }

    /** 根据是否存在分题型配额，刷新显示总量、输入状态与提示。 */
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

    /** 读取已勾选题型的配额，未填写时返回 null，非法数字留给校验入口。 */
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

    /**
     * 返回按题型编号索引的配额。未填写分题型数量时返回 null，调用方继续校验手动总量。
     * 配额超出可用题量或总量限制时抛出 IllegalArgumentException，由调用方显示错误。
     */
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

    /** 用 long 汇总各题型配额，避免加总时的 int 溢出。 */
    public static long sum(int[] counts) {
        long sum = 0;
        for (int count : counts) sum += count;
        return sum;
    }
}
