package com.example.examapp.utils;

import static org.junit.Assert.assertEquals;

import androidx.appcompat.app.AppCompatDelegate;

import org.junit.Test;

public class ThemeManagerTest {

    /** 验证浅色与深色相互切换时返回正确的夜间模式值。 */
    @Test
    public void resolveToggledNightMode_flipsBetweenLightAndDark() {
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, ThemeManager.resolveToggledNightMode(false));
        assertEquals(AppCompatDelegate.MODE_NIGHT_NO, ThemeManager.resolveToggledNightMode(true));
    }
}
