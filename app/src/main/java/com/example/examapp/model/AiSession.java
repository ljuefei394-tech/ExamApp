package com.example.examapp.model;

public class AiSession {
    private long id;
    private String source;
    private long questionId;
    private String title;
    private long createTime;
    private long updateTime;

    /** 返回本地会话记录 ID。 */
    public long getId() {
        return id;
    }

    /** 设置本地会话记录 ID。 */
    public void setId(long id) {
        this.id = id;
    }

    /** 返回会话的创建来源，如首页或练习。 */
    public String getSource() {
        return source;
    }

    /** 设置会话的创建来源，如首页或练习。 */
    public void setSource(String source) {
        this.source = source;
    }

    /** 返回会话级关联题目 ID，常见于练习或旧版问答。 */
    public long getQuestionId() {
        return questionId;
    }

    /** 设置会话级关联题目 ID，常见于练习或旧版问答。 */
    public void setQuestionId(long questionId) {
        this.questionId = questionId;
    }

    /** 返回显示在会话历史中的标题。 */
    public String getTitle() {
        return title;
    }

    /** 设置显示在会话历史中的标题。 */
    public void setTitle(String title) {
        this.title = title;
    }

    /** 返回会话建立时间，以毫秒时间戳表示。 */
    public long getCreateTime() {
        return createTime;
    }

    /** 设置会话建立时间，以毫秒时间戳表示。 */
    public void setCreateTime(long createTime) {
        this.createTime = createTime;
    }

    /** 返回会话最近活动时间，历史列表按此排序。 */
    public long getUpdateTime() {
        return updateTime;
    }

    /** 设置会话最近活动时间，历史列表按此排序。 */
    public void setUpdateTime(long updateTime) {
        this.updateTime = updateTime;
    }
}
