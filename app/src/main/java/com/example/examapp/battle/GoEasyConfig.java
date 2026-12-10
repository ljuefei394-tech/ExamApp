package com.example.examapp.battle;

import com.example.examapp.BuildConfig;

/** 将构建时注入的服务地址和 AppKey 提供给联机对战页面。 */
public class GoEasyConfig {
    public static String host = BuildConfig.GOEASY_HOST; //若是新加坡区域：singapore.goeasy.io
    public static String appkey = BuildConfig.GOEASY_APPKEY; //您的common key
}
