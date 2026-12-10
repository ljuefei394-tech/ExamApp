package com.example.examapp.model;

public class Tag {
    private long id;
    private String tagName;
    private boolean isTop;

    private int questionCount;

    /** 创建空标签对象，供查询结果填充。 */
    public Tag() {}



    /** 返回标签在本地题库中的 ID。 */
    public long getId() { return id; }
    /** 设置标签在本地题库中的 ID。 */
    public void setId(long id) { this.id = id; }

    /** 返回显示和筛选使用的标签名称。 */
    public String getTagName() { return tagName; }
    /** 设置显示和筛选使用的标签名称。 */
    public void setTagName(String tagName) { this.tagName = tagName; }

    /** 判断该标签是否标记为置顶。 */
    public boolean isTop() { return isTop; }
    /** 更新该标签的置顶标记。 */
    public void setTop(boolean top) { isTop = top; }



    /** 返回按当前查询条件统计的关联题量。 */
    public int getQuestionCount() { return questionCount; }
    /** 设置按当前查询条件统计的关联题量。 */
    public void setQuestionCount(int questionCount) { this.questionCount = questionCount; }
}