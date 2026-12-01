package com.example.sitebrowser;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * বুকমার্ক ব্যবস্থাপনা (ফিচার ৭) — SharedPreferences-ভিত্তিক সহজ সংরক্ষণ।
 */
public final class BookmarksManager {

    private static final String PREFS = "iim_bookmarks";
    private static final String KEY = "urls";

    private BookmarksManager() {
    }

    private static Set<String> load(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return new LinkedHashSet<>(p.getStringSet(KEY, new LinkedHashSet<String>()));
    }

    private static void save(Context c, Set<String> set) {
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        p.edit().putStringSet(KEY, set).apply();
    }

    public static List<String> all(Context c) {
        return new ArrayList<>(load(c));
    }

    public static boolean contains(Context c, String url) {
        return url != null && load(c).contains(url);
    }

    public static void add(Context c, String url) {
        if (url == null) {
            return;
        }
        Set<String> set = load(c);
        set.add(url);
        save(c, set);
    }

    public static void remove(Context c, String url) {
        Set<String> set = load(c);
        set.remove(url);
        save(c, set);
    }

    public static void clear(Context c) {
        save(c, new LinkedHashSet<String>());
    }
}