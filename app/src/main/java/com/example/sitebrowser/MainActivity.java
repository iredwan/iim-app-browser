package com.example.sitebrowser;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.graphics.Bitmap;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.Message;
import android.print.PrintAttributes;
import android.print.PrintManager;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.HttpAuthHandler;
import android.webkit.JsPromptResult;
import android.webkit.JsResult;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.SslError;
import android.webkit.SslErrorHandler;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * মাল্টি-ট্যাব ব্রাউজার (WebView)।
 * হোম পেজ ও পেজের লিংক ধরে যেকোনো https সাইটে যাওয়া যায়;
 * বিশেষ স্কিম সংশ্লিষ্ট অ্যাপে খোলে, বাকি সার্চ ইঞ্জিনে।
 */
public class MainActivity extends AppCompatActivity {

    private TabsManager tabs;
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

        refreshLayout = findViewById(R.id.refreshLayout);
        progressBar = findViewById(R.id.progressBar);
        errorView = findViewById(R.id.errorView);
        TextView retry = findViewById(R.id.retryButton);

        // ট্যাব ব্যবস্থাপনা (প্রতিটি ট্যাবের জন্য configureWebView কল হবে)
        tabs = new TabsManager(this, refreshLayout, this::configureWebView);

        refreshLayout.setOnRefreshListener(() -> {
            WebView w = tabs.current();
            if (w != null) {
                w.reload();
            }
        });
        retry.setOnClickListener(v -> {
            errorView.setVisibility(View.GONE);
            WebView w = tabs.current();
            if (w != null && w.getUrl() != null) {
                w.reload();
            } else {
                loadHome();
            }
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (tabs.canGoBack()) {
                    tabs.goBack();
                } else {
                    finish();
                }
            }
        });

        // সেভ করা ট্যাব থাকলে ফিরিয়ে আনে, নাহলে হোম পেজ
        tabs.restore();

        checkWebViewVersion();

        splashView = findViewById(R.id.splashView);
        splashLogo = findViewById(R.id.splashLogo);
        splashName = findViewById(R.id.splashName);
        runSplashAnimation();
    }

    /** প্রতিটি নতুন WebView-এ কোর কনফিগারেশন ও ক্লায়েন্ট সেট করে। */
    @SuppressLint("SetJavaScriptEnabled")
    private void configureWebView(WebView webView) {
        // পাসওয়ার্ড অটোফিল: ফোনের সিস্টেম Autofill সার্ভিস ব্যবহার হবে
        webView.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_YES);

        // কোর WebView কনফিগারেশন (JS, DOM storage, cookies, dark mode ইত্যাদি)
        BrowserSettings.apply(this, webView);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return UrlHandler.handle(MainActivity.this, view, request.getUrl());
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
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
                HistoryManager.record(MainActivity.this, url);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    showError();
                }
            }

            // SSL এরর: ডিফল্ট বাতিল; ইউজারকে সতর্ক করে ঐচ্ছিক proceed
            @Override
            public void onReceivedSslError(WebView view, final SslErrorHandler handler,
                                           SslError error) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle(R.string.ssl_error_title)
                        .setMessage(R.string.ssl_error_message)
                        .setPositiveButton(R.string.ssl_proceed, (d, w) -> handler.proceed())
                        .setNegativeButton(R.string.ssl_cancel, (d, w) -> handler.cancel())
                        .setOnCancelListener(d -> handler.cancel())
                        .show();
            }

            // HTTP Basic Auth ডায়ালগ
            @Override
            public void onReceivedHttpAuthRequest(WebView view, final HttpAuthHandler handler,
                                                  String host, String realm) {
                final EditText user = new EditText(MainActivity.this);
                user.setHint(R.string.auth_user);
                final EditText pass = new EditText(MainActivity.this);
                pass.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
                pass.setHint(R.string.auth_pass);
                FrameLayout container = new FrameLayout(MainActivity.this);
                int pad = (int) (16 * getResources().getDisplayMetrics().density);
                container.setPadding(pad, pad, pad, pad);
                container.addView(user);
                container.addView(pass);
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) pass.getLayoutParams();
                lp.topMargin = pad;
                pass.setLayoutParams(lp);
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle(R.string.auth_title)
                        .setView(container)
                        .setPositiveButton(R.string.auth_ok, (d, w) ->
                                handler.proceed(user.getText().toString(), pass.getText().toString()))
                        .setNegativeButton(android.R.string.cancel, (d, w) -> handler.cancel())
                        .show();
            }

            // রেন্ডার প্রসেস ক্র্যাশ হলে ট্যাব পুনরায় তৈরি (ক্র্যাশ এড়াতে)
            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                String id = tabs.currentId();
                if (id != null) {
                    tabs.closeTab(id);
                }
                return true;
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progressBar.setProgress(newProgress);
            }

            // নতুন উইন্ডো/পপআপ: https হলে বর্তমান ট্যাবেই খুলবে
            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
                WebView temp = new WebView(MainActivity.this);
                BrowserSettings.apply(MainActivity.this, temp);
                temp.setWebViewClient(new WebViewClient() {
                    @Override
                    public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest request) {
                        WebView target = tabs.current();
                        if (UrlHandler.isHttps(request.getUrl())) {
                            target.loadUrl(request.getUrl().toString());
                        } else {
                            UrlHandler.handle(MainActivity.this, target, request.getUrl());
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
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        WebView w = tabs.current();
        int id = item.getItemId();
        if (id == R.id.action_tabs) {
            TabSwitcherDialog.newInstance(tabs, this::openNewTab).show(getSupportFragmentManager(), "tabs");
            return true;
        } else if (id == R.id.action_new_tab) {
            openNewTab();
            return true;
        } else if (id == R.id.action_share) {
            shareCurrent();
            return true;
        } else if (id == R.id.action_copy_link) {
            copyLink(w);
            return true;
        } else if (id == R.id.action_find) {
            FindInPageDialog.newInstance(tabs).show(getSupportFragmentManager(), "find");
            return true;
        } else if (id == R.id.action_desktop) {
            toggleDesktop(w);
            return true;
        } else if (id == R.id.action_text_size) {
            showTextSizeDialog(w);
            return true;
        } else if (id == R.id.action_bookmarks) {
            showBookmarksDialog();
            return true;
        } else if (id == R.id.action_history) {
            showHistoryDialog();
            return true;
        } else if (id == R.id.action_print) {
            printPage(w);
            return true;
        } else if (id == R.id.action_add_to_home) {
            addToHome(w);
            return true;
        } else if (id == R.id.action_clear_data) {
            showClearDataDialog();
            return true;
        } else if (id == R.id.action_settings) {
            showSettingsDialog();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void openNewTab() {
        tabs.newTab(BuildConfig.HOME_URL);
    }

    private void shareCurrent() {
        WebView w = tabs.current();
        if (w == null || w.getUrl() == null) {
            return;
        }
        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_SUBJECT, getString(R.string.share_subject));
        share.putExtra(Intent.EXTRA_TEXT, w.getUrl());
        startActivity(Intent.createChooser(share, getString(R.string.action_share)));
    }

    private void copyLink(WebView w) {
        if (w == null || w.getUrl() == null) {
            return;
        }
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("link", w.getUrl()));
            Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show();
        }
    }

    private boolean desktopMode = false;

    private void toggleDesktop(WebView w) {
        if (w == null) {
            return;
        }
        desktopMode = !desktopMode;
        WebSettings s = w.getSettings();
        if (desktopMode) {
            s.setUserAgentString("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/120.0 Safari/537.36");
        } else {
            s.setUserAgentString(null); // ডিফল্ট মোবাইল UA
        }
        w.reload();
        Toast.makeText(this, desktopMode ? R.string.action_desktop : R.string.action_settings,
                Toast.LENGTH_SHORT).show();
    }

    private void showTextSizeDialog(WebView w) {
        if (w == null) {
            return;
        }
        final String[] labels = {
                getString(R.string.text_size_small),
                getString(R.string.text_size_normal),
                getString(R.string.text_size_large)
        };
        final int[] sizes = {WebSettings.TextSize.SMALL, WebSettings.TextSize.NORMAL, WebSettings.TextSize.LARGE};
        new AlertDialog.Builder(this)
                .setTitle(R.string.action_text_size)
                .setItems(labels, (d, which) -> {
                    w.getSettings().setTextSize(sizes[which]);
                    w.reload();
                })
                .show();
    }

    private void showBookmarksDialog() {
        final List<String> urls = BookmarksManager.all(this);
        if (urls.isEmpty()) {
            Toast.makeText(this, R.string.no_bookmarks, Toast.LENGTH_SHORT).show();
            WebView cur = tabs.current();
            if (cur != null && cur.getUrl() != null) {
                BookmarksManager.add(this, cur.getUrl());
                Toast.makeText(this, R.string.bookmark_added, Toast.LENGTH_SHORT).show();
            }
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.action_bookmarks)
                .setItems(urls.toArray(new String[0]), (d, which) -> tabs.newTab(urls.get(which)))
                .setPositiveButton(R.string.bookmark_added, (d, w) -> {
                    WebView cur = tabs.current();
                    if (cur != null && cur.getUrl() != null) {
                        BookmarksManager.add(this, cur.getUrl());
                        Toast.makeText(this, R.string.bookmark_added, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNeutralButton(R.string.clear_all, (d, w) -> BookmarksManager.clear(this))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showHistoryDialog() {
        final List<String> urls = HistoryManager.all(this);
        if (urls.isEmpty()) {
            Toast.makeText(this, R.string.no_history, Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.action_history)
                .setItems(urls.toArray(new String[0]), (d, which) -> tabs.newTab(urls.get(which)))
                .setNeutralButton(R.string.clear_all, (d, w) -> HistoryManager.clear(this))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void printPage(WebView w) {
        if (w == null) {
            return;
        }
        PrintManager pm = (PrintManager) getSystemService(Context.PRINT_SERVICE);
        if (pm != null) {
            String jobName = (w.getUrl() == null) ? "iim" : w.getUrl();
            pm.print(jobName, w.createPrintDocumentAdapter(jobName),
                    new PrintAttributes.Builder().build());
        }
    }

    private void addToHome(WebView w) {
        if (w == null || w.getUrl() == null) {
            return;
        }
        Intent shortcut = new Intent(Intent.ACTION_VIEW, Uri.parse(w.getUrl()));
        shortcut.addCategory(Intent.CATEGORY_BROWSABLE);
        Intent add = new Intent("com.android.launcher.action.INSTALL_SHORTCUT");
        add.putExtra(Intent.EXTRA_SHORTCUT_INTENT, shortcut);
        add.putExtra(Intent.EXTRA_SHORTCUT_NAME, getString(R.string.app_name));
        add.putExtra(Intent.EXTRA_SHORTCUT_ICON_RESOURCE,
                Intent.ShortcutIconResource.fromContext(this, R.mipmap.ic_launcher));
        add.putExtra("duplicate", false);
        try {
            sendBroadcast(add);
            Toast.makeText(this, R.string.add_to_home, Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, R.string.add_to_home, Toast.LENGTH_SHORT).show();
        }
    }

    private void showClearDataDialog() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.action_clear_data)
                .setItems(new String[]{
                        getString(R.string.clear_cache),
                        getString(R.string.clear_cookies),
                        getString(R.string.clear_history),
                        getString(R.string.clear_all)
                }, (d, which) -> {
                    WebView cur = tabs.current();
                    switch (which) {
                        case 0:
                            if (cur != null) {
                                cur.clearCache(true);
                            }
                            break;
                        case 1:
                            CookieManager.getInstance().removeAllCookie();
                            break;
                        case 2:
                            if (cur != null) {
                                cur.clearHistory();
                            }
                            HistoryManager.clear(this);
                            break;
                        default:
                            if (cur != null) {
                                cur.clearCache(true);
                                cur.clearHistory();
                            }
                            CookieManager.getInstance().removeAllCookie();
                            HistoryManager.clear(this);
                            BookmarksManager.clear(this);
                            break;
                    }
                    Toast.makeText(this, R.string.cleared, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showSettingsDialog() {
        final int[] modes = {ThemeHelper.MODE_SYSTEM, ThemeHelper.MODE_LIGHT, ThemeHelper.MODE_DARK};
        final String[] labels = {
                getString(R.string.theme_system),
                getString(R.string.theme_light),
                getString(R.string.theme_dark)
        };
        int checked = 0;
        int current = ThemeHelper.getThemeMode(this);
        for (int i = 0; i < modes.length; i++) {
            if (modes[i] == current) {
                checked = i;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.pref_theme_title)
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    ThemeHelper.setThemeMode(this, modes[which]);
                    d.dismiss();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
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
        WebView w = tabs.current();
        if (w != null) {
            w.loadUrl(BuildConfig.HOME_URL);
        } else {
            tabs.newTab(BuildConfig.HOME_URL);
        }
    }

    private void showError() {
        progressBar.setVisibility(View.GONE);
        refreshLayout.setRefreshing(false);
        errorView.setVisibility(View.VISIBLE);
    }

    /** পুরনো WebView সংস্করণ ডিটেক্ট করে আপডেটের পরামর্শ (ফিচার ৬)। */
    private void checkWebViewVersion() {
        try {
            PackageInfo info = WebView.getCurrentWebViewPackage();
            if (info == null || info.versionName == null) {
                return;
            }
            int major = 0;
            try {
                major = Integer.parseInt(info.versionName.split("\\.")[0]);
            } catch (Exception ignored) {
            }
            if (major > 0 && major < 80) {
                Toast.makeText(this, "WebView পুরনো — Play Store থেকে আপডেট করুন",
                        Toast.LENGTH_LONG).show();
            }
        } catch (Exception ignored) {
        }
    }

    private boolean isOnline() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        NetworkInfo ni = cm == null ? null : cm.getActiveNetworkInfo();
        return ni != null && ni.isConnected();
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
        tabs.pauseAll();
        tabs.saveState();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        tabs.resumeAll();
    }

    @Override
    protected void onDestroy() {
        tabs.destroyAll();
        super.onDestroy();
    }
}