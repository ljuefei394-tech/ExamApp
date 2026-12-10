package com.example.examapp.model;

import java.util.Collections;
import java.util.List;

public class AiMessage {
    public static final String ROLE_USER = "user";
    public static final String ROLE_ASSISTANT = "assistant";

    private long id;
    private long sessionId;
    private String role;
    private String content;
    private List<String> questionReferences = Collections.emptyList();
    private int score = -1;
    private int isCorrect = -1;
    private long createTime;

    /** 返回本地消息记录 ID。 */
    public long getId() {
        return id;
    }

    /** 设置本地消息记录 ID。 */
    public void setId(long id) {
        this.id = id;
    }

    /** 返回消息所属的 AI 会话 ID。 */
    public long getSessionId() {
        return sessionId;
    }

    /** 设置消息所属的 AI 会话 ID。 */
    public void setSessionId(long sessionId) {
        this.sessionId = sessionId;
    }

    /** 返回消息角色，例如 user 或 assistant。 */
    public String getRole() {
        return role;
    }

    /** 设置消息角色，例如 user 或 assistant。 */
    public void setRole(String role) {
        this.role = role;
    }

    /** 返回消息正文。 */
    public String getContent() {
        return content;
    }

    /** 设置消息正文。 */
    public void setContent(String content) {
        this.content = content;
    }

    /** 返回发送时保存的题目文本快照列表。 */
    public List<String> getQuestionReferences() {
        return questionReferences;
    }

    /** 设置发送时保存的题目文本快照列表。 */
    public void setQuestionReferences(List<String> questionReferences) {
        this.questionReferences = questionReferences;
    }

    /** 返回可选评分，-1 表示未评分。 */
    public int getScore() {
        return score;
    }

    /** 设置可选评分，-1 表示未评分。 */
    public void setScore(int score) {
        this.score = score;
    }

    /** 返回可选判定值，1 表示正确、0 表示错误、-1 表示未判定。 */
    public int getIsCorrect() {
        return isCorrect;
    }

    /** 设置可选判定值，1 表示正确、0 表示错误、-1 表示未判定。 */
    public void setIsCorrect(int isCorrect) {
        this.isCorrect = isCorrect;
    }

    /** 返回消息创建时间，以毫秒时间戳表示。 */
    public long getCreateTime() {
        return createTime;
    }

    /** 设置消息创建时间，以毫秒时间戳表示。 */
    public void setCreateTime(long createTime) {
        this.createTime = createTime;
    }
}
