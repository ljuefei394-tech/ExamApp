package com.example.examapp.importer;

/**
 * 题目导入内置示例模板（涵盖 5 种题型），供用户查看、复制或直接填入试用。
 */
public final class ImportTemplates {

    /** 限制直接构造，示例模板由静态常量提供。 */
    private ImportTemplates() {
    }

    public static final String JSON_TEMPLATE =
            "{\n"
                    + "  \"tagName\": \"示例导入题库\",\n"
                    + "  \"questions\": [\n"
                    + "    {\n"
                    + "      \"questionText\": \"Java 中用于声明常量的关键字是？\",\n"
                    + "      \"questionType\": 0,\n"
                    + "      \"options\": [\"static\", \"final\", \"abstract\", \"native\"],\n"
                    + "      \"answer\": \"final\",\n"
                    + "      \"explanation\": \"final 修饰的变量初始化后不可修改。\",\n"
                    + "      \"knowledgePoint\": \"Java基础\"\n"
                    + "    },\n"
                    + "    {\n"
                    + "      \"questionText\": \"以下哪些属于 Android 四大组件？\",\n"
                    + "      \"questionType\": 1,\n"
                    + "      \"options\": [\"Activity\", \"Service\", \"BroadcastReceiver\", \"Fragment\"],\n"
                    + "      \"answer\": \"Activity,Service,BroadcastReceiver\",\n"
                    + "      \"explanation\": \"四大组件为 Activity、Service、BroadcastReceiver 和 ContentProvider。\",\n"
                    + "      \"knowledgePoint\": \"Android基础\"\n"
                    + "    },\n"
                    + "    {\n"
                    + "      \"questionText\": \"队列遵循先进先出（FIFO）的原则。\",\n"
                    + "      \"questionType\": 2,\n"
                    + "      \"options\": [\"正确\", \"错误\"],\n"
                    + "      \"answer\": \"正确\",\n"
                    + "      \"explanation\": \"队列只允许在一端入队、另一端出队。\",\n"
                    + "      \"knowledgePoint\": \"数据结构\"\n"
                    + "    },\n"
                    + "    {\n"
                    + "      \"questionText\": \"HTTP 协议默认使用的端口号是______。\",\n"
                    + "      \"questionType\": 3,\n"
                    + "      \"options\": [],\n"
                    + "      \"answer\": \"80\",\n"
                    + "      \"explanation\": \"HTTP 默认端口为 80，HTTPS 默认端口为 443。\",\n"
                    + "      \"knowledgePoint\": \"计算机网络\"\n"
                    + "    },\n"
                    + "    {\n"
                    + "      \"questionText\": \"请简述栈和队列的主要区别。\",\n"
                    + "      \"questionType\": 4,\n"
                    + "      \"options\": [],\n"
                    + "      \"answer\": \"栈是后进先出（LIFO）的线性表，队列是先进先出（FIFO）的线性表。\",\n"
                    + "      \"explanation\": \"两者的核心区别在于插入与删除位置不同。\",\n"
                    + "      \"knowledgePoint\": \"数据结构\"\n"
                    + "    }\n"
                    + "  ]\n"
                    + "}";

    public static final String CSV_TEMPLATE =
            "题型,题干,选项A,选项B,选项C,选项D,答案,解析,知识点,标签\n"
                    + "单选题,\"Java 中用于声明常量的关键字是？\",static,final,abstract,native,B,\"final 修饰的变量初始化后不可修改。\",Java基础,示例导入题库\n"
                    + "多选题,\"以下哪些属于 Android 四大组件？\",Activity,Service,BroadcastReceiver,Fragment,\"A,B,C\",\"四大组件为 Activity、Service、BroadcastReceiver 和 ContentProvider。\",Android基础,示例导入题库\n"
                    + "判断题,\"队列遵循先进先出（FIFO）的原则。\",,,,,正确,\"队列只允许在一端入队、另一端出队。\",数据结构,示例导入题库\n"
                    + "填空题,\"HTTP 协议默认使用的端口号是______。\",,,,,80,\"HTTP 默认端口为 80，HTTPS 默认端口为 443。\",计算机网络,示例导入题库\n"
                    + "问答题,\"请简述栈和队列的主要区别。\",,,,,\"栈是后进先出（LIFO）的线性表，队列是先进先出（FIFO）的线性表。\",\"两者的核心区别在于插入与删除位置不同。\",数据结构,示例导入题库";

    public static final String TXT_TEMPLATE =
            "1. [单选题] Java 中用于声明常量的关键字是？\n"
                    + "A. static\n"
                    + "B. final\n"
                    + "C. abstract\n"
                    + "D. native\n"
                    + "答案：B\n"
                    + "解析：final 修饰的变量初始化后不可修改。\n"
                    + "知识点：Java基础\n\n"
                    + "2. [多选题] 以下哪些属于 Android 四大组件？\n"
                    + "A. Activity  B. Service  C. BroadcastReceiver  D. Fragment\n"
                    + "答案：ABC\n"
                    + "解析：四大组件为 Activity、Service、BroadcastReceiver 和 ContentProvider。\n"
                    + "知识点：Android基础\n\n"
                    + "3. [判断题] 队列遵循先进先出（FIFO）的原则。\n"
                    + "答案：正确\n"
                    + "解析：队列只允许在一端入队、另一端出队。\n"
                    + "知识点：数据结构\n\n"
                    + "4. [填空题] HTTP 协议默认使用的端口号是______。\n"
                    + "答案：80\n"
                    + "解析：HTTP 默认端口为 80，HTTPS 默认端口为 443。\n"
                    + "知识点：计算机网络\n\n"
                    + "5. [问答题] 请简述栈和队列的主要区别。\n"
                    + "答案：栈是后进先出（LIFO）的线性表，队列是先进先出（FIFO）的线性表。\n"
                    + "解析：两者的核心区别在于插入与删除位置不同。\n"
                    + "知识点：数据结构";
}
