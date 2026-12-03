package com.example.examapp.utils;

import static org.junit.Assert.assertEquals;

import androidx.appcompat.app.AppCompatDelegate;

import org.junit.Test;

public class ThemeManagerTest {

    @Test
    public void resolveToggledNightMode_flipsBetweenLightAndDark() {
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, ThemeManager.resolveToggledNightMode(false));
        assertEquals(AppCompatDelegate.MODE_NIGHT_NO, ThemeManager.resolveToggledNightMode(true));
    }
}
