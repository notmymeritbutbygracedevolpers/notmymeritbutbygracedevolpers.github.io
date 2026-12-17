package io.github.notmymeritbutbygrace.sna;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintManager;
import android.provider.MediaStore;
import android.speech.tts.TextToSpeech;
import android.util.Base64;
import android.view.Window;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.Locale;

/**
 * SNA – Student Nurses App: full-screen Android shell around https://notmymeritbutbygracedevolpers.github.io/sna/.
 * Shows Google Drive previews inside the app, sends Drive downloads and other sites to the right app,
 * keeps saved items in localStorage, works offline through the site's service worker, saves backups to
 * Downloads, prints letters to PDF, shares text and maps hardware Back to the app (window.onBack).
 */
public class MainActivity extends Activity {

    static final String HOST = "notmymeritbutbygracedevolpers.github.io";
    static final String PATH = "/sna/";
    static final String START = "https://" + HOST + PATH;
    static final int REQ_FILE = 4101;

    private WebView web;
    private ValueCallback<Uri[]> fileCallback;
    private TextToSpeech tts;
    private WebView printView;   // kept referenced until the print job is spooled

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Window w = getWindow();
        w.setStatusBarColor(Color.parseColor("#0B121A"));
        if (Build.VERSION.SDK_INT >= 27) w.setNavigationBarColor(Color.parseColor("#0B121A"));

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#0B121A"));
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);          // progress, notes, marks live in localStorage
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);         // file chooser results (content://)
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setTextZoom(100);
        s.setUserAgentString(s.getUserAgentString() + " SNAApp/2");
        s.setCacheMode(isOnline() ? WebSettings.LOAD_DEFAULT : WebSettings.LOAD_CACHE_ELSE_NETWORK);

        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);   // Google Drive previews in iframes

        // Drive "download" responses and any other file go to the browser / Drive app, which handles them best
        web.setDownloadListener((DownloadListener) (url, ua, disp, mime, len) -> openOutside(Uri.parse(url)));

        tts = new TextToSpeech(this, status -> { });
        web.addJavascriptInterface(new Bridge(this), "AndroidBridge");

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                try {
                    Intent i = params.createIntent();
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    startActivityForResult(Intent.createChooser(i, "Choose file"), REQ_FILE);
                } catch (Exception e) {
                    fileCallback = null;
                    toast("No file picker available");
                    return false;
                }
                return true;
            }
        });

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                String host = u.getHost() != null ? u.getHost() : "";
                String path = u.getPath() != null ? u.getPath() : "";
                if (!r.isForMainFrame()) return false;
                if (HOST.equals(host) && path.startsWith(PATH)) return false;   // stay inside SNA
                openOutside(u);                                                  // Drive, Sheets, other sites
                return true;
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (!r.isForMainFrame()) return;
                if (v.getSettings().getCacheMode() != WebSettings.LOAD_CACHE_ELSE_NETWORK) {
                    v.getSettings().setCacheMode(WebSettings.LOAD_CACHE_ELSE_NETWORK);
                    v.reload();   // retry from the offline cache
                } else {
                    v.loadDataWithBaseURL(START, OFFLINE, "text/html", "UTF-8", null);
                }
            }
        });

        if (state != null) web.restoreState(state);
        else {
            Uri deep = getIntent() != null ? getIntent().getData() : null;
            web.loadUrl(deep != null && HOST.equals(deep.getHost()) ? deep.toString() : START);
        }
    }

    /** Native helpers used by the web app (window.AndroidBridge). All calls are optional on the web side. */
    public class Bridge {
        private final Context ctx;
        Bridge(Context c) { ctx = c; }

        @JavascriptInterface
        public void saveFile(String name, String mime, String base64) {
            try {
                byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                String safe = name.replaceAll("[\\\\/:*?\"<>|]", "_");
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues cv = new ContentValues();
                    cv.put(MediaStore.MediaColumns.DISPLAY_NAME, safe);
                    cv.put(MediaStore.MediaColumns.MIME_TYPE, mime == null || mime.isEmpty() ? "application/octet-stream" : mime);
                    cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/SNA");
                    Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                    if (uri == null) throw new IllegalStateException("insert failed");
                    try (OutputStream os = getContentResolver().openOutputStream(uri)) { os.write(bytes); }
                    toast("Saved to Downloads/SNA: " + safe);
                } else {
                    File dir = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                    if (dir != null && !dir.exists()) dir.mkdirs();
                    File f = new File(dir, safe);
                    try (FileOutputStream os = new FileOutputStream(f)) { os.write(bytes); }
                    toast("Saved: " + f.getAbsolutePath());
                }
            } catch (Exception e) {
                toast("Could not save the file");
            }
        }

        @JavascriptInterface
        public void printHtml(String html, String jobName) {
            runOnUiThread(() -> {
                WebView pv = new WebView(MainActivity.this);
                printView = pv;
                pv.setWebViewClient(new WebViewClient() {
                    @Override
                    public void onPageFinished(WebView view, String url) {
                        PrintManager pm = (PrintManager) getSystemService(Context.PRINT_SERVICE);
                        String job = (jobName == null || jobName.isEmpty()) ? "SNA" : jobName;
                        PrintDocumentAdapter ad = view.createPrintDocumentAdapter(job);
                        if (pm != null) pm.print(job, ad, new PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build());
                    }
                });
                pv.loadDataWithBaseURL(START, html, "text/html", "UTF-8", null);
            });
        }

        @JavascriptInterface
        public void shareText(String text) {
            runOnUiThread(() -> {
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType("text/plain");
                i.putExtra(Intent.EXTRA_TEXT, text);
                try { startActivity(Intent.createChooser(i, "Share")); } catch (Exception ignored) { }
            });
        }

        @JavascriptInterface
        public void speak(String text, String lang, float rate, int queue) {
            runOnUiThread(() -> {
                if (tts == null) return;
                try { tts.setLanguage(Locale.forLanguageTag(lang == null || lang.isEmpty() ? "en-IN" : lang)); } catch (Exception ignored) { }
                tts.setSpeechRate(rate > 0 ? rate : 1f);
                tts.speak(text, queue == 1 ? TextToSpeech.QUEUE_ADD : TextToSpeech.QUEUE_FLUSH, null, "sna");
            });
        }

        @JavascriptInterface
        public void openExternal(String url) {
            runOnUiThread(() -> { try { openOutside(Uri.parse(url)); } catch (Exception ignored) { } });
        }

        @JavascriptInterface
        public void stopSpeak() {
            runOnUiThread(() -> { if (tts != null) tts.stop(); });
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FILE) {
            if (fileCallback != null) {
                fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data));
                fileCallback = null;
            }
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        Uri deep = intent != null ? intent.getData() : null;
        if (web != null && deep != null && HOST.equals(deep.getHost())) web.loadUrl(deep.toString());
    }

    private void openOutside(Uri u) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) { }
    }

    private void toast(String msg) {
        runOnUiThread(() -> Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show());
    }

    private boolean isOnline() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        NetworkInfo n = cm != null ? cm.getActiveNetworkInfo() : null;
        return n != null && n.isConnected();
    }

    @Override
    public void onBackPressed() {
        if (web == null) { super.onBackPressed(); return; }
        // Let SNA close an open sheet/dialog or return to Home first (window.onBack)
        web.evaluateJavascript(
            "(function(){ try { return (typeof window.onBack === 'function' && window.onBack()) ? '1' : '0'; } catch (e) { return '0'; } })()",
            value -> {
                if ("\"1\"".equals(value)) return;
                if (web.canGoBack()) web.goBack();
                else MainActivity.super.onBackPressed();
            });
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

    @Override
    protected void onDestroy() {
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }

    static final String OFFLINE = "<html><body style='font-family:sans-serif;padding:32px;background:#140E1B;color:#E9EFF6'>"
            + "<h2>You're offline</h2><p>Open SNA once with internet so it can save itself for offline use. "
            + "After that the app, your saved items, planner and calculators work without a connection. Books and forms need internet.</p>"
            + "<p><a href='" + START + "' style='color:#FF4F8B;font-weight:bold'>Try again</a></p></body></html>";
}
