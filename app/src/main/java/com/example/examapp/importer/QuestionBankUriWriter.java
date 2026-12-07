package com.example.examapp.importer;

import android.content.Context;
import android.net.Uri;

import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.model.Question;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

/**
 * 将本地题库通过 SAF Uri 写入 JSON 文件的共用辅助类。
 */
public final class QuestionBankUriWriter {

    private QuestionBankUriWriter() {
    }

    public static int exportToUri(Context context, DatabaseHelper dbHelper,
                                  long tagId, String tagName, Uri uri) throws IOException {
        if (context == null || dbHelper == null || uri == null) {
            throw new IOException("导出参数无效");
        }

        final String json;
        final int exportedCount;
        if (tagId <= 0 || "全部".equals(tagName)) {
            LinkedHashMap<String, List<Question>> grouped = dbHelper.getAllTaggedQuestionsGrouped();
            List<Question> untagged = dbHelper.getUntaggedQuestions();
            Set<Long> uniqueIds = new HashSet<>();
            for (List<Question> group : grouped.values()) {
                for (Question q : group) {
                    uniqueIds.add(q.getId());
                }
            }
            for (Question q : untagged) {
                uniqueIds.add(q.getId());
            }
            exportedCount = uniqueIds.size();
            json = QuestionBankExporter.exportAllTags(grouped, untagged);
        } else {
            List<Question> items = dbHelper.getQuestionsByTagId(tagId);
            exportedCount = items.size();
            json = QuestionBankExporter.exportSingleTag(tagName, items);
        }

        try (OutputStream out = context.getContentResolver().openOutputStream(uri)) {
            if (out == null) {
                throw new IOException("无法打开导出目标文件");
            }
            out.write(json.getBytes(StandardCharsets.UTF_8));
            out.flush();
        }
        return exportedCount;
    }
}
