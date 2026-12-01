package com.example.sitebrowser;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * ব্রাউজিং হিস্টোরি (ফিচার ৭) — সর্বশেষ ১০০টি URL সংরক্ষণ।
 */
public final class HistoryManager {

    private static final String PREFS = "iim_history";
    private static final String KEY = "urls";
    private static final int MAX = 100;

    private HistoryManager() {
    }

    private static LinkedHashSet<String> load(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return new LinkedHashSet<>(p.getStringSet(KEY, new LinkedHashSet<String>()));
    }

    private static void save(Context c, Set<String> set) {
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        p.edit().putStringSet(KEY, set).apply();
    }

    /** পেজ ভিজিটের পর ডাকে (সর্বশেষে যোগ, ডুপ্লিকেট সরানো)। */
    public static void record(Context c, String url) {
        if (url == null || url.isEmpty()) {
            return;
        }
        LinkedHashSet<String> set = load(c);
        set.remove(url);
        set.add(url);
        List<String> list = new ArrayList<>(set);
        while (list.size() > MAX) {
            list.remove(0);
        }
        save(c, new LinkedHashSet<>(list));
    }

    public static List<String> all(Context c) {
        List<String> list = new ArrayList<>(load(c));
        java.util.Collections.reverse(list);
        return list;
    }

    public static void remove(Context c, String url) {
        LinkedHashSet<String> set = load(c);
        set.remove(url);
        save(c, set);
    }

    public static void clear(Context c) {
        save(c, new LinkedHashSet<String>());
    }
}