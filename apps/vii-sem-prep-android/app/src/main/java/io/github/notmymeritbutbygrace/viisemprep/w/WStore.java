package io.github.notmymeritbutbygrace.viisemprep.w;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetManager;
import android.graphics.Typeface;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Widget data (bundled asset, refreshed from the website), fonts and saved widget state. */
public final class WStore {
    static final String TAG = "VIIWidgets";
    public static final String PREFS = "viiw";
    public static final String DATA_URL = "https://notmymeritbutbygracedevolpers.github.io/vii-sem-prep/data/widget-data.json";
    static WData cache;
    static long cacheStamp = -2;
    static boolean fontsLoaded;

    public static SharedPreferences prefs(Context c) { return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    public static synchronized void fonts(Context c) {
        if (fontsLoaded) return;
        fontsLoaded = true;
        try {
            AssetManager am = c.getAssets();
            Gfx.REG = Typeface.createFromAsset(am, "fonts/Inter-Regular.otf");
            Gfx.MED = Typeface.createFromAsset(am, "fonts/Inter-Medium.otf");
            Gfx.SEMI = Typeface.createFromAsset(am, "fonts/Inter-SemiBold.otf");
            Gfx.BOLD = Typeface.createFromAsset(am, "fonts/Inter-Bold.otf");
            Gfx.BLACK = Typeface.createFromAsset(am, "fonts/Inter-ExtraBold.otf");
        } catch (Exception e) {
            Log.w(TAG, "fonts", e);
            Gfx.REG = Typeface.create("sans-serif", Typeface.NORMAL);
            Gfx.MED = Typeface.create("sans-serif-medium", Typeface.NORMAL);
            Gfx.SEMI = Typeface.create("sans-serif-medium", Typeface.NORMAL);
            Gfx.BOLD = Typeface.create("sans-serif", Typeface.BOLD);
            Gfx.BLACK = Typeface.create("sans-serif-black", Typeface.NORMAL);
        }
    }

    static File file(Context c) { return new File(c.getFilesDir(), "widget-data.json"); }

    public static synchronized WData data(Context c) {
        File f = file(c);
        long st = f.exists() ? f.lastModified() : -1;
        if (cache != null && st == cacheStamp) return cache;
        WData w = null;
        if (st > 0) {
            try { w = WData.parse(readAll(new FileInputStream(f))); } catch (Exception e) { Log.w(TAG, "cached data bad", e); f.delete(); st = -1; }
        }
        if (w == null) {
            try { w = WData.parse(readAll(c.getAssets().open("widget-data.json"))); } catch (Exception e) { Log.e(TAG, "asset data bad", e); w = new WData(); }
        }
        cache = w; cacheStamp = st;
        return w;
    }

    /** Fetch fresh widget data from the website at most every 6 hours (background thread). */
    public static void refreshIfStale(final Context ctx) {
        final Context c = ctx.getApplicationContext();
        final SharedPreferences p = prefs(c);
        long now = System.currentTimeMillis();
        if (now - p.getLong("fetched", 0) < 6 * 3600_000L) return;
        p.edit().putLong("fetched", now).apply();
        new Thread(() -> {
            HttpURLConnection con = null;
            try {
                con = (HttpURLConnection) new URL(DATA_URL + "?t=" + (now / 3600_000L)).openConnection();
                con.setConnectTimeout(10000); con.setReadTimeout(15000);
                if (con.getResponseCode() != 200) return;
                String json = readAll(con.getInputStream());
                WData.parse(json); // validate
                File tmp = new File(c.getFilesDir(), "widget-data.tmp");
                try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(json.getBytes("UTF-8")); }
                if (tmp.renameTo(file(c))) WBase.refreshAll(c);
            } catch (Exception e) {
                Log.w(TAG, "refresh failed", e);
            } finally { if (con != null) con.disconnect(); }
        }).start();
    }

    static String readAll(InputStream in) throws java.io.IOException {
        try (InputStream i = in) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[16384]; int n;
            while ((n = i.read(buf)) > 0) b.write(buf, 0, n);
            return b.toString("UTF-8");
        }
    }

    /* ---------------- ticks shared by Panic meter + Today widgets */
    public static boolean[] ticks(Context c, String iso) {
        SharedPreferences p = prefs(c);
        return new boolean[]{p.getBoolean("tick:" + iso + ":0", false), p.getBoolean("tick:" + iso + ":1", false), p.getBoolean("tick:" + iso + ":2", false)};
    }

    public static void toggle(Context c, String iso, int i) {
        SharedPreferences p = prefs(c);
        String k = "tick:" + iso + ":" + i;
        p.edit().putBoolean(k, !p.getBoolean(k, false)).apply();
    }

    public static WData.Prog prog(Context c) {
        WData d = data(c); int total = 0;
        for (WData.Subj s : d.subj.values()) total += s.topics;
        return WData.Prog.parse(prefs(c).getString("progress", ""), total);
    }
}
