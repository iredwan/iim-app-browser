package com.example.sitebrowser;

import android.app.DownloadManager;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.util.Base64;
import android.webkit.DownloadListener;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;

/**
 * ডাউনলোড হ্যান্ডলিং (ফিচার ৪)।
 * সাধারণ http/https → Android DownloadManager (নোটিফিকেশনসহ)।
 * blob:/data: → JS দিয়ে base64 এনে ফাইলে সেভ।
 */
public final class DownloadHandler {

    private DownloadHandler() {
    }

    public static void attach(final Context context, final WebView webView) {
        webView.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String userAgent,
                                        String contentDisposition, String mimetype,
                                        long contentLength) {
                if (url.startsWith("blob:") || url.startsWith("data:")) {
                    fetchBlob(context, webView, url, mimetype);
                } else {
                    enqueue(context, url, userAgent, contentDisposition, mimetype);
                }
            }
        });
    }

    private static void enqueue(Context context, String url, String ua,
                                String contentDisposition, String mimetype) {
        try {
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
            request.setMimeType(mimetype);
            request.addRequestHeader("User-Agent", ua);
            String name = guessName(url, contentDisposition, mimetype);
            request.setTitle(name);
            request.setDescription(context.getString(R.string.download_started));
            request.setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            DownloadManager dm = (DownloadManager) context.getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm != null) {
                dm.enqueue(request);
                Toast.makeText(context, R.string.download_started, Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Toast.makeText(context, R.string.download_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private static String guessName(String url, String disposition, String mimetype) {
        String name = null;
        if (disposition != null) {
            int f = disposition.indexOf("filename=");
            if (f >= 0) {
                name = disposition.substring(f + 9).replace("\"", "").trim();
            }
        }
        if (name == null || name.isEmpty()) {
            name = url.substring(url.lastIndexOf('/') + 1);
            int q = name.indexOf('?');
            if (q >= 0) {
                name = name.substring(0, q);
            }
        }
        if (name == null || name.isEmpty() || name.contains(".") == false) {
            String ext = extForMime(mimetype);
            name = "download_" + System.currentTimeMillis() + ext;
        }
        return name;
    }

    private static String extForMime(String mimetype) {
        if (mimetype == null) {
            return ".bin";
        }
        if (mimetype.contains("pdf")) return ".pdf";
        if (mimetype.contains("zip")) return ".zip";
        if (mimetype.contains("png")) return ".png";
        if (mimetype.contains("jpeg") || mimetype.contains("jpg")) return ".jpg";
        if (mimetype.contains("gif")) return ".gif";
        if (mimetype.contains("text")) return ".txt";
        return ".bin";
    }

    /** blob:/data: URL কে JS দিয়ে base64 হিসেবে এনে ফাইলে লেখা। */
    private static void fetchBlob(Context context, WebView webView, String url, String mimetype) {
        final String mime = (mimetype == null) ? "application/octet-stream" : mimetype;
        webView.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public void save(String base64) {
                saveBase64(context, base64, mime);
            }
        }, "AndroidBlobSaver");

        String js = "(function(){" +
                "var xhr=new XMLHttpRequest();" +
                "xhr.open('GET','" + url + "',true);" +
                "xhr.responseType='blob';" +
                "xhr.onload=function(){" +
                "var r=new FileReader();" +
                "r.onloadend=function(){" +
                "AndroidBlobSaver.save(r.result.split(',')[1]);" +
                "};" +
                "r.readAsDataURL(xhr.response);" +
                "};" +
                "xhr.send();" +
                "})();";
        webView.evaluateJavascript(js, null);
        // নিরাপত্তা: কাজ শেষে ইন্টারফেস সরানো (পরবর্তী লোডে পুনরায় যোগ হবে)
        webView.removeJavascriptInterface("AndroidBlobSaver");
    }

    private static void saveBase64(Context context, String base64, String mimetype) {
        try {
            byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
            String name = "download_" + System.currentTimeMillis() + extForMime(mimetype);
            File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (!dir.exists()) {
                dir.mkdirs();
            }
            File file = new File(dir, name);
            FileOutputStream fos = new FileOutputStream(file);
            fos.write(bytes);
            fos.close();
            Toast.makeText(context, R.string.download_complete, Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(context, R.string.download_failed, Toast.LENGTH_SHORT).show();
        }
    }
}