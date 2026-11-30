package com.example.sitebrowser;

import android.annotation.SuppressLint;
import android.graphics.Bitmap;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.Message;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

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

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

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

        // লগইন সেশন (কুকি) ধরে রাখা; থার্ড-পার্টি কুকি বন্ধ
        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(webView, false);
        refreshLayout = findViewById(R.id.refreshLayout);
        progressBar = findViewById(R.id.progressBar);
        errorView = findViewById(R.id.errorView);
        TextView retry = findViewById(R.id.retryButton);

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setBuiltInZoomControls(false);
        s.setSafeBrowsingEnabled(true);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                // true = ব্লক। শুধু https পেজ চলবে; intent:, file:, tel:, market: ইত্যাদি ব্লক।
                return !isHttps(request.getUrl());
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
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
                temp.setWebViewClient(new WebViewClient() {
                    @Override
                    public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest request) {
                        if (isHttps(request.getUrl())) {
                            webView.loadUrl(request.getUrl().toString());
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
        });

        // ডাউনলোড বন্ধ (কোনো DownloadListener সেট করা হয়নি)
        webView.setOnLongClickListener(v -> true); // লং-প্রেস মেনু (লিংক কপি/শেয়ার) বন্ধ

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
