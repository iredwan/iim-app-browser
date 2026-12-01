package com.example.sitebrowser;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.Message;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.JsPromptResult;
import android.webkit.JsResult;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * সার্চ/অ্যাড্রেস বার ছাড়া ব্রাউজার।
 * ইউজার শুধু হোম পেজ ও পেজের ভিতরের লিংক ধরে যেকোনো https সাইটে যেতে পারে।
 */
public class MainActivity extends AppCompatActivity {

    private WebView webView;
    private SwipeRefreshLayout refreshLayout;
    private ProgressBar progressBar;
    private View errorView;
    private View splashView;
    private View splashLogo;
    private View splashName;
    private String lastUrl;
    private int redirectCount;
    private ValueCallback<Uri[]> filePathCallback;
    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private static final int FILE_CHOOSER_REQ = 4201;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // সেভ করা থিম মোড প্রয়োগ (System/Light/Dark)
        ThemeHelper.applySaved(this);

        // স্ক্রিনশট ও রিসেন্ট-অ্যাপ প্রিভিউ বন্ধ (লগইন/পাসওয়ার্ড স্ক্রিন সুরক্ষিত রাখতে)
        if (BuildConfig.SECURE_SCREEN) {
            getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE,
                    WindowManager.LayoutParams.FLAG_SECURE);
        }

        setContentView(R.layout.activity_main);

        webView = findViewById(R.id.webView);

        // পাসওয়ার্ড সেভ/অটোফিল: ফোনের সিস্টেম Autofill সার্ভিস (Google Password Manager, Bitwarden ইত্যাদি) ব্যবহার হবে।
        // অ্যাপ নিজে কোনো পাসওয়ার্ড দেখে না বা সংরক্ষণ করে না।
        webView.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_YES);

        // কোর WebView কনফিগারেশন (JS, DOM storage, cookies, dark mode ইত্যাদি)
        BrowserSettings.apply(this, webView);

        refreshLayout = findViewById(R.id.refreshLayout);
        progressBar = findViewById(R.id.progressBar);
        errorView = findViewById(R.id.errorView);
        TextView retry = findViewById(R.id.retryButton);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                // http/https → ভেতরে; বিশেষ স্কিম → সংশ্লিষ্ট অ্যাপে; বাকি → সার্চ
                return UrlHandler.handle(MainActivity.this, view, request.getUrl());
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                // রিডাইরেক্ট লুপ ডিটেকশন
                if (url != null && url.equals(lastUrl)) {
                    redirectCount++;
                    if (redirectCount > 5) {
                        showError();
                        return;
                    }
                } else {
                    redirectCount = 0;
                    lastUrl = url;
                }
                progressBar.setVisibility(View.VISIBLE);
                errorView.setVisibility(View.GONE);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                progressBar.setVisibility(View.GONE);
                refreshLayout.setRefreshing(false);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    showError();
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progressBar.setProgress(newProgress);
            }

            // নতুন উইন্ডো/পপআপ: https হলে একই WebView-তে খুলবে (আলাদা ট্যাব/উইন্ডো নেই)
            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
                WebView temp = new WebView(MainActivity.this);
                BrowserSettings.apply(MainActivity.this, temp);
                temp.setWebViewClient(new WebViewClient() {
                    @Override
                    public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest request) {
                        if (UrlHandler.isHttps(request.getUrl())) {
                            webView.loadUrl(request.getUrl().toString());
                        } else {
                            UrlHandler.handle(MainActivity.this, webView, request.getUrl());
                        }
                        v.destroy();
                        return true;
                    }
                });
                WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
                transport.setWebView(temp);
                resultMsg.sendToTarget();
                return true;
            }

            // ফাইল আপলোড (গ্যালারি/ক্যামেরা/ফাইল ম্যানেজার, একাধিক ফাইল)
            @Override
            public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (filePathCallback != null) {
                    filePathCallback.onReceiveValue(null);
                }
                filePathCallback = callback;
                Intent intent;
                try {
                    intent = params.createIntent();
                } catch (Exception e) {
                    filePathCallback = null;
                    return false;
                }
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                Intent chooser = Intent.createChooser(intent, "Choose File");
                // ক্যামেরা অপশন (accept image হলে)
                try {
                    String[] accept = params.getAcceptTypes();
                    boolean wantsImage = accept != null;
                    for (String a : accept == null ? new String[0] : accept) {
                        if (a != null && a.contains("image")) {
                            wantsImage = true;
                        }
                    }
                    if (wantsImage) {
                        Intent camera = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                        if (camera.resolveActivity(getPackageManager()) != null) {
                            chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[]{camera});
                        }
                    }
                } catch (Exception ignored) {
                }
                try {
                    startActivityForResult(chooser, FILE_CHOOSER_REQ);
                } catch (ActivityNotFoundException e) {
                    filePathCallback = null;
                    return false;
                }
                return true;
            }

            // ক্যামেরা/মাইক পারমিশন (WebRTC ভিডিও কল, QR স্ক্যান)
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                List<String> perms = new ArrayList<>();
                for (String r : request.getResources()) {
                    if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r)) {
                        perms.add(Manifest.permission.CAMERA);
                    } else if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)) {
                        perms.add(Manifest.permission.RECORD_AUDIO);
                    }
                }
                if (perms.isEmpty()) {
                    request.deny();
                    return;
                }
                PermissionHelper.request(MainActivity.this, perms.toArray(new String[0]),
                        granted -> {
                            if (granted) {
                                request.grant(request.getResources());
                            } else {
                                request.deny();
                            }
                        });
            }

            // লোকেশন (Google Maps ইত্যাদি)
            @Override
            public void onGeolocationPermissionsShowPrompt(final String origin,
                                                           final GeolocationPermissions.Callback callback) {
                PermissionHelper.request(MainActivity.this,
                        new String[]{Manifest.permission.ACCESS_FINE_LOCATION},
                        granted -> callback.invoke(origin, granted, false));
            }

            // ফুলস্ক্রিন ভিডিও
            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customView != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                customView = view;
                customViewCallback = callback;
                getWindow().getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
                ((FrameLayout) getWindow().getDecorView()).addView(customView,
                        new FrameLayout.LayoutParams(-1, -1));
            }

            @Override
            public void onHideCustomView() {
                if (customView == null) {
                    return;
                }
                getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
                FrameLayout decor = (FrameLayout) getWindow().getDecorView();
                decor.removeView(customView);
                customView = null;
                if (customViewCallback != null) {
                    customViewCallback.onCustomViewHidden();
                    customViewCallback = null;
                }
            }

            // JS ডায়ালগ: alert / confirm / prompt
            @Override
            public boolean onJsAlert(WebView view, String url, String message,
                                     final JsResult result) {
                new AlertDialog.Builder(MainActivity.this)
                        .setMessage(message)
                        .setPositiveButton(android.R.string.ok, (d, w) -> result.confirm())
                        .setNegativeButton(android.R.string.cancel, (d, w) -> result.cancel())
                        .setOnCancelListener(d -> result.cancel())
                        .show();
                return true;
            }

            @Override
            public boolean onJsConfirm(WebView view, String url, String message,
                                       final JsResult result) {
                new AlertDialog.Builder(MainActivity.this)
                        .setMessage(message)
                        .setPositiveButton(android.R.string.ok, (d, w) -> result.confirm())
                        .setNegativeButton(android.R.string.cancel, (d, w) -> result.cancel())
                        .setOnCancelListener(d -> result.cancel())
                        .show();
                return true;
            }

            @Override
            public boolean onJsPrompt(WebView view, String url, String message,
                                      String defaultValue, final JsPromptResult result) {
                final EditText input = new EditText(MainActivity.this);
                input.setInputType(InputType.TYPE_CLASS_TEXT);
                input.setText(defaultValue);
                new AlertDialog.Builder(MainActivity.this)
                        .setMessage(message)
                        .setView(input)
                        .setPositiveButton(android.R.string.ok, (d, w) ->
                                result.confirm(input.getText().toString()))
                        .setNegativeButton(android.R.string.cancel, (d, w) -> result.cancel())
                        .setOnCancelListener(d -> result.cancel())
                        .show();
                return true;
            }
        });

        // ডাউনলোড চালু (DownloadManager + blob/data ফলব্যাক)
        DownloadHandler.attach(this, webView);

        // লং-প্রেস মেনু বন্ধ (লিংক কপি/শেয়ার)
        webView.setOnLongClickListener(v -> true);

        refreshLayout.setOnRefreshListener(() -> webView.reload());
        retry.setOnClickListener(v -> {
            errorView.setVisibility(View.GONE);
            if (webView.getUrl() != null) {
                webView.reload();
            } else {
                loadHome();
            }
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (webView.canGoBack()) {
                    webView.goBack();
                } else {
                    finish();
                }
            }
        });

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {
            loadHome();
        }

        splashView = findViewById(R.id.splashView);
        splashLogo = findViewById(R.id.splashLogo);
        splashName = findViewById(R.id.splashName);
        runSplashAnimation();
    }

    private void runSplashAnimation() {
        if (splashView == null) {
            return;
        }
        splashLogo.setScaleX(0.5f);
        splashLogo.setScaleY(0.5f);
        splashLogo.setAlpha(0f);
        splashLogo.setRotation(-30f);
        splashName.setAlpha(0f);

        splashLogo.animate()
                .scaleX(1f).scaleY(1f)
                .alpha(1f)
                .rotation(0f)
                .setStartDelay(100L)
                .setDuration(700L)
                .setInterpolator(new OvershootInterpolator())
                .withEndAction(() -> splashName.animate()
                        .alpha(1f)
                        .setDuration(400L)
                        .withEndAction(() -> splashView.animate()
                                .alpha(0f)
                                .setStartDelay(500L)
                                .setDuration(400L)
                                .withEndAction(() -> splashView.setVisibility(View.GONE))
                                .start())
                        .start())
                .start();
    }

    private void loadHome() {
        errorView.setVisibility(View.GONE);
        if (!isOnline()) {
            showError();
            return;
        }
        webView.loadUrl(BuildConfig.HOME_URL);
    }

    private void showError() {
        progressBar.setVisibility(View.GONE);
        refreshLayout.setRefreshing(false);
        errorView.setVisibility(View.VISIBLE);
    }

    private static boolean isHttps(Uri uri) {
        return uri != null && "https".equals(uri.getScheme()) && uri.getHost() != null;
    }

    private boolean isOnline() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        NetworkInfo ni = cm == null ? null : cm.getActiveNetworkInfo();
        return ni != null && ni.isConnected();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        webView.saveState(outState);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER_REQ) {
            if (filePathCallback == null) {
                return;
            }
            Uri[] results = null;
            if (resultCode == Activity.RESULT_OK && data != null) {
                if (data.getClipData() != null) {
                    int count = data.getClipData().getItemCount();
                    results = new Uri[count];
                    for (int i = 0; i < count; i++) {
                        results[i] = data.getClipData().getItemAt(i).getUri();
                    }
                } else if (data.getData() != null) {
                    results = new Uri[]{data.getData()};
                }
            }
            filePathCallback.onReceiveValue(results);
            filePathCallback = null;
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        PermissionHelper.handleResult(requestCode, grantResults);
    }

    @Override
    protected void onPause() {
        CookieManager.getInstance().flush(); // লগইন সেশন ডিস্কে সেভ
        webView.onPause();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        webView.onResume();
    }

    @Override
    protected void onDestroy() {
        webView.destroy();
        super.onDestroy();
    }
}
