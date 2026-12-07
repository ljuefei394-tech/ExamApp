package com.example.examapp.database;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.content.ContentValues;
import android.database.Cursor;
import android.text.TextUtils;
import android.util.Log;

import com.example.examapp.importer.ImportedQuestion;
import com.example.examapp.model.AiMessage;
import com.example.examapp.model.AiSession;
import com.example.examapp.model.BattleDetailItem;
import com.example.examapp.model.BattleHistoryRecord;
import com.example.examapp.model.Question;
import com.example.examapp.model.Tag;
import com.example.examapp.utils.Constants;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class DatabaseHelper extends SQLiteOpenHelper {
    private static final String TAG = "DatabaseHelper";
    private static final String DATABASE_NAME = "exam_app.db";
    private static final int DATABASE_VERSION = 6;
    private static final String QUESTION_BANK_ASSET = "xi_question_bank.json";
    private static final String DEFAULT_TAG_QUESTIONS_ASSET = "default_tag_questions.json";
    private final Context appContext;

    // 表名
    public static final String TABLE_QUESTIONS = "questions";
    public static final String TABLE_TAGS = "tags";
    public static final String TABLE_MISTAKES = "mistakes";
    public static final String TABLE_QUESTION_TAG = "question_tag";
    public static final String TABLE_USER = "user";
    public static final String COLUMN_USER_ID = "id";
    public static final String COLUMN_USERNAME = "username";
    public static final String COLUMN_CREATE_TIME = "create_time";
    public static final String TABLE_BATTLE_RECORD = "battle_record";
    public static final String COLUMN_RECORD_ID = "id";
    public static final String COLUMN_ROOM_ID = "room_id";
    public static final String COLUMN_PLAYER1_ID = "player1_id";
    public static final String COLUMN_PLAYER2_ID = "player2_id";
    public static final String COLUMN_PLAYER1_NAME = "player1_name";
    public static final String COLUMN_PLAYER2_NAME = "player2_name";
    public static final String COLUMN_WINNER_ID = "winner_id";
    public static final String COLUMN_PLAYER1_SCORE = "player1_score";
    public static final String COLUMN_PLAYER2_SCORE = "player2_score";
    public static final String COLUMN_PLAYER1_ACCURACY = "player1_accuracy";
    public static final String COLUMN_PLAYER2_ACCURACY = "player2_accuracy";
    public static final String COLUMN_START_TIME = "start_time";
    public static final String COLUMN_END_TIME = "end_time";
    public static final String COLUMN_TOTAL_QUESTIONS = "total_questions";
    public static final String TABLE_BATTLE_DETAIL = "battle_detail";
    public static final String TABLE_AI_SESSIONS = "ai_sessions";
    public static final String TABLE_AI_MESSAGES = "ai_messages";
    public static final String COLUMN_DETAIL_ID = "id";
    public static final String COLUMN_BATTLE_RECORD_ID = "battle_record_id";
    public static final String COLUMN_QUESTION_ID_FK = "question_id";
    public static final String COLUMN_PLAYER_ID = "player_id";
    public static final String COLUMN_SELECTED_ANSWER = "selected_answer";
    public static final String COLUMN_IS_CORRECT = "is_correct";
    public static final String COLUMN_ANSWER_TIME = "answer_time";
    public static final String COLUMN_TIME_COST = "time_cost";


    // 创建题目表
    private static final String CREATE_TABLE_QUESTIONS =
            "CREATE TABLE " + TABLE_QUESTIONS + " (" +
                    "_id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "question_text TEXT NOT NULL, " +
                    "question_type INTEGER DEFAULT 0, " + // 0:单选 1:多选 2:判断
                    "options TEXT, " + // JSON格式存储选项
                    "answer TEXT NOT NULL, " +
                    "explanation TEXT, " +
                    "knowledge_point TEXT, " +
                    "image_path TEXT, " +
                    "create_time INTEGER DEFAULT 0" +
                    ")";

    // 创建标签表
    private static final String CREATE_TABLE_TAGS =
            "CREATE TABLE " + TABLE_TAGS + " (" +
                    "_id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "tag_name TEXT NOT NULL UNIQUE, " +
                    "is_top INTEGER DEFAULT 0, " + // 是否置顶
                    "create_time INTEGER DEFAULT 0" +
                    ")";

    // 创建错题记录表
    private static final String CREATE_TABLE_MISTAKES =
            "CREATE TABLE " + TABLE_MISTAKES + " (" +
                    "_id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "question_id INTEGER NOT NULL, " +
                    "mistake_count INTEGER DEFAULT 1, " +
                    "last_mistake_time INTEGER DEFAULT 0, " +
                    "FOREIGN KEY(question_id) REFERENCES " + TABLE_QUESTIONS + "(_id)" +
                    ")";

    // 创建题目-标签关联表
    private static final String CREATE_TABLE_QUESTION_TAG =
            "CREATE TABLE " + TABLE_QUESTION_TAG + " (" +
                    "_id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "question_id INTEGER NOT NULL, " +
                    "tag_id INTEGER NOT NULL, " +
                    "FOREIGN KEY(question_id) REFERENCES " + TABLE_QUESTIONS + "(_id), " +
                    "FOREIGN KEY(tag_id) REFERENCES " + TABLE_TAGS + "(_id)" +
                    ")";

    private static final String CREATE_TABLE_AI_SESSIONS =
            "CREATE TABLE IF NOT EXISTS " + TABLE_AI_SESSIONS + " (" +
                    "_id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "source TEXT NOT NULL, " +
                    "question_id INTEGER DEFAULT -1, " +
                    "title TEXT NOT NULL, " +
                    "create_time INTEGER DEFAULT 0, " +
                    "update_time INTEGER DEFAULT 0, " +
                    "FOREIGN KEY(question_id) REFERENCES " + TABLE_QUESTIONS + "(_id)" +
                    ")";

    private static final String CREATE_TABLE_AI_MESSAGES =
            "CREATE TABLE IF NOT EXISTS " + TABLE_AI_MESSAGES + " (" +
                    "_id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "session_id INTEGER NOT NULL, " +
                    "role TEXT NOT NULL, " +
                    "content TEXT NOT NULL, " +
                    "score INTEGER DEFAULT -1, " +
                    "is_correct INTEGER DEFAULT -1, " +
                    "create_time INTEGER DEFAULT 0, " +
                    "question_references TEXT NOT NULL DEFAULT '[]', " +
                    "FOREIGN KEY(session_id) REFERENCES " + TABLE_AI_SESSIONS + "(_id)" +
                    ")";

    public DatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
        appContext = context.getApplicationContext();
    }

    // 创建用户表
    String createUserTable = "CREATE TABLE IF NOT EXISTS " + TABLE_USER + " (" +
            COLUMN_USER_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
            COLUMN_USERNAME + " TEXT UNIQUE NOT NULL, " +
            COLUMN_CREATE_TIME + " TIMESTAMP DEFAULT CURRENT_TIMESTAMP)";

    // 创建对战记录表
    String createBattleRecordTable = "CREATE TABLE IF NOT EXISTS " + TABLE_BATTLE_RECORD + " (" +
            COLUMN_RECORD_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
            COLUMN_ROOM_ID + " TEXT NOT NULL, " +
            COLUMN_PLAYER1_ID + " INTEGER NOT NULL, " +
            COLUMN_PLAYER2_ID + " INTEGER NOT NULL, " +
            COLUMN_PLAYER1_NAME + " TEXT DEFAULT '', " +
            COLUMN_PLAYER2_NAME + " TEXT DEFAULT '', " +
            COLUMN_WINNER_ID + " INTEGER, " +
            COLUMN_PLAYER1_SCORE + " INTEGER DEFAULT 0, " +
            COLUMN_PLAYER2_SCORE + " INTEGER DEFAULT 0, " +
            COLUMN_PLAYER1_ACCURACY + " REAL DEFAULT 0.0, " +
            COLUMN_PLAYER2_ACCURACY + " REAL DEFAULT 0.0, " +
            COLUMN_START_TIME + " INTEGER DEFAULT 0, " +
            COLUMN_END_TIME + " INTEGER DEFAULT 0, " +
            COLUMN_TOTAL_QUESTIONS + " INTEGER DEFAULT 0)";

    // 创建对战详情表
    String createBattleDetailTable = "CREATE TABLE IF NOT EXISTS " + TABLE_BATTLE_DETAIL + " (" +
            COLUMN_DETAIL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
            COLUMN_BATTLE_RECORD_ID + " INTEGER NOT NULL, " +
            COLUMN_QUESTION_ID_FK + " INTEGER NOT NULL, " +
            COLUMN_PLAYER_ID + " INTEGER NOT NULL, " +
            COLUMN_SELECTED_ANSWER + " TEXT, " +
            COLUMN_IS_CORRECT + " INTEGER DEFAULT 0, " +
            COLUMN_ANSWER_TIME + " INTEGER DEFAULT 0, " +
            COLUMN_TIME_COST + " INTEGER DEFAULT 0)";


    // 插入示例题目

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(CREATE_TABLE_QUESTIONS);
        db.execSQL(CREATE_TABLE_TAGS);
        db.execSQL(CREATE_TABLE_MISTAKES);
        db.execSQL(CREATE_TABLE_QUESTION_TAG);
        db.execSQL(createBattleDetailTable);
        db.execSQL(createBattleRecordTable);
        db.execSQL(createUserTable);
        createAiTables(db);
        // 插入默认标签
        insertDefaultTags(db);
        // 插入示例题目
        insertSampleQuestions(db);
        insertAssetQuestionBank(db);
        insertDefaultTagQuestions(db);
    }

    private void createAiTables(SQLiteDatabase db) {
        db.execSQL(CREATE_TABLE_AI_SESSIONS);
        db.execSQL(CREATE_TABLE_AI_MESSAGES);
    }

    private void insertDefaultTags(SQLiteDatabase db) {
        String[] defaultTags = {"全部", "Java", "Android", "算法", "数据结构"};
        for (String tag : defaultTags) {
            ContentValues values = new ContentValues();
            values.put("tag_name", tag);
            values.put("create_time", System.currentTimeMillis());
            db.insert(TABLE_TAGS, null, values);
        }
    }

    private void insertSampleQuestions(SQLiteDatabase db) {
        // ==================== 单选题 (5道) ====================
        
        // 单选题1
        ContentValues sq1 = new ContentValues();
        sq1.put("question_text", "Java中，哪个关键字用于定义类？");
        sq1.put("question_type", 0);
        sq1.put("options", "[\"class\",\"interface\",\"enum\",\"struct\"]");
        sq1.put("answer", "class");
        sq1.put("explanation", "Java中使用class关键字来定义一个类。");
        sq1.put("knowledge_point", "Java基础语法");
        sq1.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, sq1);

        // 单选题2
        ContentValues sq2 = new ContentValues();
        sq2.put("question_text", "Android中，以下哪个不是布局管理器？");
        sq2.put("question_type", 0);
        sq2.put("options", "[\"LinearLayout\",\"RelativeLayout\",\"GridLayout\",\"ListLayout\"]");
        sq2.put("answer", "ListLayout");
        sq2.put("explanation", "Android中没有ListLayout这个布局管理器，常用的布局有LinearLayout、RelativeLayout、GridLayout等。");
        sq2.put("knowledge_point", "Android布局");
        sq2.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, sq2);

        // 单选题3
        ContentValues sq3 = new ContentValues();
        sq3.put("question_text", "在数据结构中，栈的特点是？");
        sq3.put("question_type", 0);
        sq3.put("options", "[\"先进先出\",\"后进先出\",\"随机访问\",\"有序存储\"]");
        sq3.put("answer", "后进先出");
        sq3.put("explanation", "栈是一种后进先出（LIFO）的数据结构，最后进入的元素最先被取出。");
        sq3.put("knowledge_point", "数据结构-栈");
        sq3.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, sq3);

        // 单选题4
        ContentValues sq4 = new ContentValues();
        sq4.put("question_text", "以下哪种排序算法的平均时间复杂度为O(n log n)？");
        sq4.put("question_type", 0);
        sq4.put("options", "[\"冒泡排序\",\"选择排序\",\"快速排序\",\"插入排序\"]");
        sq4.put("answer", "快速排序");
        sq4.put("explanation", "快速排序的平均时间复杂度为O(n log n)，而冒泡、选择、插入排序的平均时间复杂度都是O(n²)。");
        sq4.put("knowledge_point", "算法-排序");
        sq4.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, sq4);

        // 单选题5
        ContentValues sq5 = new ContentValues();
        sq5.put("question_text", "Java中，以下哪个集合类是线程安全的？");
        sq5.put("question_type", 0);
        sq5.put("options", "[\"ArrayList\",\"HashMap\",\"Vector\",\"LinkedList\"]");
        sq5.put("answer", "Vector");
        sq5.put("explanation", "Vector是线程安全的集合类，它的方法都使用了synchronized关键字进行同步。");
        sq5.put("knowledge_point", "Java集合框架");
        sq5.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, sq5);

        // ==================== 多选题 (5道) ====================
        
        // 多选题1
        ContentValues mq1 = new ContentValues();
        mq1.put("question_text", "以下哪些是Java的基本数据类型？");
        mq1.put("question_type", 1);
        mq1.put("options", "[\"int\",\"String\",\"boolean\",\"float\",\"Object\"]");
        mq1.put("answer", "int,boolean,float");
        mq1.put("explanation", "Java的8种基本数据类型包括：byte、short、int、long、float、double、char、boolean。String和Object都是引用类型。");
        mq1.put("knowledge_point", "Java基础类型");
        mq1.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, mq1);

        // 多选题2
        ContentValues mq2 = new ContentValues();
        mq2.put("question_text", "Android中，以下哪些方式可以启动Activity？");
        mq2.put("question_type", 1);
        mq2.put("options", "[\"startActivity()\",\"startActivityForResult()\",\"startService()\",\"sendBroadcast()\"]");
        mq2.put("answer", "startActivity(),startActivityForResult()");
        mq2.put("explanation", "startActivity()和startActivityForResult()都可以启动Activity，startService()用于启动服务，sendBroadcast()用于发送广播。");
        mq2.put("knowledge_point", "Android Activity");
        mq2.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, mq2);

        // 多选题3
        ContentValues mq3 = new ContentValues();
        mq3.put("question_text", "以下哪些数据结构属于线性结构？");
        mq3.put("question_type", 1);
        mq3.put("options", "[\"数组\",\"链表\",\"树\",\"图\",\"栈\"]");
        mq3.put("answer", "数组,链表,栈");
        mq3.put("explanation", "线性结构包括数组、链表、栈、队列等。树和图属于非线性结构。");
        mq3.put("knowledge_point", "数据结构分类");
        mq3.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, mq3);

        // 多选题4
        ContentValues mq4 = new ContentValues();
        mq4.put("question_text", "以下哪些是常见的查找算法？");
        mq4.put("question_type", 1);
        mq4.put("options", "[\"顺序查找\",\"二分查找\",\"哈希查找\",\"深度优先搜索\",\"广度优先搜索\"]");
        mq4.put("answer", "顺序查找,二分查找,哈希查找");
        mq4.put("explanation", "顺序查找、二分查找、哈希查找都是查找算法。深度优先搜索和广度优先搜索是图的遍历算法。");
        mq4.put("knowledge_point", "算法-查找");
        mq4.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, mq4);

        // 多选题5
        ContentValues mq5 = new ContentValues();
        mq5.put("question_text", "Java中，以下哪些关键字可以用于访问控制？");
        mq5.put("question_type", 1);
        mq5.put("options", "[\"public\",\"private\",\"protected\",\"static\",\"final\"]");
        mq5.put("answer", "public,private,protected");
        mq5.put("explanation", "public、private、protected是访问控制修饰符。static表示静态，final表示最终，它们不是访问控制修饰符。");
        mq5.put("knowledge_point", "Java访问控制");
        mq5.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, mq5);

        // ==================== 判断题 (5道) ====================
        
        // 判断题1
        ContentValues tq1 = new ContentValues();
        tq1.put("question_text", "Java中的字符串是不可变的。");
        tq1.put("question_type", 2);
        tq1.put("options", "[\"正确\",\"错误\"]");
        tq1.put("answer", "正确");
        tq1.put("explanation", "Java中的String对象是不可变的，一旦创建就不能修改。对字符串的任何修改都会创建新的String对象。");
        tq1.put("knowledge_point", "Java字符串");
        tq1.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, tq1);

        // 判断题2
        ContentValues tq2 = new ContentValues();
        tq2.put("question_text", "Android的Activity可以在没有声明的情况下直接使用。");
        tq2.put("question_type", 2);
        tq2.put("options", "[\"正确\",\"错误\"]");
        tq2.put("answer", "错误");
        tq2.put("explanation", "所有Activity必须在AndroidManifest.xml文件中声明后才能使用，否则会抛出异常。");
        tq2.put("knowledge_point", "Android Manifest");
        tq2.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, tq2);

        // 判断题3
        ContentValues tq3 = new ContentValues();
        tq3.put("question_text", "二叉树的每个节点最多只能有两个子节点。");
        tq3.put("question_type", 2);
        tq3.put("options", "[\"正确\",\"错误\"]");
        tq3.put("answer", "正确");
        tq3.put("explanation", "二叉树的定义就是每个节点最多有两个子节点，分别称为左子节点和右子节点。");
        tq3.put("knowledge_point", "数据结构-二叉树");
        tq3.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, tq3);

        // 判断题4
        ContentValues tq4 = new ContentValues();
        tq4.put("question_text", "快速排序是一种稳定的排序算法。");
        tq4.put("question_type", 2);
        tq4.put("options", "[\"正确\",\"错误\"]");
        tq4.put("answer", "错误");
        tq4.put("explanation", "快速排序是不稳定的排序算法，因为在分区过程中可能会改变相同元素的相对位置。");
        tq4.put("knowledge_point", "算法稳定性");
        tq4.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, tq4);

        // 判断题5
        ContentValues tq5 = new ContentValues();
        tq5.put("question_text", "Java接口中的所有方法默认都是public abstract的。");
        tq5.put("question_type", 2);
        tq5.put("options", "[\"正确\",\"错误\"]");
        tq5.put("answer", "正确");
        tq5.put("explanation", "在Java 8之前，接口中的所有方法默认都是public abstract的。Java 8之后可以有default方法和static方法，但抽象方法仍然是public的。");
        tq5.put("knowledge_point", "Java接口");
        tq5.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, tq5);

        // ==================== 填空题 (5道) ====================
        
        // 填空题1
        ContentValues fq1 = new ContentValues();
        fq1.put("question_text", "Java程序的入口方法是______。");
        fq1.put("question_type", 3);
        fq1.put("options", "[]");
        fq1.put("answer", "main");
        fq1.put("explanation", "Java程序的入口方法是main方法，其签名为：public static void main(String[] args)");
        fq1.put("knowledge_point", "Java程序结构");
        fq1.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, fq1);

        // 填空题2
        ContentValues fq2 = new ContentValues();
        fq2.put("question_text", "Android中，用于显示文本的视图组件是______。");
        fq2.put("question_type", 3);
        fq2.put("options", "[]");
        fq2.put("answer", "TextView");
        fq2.put("explanation", "TextView是Android中用于显示文本内容的基本视图组件。");
        fq2.put("knowledge_point", "Android UI组件");
        fq2.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, fq2);

        // 填空题3
        ContentValues fq3 = new ContentValues();
        fq3.put("question_text", "在链表中，每个节点包含数据域和______域。");
        fq3.put("question_type", 3);
        fq3.put("options", "[]");
        fq3.put("answer", "指针");
        fq3.put("explanation", "链表中的每个节点包含两部分：数据域（存储数据）和指针域（存储下一个节点的地址）。");
        fq3.put("knowledge_point", "数据结构-链表");
        fq3.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, fq3);

        // 填空题4
        ContentValues fq4 = new ContentValues();
        fq4.put("question_text", "二分查找算法要求数据必须是______的。");
        fq4.put("question_type", 3);
        fq4.put("options", "[]");
        fq4.put("answer", "有序");
        fq4.put("explanation", "二分查找的前提条件是数据必须是有序的，这样才能通过比较中间值来确定查找范围。");
        fq4.put("knowledge_point", "算法-二分查找");
        fq4.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, fq4);

        // 填空题5
        ContentValues fq5 = new ContentValues();
        fq5.put("question_text", "Java中，继承使用的关键字是______。");
        fq5.put("question_type", 3);
        fq5.put("options", "[]");
        fq5.put("answer", "extends");
        fq5.put("explanation", "Java中使用extends关键字来实现类的继承关系。");
        fq5.put("knowledge_point", "Java继承");
        fq5.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, fq5);

        // ==================== 问答题 (5道) ====================
        
        // 问答题1
        ContentValues aq1 = new ContentValues();
        aq1.put("question_text", "请简述Java中重载(Overload)和重写(Override)的区别。");
        aq1.put("question_type", 4);
        aq1.put("options", "[]");
        aq1.put("answer", "重载发生在同一个类中，方法名相同但参数列表不同；重写发生在父子类之间，方法名、参数列表、返回类型都相同。重载是编译时多态，重写是运行时多态。");
        aq1.put("explanation", "重载和重写是多态的两种实现方式，主要区别在于发生的位置和方法签名的要求不同。");
        aq1.put("knowledge_point", "Java面向对象");
        aq1.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, aq1);

        // 问答题2
        ContentValues aq2 = new ContentValues();
        aq2.put("question_text", "请说明Android中Activity的生命周期方法有哪些？");
        aq2.put("question_type", 4);
        aq2.put("options", "[]");
        aq2.put("answer", "onCreate()、onStart()、onResume()、onPause()、onStop()、onDestroy()、onRestart()");
        aq2.put("explanation", "Activity的完整生命周期包括这7个回调方法，它们在Activity的不同状态时被系统调用。");
        aq2.put("knowledge_point", "Android生命周期");
        aq2.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, aq2);

        // 问答题3
        ContentValues aq3 = new ContentValues();
        aq3.put("question_text", "什么是哈希表？请简述其工作原理。");
        aq3.put("question_type", 4);
        aq3.put("options", "[]");
        aq3.put("answer", "哈希表是一种基于键值对存储的数据结构，通过哈希函数将键映射到数组中的位置，从而实现快速查找、插入和删除操作。当发生哈希冲突时，通常使用链地址法或开放地址法来解决。");
        aq3.put("explanation", "哈希表通过哈希函数实现O(1)的平均时间复杂度，是重要的数据结构之一。");
        aq3.put("knowledge_point", "数据结构-哈希表");
        aq3.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, aq3);

        // 问答题4
        ContentValues aq4 = new ContentValues();
        aq4.put("question_text", "请解释什么是递归算法，并举例说明其优缺点。");
        aq4.put("question_type", 4);
        aq4.put("options", "[]");
        aq4.put("answer", "递归是函数直接或间接调用自身的算法。优点：代码简洁、易于理解，适合解决分治问题。缺点：可能导致栈溢出、性能较低（重复计算）、空间复杂度高。例如：斐波那契数列、阶乘计算都可以用递归实现。");
        aq4.put("explanation", "递归是一种重要的算法思想，但需要注意终止条件和性能问题。");
        aq4.put("knowledge_point", "算法-递归");
        aq4.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, aq4);

        // 问答题5
        ContentValues aq5 = new ContentValues();
        aq5.put("question_text", "Java中abstract类和interface有什么区别？");
        aq5.put("question_type", 4);
        aq5.put("options", "[]");
        aq5.put("answer", "1)abstract类可以有构造方法，interface不能；2)abstract类可以有成员变量，interface只能有常量；3)一个类只能继承一个abstract类，但可以实现多个interface；4)abstract类可以有普通方法，interface在Java 8之前只能有抽象方法；5)设计层面上，abstract类是对事物的抽象，interface是对行为的抽象。");
        aq5.put("explanation", "abstract类和interface都是实现抽象的方式，但在使用场景和设计思想上有明显区别。");
        aq5.put("knowledge_point", "Java抽象设计");
        aq5.put("create_time", System.currentTimeMillis());
        db.insert(TABLE_QUESTIONS, null, aq5);
    }

    private void insertAssetQuestionBank(SQLiteDatabase db) {
        try {
            JSONObject payload = new JSONObject(readAssetText(QUESTION_BANK_ASSET));
            String tagName = payload.optString("tagName", QUESTION_BANK_ASSET);
            importQuestionBankForTag(db, tagName, payload.optJSONArray("questions"));
        } catch (Exception e) {
            Log.e(TAG, "Failed to import asset question bank", e);
        }
    }

    private void insertDefaultTagQuestions(SQLiteDatabase db) {
        try {
            JSONObject payload = new JSONObject(readAssetText(DEFAULT_TAG_QUESTIONS_ASSET));
            JSONArray tagBanks = payload.optJSONArray("tagBanks");
            if (tagBanks == null) {
                return;
            }
            for (int i = 0; i < tagBanks.length(); i++) {
                JSONObject bank = tagBanks.optJSONObject(i);
                if (bank == null) {
                    continue;
                }
                String tagName = bank.optString("tagName", "").trim();
                importQuestionBankForTag(db, tagName, bank.optJSONArray("questions"));
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to import default tag questions", e);
        }
    }

    private void importQuestionBankForTag(SQLiteDatabase db, String tagName, JSONArray questions) {
        if (tagName == null || tagName.isEmpty() || questions == null) {
            return;
        }

        long tagId = getOrCreateTag(db, tagName);
        for (int i = 0; i < questions.length(); i++) {
            JSONObject item = questions.optJSONObject(i);
            if (item == null) {
                continue;
            }

            String questionText = item.optString("questionText", "").trim();
            String answer = item.optString("answer", "").trim();
            if (questionText.isEmpty() || answer.isEmpty()) {
                continue;
            }

            long questionId = getQuestionIdByText(db, questionText);
            if (questionId == -1) {
                ContentValues values = new ContentValues();
                values.put("question_text", questionText);
                values.put("question_type", item.optInt("questionType", 0));
                JSONArray options = item.optJSONArray("options");
                values.put("options", options == null ? "[]" : options.toString());
                values.put("answer", answer);
                values.put("explanation", item.optString("explanation", ""));
                values.put("knowledge_point", item.optString("knowledgePoint", ""));
                values.put("create_time", System.currentTimeMillis());
                questionId = db.insert(TABLE_QUESTIONS, null, values);
            }

            if (questionId != -1 && tagId != -1) {
                insertQuestionTagIfAbsent(db, questionId, tagId);
            }
        }
    }

    private String readAssetText(String assetName) throws Exception {
        StringBuilder builder = new StringBuilder();
        try (InputStream inputStream = appContext.getAssets().open(assetName);
             BufferedReader reader = new BufferedReader(
                     new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line);
            }
        }
        return builder.toString();
    }

    private long getOrCreateTag(SQLiteDatabase db, String tagName) {
        long tagId = getTagIdByName(db, tagName);
        if (tagId != -1) {
            return tagId;
        }

        ContentValues values = new ContentValues();
        values.put("tag_name", tagName);
        values.put("create_time", System.currentTimeMillis());
        return db.insert(TABLE_TAGS, null, values);
    }

    private long getTagIdByName(SQLiteDatabase db, String tagName) {
        Cursor cursor = db.query(TABLE_TAGS, new String[]{"_id"},
                "tag_name=?", new String[]{tagName}, null, null, null, "1");
        try {
            return cursor.moveToFirst() ? cursor.getLong(0) : -1;
        } finally {
            cursor.close();
        }
    }

    private long getQuestionIdByText(SQLiteDatabase db, String questionText) {
        Cursor cursor = db.query(TABLE_QUESTIONS, new String[]{"_id"},
                "question_text=?", new String[]{questionText}, null, null, null, "1");
        try {
            return cursor.moveToFirst() ? cursor.getLong(0) : -1;
        } finally {
            cursor.close();
        }
    }

    private void insertQuestionTagIfAbsent(SQLiteDatabase db, long questionId, long tagId) {
        Cursor cursor = db.query(TABLE_QUESTION_TAG, new String[]{"_id"},
                "question_id=? AND tag_id=?",
                new String[]{String.valueOf(questionId), String.valueOf(tagId)},
                null, null, null, "1");
        try {
            if (cursor.moveToFirst()) {
                return;
            }
        } finally {
            cursor.close();
        }

        ContentValues values = new ContentValues();
        values.put("question_id", questionId);
        values.put("tag_id", tagId);
        db.insert(TABLE_QUESTION_TAG, null, values);
    }

    // ======================== 对战相关方法 ========================

    /**
     * 根据用户名查询用户
     */
    public Cursor getUserByUsername(String username) {
        SQLiteDatabase db = getReadableDatabase();
        return db.query(TABLE_USER, null, COLUMN_USERNAME + "=?",
                new String[]{username}, null, null, null);
    }

    /**
     * 插入新用户
     */
    public long insertUser(String username) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_USERNAME, username);
        return db.insert(TABLE_USER, null, values);
    }

    /**
     * 根据题目ID列表查询题目（用于对战）
     */
    public Cursor getQuestionsByIds(java.util.List<Integer> ids) {
        if (ids == null || ids.isEmpty()) return null;
        SQLiteDatabase db = getReadableDatabase();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(ids.get(i));
        }
        return db.rawQuery("SELECT * FROM " + TABLE_QUESTIONS +
                " WHERE _id IN (" + sb.toString() + ")", null);
    }

    /**
     * 随机获取指定数量的题目（按题型过滤），默认只取单选/多选/判断（0,1,2）
     */
    public Map<Integer, Integer> getQuestionCountsByType(String tagFilter) {
        String filter = questionTagFilter(tagFilter);
        Map<Integer, Integer> counts = new HashMap<>();
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT question_type, COUNT(*) FROM " + TABLE_QUESTIONS
                        + " WHERE 1=1" + filter + " GROUP BY question_type", null)) {
            while (cursor.moveToNext()) counts.put(cursor.getInt(0), cursor.getInt(1));
        }
        return counts;
    }

    public List<Tag> getSelectableTags() {
        List<Tag> tags = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(TABLE_TAGS,
                new String[]{"_id", "tag_name", "is_top"}, "tag_name <> ?", new String[]{"全部"},
                null, null, "is_top DESC, create_time DESC")) {
            while (cursor.moveToNext()) {
                Tag tag = new Tag();
                tag.setId(cursor.getLong(0));
                tag.setTagName(cursor.getString(1));
                tag.setTop(cursor.getInt(2) != 0);
                tags.add(tag);
            }
        }
        return tags;
    }

    public Cursor getRandomQuestions(int count, String typeFilter) {
        return getRandomQuestions(count, typeFilter, null);
    }

    public Cursor getRandomQuestions(int count, String typeFilter, String tagFilter) {
        String types = typeFilter == null || typeFilter.isEmpty() ? "0,1,2" : typeFilter;
        if (!types.matches("[012](,[012])*")) throw new IllegalArgumentException("Invalid question types");
        String sql = "SELECT * FROM " + TABLE_QUESTIONS + " WHERE question_type IN (" + types + ")";
        return getReadableDatabase().rawQuery(sql + questionTagFilter(tagFilter) + " ORDER BY RANDOM() LIMIT ?",
                new String[]{String.valueOf(count)});
    }

    private String questionTagFilter(String tagFilter) {
        if (tagFilter == null || tagFilter.isEmpty()) return "";
        if (!tagFilter.matches("[0-9]+(,[0-9]+)*")) throw new IllegalArgumentException("Invalid tag ids");
        return " AND _id IN (SELECT question_id FROM " + TABLE_QUESTION_TAG + " WHERE tag_id IN (" + tagFilter + "))";
    }

    /**
     * 创建对战记录
     */
    public long insertBattleRecord(String roomId, int player1Id, int player2Id,
                                   String player1Name, String player2Name, int totalQuestions) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_ROOM_ID, roomId);
        values.put(COLUMN_PLAYER1_ID, player1Id);
        values.put(COLUMN_PLAYER2_ID, player2Id);
        values.put(COLUMN_PLAYER1_NAME, player1Name);
        values.put(COLUMN_PLAYER2_NAME, player2Name);
        values.put(COLUMN_START_TIME, System.currentTimeMillis());
        values.put(COLUMN_TOTAL_QUESTIONS, totalQuestions);
        return db.insert(TABLE_BATTLE_RECORD, null, values);
    }

    /**
     * 更新对战中player2的信息
     */
    public void updateBattleRecordPlayer2(long recordId, int player2Id) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_PLAYER2_ID, player2Id);
        db.update(TABLE_BATTLE_RECORD, values, COLUMN_RECORD_ID + "=?",
                new String[]{String.valueOf(recordId)});
    }

    /**
     * 插入对战答题详情
     */
    public void insertBattleDetail(long battleRecordId, int questionId, int playerId,
                                   String selectedAnswer, boolean isCorrect, long timeCost) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_BATTLE_RECORD_ID, battleRecordId);
        values.put(COLUMN_QUESTION_ID_FK, questionId);
        values.put(COLUMN_PLAYER_ID, playerId);
        values.put(COLUMN_SELECTED_ANSWER, selectedAnswer);
        values.put(COLUMN_IS_CORRECT, isCorrect ? 1 : 0);
        values.put(COLUMN_ANSWER_TIME, System.currentTimeMillis());
        values.put(COLUMN_TIME_COST, timeCost);
        db.insert(TABLE_BATTLE_DETAIL, null, values);
    }

    /**
     * 更新对战结果（结束时调用）
     */
    public void updateBattleResult(long recordId, int winnerId, int player1Score,
                                   int player2Score, double player1Accuracy, double player2Accuracy,
                                   String player1Name, String player2Name) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_WINNER_ID, winnerId);
        values.put(COLUMN_PLAYER1_SCORE, player1Score);
        values.put(COLUMN_PLAYER2_SCORE, player2Score);
        values.put(COLUMN_PLAYER1_ACCURACY, player1Accuracy);
        values.put(COLUMN_PLAYER2_ACCURACY, player2Accuracy);
        values.put(COLUMN_PLAYER1_NAME, player1Name);
        values.put(COLUMN_PLAYER2_NAME, player2Name);
        values.put(COLUMN_END_TIME, System.currentTimeMillis());
        db.update(TABLE_BATTLE_RECORD, values, COLUMN_RECORD_ID + "=?",
                new String[]{String.valueOf(recordId)});
    }

    /**
     * 根据用户ID查询对战记录
     */
    public Cursor getBattleRecordsByUserId(int userId) {
        SQLiteDatabase db = getReadableDatabase();
        return db.rawQuery(
                "SELECT * FROM " + TABLE_BATTLE_RECORD +
                        " WHERE " + COLUMN_PLAYER1_ID + "=? OR " + COLUMN_PLAYER2_ID + "=?" +
                        " ORDER BY " + COLUMN_START_TIME + " DESC",
                new String[]{String.valueOf(userId), String.valueOf(userId)});
    }

    public List<BattleHistoryRecord> getBattleHistoryRecords(int userId) {
        List<BattleHistoryRecord> records = new ArrayList<>();
        try (Cursor cursor = getBattleRecordsByUserId(userId)) {
            if (cursor == null) {
                return records;
            }
            int idxId = cursor.getColumnIndexOrThrow(COLUMN_RECORD_ID);
            int idxRoomId = cursor.getColumnIndexOrThrow(COLUMN_ROOM_ID);
            int idxPlayer1Id = cursor.getColumnIndexOrThrow(COLUMN_PLAYER1_ID);
            int idxPlayer2Id = cursor.getColumnIndexOrThrow(COLUMN_PLAYER2_ID);
            int idxPlayer1Name = cursor.getColumnIndexOrThrow(COLUMN_PLAYER1_NAME);
            int idxPlayer2Name = cursor.getColumnIndexOrThrow(COLUMN_PLAYER2_NAME);
            int idxWinnerId = cursor.getColumnIndexOrThrow(COLUMN_WINNER_ID);
            int idxPlayer1Score = cursor.getColumnIndexOrThrow(COLUMN_PLAYER1_SCORE);
            int idxPlayer2Score = cursor.getColumnIndexOrThrow(COLUMN_PLAYER2_SCORE);
            int idxPlayer1Acc = cursor.getColumnIndexOrThrow(COLUMN_PLAYER1_ACCURACY);
            int idxPlayer2Acc = cursor.getColumnIndexOrThrow(COLUMN_PLAYER2_ACCURACY);
            int idxStartTime = cursor.getColumnIndexOrThrow(COLUMN_START_TIME);
            int idxEndTime = cursor.getColumnIndexOrThrow(COLUMN_END_TIME);
            int idxTotalQuestions = cursor.getColumnIndexOrThrow(COLUMN_TOTAL_QUESTIONS);

            while (cursor.moveToNext()) {
                BattleHistoryRecord record = new BattleHistoryRecord();
                record.setId(cursor.getLong(idxId));
                record.setRoomId(cursor.getString(idxRoomId));
                record.setPlayer1Id(cursor.getInt(idxPlayer1Id));
                record.setPlayer2Id(cursor.getInt(idxPlayer2Id));
                record.setPlayer1Name(cursor.getString(idxPlayer1Name));
                record.setPlayer2Name(cursor.getString(idxPlayer2Name));
                record.setWinnerId(cursor.isNull(idxWinnerId) ? null : cursor.getInt(idxWinnerId));
                record.setPlayer1Score(cursor.getInt(idxPlayer1Score));
                record.setPlayer2Score(cursor.getInt(idxPlayer2Score));
                record.setPlayer1Accuracy(cursor.getDouble(idxPlayer1Acc));
                record.setPlayer2Accuracy(cursor.getDouble(idxPlayer2Acc));
                record.setStartTime(cursor.getLong(idxStartTime));
                record.setEndTime(cursor.getLong(idxEndTime));
                record.setTotalQuestions(cursor.getInt(idxTotalQuestions));
                records.add(record);
            }
        }
        return records;
    }

    public List<BattleDetailItem> getBattleDetailItems(long battleRecordId, int currentUserId) {
        Map<Integer, BattleDetailItem> itemsByQuestion = new LinkedHashMap<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor cursor = db.query(TABLE_BATTLE_DETAIL,
                new String[]{COLUMN_QUESTION_ID_FK, COLUMN_PLAYER_ID, COLUMN_SELECTED_ANSWER,
                        COLUMN_IS_CORRECT, COLUMN_TIME_COST},
                COLUMN_BATTLE_RECORD_ID + "=?",
                new String[]{String.valueOf(battleRecordId)},
                null, null, COLUMN_DETAIL_ID + " ASC")) {
            while (cursor.moveToNext()) {
                int questionId = cursor.getInt(0);
                int playerId = cursor.getInt(1);
                String selectedAnswer = cursor.getString(2);
                boolean isCorrect = cursor.getInt(3) != 0;
                long timeCost = cursor.getLong(4);

                BattleDetailItem item = itemsByQuestion.get(questionId);
                if (item == null) {
                    item = new BattleDetailItem(questionId);
                    itemsByQuestion.put(questionId, item);
                }

                if (playerId == currentUserId && !item.hasMyDetail()) {
                    item.setHasMyDetail(true);
                    item.setMySelectedAnswer(selectedAnswer);
                    item.setMyCorrect(isCorrect);
                    item.setMyTimeCost(timeCost);
                } else if (!item.hasOpponentDetail()) {
                    item.setHasOpponentDetail(true);
                    item.setOpponentSelectedAnswer(selectedAnswer);
                    item.setOpponentCorrect(isCorrect);
                    item.setOpponentTimeCost(timeCost);
                }
            }
        }

        for (BattleDetailItem item : itemsByQuestion.values()) {
            Question question = getQuestionById(item.getQuestionId());
            if (question != null) {
                item.setQuestionText(question.getQuestionText());
                item.setQuestionType(question.getQuestionType());
                List<String> options = question.getOptions();
                if (question.getQuestionType() == Constants.TYPE_TRUE_FALSE
                        && (options == null || options.isEmpty())) {
                    options = Arrays.asList("正确", "错误");
                }
                item.setOptions(options);
                item.setCorrectAnswer(question.getAnswer());
            }
        }

        return new ArrayList<>(itemsByQuestion.values());
    }

    public boolean deleteBattleRecord(long recordId) {
        SQLiteDatabase db = getWritableDatabase();
        String[] args = {String.valueOf(recordId)};
        db.beginTransaction();
        try {
            db.delete(TABLE_BATTLE_DETAIL, COLUMN_BATTLE_RECORD_ID + "=?", args);
            boolean deleted = db.delete(TABLE_BATTLE_RECORD, COLUMN_RECORD_ID + "=?", args) > 0;
            db.setTransactionSuccessful();
            return deleted;
        } finally {
            db.endTransaction();
        }
    }

    public int clearBattleHistory(int userId) {
        SQLiteDatabase db = getWritableDatabase();
        String uid = String.valueOf(userId);
        String[] args = {uid, uid};
        db.beginTransaction();
        try {
            db.delete(TABLE_BATTLE_DETAIL,
                    COLUMN_BATTLE_RECORD_ID + " IN (SELECT " + COLUMN_RECORD_ID + " FROM " + TABLE_BATTLE_RECORD
                            + " WHERE " + COLUMN_PLAYER1_ID + "=? OR " + COLUMN_PLAYER2_ID + "=?)",
                    args);
            int deletedRows = db.delete(TABLE_BATTLE_RECORD,
                    COLUMN_PLAYER1_ID + "=? OR " + COLUMN_PLAYER2_ID + "=?",
                    args);
            db.setTransactionSuccessful();
            return deletedRows;
        } finally {
            db.endTransaction();
        }
    }

    // ======================== AI问答历史相关方法 ========================

    public long insertAiSession(String source, long questionId, String title) {
        return insertAiSession(getWritableDatabase(), source, questionId, title);
    }

    private long insertAiSession(SQLiteDatabase db, String source, long questionId, String title) {
        long now = System.currentTimeMillis();
        ContentValues values = new ContentValues();
        values.put("source", source == null ? "home" : source);
        values.put("question_id", questionId);
        values.put("title", safeTitle(title));
        values.put("create_time", now);
        values.put("update_time", now);
        return db.insert(TABLE_AI_SESSIONS, null, values);
    }

    public void touchAiSession(long sessionId) {
        SQLiteDatabase db = getWritableDatabase();
        touchAiSession(db, sessionId);
    }

    public long insertAiMessage(long sessionId, String role, String content, Integer score, Boolean isCorrect) {
        AiMessage message = new AiMessage();
        message.setRole(role == null ? AiMessage.ROLE_USER : role);
        message.setContent(content);
        message.setScore(score == null ? -1 : score);
        message.setIsCorrect(isCorrect == null ? -1 : (isCorrect ? 1 : 0));
        return insertAiMessage(sessionId, message);
    }

    public long insertAiMessage(long sessionId, AiMessage message) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            String[] sessionArgs = {String.valueOf(sessionId)};
            try (Cursor cursor = db.query(TABLE_AI_SESSIONS, new String[]{"_id"},
                    "_id=?", sessionArgs, null, null, null)) {
                if (!cursor.moveToFirst()) {
                    return -1;
                }
            }
            long id = insertAiMessage(db, sessionId, message);
            if (id != -1) {
                db.setTransactionSuccessful();
            }
            return id;
        } finally {
            db.endTransaction();
        }
    }

    public long createAiSessionWithMessage(String title, AiMessage message) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            long sessionId = insertAiSession(db, "home", -1, title);
            if (sessionId == -1 || insertAiMessage(db, sessionId, message) == -1) {
                return -1;
            }
            db.setTransactionSuccessful();
            return sessionId;
        } finally {
            db.endTransaction();
        }
    }

    private long insertAiMessage(SQLiteDatabase db, long sessionId, AiMessage message) {
        ContentValues values = new ContentValues();
        values.put("session_id", sessionId);
        values.put("role", message.getRole());
        values.put("content", message.getContent() == null ? "" : message.getContent());
        values.put("score", message.getScore());
        values.put("is_correct", message.getIsCorrect());
        values.put("question_references", new JSONArray(message.getQuestionReferences()).toString());
        values.put("create_time", System.currentTimeMillis());
        long id = db.insert(TABLE_AI_MESSAGES, null, values);
        if (id != -1) {
            touchAiSession(db, sessionId);
        }
        return id;
    }

    public boolean renameAiSession(long sessionId, String title) {
        ContentValues values = new ContentValues();
        values.put("title", safeTitle(title));
        return getWritableDatabase().update(TABLE_AI_SESSIONS, values, "_id=?",
                new String[]{String.valueOf(sessionId)}) > 0;
    }

    public boolean deleteAiSession(long sessionId) {
        SQLiteDatabase db = getWritableDatabase();
        String[] args = {String.valueOf(sessionId)};
        db.beginTransaction();
        try {
            db.delete(TABLE_AI_MESSAGES, "session_id=?", args);
            boolean deleted = db.delete(TABLE_AI_SESSIONS, "_id=?", args) > 0;
            db.setTransactionSuccessful();
            return deleted;
        } finally {
            db.endTransaction();
        }
    }

    public AiSession getAiSession(long sessionId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_AI_SESSIONS,
                new String[]{"_id", "source", "question_id", "title", "create_time", "update_time"},
                "_id=?", new String[]{String.valueOf(sessionId)}, null, null, null);
        try {
            if (cursor.moveToFirst()) {
                return readAiSession(cursor);
            }
        } finally {
            cursor.close();
        }
        return null;
    }

    public List<AiSession> getAiSessionsList() {
        SQLiteDatabase db = getReadableDatabase();
        List<AiSession> sessions = new ArrayList<>();
        Cursor cursor = db.query(TABLE_AI_SESSIONS,
                new String[]{"_id", "source", "question_id", "title", "create_time", "update_time"},
                null, null, null, null, "update_time DESC");
        try {
            while (cursor.moveToNext()) {
                sessions.add(readAiSession(cursor));
            }
        } finally {
            cursor.close();
        }
        return sessions;
    }

    public List<AiMessage> getAiMessagesList(long sessionId) {
        SQLiteDatabase db = getReadableDatabase();
        List<AiMessage> messages = new ArrayList<>();
        Cursor cursor = db.query(TABLE_AI_MESSAGES,
                new String[]{"_id", "session_id", "role", "content", "score", "is_correct", "create_time",
                        "question_references"},
                "session_id=?", new String[]{String.valueOf(sessionId)}, null, null, "create_time ASC, _id ASC");
        try {
            while (cursor.moveToNext()) {
                AiMessage message = new AiMessage();
                message.setId(cursor.getLong(0));
                message.setSessionId(cursor.getLong(1));
                message.setRole(cursor.getString(2));
                message.setContent(cursor.getString(3));
                message.setScore(cursor.getInt(4));
                message.setIsCorrect(cursor.getInt(5));
                message.setCreateTime(cursor.getLong(6));
                message.setQuestionReferences(parseOptions(cursor.getString(7)));
                messages.add(message);
            }
        } finally {
            cursor.close();
        }
        return messages;
    }

    public Question getQuestionById(long questionId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_QUESTIONS,
                new String[]{"_id", "question_text", "question_type", "options", "answer", "explanation", "knowledge_point"},
                "_id=?", new String[]{String.valueOf(questionId)}, null, null, null);
        try {
            if (cursor.moveToFirst()) {
                return readQuestion(cursor);
            }
        } finally {
            cursor.close();
        }
        return null;
    }

    public List<Tag> getQuestionTags() {
        SQLiteDatabase db = getReadableDatabase();
        List<Tag> tags = new ArrayList<>();
        try (Cursor cursor = db.query(TABLE_TAGS, new String[]{"_id", "tag_name"},
                "tag_name <> ?", new String[]{"全部"}, null, null, "is_top DESC, create_time DESC, _id DESC")) {
            while (cursor.moveToNext()) {
                Tag tag = new Tag();
                tag.setId(cursor.getLong(0));
                tag.setTagName(cursor.getString(1));
                tags.add(tag);
            }
        }
        return tags;
    }

    public List<Question> findQuestions(String keyword, Collection<Long> tagIds, Collection<Integer> questionTypes) {
        SQLiteDatabase db = getReadableDatabase();
        StringBuilder query = new StringBuilder("SELECT q._id, q.question_text, q.question_type, q.options, ")
                .append("q.answer, q.explanation, q.knowledge_point FROM ").append(TABLE_QUESTIONS)
                .append(" q WHERE 1=1");
        List<String> args = new ArrayList<>();
        if (!tagIds.isEmpty()) {
            query.append(" AND EXISTS (SELECT 1 FROM ").append(TABLE_QUESTION_TAG)
                    .append(" qt WHERE qt.question_id=q._id AND qt.tag_id IN ");
            appendFilterValues(query, args, tagIds);
            query.append(")");
        }
        if (!questionTypes.isEmpty()) {
            query.append(" AND q.question_type IN ");
            appendFilterValues(query, args, questionTypes);
        }
        String trimmedKeyword = keyword == null ? "" : keyword.trim();
        if (!trimmedKeyword.isEmpty()) {
            query.append(" AND (q.question_text LIKE ? OR q.answer LIKE ? OR q.explanation LIKE ?")
                    .append(" OR q.knowledge_point LIKE ? OR EXISTS (SELECT 1 FROM ").append(TABLE_QUESTION_TAG)
                    .append(" qt JOIN ").append(TABLE_TAGS)
                    .append(" t ON t._id=qt.tag_id WHERE qt.question_id=q._id AND t.tag_name LIKE ?))");
            String like = "%" + trimmedKeyword + "%";
            for (int i = 0; i < 5; i++) {
                args.add(like);
            }
        }
        query.append(" ORDER BY q._id DESC");
        List<Question> results = new ArrayList<>();
        try (Cursor cursor = db.rawQuery(query.toString(), args.toArray(new String[0]))) {
            while (cursor.moveToNext()) {
                results.add(readQuestion(cursor));
            }
        }
        return results;
    }

    private void appendFilterValues(StringBuilder query, List<String> args, Collection<? extends Number> values) {
        query.append("(").append(TextUtils.join(",", Collections.nCopies(values.size(), "?"))).append(")");
        for (Number value : values) {
            args.add(value.toString());
        }
    }

    private void touchAiSession(SQLiteDatabase db, long sessionId) {
        ContentValues values = new ContentValues();
        values.put("update_time", System.currentTimeMillis());
        db.update(TABLE_AI_SESSIONS, values, "_id=?", new String[]{String.valueOf(sessionId)});
    }

    private AiSession readAiSession(Cursor cursor) {
        AiSession session = new AiSession();
        session.setId(cursor.getLong(0));
        session.setSource(cursor.getString(1));
        session.setQuestionId(cursor.getLong(2));
        session.setTitle(cursor.getString(3));
        session.setCreateTime(cursor.getLong(4));
        session.setUpdateTime(cursor.getLong(5));
        return session;
    }

    private Question readQuestion(Cursor cursor) {
        Question question = new Question();
        question.setId(cursor.getLong(0));
        question.setQuestionText(cursor.getString(1));
        question.setQuestionType(cursor.getInt(2));
        question.setOptions(parseOptions(cursor.getString(3)));
        question.setAnswer(cursor.getString(4));
        question.setExplanation(cursor.getString(5));
        question.setKnowledgePoint(cursor.getString(6));
        return question;
    }

    public enum DuplicateStrategy {
        SKIP,
        LINK_TAG_ONLY,
        OVERWRITE
    }

    public static class ImportCommitSummary {
        private int insertedCount;
        private int overwrittenCount;
        private int linkedOnlyCount;
        private int skippedDuplicateCount;
        private final List<String> createdTags = new ArrayList<>();
        private long primaryTagId = -1;
        private String primaryTagName;

        public int getInsertedCount() {
            return insertedCount;
        }

        public int getOverwrittenCount() {
            return overwrittenCount;
        }

        public int getLinkedOnlyCount() {
            return linkedOnlyCount;
        }

        public int getSkippedDuplicateCount() {
            return skippedDuplicateCount;
        }

        public List<String> getCreatedTags() {
            return createdTags;
        }

        public long getPrimaryTagId() {
            return primaryTagId;
        }

        public String getPrimaryTagName() {
            return primaryTagName;
        }
    }

    public Set<String> findExistingQuestionTexts(Collection<String> questionTexts) {
        Set<String> existing = new HashSet<>();
        if (questionTexts == null || questionTexts.isEmpty()) {
            return existing;
        }
        List<String> distinct = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String text : questionTexts) {
            if (text == null) {
                continue;
            }
            String trimmed = text.trim();
            if (!trimmed.isEmpty() && seen.add(trimmed)) {
                distinct.add(trimmed);
            }
        }
        if (distinct.isEmpty()) {
            return existing;
        }

        SQLiteDatabase db = getReadableDatabase();
        final int batchSize = 400;
        for (int start = 0; start < distinct.size(); start += batchSize) {
            int end = Math.min(start + batchSize, distinct.size());
            List<String> slice = distinct.subList(start, end);
            String placeholders = TextUtils.join(",", Collections.nCopies(slice.size(), "?"));
            try (Cursor cursor = db.rawQuery(
                    "SELECT question_text FROM " + TABLE_QUESTIONS + " WHERE question_text IN (" + placeholders + ")",
                    slice.toArray(new String[0]))) {
                while (cursor.moveToNext()) {
                    existing.add(cursor.getString(0));
                }
            }
        }
        return existing;
    }

    public ImportCommitSummary importQuestionsBatch(List<ImportedQuestion> items,
                                                    Long overrideTagId,
                                                    String fallbackTagName,
                                                    DuplicateStrategy strategy) {
        ImportCommitSummary summary = new ImportCommitSummary();
        if (items == null || items.isEmpty()) {
            return summary;
        }
        DuplicateStrategy effectiveStrategy = strategy == null ? DuplicateStrategy.SKIP : strategy;
        String safeFallbackTag = sanitizeTagName(fallbackTagName);

        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            Map<String, Long> tagIdCache = new HashMap<>();
            Set<Long> insertedInBatch = new HashSet<>();
            Map<String, Set<String>> batchAnswers = new HashMap<>();
            for (ImportedQuestion item : items) {
                if (item == null || !item.isSelected()) continue;
                String shape = importShape(item);
                if (!batchAnswers.containsKey(shape)) batchAnswers.put(shape, new HashSet<>());
                batchAnswers.get(shape).add(item.getAnswer().trim());
            }
            Set<Long> usedTagIds = new LinkedHashSet<>();
            Map<Long, String> usedTagNames = new HashMap<>();

            String overrideTagName = null;
            if (overrideTagId != null && overrideTagId > 0) {
                overrideTagName = queryTagNameById(db, overrideTagId);
                if (overrideTagName == null) {
                    overrideTagId = null;
                }
            }

            long now = System.currentTimeMillis();
            for (ImportedQuestion item : items) {
                if (item == null || !item.isSelected()) {
                    continue;
                }
                String questionText = item.getQuestionText() == null ? "" : item.getQuestionText().trim();
                String answer = item.getAnswer() == null ? "" : item.getAnswer().trim();
                if (questionText.isEmpty() || answer.isEmpty()) {
                    continue;
                }

                long tagId = -1;
                String resolvedTagName = null;
                if (overrideTagId != null && overrideTagId > 0) {
                    tagId = overrideTagId;
                    resolvedTagName = overrideTagName;
                } else {
                    String candidate = sanitizeTagName(item.getSourceTagName());
                    if (candidate == null) {
                        candidate = safeFallbackTag;
                    }
                    if (candidate != null) {
                        resolvedTagName = candidate;
                        Long cached = tagIdCache.get(candidate);
                        if (cached != null) {
                            tagId = cached;
                        } else {
                            long existingTagId = getTagIdByName(db, candidate);
                            if (existingTagId != -1) {
                                tagId = existingTagId;
                            } else {
                                tagId = insertNewTag(db, candidate, now);
                                if (tagId != -1) {
                                    summary.createdTags.add(candidate);
                                }
                            }
                            if (tagId != -1) {
                                tagIdCache.put(candidate, tagId);
                            }
                        }
                    }
                }

                if (tagId != -1) {
                    usedTagIds.add(tagId);
                    if (resolvedTagName != null) {
                        usedTagNames.put(tagId, resolvedTagName);
                    }
                }

                boolean allowAnswerChange = effectiveStrategy != DuplicateStrategy.SKIP
                        && batchAnswers.get(importShape(item)).size() == 1;
                long existingQuestionId = findImportMatch(db, item, allowAnswerChange);
                if (insertedInBatch.contains(existingQuestionId)) {
                    if (tagId != -1) insertQuestionTagIfAbsent(db, existingQuestionId, tagId);
                    continue;
                }
                if (existingQuestionId == -1) {
                    ContentValues values = toQuestionValues(item, questionText, answer, now);
                    long newId = db.insert(TABLE_QUESTIONS, null, values);
                    if (newId != -1) {
                        insertedInBatch.add(newId);
                        if (tagId != -1) {
                            insertQuestionTagIfAbsent(db, newId, tagId);
                        }
                        summary.insertedCount++;
                    }
                } else {
                    switch (effectiveStrategy) {
                        case SKIP:
                            summary.skippedDuplicateCount++;
                            break;
                        case LINK_TAG_ONLY:
                            if (tagId != -1) {
                                insertQuestionTagIfAbsent(db, existingQuestionId, tagId);
                            }
                            summary.linkedOnlyCount++;
                            break;
                        case OVERWRITE:
                            ContentValues values = toQuestionValues(item, questionText, answer, now);
                            db.update(TABLE_QUESTIONS, values, "_id=?",
                                    new String[]{String.valueOf(existingQuestionId)});
                            if (tagId != -1) {
                                insertQuestionTagIfAbsent(db, existingQuestionId, tagId);
                            }
                            summary.overwrittenCount++;
                            break;
                    }
                }
            }

            if (overrideTagId != null && overrideTagId > 0) {
                summary.primaryTagId = overrideTagId;
                summary.primaryTagName = overrideTagName;
            } else if (usedTagIds.size() == 1) {
                long onlyId = usedTagIds.iterator().next();
                summary.primaryTagId = onlyId;
                summary.primaryTagName = usedTagNames.get(onlyId);
            }

            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return summary;
    }

    private String importShape(ImportedQuestion item) {
        return new JSONArray().put(item.getQuestionText().trim()).put(item.getQuestionType())
                .put(new JSONArray(item.getOptions())).toString();
    }

    private long findImportMatch(SQLiteDatabase db, ImportedQuestion item, boolean allowAnswerChange) {
        long candidate = -1;
        int candidates = 0;
        try (Cursor cursor = db.query(TABLE_QUESTIONS, new String[]{"_id", "options", "answer"},
                "question_text=? AND question_type=?", new String[]{item.getQuestionText().trim(),
                        String.valueOf(item.getQuestionType())}, null, null, null)) {
            while (cursor.moveToNext()) {
                if (item.getQuestionType() <= 1 && !parseOptions(cursor.getString(1)).equals(item.getOptions())) continue;
                long id = cursor.getLong(0);
                if (item.getAnswer().trim().equals(cursor.getString(2))) return id;
                candidates++;
                candidate = id;
            }
        }
        return allowAnswerChange && candidates == 1 ? candidate : -1;
    }

    public long createOrGetTag(String tagName) {
        String sanitized = sanitizeTagName(tagName);
        if (sanitized == null) {
            return -1;
        }
        return getOrCreateTag(getWritableDatabase(), sanitized);
    }

    public List<Question> getQuestionsByTagId(long tagId) {
        List<Question> results = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT q._id, q.question_text, q.question_type, q.options, q.answer, q.explanation, q.knowledge_point "
                        + "FROM " + TABLE_QUESTIONS + " q "
                        + "INNER JOIN " + TABLE_QUESTION_TAG + " qt ON q._id = qt.question_id "
                        + "WHERE qt.tag_id = ? ORDER BY q._id ASC",
                new String[]{String.valueOf(tagId)})) {
            while (cursor.moveToNext()) {
                results.add(readQuestion(cursor));
            }
        }
        return results;
    }

    public LinkedHashMap<String, List<Question>> getAllTaggedQuestionsGrouped() {
        LinkedHashMap<String, List<Question>> grouped = new LinkedHashMap<>();
        for (Tag tag : getQuestionTags()) {
            List<Question> items = getQuestionsByTagId(tag.getId());
            if (!items.isEmpty()) {
                grouped.put(tag.getTagName(), items);
            }
        }
        return grouped;
    }

    public List<Question> getUntaggedQuestions() {
        List<Question> results = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT _id, question_text, question_type, options, answer, explanation, knowledge_point "
                        + "FROM " + TABLE_QUESTIONS
                        + " WHERE _id NOT IN (SELECT DISTINCT question_id FROM " + TABLE_QUESTION_TAG + ") "
                        + "ORDER BY _id ASC",
                null)) {
            while (cursor.moveToNext()) {
                results.add(readQuestion(cursor));
            }
        }
        return results;
    }

    private ContentValues toQuestionValues(ImportedQuestion item, String questionText, String answer, long timestamp) {
        ContentValues values = new ContentValues();
        values.put("question_text", questionText);
        values.put("question_type", item.getQuestionType());
        values.put("options", new JSONArray(item.getOptions()).toString());
        values.put("answer", answer);
        values.put("explanation", item.getExplanation() == null ? "" : item.getExplanation().trim());
        values.put("knowledge_point", item.getKnowledgePoint() == null ? "" : item.getKnowledgePoint().trim());
        values.put("create_time", timestamp);
        return values;
    }

    private long insertNewTag(SQLiteDatabase db, String tagName, long timestamp) {
        ContentValues values = new ContentValues();
        values.put("tag_name", tagName);
        values.put("create_time", timestamp);
        return db.insert(TABLE_TAGS, null, values);
    }

    private String queryTagNameById(SQLiteDatabase db, long tagId) {
        try (Cursor cursor = db.query(TABLE_TAGS, new String[]{"tag_name"},
                "_id=?", new String[]{String.valueOf(tagId)}, null, null, null, "1")) {
            return cursor.moveToFirst() ? cursor.getString(0) : null;
        }
    }

    private String sanitizeTagName(String tagName) {
        if (tagName == null) {
            return null;
        }
        String trimmed = tagName.trim();
        if (trimmed.isEmpty() || "全部".equals(trimmed)) {
            return null;
        }
        return trimmed;
    }

    public static List<String> parseOptions(String optionsStr) {
        List<String> options = new ArrayList<>();
        if (optionsStr == null || optionsStr.trim().isEmpty()) {
            return options;
        }
        try {
            JSONArray array = new JSONArray(optionsStr);
            for (int i = 0; i < array.length(); i++) {
                options.add(array.optString(i));
            }
        } catch (Exception e) {
            String cleaned = optionsStr.replace("[", "").replace("]", "").replace("\"", "");
            String[] parts = cleaned.split(",");
            for (String part : parts) {
                if (!part.trim().isEmpty()) {
                    options.add(part.trim());
                }
            }
        }
        return options;
    }

    private String safeTitle(String title) {
        if (title == null || title.trim().isEmpty()) {
            return "AI 问答";
        }
        String value = title.trim().replace("\n", " ");
        return value.length() > 40 ? value.substring(0, 40) + "..." : value;
    }

    // Both earlier v4 builds exist: only the AI build added question_references.
    private boolean hasQuestionReferences(SQLiteDatabase db) {
        try (Cursor columns = db.rawQuery("PRAGMA table_info(" + TABLE_AI_MESSAGES + ")", null)) {
            int name = columns.getColumnIndexOrThrow("name");
            while (columns.moveToNext()) {
                if ("question_references".equals(columns.getString(name))) return true;
            }
            return false;
        }
    }

    private boolean hasTable(SQLiteDatabase db, String tableName) {
        try (Cursor cursor = db.rawQuery(
                "SELECT 1 FROM sqlite_master WHERE type='table' AND name=? LIMIT 1",
                new String[]{tableName})) {
            return cursor.moveToFirst();
        }
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL(createUserTable);
        db.execSQL(createBattleRecordTable);
        db.execSQL(createBattleDetailTable);
        if (oldVersion < 2) {
            insertAssetQuestionBank(db);
        }
        if (oldVersion < 3) {
            createAiTables(db);
        } else if (oldVersion < 5 && !hasQuestionReferences(db)) {
            db.execSQL("ALTER TABLE " + TABLE_AI_MESSAGES +
                    " ADD COLUMN question_references TEXT NOT NULL DEFAULT '[]'");
        }
        if (oldVersion < 6
                && hasTable(db, TABLE_TAGS)
                && hasTable(db, TABLE_QUESTIONS)
                && hasTable(db, TABLE_QUESTION_TAG)) {
            insertDefaultTagQuestions(db);
        }
    }
}
