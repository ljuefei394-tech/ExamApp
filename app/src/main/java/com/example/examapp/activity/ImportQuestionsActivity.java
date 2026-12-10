package com.example.examapp.activity;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.examapp.R;
import com.example.examapp.adapter.ImportPreviewAdapter;
import com.example.examapp.ai.DeepSeekClient;
import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.importer.ImportParseResult;
import com.example.examapp.importer.ImportTemplates;
import com.example.examapp.importer.ImportedQuestion;
import com.example.examapp.importer.QuestionImportParser;
import com.example.examapp.model.Tag;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 题库导入页面。选择文件、粘贴文本或用 AI 整理后，先显示可勾选预览及解析错误。
 * 用户确认后才批量落库。文件读取和数据库操作放在后台线程，界面状态在主线程更新。
 */
public class ImportQuestionsActivity extends AppCompatActivity {

    public static final String EXTRA_TAG_ID = "tag_id";
    public static final String EXTRA_TAG_NAME = "tag_name";

    private static final int MAX_IMPORT_FILE_BYTES = 15 * 1024 * 1024;
    private static final int MAX_AI_TEXT_CHARS = 12000;

    private ImageView backButton;
    private Button templateButton;
    private Button toggleInputButton;
    private View inputBody;
    private Button pickFileButton;
    private TextView fileStatusText;
    private EditText pasteInput;
    private Button parseLocalButton;
    private Button parseAiButton;
    private Spinner targetTagSpinner;
    private Button createTagButton;
    private RadioGroup duplicateStrategyGroup;
    private View previewHeaderBar;
    private TextView previewSummaryText;
    private TextView viewErrorsButton;
    private Button toggleSelectAllButton;
    private RecyclerView previewRecyclerView;
    private TextView emptyHintText;
    private ProgressBar loadingBar;
    private Button confirmImportButton;

    private DatabaseHelper dbHelper;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private final List<Tag> tagList = new ArrayList<>();
    private final List<String> spinnerLabels = new ArrayList<>();
    private final List<ImportedQuestion> previewItems = new ArrayList<>();
    private ImportPreviewAdapter previewAdapter;
    private ImportParseResult lastParseResult;

    private long preselectedTagId = -1;
    private String preselectedTagName;
    private boolean isBusy = false;
    private boolean inputCollapsed = false;

    private final ActivityResultLauncher<String[]> openDocumentLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    handleSelectedFile(uri);
                }
            });

    /** 初始化文件选择和导入预览界面，加载可用标签并绑定操作入口。 */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_import_questions);

        preselectedTagId = getIntent().getLongExtra(EXTRA_TAG_ID, -1);
        preselectedTagName = getIntent().getStringExtra(EXTRA_TAG_NAME);
        if ("全部".equals(preselectedTagName)) {
            preselectedTagId = -1;
            preselectedTagName = null;
        }

        dbHelper = new DatabaseHelper(this);
        initViews();
        loadTargetTags(preselectedTagId);
        setupListeners();
        updatePreviewState();
    }

    /** 销毁页面时把数据库关闭排在既有导入任务之后，然后停止接受新任务。 */
    @Override
    protected void onDestroy() {
        super.onDestroy();
        ioExecutor.execute(dbHelper::close);
        ioExecutor.shutdown();
    }

    /** 绑定输入区、解析预览、标签选择和导入确认相关控件。 */
    private void initViews() {
        backButton = findViewById(R.id.back_button);
        templateButton = findViewById(R.id.template_button);
        toggleInputButton = findViewById(R.id.toggle_input_button);
        inputBody = findViewById(R.id.input_body);
        pickFileButton = findViewById(R.id.pick_file_button);
        fileStatusText = findViewById(R.id.file_status_text);
        pasteInput = findViewById(R.id.paste_input);
        parseLocalButton = findViewById(R.id.parse_local_button);
        parseAiButton = findViewById(R.id.parse_ai_button);
        targetTagSpinner = findViewById(R.id.target_tag_spinner);
        createTagButton = findViewById(R.id.create_tag_button);
        duplicateStrategyGroup = findViewById(R.id.duplicate_strategy_group);
        previewHeaderBar = findViewById(R.id.preview_header_bar);
        previewSummaryText = findViewById(R.id.preview_summary_text);
        viewErrorsButton = findViewById(R.id.view_errors_button);
        toggleSelectAllButton = findViewById(R.id.toggle_select_all_button);
        previewRecyclerView = findViewById(R.id.preview_recycler_view);
        emptyHintText = findViewById(R.id.empty_hint_text);
        loadingBar = findViewById(R.id.loading_bar);
        confirmImportButton = findViewById(R.id.confirm_import_button);

        previewAdapter = new ImportPreviewAdapter(
                this,
                previewItems,
                this::updateSelectionCounts,
                this::showQuestionDetailDialog);
        previewRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        previewRecyclerView.setAdapter(previewAdapter);
    }

    /** 绑定文件选择、粘贴解析、全选和确认导入等操作。 */
    private void setupListeners() {
        backButton.setOnClickListener(v -> finish());
        templateButton.setOnClickListener(v -> showTemplateDialog());

        toggleInputButton.setOnClickListener(v -> setInputCollapsed(!inputCollapsed));

        pickFileButton.setOnClickListener(v -> {
            if (!isBusy) {
                openDocumentLauncher.launch(new String[]{"*/*"});
            }
        });

        parseLocalButton.setOnClickListener(v -> parsePastedTextLocally());
        parseAiButton.setOnClickListener(v -> parsePastedTextWithAi());
        createTagButton.setOnClickListener(v -> showCreateTagDialog());

        targetTagSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            /** 目标标签变化时更新预览列表中的默认标签展示。 */
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                refreshAdapterDefaultDisplayTag();
            }

            /** 实现标签下拉框的回调接口，空选择状态无需触发额外操作。 */
            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        viewErrorsButton.setOnClickListener(v -> showErrorsDialog());
        toggleSelectAllButton.setOnClickListener(v -> toggleSelectAll());
        confirmImportButton.setOnClickListener(v -> commitSelectedQuestions());
    }

    /** 重新查询可用标签，按传入 ID 尝试恢复当前选择。 */
    private void loadTargetTags(long selectTagId) {
        tagList.clear();
        tagList.addAll(dbHelper.getQuestionTags());

        int selectedPosition = 0;
        spinnerLabels.clear();
        spinnerLabels.add(buildAutoTagLabel());
        for (int i = 0; i < tagList.size(); i++) {
            Tag tag = tagList.get(i);
            spinnerLabels.add(tag.getTagName());
            if (selectTagId > 0 && tag.getId() == selectTagId) {
                selectedPosition = i + 1;
            }
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, spinnerLabels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        targetTagSpinner.setAdapter(adapter);
        targetTagSpinner.setSelection(selectedPosition);
        refreshAdapterDefaultDisplayTag();
    }

    /** 把解析结果中的默认标签名转换为下拉栏的自动标签提示。 */
    private String buildAutoTagLabel() {
        String defaultTag = lastParseResult == null ? null : lastParseResult.getDefaultTagName();
        if (defaultTag != null && !defaultTag.isEmpty()) {
            return "自动归类（默认：" + defaultTag + "）";
        }
        return "自动归类（按文件/文本内标签）";
    }

    /** 更新下拉列表的自动标签文案并保留当前选择。 */
    private void refreshSpinnerAutoLabel() {
        if (!spinnerLabels.isEmpty()) {
            spinnerLabels.set(0, buildAutoTagLabel());
            if (targetTagSpinner.getAdapter() instanceof ArrayAdapter) {
                ((ArrayAdapter<?>) targetTagSpinner.getAdapter()).notifyDataSetChanged();
            }
        }
        refreshAdapterDefaultDisplayTag();
    }

    /** 把当前目标标签或自动标签信息同步给预览适配器。 */
    private void refreshAdapterDefaultDisplayTag() {
        int pos = targetTagSpinner.getSelectedItemPosition();
        if (pos > 0 && pos - 1 < tagList.size()) {
            previewAdapter.setDefaultDisplayTag(tagList.get(pos - 1).getTagName());
        } else if (lastParseResult != null) {
            previewAdapter.setDefaultDisplayTag(lastParseResult.getDefaultTagName());
        } else if (preselectedTagName != null) {
            previewAdapter.setDefaultDisplayTag(preselectedTagName);
        } else {
            previewAdapter.setDefaultDisplayTag(null);
        }
        previewAdapter.notifyDataSetChanged();
    }

    /** 通过系统文档选择器返回的 URI 读取文件，再按文件名和内容选择解析方式。 */
    private void handleSelectedFile(Uri uri) {
        String displayName = queryDisplayName(uri);
        fileStatusText.setText(displayName == null || displayName.isEmpty() ? "已选择文件" : displayName);
        setBusy(true, "正在读取并解析文件...");

        // 后台读文件、解析和标记疑似重复，避免阻塞导入页面。
        ioExecutor.execute(() -> {
            try {
                byte[] bytes = readUriBytes(uri);
                ImportParseResult parsed = QuestionImportParser.parseFile(displayName, bytes);
                flagDuplicates(parsed);
                // 回到主线程后检查页面状态，再填充预览。确认导入时才写库。
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    setBusy(false, null);
                    onParseSuccess(parsed, true);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    setBusy(false, null);
                    Toast.makeText(this, "读取文件失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    /** 后台解析粘贴文字和重复题干，结束后更新预览。 */
    private void parsePastedTextLocally() {
        if (isBusy) {
            return;
        }
        String raw = pasteInput.getText().toString().trim();
        if (raw.isEmpty()) {
            Toast.makeText(this, "请先选择文件或在文本框中粘贴内容", Toast.LENGTH_SHORT).show();
            return;
        }

        setBusy(true, "正在解析文本...");
        ioExecutor.execute(() -> {
            ImportParseResult parsed = QuestionImportParser.parseText(raw);
            flagDuplicates(parsed);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                setBusy(false, null);
                onParseSuccess(parsed, false);
            });
        });
    }

    /** AI 返回的 JSON 仍走本地解析和校验，结果先进入同一套导入预览。 */
    private void parsePastedTextWithAi() {
        if (isBusy) {
            return;
        }
        String raw = pasteInput.getText().toString().trim();
        if (raw.isEmpty()) {
            Toast.makeText(this, "请先粘贴需要由 AI 整理的题目文本", Toast.LENGTH_SHORT).show();
            return;
        }
        if (raw.length() > MAX_AI_TEXT_CHARS) {
            Toast.makeText(this, "文本超过 " + MAX_AI_TEXT_CHARS + " 字，请分批粘贴后再整理", Toast.LENGTH_LONG).show();
            return;
        }
        if (!DeepSeekClient.hasApiKey(this)) {
            new AlertDialog.Builder(this)
                    .setTitle("需要 DeepSeek API Key")
                    .setMessage("使用「AI 智能整理」前需先配置 DeepSeek API Key。是否现在前往设置？")
                    .setPositiveButton("去设置", (d, w) -> startActivity(new Intent(this, AiSettingsActivity.class)))
                    .setNegativeButton("取消", null)
                    .show();
            return;
        }

        setBusy(true, "AI 正在整理题目，请稍候...");
        DeepSeekClient.getInstance().parseQuestionsFromText(this, raw, new DeepSeekClient.Callback<ImportParseResult>() {
            /** 收到 AI 整理结果后标记疑似重复题，再交给预览显示。 */
            @Override
            public void onSuccess(ImportParseResult parsed) {
                if (isFinishing() || isDestroyed() || ioExecutor.isShutdown()) return;
                ioExecutor.execute(() -> {
                    flagDuplicates(parsed);
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        setBusy(false, null);
                        onParseSuccess(parsed, false);
                    });
                });
            }

            /** 恢复导入页的交互状态并提示 AI 整理失败原因。 */
            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                setBusy(false, null);
                Toast.makeText(ImportQuestionsActivity.this, "AI 整理失败：" + message, Toast.LENGTH_LONG).show();
            }
        });
    }

    /** 按题干给预览标出可能重复项。提交时由数据库按更完整的匹配条件和所选策略处理。 */
    private void flagDuplicates(ImportParseResult parsed) {
        if (parsed == null || parsed.getQuestions().isEmpty()) {
            return;
        }
        List<String> stems = new ArrayList<>(parsed.getQuestions().size());
        for (ImportedQuestion item : parsed.getQuestions()) {
            stems.add(item.getQuestionText());
        }
        Set<String> existing = dbHelper.findExistingQuestionTexts(stems);
        Set<String> seen = new java.util.HashSet<>();
        for (String stem : stems) {
            if (!seen.add(stem)) existing.add(stem);
        }
        for (ImportedQuestion item : parsed.getQuestions()) {
            item.setDuplicate(existing.contains(item.getQuestionText().trim()));
        }
    }

    /** 更新本次解析结果、预览条目和输入区折叠状态。 */
    private void onParseSuccess(ImportParseResult parsed, boolean collapseInputOnSuccess) {
        lastParseResult = parsed;
        previewItems.clear();
        if (parsed != null) {
            previewItems.addAll(parsed.getQuestions());
        }
        refreshSpinnerAutoLabel();
        updatePreviewState();

        if (!previewItems.isEmpty()) {
            toggleInputButton.setVisibility(View.VISIBLE);
            if (collapseInputOnSuccess) {
                setInputCollapsed(true);
            }
        }

        if (previewItems.isEmpty()) {
            String hint = (parsed != null && !parsed.getErrors().isEmpty())
                    ? parsed.getErrors().get(0)
                    : "未能识别出有效题目，请对照右上角「示例模板」调整格式或尝试「AI 智能整理」。";
            Toast.makeText(this, hint, Toast.LENGTH_LONG).show();
        }
    }

    /** 根据有效题、错误和重复数量刷新预览区域及操作入口。 */
    private void updatePreviewState() {
        boolean hasItems = !previewItems.isEmpty();
        boolean hasErrors = lastParseResult != null && !lastParseResult.getErrors().isEmpty();

        previewHeaderBar.setVisibility((hasItems || hasErrors) ? View.VISIBLE : View.GONE);
        previewRecyclerView.setVisibility(hasItems ? View.VISIBLE : View.GONE);
        emptyHintText.setVisibility(hasItems || isBusy ? View.GONE : View.VISIBLE);

        if (hasErrors) {
            viewErrorsButton.setVisibility(View.VISIBLE);
            viewErrorsButton.setText("异常 " + lastParseResult.getErrors().size());
        } else {
            viewErrorsButton.setVisibility(View.GONE);
        }

        if (hasItems) {
            int[] counts = lastParseResult.getTypeCounts();
            int duplicateCount = 0;
            for (ImportedQuestion item : previewItems) {
                if (item.isDuplicate()) {
                    duplicateCount++;
                }
            }
            String formatPrefix = lastParseResult.getDetectedFormat().isEmpty()
                    ? ""
                    : "[" + lastParseResult.getDetectedFormat() + "] ";
            StringBuilder summary = new StringBuilder();
            summary.append(formatPrefix)
                    .append("共 ").append(previewItems.size()).append(" 题")
                    .append("（单").append(counts[0])
                    .append(" 多").append(counts[1])
                    .append(" 判").append(counts[2])
                    .append(" 填").append(counts[3])
                    .append(" 问").append(counts[4]).append("）");
            if (duplicateCount > 0) {
                summary.append(" · 同题干 ").append(duplicateCount);
            }
            previewSummaryText.setText(summary.toString());
        } else if (hasErrors) {
            previewSummaryText.setText("解析失败，可点击右侧查看异常详情");
        }

        toggleSelectAllButton.setVisibility(hasItems ? View.VISIBLE : View.GONE);
        updateSelectionCounts();
    }

    /** 统计当前勾选题量，更新全选控件和确认按钮。 */
    private void updateSelectionCounts() {
        int selectedCount = 0;
        for (ImportedQuestion item : previewItems) {
            if (item.isSelected()) {
                selectedCount++;
            }
        }
        confirmImportButton.setText("确认导入（已选 " + selectedCount + " 题）");
        confirmImportButton.setEnabled(!isBusy && selectedCount > 0);
        boolean allSelected = !previewItems.isEmpty() && selectedCount == previewItems.size();
        toggleSelectAllButton.setText(allSelected ? "取消全选" : "全选");
    }

    /** 根据当前状态选中全部预览题或清空勾选。 */
    private void toggleSelectAll() {
        if (previewItems.isEmpty()) {
            return;
        }
        int selectedCount = 0;
        for (ImportedQuestion item : previewItems) {
            if (item.isSelected()) {
                selectedCount++;
            }
        }
        boolean targetState = selectedCount < previewItems.size();
        for (ImportedQuestion item : previewItems) {
            item.setSelected(targetState);
        }
        previewAdapter.notifyDataSetChanged();
        updateSelectionCounts();
    }

    /** 在提交前捕获本次选择的题目、标签和重复策略，再交给后台事务处理。 */
    private void commitSelectedQuestions() {
        if (isBusy) {
            return;
        }
        // 确认导入只收集当前勾选的预览题。
        List<ImportedQuestion> selected = new ArrayList<>();
        for (ImportedQuestion item : previewItems) {
            if (item.isSelected()) {
                selected.add(item);
            }
        }
        if (selected.isEmpty()) {
            Toast.makeText(this, "请至少勾选一道题目", Toast.LENGTH_SHORT).show();
            return;
        }

        // 固定本次提交的标签和重复策略，再把它们传给后台。
        int spinnerPos = targetTagSpinner.getSelectedItemPosition();
        final Long overrideTagId = (spinnerPos > 0 && spinnerPos - 1 < tagList.size())
                ? tagList.get(spinnerPos - 1).getId()
                : null;
        final String fallbackTagName = lastParseResult == null ? null : lastParseResult.getDefaultTagName();
        final DatabaseHelper.DuplicateStrategy strategy = getSelectedDuplicateStrategy();

        setBusy(true, "正在写入题库...");
        ioExecutor.execute(() -> {
            DatabaseHelper.ImportCommitSummary summary =
                    dbHelper.importQuestionsBatch(selected, overrideTagId, fallbackTagName, strategy);
            // 按事务返回的结果更新页面，并通知题库刷新标签。
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                setBusy(false, null);
                sendBroadcast(new Intent("TAG_DATA_CHANGED"));
                setResult(RESULT_OK);
                showCommitSummaryDialog(summary);
            });
        });
    }

    /** 把重复处理的单选项转换为数据库导入策略。 */
    private DatabaseHelper.DuplicateStrategy getSelectedDuplicateStrategy() {
        int checkedId = duplicateStrategyGroup.getCheckedRadioButtonId();
        if (checkedId == R.id.strategy_link) {
            return DatabaseHelper.DuplicateStrategy.LINK_TAG_ONLY;
        }
        if (checkedId == R.id.strategy_overwrite) {
            return DatabaseHelper.DuplicateStrategy.OVERWRITE;
        }
        return DatabaseHelper.DuplicateStrategy.SKIP;
    }

    /** 根据事务返回的统计显示导入结果，并提供相应的题库入口。 */
    private void showCommitSummaryDialog(DatabaseHelper.ImportCommitSummary summary) {
        StringBuilder message = new StringBuilder();
        message.append("新增题目：").append(summary.getInsertedCount()).append(" 道\n");
        if (summary.getOverwrittenCount() > 0) {
            message.append("覆盖更新：").append(summary.getOverwrittenCount()).append(" 道\n");
        }
        if (summary.getLinkedOnlyCount() > 0) {
            message.append("仅补关联标签：").append(summary.getLinkedOnlyCount()).append(" 道\n");
        }
        if (summary.getSkippedDuplicateCount() > 0) {
            message.append("跳过重复：").append(summary.getSkippedDuplicateCount()).append(" 道\n");
        }
        if (!summary.getCreatedTags().isEmpty()) {
            message.append("自动新建标签：").append(android.text.TextUtils.join("、", summary.getCreatedTags()));
        }

        new AlertDialog.Builder(this)
                .setTitle("导入完成")
                .setMessage(message.toString().trim())
                .setCancelable(false)
                .setPositiveButton("完成", (d, w) -> finish())
                .setNegativeButton("继续导入", (d, w) -> {
                    loadTargetTags(targetTagSpinner.getSelectedItemPosition() > 0
                            && targetTagSpinner.getSelectedItemPosition() - 1 < tagList.size()
                            ? tagList.get(targetTagSpinner.getSelectedItemPosition() - 1).getId()
                            : -1);
                    flagCurrentPreviewAfterCommit();
                })
                .show();
    }

    /** 导入后重新检查当前预览中的重复项，更新列表提示。 */
    private void flagCurrentPreviewAfterCommit() {
        ioExecutor.execute(() -> {
            flagDuplicates(lastParseResult);
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    updatePreviewState();
                    previewAdapter.notifyDataSetChanged();
                }
            });
        });
    }

    /** 从导入页新建目标标签，成功后刷新并定位该标签。 */
    private void showCreateTagDialog() {
        final EditText input = new EditText(this);
        input.setHint("输入新标签名称");
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad, pad, pad);

        new AlertDialog.Builder(this)
                .setTitle("新建目标标签")
                .setView(input)
                .setPositiveButton("确定", (dialog, which) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty() || "全部".equals(name)) {
                        Toast.makeText(this, "请输入有效的标签名称", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    long tagId = dbHelper.createOrGetTag(name);
                    if (tagId != -1) {
                        loadTargetTags(tagId);
                        sendBroadcast(new Intent("TAG_DATA_CHANGED"));
                        Toast.makeText(this, "已选择标签「" + name + "」", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, "创建标签失败", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** 显示本次解析错误，帮助用户定位需要修改的输入。 */
    private void showErrorsDialog() {
        if (lastParseResult == null || lastParseResult.getErrors().isEmpty()) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        List<String> errors = lastParseResult.getErrors();
        for (int i = 0; i < errors.size(); i++) {
            if (i > 0) {
                sb.append("\n\n");
            }
            sb.append(i + 1).append(". ").append(errors.get(i));
        }
        new AlertDialog.Builder(this)
                .setTitle("解析异常明细（共 " + errors.size() + " 条）")
                .setMessage(sb.toString())
                .setPositiveButton("知道了", null)
                .show();
    }

    /** 显示该预览题的题干、选项、答案和导入提示。 */
    private void showQuestionDetailDialog(ImportedQuestion item) {
        StringBuilder sb = new StringBuilder();
        sb.append("题型：").append(item.getTypeString()).append("\n");
        if (item.getSourceTagName() != null) {
            sb.append("文件内标签：").append(item.getSourceTagName()).append("\n");
        }
        if (item.isDuplicate()) {
            sb.append("状态：本批或本地有相同题干。题型或选项不同会分别保留\n");
        }
        sb.append("\n题干：\n").append(item.getQuestionText()).append("\n");
        if (!item.getOptions().isEmpty()) {
            sb.append("\n选项：\n");
            for (int i = 0; i < item.getOptions().size(); i++) {
                char letter = (char) ('A' + i);
                sb.append(letter).append(". ").append(item.getOptions().get(i)).append("\n");
            }
        }
        sb.append("\n答案：\n").append(item.getAnswer());
        if (!item.getExplanation().isEmpty()) {
            sb.append("\n\n解析：\n").append(item.getExplanation());
        }
        if (!item.getKnowledgePoint().isEmpty()) {
            sb.append("\n\n知识点：").append(item.getKnowledgePoint());
        }

        new AlertDialog.Builder(this)
                .setTitle("题目预览")
                .setMessage(sb.toString())
                .setPositiveButton("关闭", null)
                .show();
    }

    /** 模板预览跟随 RadioGroup 的选中项。填入和复制直接读取预览文字，使用同一份内容。 */
    private void showTemplateDialog() {
        final String[] templates = {
                ImportTemplates.TXT_TEMPLATE,
                ImportTemplates.CSV_TEMPLATE,
                ImportTemplates.JSON_TEMPLATE
        };
        float density = getResources().getDisplayMetrics().density;
        int pad = (int) (16 * density);

        android.widget.LinearLayout container = new android.widget.LinearLayout(this);
        container.setOrientation(android.widget.LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, 0);

        RadioGroup formatGroup = new RadioGroup(this);
        formatGroup.setOrientation(RadioGroup.HORIZONTAL);
        String[] shortNames = {"TXT 文本", "CSV 表格", "JSON 题库"};
        for (int i = 0; i < shortNames.length; i++) {
            android.widget.RadioButton rb = new android.widget.RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(shortNames[i]);
            rb.setTextSize(13);
            rb.setTag(templates[i]);
            formatGroup.addView(rb);
        }
        container.addView(formatGroup);

        ScrollView scrollView = new ScrollView(this);
        android.widget.LinearLayout.LayoutParams scrollParams = new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                (int) (260 * density));
        scrollParams.topMargin = (int) (8 * density);
        scrollView.setLayoutParams(scrollParams);

        TextView codeView = new TextView(this);
        codeView.setTypeface(Typeface.MONOSPACE);
        codeView.setTextSize(12);
        codeView.setTextIsSelectable(true);
        scrollView.addView(codeView);
        container.addView(scrollView);

        formatGroup.setOnCheckedChangeListener((group, checkedId) -> {
            View selected = group.findViewById(checkedId);
            if (selected != null) {
                codeView.setText((String) selected.getTag());
            }
        });
        formatGroup.check(formatGroup.getChildAt(0).getId());

        new AlertDialog.Builder(this)
                .setTitle("示例模板")
                .setView(container)
                .setPositiveButton("填入粘贴框", (d, w) -> {
                    setInputCollapsed(false);
                    pasteInput.setText(codeView.getText().toString());
                    Toast.makeText(this, "已填入模板，点击「本地规则解析」即可预览", Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("复制模板", (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("ExamAPP模板", codeView.getText().toString()));
                        Toast.makeText(this, "模板已复制到剪贴板", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    /** 控制文件和粘贴输入区的折叠状态及按钮文字。 */
    private void setInputCollapsed(boolean collapsed) {
        inputCollapsed = collapsed;
        inputBody.setVisibility(collapsed ? View.GONE : View.VISIBLE);
        toggleInputButton.setText(collapsed ? "展开" : "收起");
    }

    /** 导入处理期间锁定相关操作，刷新进度和当前状态提示。 */
    private void setBusy(boolean busy, String statusMessage) {
        isBusy = busy;
        loadingBar.setVisibility(busy ? View.VISIBLE : View.GONE);
        if (busy) {
            emptyHintText.setVisibility(View.GONE);
        } else if (previewItems.isEmpty()) {
            emptyHintText.setVisibility(View.VISIBLE);
        }
        pickFileButton.setEnabled(!busy);
        parseLocalButton.setEnabled(!busy);
        parseAiButton.setEnabled(!busy);
        createTagButton.setEnabled(!busy);
        if (statusMessage != null && !statusMessage.isEmpty()) {
            previewSummaryText.setText(statusMessage);
        }
        updateSelectionCounts();
    }

    /**
     * 通过内容解析器从系统文档 URI 读取文件。
     * 读取过程中累计字节数，超过 15 MiB 时抛出异常并关闭输入流。
     */
    private byte[] readUriBytes(Uri uri) throws IOException {
        try (InputStream is = getContentResolver().openInputStream(uri)) {
            if (is == null) {
                throw new IOException("无法打开选中的文件");
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = is.read(buffer)) != -1) {
                total += read;
                if (total > MAX_IMPORT_FILE_BYTES) {
                    throw new IOException("文件过大，请选择 15MB 以内的文件");
                }
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }

    /** 查询系统文档的显示名称，供格式识别和默认标签推断。 */
    private String queryDisplayName(Uri uri) {
        if ("file".equalsIgnoreCase(uri.getScheme())) {
            return uri.getLastPathSegment();
        }
        try (Cursor cursor = getContentResolver().query(
                uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getString(0);
            }
        } catch (Exception ignored) {
        }
        return uri.getLastPathSegment();
    }
}
