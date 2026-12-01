package com.example.sitebrowser;

import android.content.Context;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;

import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewFeature;

/**
 * কোর WebView কনফিগারেশন (ফিচার ১) এক জায়গায় কেন্দ্রীভূত করে।
 * MainActivity-তে বিদ্যমান ইনলাইন সেটিংসের বদলে এটি ব্যবহার করা হয়।
 */
public final class BrowserSettings {

    private BrowserSettings() {
    }

    /** প্রয়োজনীয় সব WebSettings ও কুকি কনফিগারেশন প্রয়োগ করে। */
    public static void apply(Context context, WebView webView) {
        WebSettings s = webView.getSettings();

        // JavaScript ও পপআপ
        s.setJavaScriptEnabled(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);

        // স্টোরেজ ও ক্যাশ
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setAppCacheEnabled(true);

        // জুম (কন্ট্রোল লুকানো)
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);

        // ভিউপোর্ট
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);

        // মিডিয়া প্লেব্যাক
        s.setMediaPlaybackRequiresUserGesture(false);

        // ফাইল/কনটেন্ট অ্যাক্সেস (ফাইল আপলোড/ডাউনলোডের জন্য)
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        // নিরাপত্তা: file:// থেকে অন্য উৎসে অ্যাক্সেস বন্ধ
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);

        // মিশ্র কনটেন্ট (compatibility)
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);

        // Safe Browsing
        if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
            WebSettingsCompat.setSafeBrowsingEnabled(s, true);
        } else {
            s.setSafeBrowsingEnabled(true);
        }

        // একাধিক উইন্ডো (target=_blank / window.open)
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);

        // কুকি: first-party ও third-party দুটোই, সেশন পার্সিস্ট
        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(webView, true);

        // ডার্ক মোড: সিস্টেম ডার্ক হলে ওয়েবসাইটে prefers-color-scheme পৌঁছাবে
        applyDarkMode(s, ThemeHelper.isForceDark(context));
    }

    /** অ্যালগরিদমিক ডার্ক ও ফোর্স-ডার্ক প্রয়োগ (সাপোর্ট থাকলে)। */
    public static void applyDarkMode(WebSettings s, boolean forceDark) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(s, true);
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
            WebSettingsCompat.setForceDark(s, forceDark
                    ? WebSettingsCompat.FORCE_DARK_ON
                    : WebSettingsCompat.FORCE_DARK_OFF);
        }
    }
}