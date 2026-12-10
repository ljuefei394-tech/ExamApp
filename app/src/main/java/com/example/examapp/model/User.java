package com.example.examapp.model;

public class User {
    private int id;
    private String username;
    private long createTime;



    /** 用本机 ID、用户名和创建时间构建对战用户。 */
    public User(int id, String username, long createTime) {
        this.id = id;
        this.username = username;
        this.createTime = createTime;
    }

    /** 返回本机对战用户记录 ID。 */
    public int getId() { return id; }
    /** 设置本机对战用户记录 ID。 */
    public void setId(int id) { this.id = id; }
    /** 返回该玩家在对战中显示的用户名。 */
    public String getUsername() { return username; }

}
