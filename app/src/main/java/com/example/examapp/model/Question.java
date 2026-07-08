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


    public Question() {}

    // Getters and Setters
    public long getId() { return id; }
    public void setId(long id) { this.id = id; }

    public String getQuestionText() { return questionText; }
    public void setQuestionText(String questionText) { this.questionText = questionText; }

    public int getQuestionType() { return questionType; }
    public void setQuestionType(int questionType) { this.questionType = questionType; }

    public List<String> getOptions() { return options; }
    public void setOptions(List<String> options) { this.options = options; }

    public String getAnswer() { return answer; }
    public void setAnswer(String answer) { this.answer = answer; }

    public String getExplanation() { return explanation; }
    public void setExplanation(String explanation) { this.explanation = explanation; }

    public String getKnowledgePoint() { return knowledgePoint; }
    public void setKnowledgePoint(String knowledgePoint) { this.knowledgePoint = knowledgePoint; }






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