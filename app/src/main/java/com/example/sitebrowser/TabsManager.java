package com.example.sitebrowser;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.webkit.WebView;

import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * মাল্টি-ট্যাব ব্যবস্থাপনা (ফিচার ৩)।
 * প্রতিটি ট্যাবের আলাদা WebView, history ও scroll position থাকে।
 * ট্যাবের URL তালিকা SharedPreferences-এ সেভ হয় (অ্যাপ রিস্টার্টে ফিরে আসে)।
 */
public class TabsManager {

    /** প্রতিটি নতুন WebView কনফিগার করার কলব্যাক (MainActivity থেকে আসে)। */
    public interface Factory {
        void configure(WebView webView);
    }

    private static final String PREFS = "iim_tabs";
    private static final String KEY_URLS = "urls";
    private static final String KEY_CURRENT = "current";

    private final Context context;
    private final SwipeRefreshLayout container;
    private final Factory factory;
    private final LinkedHashMap<String, WebView> tabs = new LinkedHashMap<>();
    private String currentId;
    private int counter = 0;

    public TabsManager(Context context, SwipeRefreshLayout container, Factory factory) {
        this.context = context;
        this.container = container;
        this.factory = factory;
    }

    private String nextId() {
        return "tab_" + (++counter);
    }

    /** নতুন ট্যাব খুলে সেটিতে যায়। */
    public WebView newTab(String url) {
        WebView webView = new WebView(context);
        factory.configure(webView);
        String id = nextId();
        tabs.put(id, webView);
        switchTo(id);
        if (url != null) {
            webView.loadUrl(url);
        }
        return webView;
    }

    public void switchTo(String id) {
        WebView webView = tabs.get(id);
        if (webView == null) {
            return;
        }
        currentId = id;
        container.removeAllViews();
        container.addView(webView, new SwipeRefreshLayout.LayoutParams(
                SwipeRefreshLayout.LayoutParams.MATCH_PARENT,
                SwipeRefreshLayout.LayoutParams.MATCH_PARENT));
    }

    public void closeTab(String id) {
        WebView webView = tabs.remove(id);
        if (webView != null) {
            container.removeView(webView);
            webView.destroy();
        }
        if (tabs.isEmpty()) {
            newTab(BuildConfig.HOME_URL);
            return;
        }
        if (id.equals(currentId)) {
            switchTo(tabs.keySet().iterator().next());
        }
    }

    public WebView current() {
        return tabs.get(currentId);
    }

    public WebView get(String id) {
        return tabs.get(id);
    }

    public String currentId() {
        return currentId;
    }

    public int size() {
        return tabs.size();
    }

    public List<String> ids() {
        return new ArrayList<>(tabs.keySet());
    }

    public String urlOf(String id) {
        WebView w = tabs.get(id);
        return w == null ? null : w.getUrl();
    }

    public boolean canGoBack() {
        WebView w = current();
        return w != null && w.canGoBack();
    }

    public void goBack() {
        WebView w = current();
        if (w != null) {
            w.goBack();
        }
    }

    public void pauseAll() {
        for (WebView w : tabs.values()) {
            w.onPause();
        }
    }

    public void resumeAll() {
        for (WebView w : tabs.values()) {
            w.onResume();
        }
    }

    public void destroyAll() {
        for (WebView w : tabs.values()) {
            container.removeView(w);
            w.destroy();
        }
        tabs.clear();
        currentId = null;
    }

    /** ট্যাবের URL তালিকা সেভ করে। */
    public void saveState() {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        List<String> urls = new ArrayList<>();
        for (Map.Entry<String, WebView> e : tabs.entrySet()) {
            String url = e.getValue().getUrl();
            urls.add(url == null ? "" : url);
        }
        prefs.edit().putString(KEY_URLS, String.join("\n", urls))
                .putString(KEY_CURRENT, currentId == null ? "" : currentId)
                .apply();
    }

    /** সেভ করা ট্যাব পুনরুদ্ধার করে। প্রথমবার কিছু না থাকলে হোম পেজ খোলে। */
    public void restore() {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String joined = prefs.getString(KEY_URLS, "");
        if (joined == null || joined.trim().isEmpty()) {
            newTab(BuildConfig.HOME_URL);
            return;
        }
        String[] urls = joined.split("\n");
        String firstId = null;
        for (String url : urls) {
            WebView w = newTab(url.trim().isEmpty() ? BuildConfig.HOME_URL : url.trim());
            if (firstId == null) {
                firstId = currentId;
            }
        }
        // শেষের বদলে প্রথম ট্যাবে ফেরা (এক্সপ্লোর করার সময় যেন হোম আগে আসে)
        if (firstId != null) {
            switchTo(firstId);
        }
    }

    /** থাম্বনেইল: ওয়েবপেজের বর্তমান দৃশ্য স্কেল করে বitmap। */
    public static Bitmap thumbnail(WebView webView, int width, int height) {
        try {
            Bitmap bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bmp);
            canvas.drawColor(Color.WHITE);
            webView.draw(canvas);
            return bmp;
        } catch (Exception e) {
            return null;
        }
    }
}