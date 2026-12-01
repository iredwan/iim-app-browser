package com.example.sitebrowser;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.webkit.WebView;

import androidx.browser.customtabs.CustomTabsIntent;

/**
 * নেভিগেশন ও URL হ্যান্ডলিং (ফিচার ২)।
 * বিশেষ স্কিম (tel, mailto, sms, geo, intent, whatsapp, market, পেমেন্ট অ্যাপ)
 * সংশ্লিষ্ট অ্যাপে খোলে; না থাকলে ওয়েব ফলব্যাক। http/https কে WebView-এ লোড করে।
 */
public final class UrlHandler {

    /** ডিফল্ট সার্চ ইঞ্জিন (ভ্যালিড URL না হলে এখানে পাঠানো হয়)। */
    private static final String SEARCH_URL = "https://www.google.com/search?q=";

    private UrlHandler() {
    }

    public static boolean isHttps(Uri uri) {
        return uri != null && "https".equals(uri.getScheme()) && uri.getHost() != null;
    }

    /**
     * URL পরিচালনা করে। true ফেরালে বাইরের অ্যাপ/অ্যাকশন চালানো হয়েছে,
     * false ফেরালে কলারকে WebView-এ লোড করতে হবে।
     */
    public static boolean handle(Context context, WebView webView, Uri uri) {
        if (uri == null) {
            return false;
        }
        String scheme = uri.getScheme();

        // http/https → WebView
        if ("http".equals(scheme) || "https".equals(scheme)) {
            return false;
        }

        // intent:// → অ্যাপ/ব্রাউজারে খোলা, না পারলে ওয়েব ফলব্যাক
        if ("intent".equals(scheme)) {
            return handleIntentScheme(context, webView, uri);
        }

        // market:// → Play Store
        if ("market".equals(scheme)) {
            return openExternal(context, uri, webView);
        }

        // বিশেষ অ্যাপ স্কিম
        if (isSpecialScheme(scheme)) {
            return openExternal(context, uri, webView);
        }

        // অচেনা স্কিম → চেষ্টা করে দেখা, না হলে সার্চ
        if (openExternal(context, uri, webView)) {
            return true;
        }
        webView.loadUrl(SEARCH_URL + Uri.encode(uri.toString()));
        return true;
    }

    private static boolean isSpecialScheme(String scheme) {
        if (scheme == null) {
            return false;
        }
        switch (scheme) {
            case "tel":
            case "mailto":
            case "sms":
            case "geo":
            case "whatsapp":
            case "bkkash":
            case "nagad":
            case "rocket":
            case "upi":
            case "gpay":
            case "phonepe":
            case "paytm":
                return true;
            default:
                return false;
        }
    }

    private static boolean handleIntentScheme(Context context, WebView webView, Uri uri) {
        try {
            Intent intent = Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME);
            // শুধু বাইরের অ্যাপে পাঠানো, ভেতরে নয়
            intent.addCategory(Intent.CATEGORY_BROWSABLE);
            intent.setComponent(null);
            intent.setSelector(null);
            context.startActivity(intent);
            return true;
        } catch (Exception e) {
            // intent URL-এর বাইরের অংশ (fallback URL) থাকলে সেটিতে যাওয়া
            String fallback = uri.getQueryParameter("fallbackUrl");
            if (fallback == null) {
                fallback = uri.getQueryParameter("browser_fallback_url");
            }
            if (fallback != null && isHttps(Uri.parse(fallback))) {
                webView.loadUrl(fallback);
            } else {
                webView.loadUrl(uri.toString().replace("intent:", "https://"));
            }
            return true;
        }
    }

    /** বাইরের অ্যাপে খোলার চেষ্টা; ব্যর্থ হলে webView-তে লোড (true)। */
    private static boolean openExternal(Context context, Uri uri, WebView webView) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, uri);
            intent.addCategory(Intent.CATEGORY_BROWSABLE);
            context.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException e) {
            // পেমেন্ট/অ্যাপ ডিপ-লিংক না থাকলে ওয়েব ফলব্যাক
            webView.loadUrl(uri.toString());
            return true;
        }
    }

    /**
     * Google/Facebook OAuth ব্লক হলে Chrome Custom Tabs ফলব্যাক।
     * Custom Tabs নাও থাকলে সাধারণ Intent।
     */
    public static void launchCustomTabs(Context context, String url) {
        try {
            CustomTabsIntent.Builder builder = new CustomTabsIntent.Builder();
            builder.setShowTitle(true);
            builder.setToolbarColor(0xFF1976D2);
            CustomTabsIntent intent = builder.build();
            intent.launchUrl(context, Uri.parse(url));
        } catch (Exception e) {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addCategory(Intent.CATEGORY_BROWSABLE);
            context.startActivity(intent);
        }
    }
}