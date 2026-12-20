package com.bavauto.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.net.http.SslError;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.SslErrorHandler;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Date;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** YouTube in a full-screen WebView, with a small diagnostic bar. */
public class MainActivity extends Activity {
    private static final String URL_MOBILE = "https://m.youtube.com/";
    private static final String URL_DESKTOP = "https://www.youtube.com/";
    private static final String URL_TV = "https://www.youtube.com/tv";

    private FrameLayout root;
    private LinearLayout page;
    private TextView status;
    private WebView webView;
    private View customView;
    private WebChromeClient.CustomViewCallback customCallback;
    private String defaultUa = "";
    private String chromeVer = "100.0.0.0";
    private String currentUa = "";
    private final StringBuilder log = new StringBuilder();

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        immersive();

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        setContentView(root);

        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        root.addView(page, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(Color.rgb(20, 20, 20));
        bar.setPadding(dp(4), 0, dp(4), 0);
        page.addView(bar, new LinearLayout.LayoutParams(-1, dp(44)));

        bar.addView(barButton("Di động", () -> load(URL_MOBILE, mobileUa())));
        bar.addView(barButton("Máy tính", () -> load(URL_DESKTOP, desktopUa())));
        bar.addView(barButton("TV", () -> load(URL_TV, tvUa())));
        bar.addView(barButton("↻", () -> { if (webView != null) webView.reload(); }));
        bar.addView(barButton("Thông tin", this::showInfo));

        status = new TextView(this);
        status.setTextColor(Color.LTGRAY);
        status.setTextSize(12);
        status.setSingleLine(true);
        status.setEllipsize(TextUtils.TruncateAt.END);
        status.setPadding(dp(10), 0, dp(6), 0);
        status.setText("Khởi động…");
        bar.addView(status, new LinearLayout.LayoutParams(0, -2, 1f));

        webView = new WebView(this);
        webView.setBackgroundColor(Color.BLACK);
        page.addView(webView, new LinearLayout.LayoutParams(-1, 0, 1f));

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setJavaScriptCanOpenWindowsAutomatically(true);

        defaultUa = s.getUserAgentString() == null ? "" : s.getUserAgentString();
        Matcher m = Pattern.compile("Chrome/([\\d.]+)").matcher(defaultUa);
        if (m.find()) chromeVer = m.group(1);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(webView, true);

        webView.setWebChromeClient(new WebChromeClient() {
            @Override public void onShowCustomView(View view, CustomViewCallback cb) {
                if (customView != null) { cb.onCustomViewHidden(); return; }
                customView = view;
                customCallback = cb;
                view.setBackgroundColor(Color.BLACK);
                root.addView(view, new FrameLayout.LayoutParams(-1, -1));
                page.setVisibility(View.GONE);
                immersive();
            }
            @Override public void onHideCustomView() { hideCustomView(); }
            @Override public boolean onConsoleMessage(ConsoleMessage c) {
                if (c.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                    addLog("JS: " + c.message() + " (" + c.lineNumber() + ")");
                }
                return true;
            }
        });

        webView.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String sc = request.getUrl().getScheme();
                return !("http".equals(sc) || "https".equals(sc));
            }
            @Override public void onPageStarted(WebView v, String url, android.graphics.Bitmap f) {
                status.setText("Đang tải: " + url);
            }
            @Override public void onPageFinished(WebView v, String url) {
                status.setText("Xong: " + url);
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) {
                    String msg = "Lỗi " + e.getErrorCode() + ": " + e.getDescription();
                    status.setText(msg);
                    addLog(msg + " @ " + r.getUrl());
                }
            }
            @Override public void onReceivedSslError(WebView v, SslErrorHandler h, SslError e) {
                h.cancel();
                String msg = "Lỗi SSL (kiểm tra ngày giờ đầu xe): " + e.getPrimaryError();
                status.setText(msg);
                addLog(msg + " @ " + e.getUrl());
            }
        });

        if (state != null) webView.restoreState(state);
        else load(URL_MOBILE, mobileUa());
    }

    private Button barButton(String label, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(13);
        b.setTextColor(Color.WHITE);
        b.setBackgroundColor(Color.rgb(45, 45, 45));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(dp(10), 0, dp(10), 0);
        b.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, dp(36));
        p.setMargins(dp(3), 0, dp(3), 0);
        b.setLayoutParams(p);
        return b;
    }

    private String mobileUa() {
        return defaultUa.replace("; wv", "").replaceAll(" Version/\\d+\\.\\d+", "");
    }

    private String desktopUa() {
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/"
                + chromeVer + " Safari/537.36";
    }

    private String tvUa() {
        return "Mozilla/5.0 (SMART-TV; Linux; Tizen 5.0) AppleWebKit/537.36 (KHTML, like Gecko) "
                + "Version/5.0 TV Safari/537.36";
    }

    private void load(String url, String ua) {
        if (webView == null) return;
        currentUa = ua;
        webView.getSettings().setUserAgentString(ua);
        webView.loadUrl(url);
    }

    private void addLog(String line) {
        if (log.length() > 4000) log.delete(0, 2000);
        log.append(line).append('\n');
    }

    private void showInfo() {
        String wv = "?";
        try {
            PackageInfo pi = WebView.getCurrentWebViewPackage();
            if (pi != null) wv = pi.packageName + " " + pi.versionName;
        } catch (Throwable ignored) { }
        String tail = log.length() > 1500 ? log.substring(log.length() - 1500) : log.toString();
        String msg = "WebView: " + wv + "\nChrome engine: " + chromeVer
                + "\nNgày giờ máy: " + new Date()
                + "\n\nUA: " + currentUa
                + "\n\nNhật ký lỗi:\n" + (tail.isEmpty() ? "(chưa có)" : tail);
        new AlertDialog.Builder(this).setTitle("Thông tin").setMessage(msg)
                .setPositiveButton("Đóng", null).show();
    }

    private void immersive() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN |
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    private void hideCustomView() {
        if (customView == null) return;
        root.removeView(customView);
        customView = null;
        page.setVisibility(View.VISIBLE);
        if (customCallback != null) customCallback.onCustomViewHidden();
        customCallback = null;
        immersive();
    }

    @Override public void onBackPressed() {
        if (customView != null) hideCustomView();
        else if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (webView != null) webView.saveState(out);
    }

    @Override protected void onResume() {
        super.onResume();
        immersive();
        if (webView != null) webView.onResume();
    }

    @Override protected void onPause() {
        if (webView != null) webView.onPause();
        CookieManager.getInstance().flush();
        super.onPause();
    }

    @Override protected void onDestroy() {
        if (webView != null) {
            ((ViewGroup) webView.getParent()).removeView(webView);
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
