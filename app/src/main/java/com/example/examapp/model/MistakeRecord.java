package com.example.examapp.model;

public class MistakeRecord {
    private long id;
    private long questionId;
    private int mistakeCount;
    private long lastMistakeTime;
    private Question question;

    /** 返回错题记录自身的主键，供移除错题使用。 */
    public long getId() { return id; }
    /** 设置错题记录自身的主键，供移除错题使用。 */
    public void setId(long id) { this.id = id; }

    /** 返回原题的 ID，供查询题目与复练使用。 */
    public long getQuestionId() { return questionId; }
    /** 设置原题的 ID，供查询题目与复练使用。 */
    public void setQuestionId(long questionId) { this.questionId = questionId; }

    /** 返回这道题累计答错的次数。 */
    public int getMistakeCount() { return mistakeCount; }
    /** 设置这道题累计答错的次数。 */
    public void setMistakeCount(int mistakeCount) { this.mistakeCount = mistakeCount; }


    /** 设置最近一次答错的毫秒时间戳。 */
    public void setLastMistakeTime(long lastMistakeTime) { this.lastMistakeTime = lastMistakeTime; }

    /** 返回与这条错题记录一起查询出的题目内容。 */
    public Question getQuestion() { return question; }
    /** 设置与这条错题记录一起查询出的题目内容。 */
    public void setQuestion(Question question) { this.question = question; }
}