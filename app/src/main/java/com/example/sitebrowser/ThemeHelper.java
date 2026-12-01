package com.example.sitebrowser;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

/**
 * অ্যাপের থিম মোড (System / Light / Dark) ও ওয়েবসাইট ফোর্স-ডার্ক পছন্দ পরিচালনা করে।
 * বিদ্যমান স্টোরেজ পদ্ধতি হিসেবে SharedPreferences ব্যবহার করা হচ্ছে।
 */
public final class ThemeHelper {

    private static final String PREFS = "iim_prefs";
    private static final String KEY_THEME = "theme_mode";
    private static final String KEY_FORCE_DARK = "force_dark";

    public static final int MODE_SYSTEM = 0;
    public static final int MODE_LIGHT = 1;
    public static final int MODE_DARK = 2;

    private ThemeHelper() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static int getThemeMode(Context c) {
        return prefs(c).getInt(KEY_THEME, MODE_SYSTEM);
    }

    public static void setThemeMode(Context c, int mode) {
        prefs(c).edit().putInt(KEY_THEME, mode).apply();
        applyMode(mode);
    }

    public static void applyMode(int mode) {
        int night;
        switch (mode) {
            case MODE_LIGHT:
                night = AppCompatDelegate.MODE_NIGHT_NO;
                break;
            case MODE_DARK:
                night = AppCompatDelegate.MODE_NIGHT_YES;
                break;
            default:
                night = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
                break;
        }
        AppCompatDelegate.setDefaultNightMode(night);
    }

    /** অ্যাপ চালু হলে সেভ করা মোড প্রয়োগ করে (MainActivity.onCreate-এ একবার)। */
    public static void applySaved(Context c) {
        applyMode(getThemeMode(c));
    }

    public static boolean isForceDark(Context c) {
        return prefs(c).getBoolean(KEY_FORCE_DARK, false);
    }

    public static void setForceDark(Context c, boolean value) {
        prefs(c).edit().putBoolean(KEY_FORCE_DARK, value).apply();
    }
}