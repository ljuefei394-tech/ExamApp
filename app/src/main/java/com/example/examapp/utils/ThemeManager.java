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

    private ThemeManager() {
    }

    public static void applySavedTheme(Context context) {
        int mode = getSavedNightMode(context);
        if (AppCompatDelegate.getDefaultNightMode() != mode) {
            AppCompatDelegate.setDefaultNightMode(mode);
        }
    }

    public static int getSavedNightMode(Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getInt(KEY_NIGHT_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
    }

    public static boolean isDarkMode(Context context) {
        int uiMode = context.getResources().getConfiguration().uiMode;
        return (uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    public static int resolveToggledNightMode(boolean currentlyDark) {
        return currentlyDark ? AppCompatDelegate.MODE_NIGHT_NO : AppCompatDelegate.MODE_NIGHT_YES;
    }

    public static void toggleDarkMode(Context context) {
        int nextMode = resolveToggledNightMode(isDarkMode(context));
        saveAndApplyNightMode(context, nextMode);
    }

    public static void setDarkMode(Context context, boolean dark) {
        int targetMode = dark ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO;
        if (getSavedNightMode(context) == targetMode && isDarkMode(context) == dark) {
            return;
        }
        saveAndApplyNightMode(context, targetMode);
    }

    private static void saveAndApplyNightMode(Context context, int mode) {
        context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_NIGHT_MODE, mode)
                .commit();
        AppCompatDelegate.setDefaultNightMode(mode);
    }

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
