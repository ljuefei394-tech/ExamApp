package com.example.examapp.model;

import java.util.List;

public class Question {
    private long id;
    private String questionText;
    private int questionType; // 0:单选 1:多选 2:判断 3:填空 4:问答
    private List<String> options;
    private String answer;
    private String explanation;
    private String knowledgePoint;


    /** 创建空题目对象，供数据库读取或逐字段构造。 */
    public Question() {}

    // Getters and Setters
    /** 返回题目在本机数据库中的 ID。 */
    public long getId() { return id; }
    /** 设置题目在本机数据库中的 ID。 */
    public void setId(long id) { this.id = id; }

    /** 返回题干正文。 */
    public String getQuestionText() { return questionText; }
    /** 设置题干正文。 */
    public void setQuestionText(String questionText) { this.questionText = questionText; }

    /** 返回题型编号，0 到 4 对应单选、多选、判断、填空和问答。 */
    public int getQuestionType() { return questionType; }
    /** 设置题型编号，0 到 4 对应单选、多选、判断、填空和问答。 */
    public void setQuestionType(int questionType) { this.questionType = questionType; }

    /** 返回按题目顺序排列的选项文字。 */
    public List<String> getOptions() { return options; }
    /** 设置按题目顺序排列的选项文字。 */
    public void setOptions(List<String> options) { this.options = options; }

    /** 返回用于展示或比较的标准答案。 */
    public String getAnswer() { return answer; }
    /** 设置用于展示或比较的标准答案。 */
    public void setAnswer(String answer) { this.answer = answer; }

    /** 返回题目的解析文本。 */
    public String getExplanation() { return explanation; }
    /** 设置题目的解析文本。 */
    public void setExplanation(String explanation) { this.explanation = explanation; }

    /** 返回题目的知识点说明。 */
    public String getKnowledgePoint() { return knowledgePoint; }
    /** 设置题目的知识点说明。 */
    public void setKnowledgePoint(String knowledgePoint) { this.knowledgePoint = knowledgePoint; }






    /** 把题型编号转换成界面使用的题型名称。 */
    public String getTypeString() {
        switch (questionType) {
            case 0: return "单选题";
            case 1: return "多选题";
            case 2: return "判断题";
            case 3: return "填空题";
            case 4: return "问答题";
            default: return "更多题型";
        }
    }
}