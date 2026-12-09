package com.example.examapp;

import android.content.Context;
import android.content.ContextWrapper;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.example.examapp.database.DatabaseHelper;
import com.example.examapp.importer.ImportedQuestion;
import com.example.examapp.model.Question;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class ImportQuestionsDatabaseTest {

    /** 验证三种重复策略、多标签关联以及含逗号选项在数据库中可正常保存。 */
    @Test
    public void batchImportSupportsAllDuplicateStrategiesMultiTagAndCommaOptions() throws Exception {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File dbFile = File.createTempFile("examapp-import-test-", ".db", app.getCacheDir());
        Context isolatedContext = new ContextWrapper(app) {
            /** 让被测帮助对象使用测试专用数据库文件。 */
            @Override
            public File getDatabasePath(String name) {
                return dbFile;
            }
        };

        try (DatabaseHelper db = new DatabaseHelper(isolatedContext)) {
            ImportedQuestion q1 = new ImportedQuestion();
            q1.setQuestionText("导入单选_含逗号选项");
            q1.setQuestionType(0);
            q1.setOptions(Arrays.asList("选项A, 逗号", "选项B", "选项C", "选项D", "选项E"));
            q1.setAnswer("选项A, 逗号");
            q1.setExplanation("原解析");
            q1.setKnowledgePoint("原知识点");
            q1.setSourceTagName("导入标签甲");

            ImportedQuestion q1SecondTag = new ImportedQuestion();
            q1SecondTag.setQuestionText("导入单选_含逗号选项");
            q1SecondTag.setQuestionType(0);
            q1SecondTag.setOptions(Arrays.asList("选项A, 逗号", "选项B", "选项C", "选项D", "选项E"));
            q1SecondTag.setAnswer("选项A, 逗号");
            q1SecondTag.setSourceTagName("导入标签乙");

            DatabaseHelper.ImportCommitSummary firstSummary = db.importQuestionsBatch(
                    Arrays.asList(q1, q1SecondTag),
                    null,
                    null,
                    DatabaseHelper.DuplicateStrategy.SKIP);
            assertEquals(1, firstSummary.getInsertedCount());
            assertEquals(2, firstSummary.getCreatedTags().size());

            Set<String> existing = db.findExistingQuestionTexts(
                    Arrays.asList("导入单选_含逗号选项", "不存在的题目"));
            assertTrue(existing.contains("导入单选_含逗号选项"));
            assertEquals(1, existing.size());

            // 1. SKIP 策略
            DatabaseHelper.ImportCommitSummary skipSummary = db.importQuestionsBatch(
                    Collections.singletonList(q1),
                    null,
                    "导入标签丙",
                    DatabaseHelper.DuplicateStrategy.SKIP);
            assertEquals(1, skipSummary.getSkippedDuplicateCount());

            // 2. LINK_TAG_ONLY 策略
            ImportedQuestion linkItem = new ImportedQuestion();
            linkItem.setQuestionText("导入单选_含逗号选项");
            linkItem.setQuestionType(0);
            linkItem.setOptions(q1.getOptions());
            linkItem.setAnswer("选项B");
            long tagBingId = db.createOrGetTag("导入标签丙");
            DatabaseHelper.ImportCommitSummary linkSummary = db.importQuestionsBatch(
                    Collections.singletonList(linkItem),
                    tagBingId,
                    null,
                    DatabaseHelper.DuplicateStrategy.LINK_TAG_ONLY);
            assertEquals(1, linkSummary.getLinkedOnlyCount());
            List<Question> bingQuestions = db.getQuestionsByTagId(tagBingId);
            assertEquals(1, bingQuestions.size());
            assertEquals("选项A, 逗号", bingQuestions.get(0).getAnswer());
            assertEquals(5, bingQuestions.get(0).getOptions().size());

            // 3. OVERWRITE 策略
            ImportedQuestion overwriteItem = new ImportedQuestion();
            overwriteItem.setQuestionText("导入单选_含逗号选项");
            overwriteItem.setQuestionType(0);
            overwriteItem.setOptions(q1.getOptions());
            overwriteItem.setAnswer("选项E");
            overwriteItem.setExplanation("新解析");
            DatabaseHelper.ImportCommitSummary overwriteSummary = db.importQuestionsBatch(
                    Collections.singletonList(overwriteItem),
                    tagBingId,
                    null,
                    DatabaseHelper.DuplicateStrategy.OVERWRITE);
            assertEquals(1, overwriteSummary.getOverwrittenCount());
            List<Question> updated = db.getQuestionsByTagId(tagBingId);
            assertEquals("选项E", updated.get(0).getAnswer());
            assertEquals("新解析", updated.get(0).getExplanation());

            // A shared stem can describe different questions, even under overwrite.
            String sharedStem = "以下说法正确的是？";
            q1.setQuestionText(sharedStem);
            q1SecondTag.setQuestionText(sharedStem);
            q1SecondTag.setAnswer("选项C");
            overwriteItem.setQuestionText(sharedStem);
            overwriteItem.setOptions(Arrays.asList("红", "蓝"));
            overwriteItem.setAnswer("蓝");
            List<ImportedQuestion> variants = Arrays.asList(q1, q1SecondTag, overwriteItem);
            DatabaseHelper.ImportCommitSummary variantsSummary = db.importQuestionsBatch(
                    variants, tagBingId, null, DatabaseHelper.DuplicateStrategy.OVERWRITE);
            assertEquals(3, variantsSummary.getInsertedCount());
            assertEquals(3, db.importQuestionsBatch(variants, tagBingId, null,
                    DatabaseHelper.DuplicateStrategy.SKIP).getSkippedDuplicateCount());
            assertEquals(4, db.getQuestionsByTagId(tagBingId).size());

            LinkedHashMap<String, List<Question>> grouped = db.getAllTaggedQuestionsGrouped();
            assertTrue(grouped.containsKey("导入标签甲"));
            assertTrue(grouped.containsKey("导入标签乙"));
            assertTrue(grouped.containsKey("导入标签丙"));
            assertEquals(25, db.getUntaggedQuestions().size());
        } finally {
            SQLiteDatabase.deleteDatabase(dbFile);
        }
    }

    /** 验证读取选项时保留 JSON 选项中的逗号和括号，并兼容旧文本。 */
    @Test
    public void parseOptionsHandlesCommasBracketsAndLegacyFallback() {
        List<String> parsedJson = DatabaseHelper.parseOptions("[\"A, B\",\"C [1]\",\"D \\\"quoted\\\"\"]");
        assertEquals(Arrays.asList("A, B", "C [1]", "D \"quoted\""), parsedJson);

        List<String> parsedLegacy = DatabaseHelper.parseOptions("[选项1, 选项2, 选项3]");
        assertEquals(Arrays.asList("选项1", "选项2", "选项3"), parsedLegacy);
    }
}
