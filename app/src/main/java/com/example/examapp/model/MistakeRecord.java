package com.example.examapp.model;

public class MistakeRecord {
    private long id;
    private long questionId;
    private int mistakeCount;
    private long lastMistakeTime;
    private Question question;

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }

    public long getQuestionId() { return questionId; }
    public void setQuestionId(long questionId) { this.questionId = questionId; }

    public int getMistakeCount() { return mistakeCount; }
    public void setMistakeCount(int mistakeCount) { this.mistakeCount = mistakeCount; }


    public void setLastMistakeTime(long lastMistakeTime) { this.lastMistakeTime = lastMistakeTime; }

    public Question getQuestion() { return question; }
    public void setQuestion(Question question) { this.question = question; }
}