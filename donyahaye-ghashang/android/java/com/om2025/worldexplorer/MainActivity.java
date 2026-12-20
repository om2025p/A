package com.om2025.worldexplorer;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.ConsoleMessage;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.HashMap;
import java.util.Map;

/**
 * Hosts the single file World Explorer game.
 *
 * The page is served from an https origin backed by assets instead of file://,
 * because a real origin keeps localStorage (the world saves) stable.
 *
 * Everything that can fail is wrapped: if the WebView, the assets or the theme
 * blow up on a particular phone, the activity shows the stack trace on screen
 * with a button that shares it, instead of vanishing without a word.
 */
public class MainActivity extends Activity {

    private static final String ORIGIN = "app.local";
    private static final String START_PAGE = "https://" + ORIGIN + "/WorldExplorer.html";
    private static final String CRASH_FILE = "last-crash.txt";

    private FrameLayout root;
    private WebView web;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        installCrashHandler();

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        setContentView(root);

        try {
            boot();
        } catch (Throwable t) {
            showError("برنامه نتوانست شروع شود", t);
        }
    }

    // ---------------------------------------------------------------- startup

    @SuppressLint("SetJavaScriptEnabled")
    private void boot() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        immersive();

        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        web.setLongClickable(false);
        web.setHapticFeedbackEnabled(false);
        web.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                return true;
            }
        });
        WebView.setWebContentsDebuggingEnabled(true);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setSupportMultipleWindows(false);
        s.setGeolocationEnabled(false);
        s.setTextZoom(100);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString();
                if (!url.startsWith("https://" + ORIGIN + "/")) return null;
                String path = request.getUrl().getPath();
                if (path == null || path.equals("/")) path = "/WorldExplorer.html";
                try {
                    InputStream in = getAssets().open("game" + path);
                    Map<String, String> headers = new HashMap<String, String>();
                    headers.put("Access-Control-Allow-Origin", "*");
                    headers.put("Cache-Control", "no-cache");
                    String type = mime(path);
                    // text needs a charset; images, fonts and wasm must get null or
                    // WebView may try to decode the bytes as text and hand the page
                    // a corrupted stream.
                    String enc = (type.startsWith("text/") || type.contains("javascript")
                            || type.contains("json") || type.contains("xml")) ? "utf-8" : null;
                    WebResourceResponse r = new WebResourceResponse(type, enc, in);
                    r.setResponseHeaders(headers);
                    return r;
                } catch (IOException e) {
                    logLine("asset missing: game" + path);
                    return null;
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !request.getUrl().toString().startsWith("https://" + ORIGIN + "/");
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request != null && request.isForMainFrame()) {
                    showMessage("بارگذاری بازی ممکن نشد\n" + error.getDescription() + "\n" + request.getUrl());
                }
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                hideBanner();
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage m) {
                logLine("console: " + m.message() + " @" + m.lineNumber());
                return true;
            }
        });

        root.addView(web, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (previousCrashExists()) addCrashBanner();
        web.loadUrl(START_PAGE);
    }

    // ------------------------------------------------------------- diagnostics

    private TextView banner;

    private void addCrashBanner() {
        banner = new TextView(this);
        banner.setText("⚠️ اجرای قبلی خطا داد — برای ارسال گزارش بزن");
        banner.setBackgroundColor(0xCC552222);
        banner.setTextColor(Color.WHITE);
        banner.setTextSize(12f);
        banner.setPadding(24, 18, 24, 18);
        banner.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                shareText(readCrash());
            }
        });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = 90;
        root.addView(banner, lp);
    }

    private void hideBanner() {
        if (banner != null && banner.getParent() != null) {
            root.removeView(banner);
            banner = null;
        }
    }

    private static String mime(String path) {
        String p = path.toLowerCase();
        if (p.endsWith(".html") || p.endsWith(".htm")) return "text/html";
        if (p.endsWith(".js")) return "application/javascript";
        if (p.endsWith(".css")) return "text/css";
        if (p.endsWith(".json")) return "application/json";
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".jpg") || p.endsWith(".jpeg")) return "image/jpeg";
        if (p.endsWith(".webp")) return "image/webp";
        if (p.endsWith(".svg")) return "image/svg+xml";
        if (p.endsWith(".wasm")) return "application/wasm";
        if (p.endsWith(".mp3")) return "audio/mpeg";
        if (p.endsWith(".ogg")) return "audio/ogg";
        if (p.endsWith(".wav")) return "audio/wav";
        return "application/octet-stream";
    }

    private void immersive() {
        try {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        } catch (Throwable ignored) { }
    }

    // --------------------------------------------------------------- error UI

    private void installCrashHandler() {
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                writeCrash(e);
                if (prev != null) prev.uncaughtException(t, e);
            }
        });
    }

    private File crashFile() {
        return new File(getFilesDir(), CRASH_FILE);
    }

    private void writeCrash(Throwable e) {
        try {
            StringWriter sw = new StringWriter();
            sw.write("World Explorer " + packageVersion() + "\n");
            sw.write("android " + android.os.Build.VERSION.RELEASE + " (api " + android.os.Build.VERSION.SDK_INT + ")\n");
            sw.write("device " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL + "\n\n");
            e.printStackTrace(new PrintWriter(sw));
            FileOutputStream out = new FileOutputStream(crashFile(), false);
            out.write(sw.toString().getBytes("UTF-8"));
            out.close();
        } catch (Throwable ignored) { }
    }

    private boolean previousCrashExists() {
        try {
            return crashFile().exists() && crashFile().length() > 0;
        } catch (Throwable t) {
            return false;
        }
    }

    private String readCrash() {
        try {
            InputStream in = new java.io.FileInputStream(crashFile());
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            in.close();
            return bos.toString("UTF-8");
        } catch (Throwable t) {
            return "گزارشی ثبت نشده";
        }
    }

    private String packageVersion() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "?";
        }
    }

    private void logLine(String s) {
        try { android.util.Log.d("WorldExplorer", s); } catch (Throwable ignored) { }
    }

    private void showError(String title, Throwable e) {
        StringWriter sw = new StringWriter();
        e.printStackTrace(new PrintWriter(sw));
        writeCrash(e);
        String trace = sw.toString();
        String hint = "";
        String low = trace.toLowerCase();
        if (low.contains("webview") || low.contains("missingwebview") || low.contains("chromium")) {
            hint = "\n\n👉 راهنما: به نظر می‌رسد WebView گوشی مشکل دارد.\n"
                    + "از Play Store «Android System WebView» و «Chrome» را به‌روز کن، "
                    + "بعد دوباره برنامه را باز کن.\n";
        } else if (low.contains("outofmemory") || low.contains("memory")) {
            hint = "\n\n👉 راهنما: حافظه کم بود. چند برنامه را ببند و دوباره باز کن.\n";
        }
        showMessage(title + hint + "\n" + trace);
    }

    private void showMessage(final String text) {
        try {
            root.removeAllViews();
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setBackgroundColor(Color.BLACK);
            box.setPadding(28, 60, 28, 28);

            TextView head = new TextView(this);
            head.setText(text);
            head.setTextColor(Color.WHITE);
            head.setTextSize(12f);
            head.setTextIsSelectable(true);

            ScrollView scroll = new ScrollView(this);
            scroll.addView(head);
            box.addView(scroll, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, 24, 0, 0);

            Button share = new Button(this);
            share.setText("📤 ارسال گزارش");
            share.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    shareText(text);
                }
            });
            row.addView(share, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Button copy = new Button(this);
            copy.setText("کپی");
            copy.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    copyText(text);
                }
            });
            row.addView(copy, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 0.6f));

            box.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            root.addView(box, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } catch (Throwable ignored) { }
    }

    private void shareText(String text) {
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_SUBJECT, "World Explorer — گزارش خطا");
            i.putExtra(Intent.EXTRA_TEXT, text);
            startActivity(Intent.createChooser(i, "ارسال گزارش خطا"));
        } catch (Throwable t) {
            Toast.makeText(this, "ارسال ممکن نشد", Toast.LENGTH_SHORT).show();
        }
    }

    private void copyText(String text) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("World Explorer", text));
            Toast.makeText(this, "کپی شد", Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) { }
    }

    // -------------------------------------------------------------- lifecycle

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) immersive();
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onPause() {
        if (web != null) web.onPause();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
        immersive();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            try {
                web.loadUrl("about:blank");
                web.destroy();
            } catch (Throwable ignored) { }
            web = null;
        }
        super.onDestroy();
    }
}
