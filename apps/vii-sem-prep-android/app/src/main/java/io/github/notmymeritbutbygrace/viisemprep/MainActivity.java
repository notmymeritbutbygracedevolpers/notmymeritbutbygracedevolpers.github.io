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
import android.view.View;
import android.view.Window;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/**
 * VII Sem Prep – a full-screen shell around the live study app.
 * Loads the exact GitHub Pages link, keeps progress (localStorage),
 * works offline from the cache, and opens Drive / other links outside the app.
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
        s.setUserAgentString(s.getUserAgentString() + " VIISemPrepApp/2");
        s.setCacheMode(isOnline() ? WebSettings.LOAD_DEFAULT : WebSettings.LOAD_CACHE_ELSE_NETWORK);
        CookieManager.getInstance().setAcceptCookie(true);

        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (HOST.equals(u.getHost()) && u.getPath() != null && u.getPath().startsWith(PATH)) return false;
                openOutside(u);   // Drive textbooks, university papers, etc.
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

        if (state != null) web.restoreState(state);
        else {
            Uri deep = getIntent() != null ? getIntent().getData() : null;
            web.loadUrl(deep != null && HOST.equals(deep.getHost()) ? deep.toString() : START);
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
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (web != null) web.saveState(out);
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
