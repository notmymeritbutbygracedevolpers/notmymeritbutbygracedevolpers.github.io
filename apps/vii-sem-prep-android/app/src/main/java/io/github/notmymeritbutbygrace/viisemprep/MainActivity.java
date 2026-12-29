package io.github.notmymeritbutbygrace.viisemprep;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Window;
import android.content.Context;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import io.github.notmymeritbutbygrace.viisemprep.w.WBase;
import io.github.notmymeritbutbygrace.viisemprep.w.WStore;

/**
 * VII Sem Prep v4 – full-screen Android shell around the live study app, plus 8 home-screen widgets.
 * The page reports progress to the widgets through the VIIApp JavaScript bridge.
 * Loads GitHub Pages, preserves progress (localStorage), supports offline cache,
 * renders in-app Google Drive PDF & Google Docs /preview modals cleanly,
 * closes active modals on hardware Back press, and opens external links outside.
 */
public class MainActivity extends Activity {

    static final String HOST = "notmymeritbutbygracedevolpers.github.io";
    static final String PATH = "/vii-sem-prep/";
    static final String START = "https://" + HOST + PATH;

    private WebView web;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Window w = getWindow();
        w.setStatusBarColor(Color.parseColor("#6D28D9"));
        if (Build.VERSION.SDK_INT >= 27) w.setNavigationBarColor(Color.parseColor("#FFFFFF"));

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#F7F5FF"));
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);          // progress, XP, streak live in localStorage
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setTextZoom(100);
        s.setUserAgentString(s.getUserAgentString() + " VIISemPrepApp/7");
        s.setCacheMode(isOnline() ? WebSettings.LOAD_DEFAULT : WebSettings.LOAD_CACHE_ELSE_NETWORK);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            cm.setAcceptThirdPartyCookies(web, true); // required for Drive PDF & Docs /preview iframes
        }

        web.addJavascriptInterface(new Bridge(getApplicationContext()), "VIIApp");
        web.setWebChromeClient(new WebChromeClient());
        web.setDownloadListener((url, ua, cd, mime, len) -> {
            try { if (url != null && url.startsWith("http")) openOutside(Uri.parse(url)); } catch (Exception ignored) { }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                String host = u.getHost() != null ? u.getHost() : "";
                String path = u.getPath() != null ? u.getPath() : "";

                // Keep in-app iframe previews (Google Drive PDF & Google Docs /preview) inside modal
                if (!r.isForMainFrame()) {
                    if (host.endsWith("google.com") || host.endsWith("googleusercontent.com") || host.endsWith("gstatic.com")) {
                        return false;
                    }
                }

                // PDF notes and other downloads open in the phone's browser / PDF app
                if (path.toLowerCase().endsWith(".pdf") || path.toLowerCase().endsWith(".gs")) {
                    openOutside(u);
                    return true;
                }

                // Keep main-frame navigation within VII Sem Prep GitHub Pages
                if (HOST.equals(host) && path.startsWith(PATH)) {
                    return false;
                }

                // Open Drive /view, Docs /edit, NotebookLM, and university links externally
                openOutside(u);
                return true;
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame() && v.getSettings().getCacheMode() != WebSettings.LOAD_CACHE_ELSE_NETWORK) {
                    v.getSettings().setCacheMode(WebSettings.LOAD_CACHE_ELSE_NETWORK);
                    v.reload();   // retry from the offline cache
                } else if (r.isForMainFrame()) {
                    v.loadData(OFFLINE, "text/html", "UTF-8");
                }
            }
        });

        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED
                && !getPreferences(MODE_PRIVATE).getBoolean("askedNotif", false)) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("askedNotif", true).apply();
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 7);
        }
        Reminders.schedule(getApplicationContext());

        if (state != null) web.restoreState(state);
        else {
            Uri deep = getIntent() != null ? getIntent().getData() : null;
            web.loadUrl(deep != null && HOST.equals(deep.getHost()) ? deep.toString() : START);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        Uri deep = intent != null ? intent.getData() : null;
        if (web != null && deep != null && HOST.equals(deep.getHost())) {
            web.loadUrl(deep.toString());
        }
    }

    private void openOutside(Uri u) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, u));
        } catch (Exception ignored) { }
    }

    private boolean isOnline() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        NetworkInfo n = cm != null ? cm.getActiveNetworkInfo() : null;
        return n != null && n.isConnected();
    }

    @Override
    public void onBackPressed() {
        if (web == null) {
            super.onBackPressed();
            return;
        }
        // First try closing any open v3 modal (Drive PDF preview, Docs preview, Fullscreen Mind Map)
        web.evaluateJavascript(
            "(function(){ return (typeof window.__closeActiveModal === 'function' && window.__closeActiveModal()) ? '1' : '0'; })()",
            value -> {
                if ("\"1\"".equals(value)) {
                    return; // Modal closed cleanly
                }
                if (web.canGoBack()) web.goBack();
                else MainActivity.super.onBackPressed();
            }
        );
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (web != null) web.saveState(out);
    }

    @Override
    protected void onResume() {
        super.onResume();
        WStore.refreshIfStale(this);
    }

    /** Progress summary from the study page → widgets. Only stores a small JSON string. */
    static final class Bridge {
        final Context ctx;
        Bridge(Context c) { ctx = c; }

        @JavascriptInterface
        public void saveProgress(String json) {
            if (json == null || json.length() > 20000 || !json.startsWith("{")) return;
            WStore.prefs(ctx).edit().putString("progress", json).putLong("progressAt", System.currentTimeMillis()).apply();
            WBase.refreshAll(ctx);
        }

        @JavascriptInterface
        public int widgetsVersion() { return 2; }

        /** Study alarms from the page → AlarmManager (ring even when the app is closed). */
        @JavascriptInterface
        public void setReminders(String json) { Reminders.save(ctx, json); }
    }

    @Override
    protected void onPause() {
        super.onPause();
        CookieManager.getInstance().flush();
    }

    static final String OFFLINE = "<html><body style='font-family:sans-serif;padding:32px;background:#F7F5FF;color:#1E1B4B'>"
            + "<h2>You're offline</h2><p>Open the app once with internet so it can save everything for offline study. "
            + "After that it works without a connection.</p>"
            + "<p><a href='" + START + "' style='color:#7C3AED;font-weight:bold'>Try again</a></p></body></html>";
}
