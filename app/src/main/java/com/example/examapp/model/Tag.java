package com.example.examapp.model;

public class Tag {
    private long id;
    private String tagName;
    private boolean isTop;

    private int questionCount;

    public Tag() {}



    public long getId() { return id; }
    public void setId(long id) { this.id = id; }

    public String getTagName() { return tagName; }
    public void setTagName(String tagName) { this.tagName = tagName; }

    public boolean isTop() { return isTop; }
    public void setTop(boolean top) { isTop = top; }



    public int getQuestionCount() { return questionCount; }
    public void setQuestionCount(int questionCount) { this.questionCount = questionCount; }
}