package com.example.examapp.utils;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Build;
import android.view.Window;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.example.examapp.R;

/**
 * Manages light/dark theme persistence and Paper Scholar system bar styling.
 */
public final class ThemeManager {
    public static final String PREFS_NAME = "app_theme_prefs";
    public static final String KEY_NIGHT_MODE = "night_mode";

    /** 限制直接构造，统一通过静态方法管理主题。 */
    private ThemeManager() {
    }

    /** 读取保存的夜间模式，必要时应用到 AppCompat。 */
    public static void applySavedTheme(Context context) {
        int mode = getSavedNightMode(context);
        if (AppCompatDelegate.getDefaultNightMode() != mode) {
            AppCompatDelegate.setDefaultNightMode(mode);
        }
    }

    /** 读取保存的主题偏好，首次使用时跟随系统。 */
    public static int getSavedNightMode(Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getInt(KEY_NIGHT_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
    }

    /** 从当前资源配置判断页面实际使用的是深色主题。 */
    public static boolean isDarkMode(Context context) {
        int uiMode = context.getResources().getConfiguration().uiMode;
        return (uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    /** 根据当前是否为深色，返回切换后应使用的明确主题配置。 */
    public static int resolveToggledNightMode(boolean currentlyDark) {
        return currentlyDark ? AppCompatDelegate.MODE_NIGHT_NO : AppCompatDelegate.MODE_NIGHT_YES;
    }

    /** 计算相反的主题并保存应用。 */
    public static void toggleDarkMode(Context context) {
        int nextMode = resolveToggledNightMode(isDarkMode(context));
        saveAndApplyNightMode(context, nextMode);
    }

    /** 显式切换到给定的深色或浅色状态。 */
    public static void setDarkMode(Context context, boolean dark) {
        int targetMode = dark ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO;
        if (getSavedNightMode(context) == targetMode && isDarkMode(context) == dark) {
            return;
        }
        saveAndApplyNightMode(context, targetMode);
    }

    /** 同步保存夜间模式偏好，再通知 AppCompat 应用到界面。 */
    private static void saveAndApplyNightMode(Context context, int mode) {
        context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_NIGHT_MODE, mode)
                .commit();
        AppCompatDelegate.setDefaultNightMode(mode);
    }

    /** 根据当前主题和设备 API 设置系统栏颜色及图标对比度。 */
    public static void applySystemBars(Activity activity) {
        if (activity == null) {
            return;
        }
        Window window = activity.getWindow();
        if (window == null) {
            return;
        }
        boolean dark = isDarkMode(activity);

        if (dark || Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            window.setStatusBarColor(ContextCompat.getColor(activity, R.color.paper_bg));
        } else {
            window.setStatusBarColor(ContextCompat.getColor(activity, R.color.primary_color));
        }

        if (dark || Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            window.setNavigationBarColor(ContextCompat.getColor(activity, R.color.paper_surface));
        } else {
            window.setNavigationBarColor(ContextCompat.getColor(activity, R.color.primary_dark));
        }

        WindowInsetsControllerCompat controller =
                new WindowInsetsControllerCompat(window, window.getDecorView());
        controller.setAppearanceLightStatusBars(!dark);
        controller.setAppearanceLightNavigationBars(!dark);
    }
}
