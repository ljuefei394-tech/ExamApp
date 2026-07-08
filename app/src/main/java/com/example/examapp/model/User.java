package com.example.examapp.model;

public class User {
    private int id;
    private String username;
    private long createTime;



    public User(int id, String username, long createTime) {
        this.id = id;
        this.username = username;
        this.createTime = createTime;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public String getUsername() { return username; }

}
