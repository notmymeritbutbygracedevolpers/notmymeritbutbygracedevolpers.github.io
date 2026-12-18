package io.github.notmymeritbutbygrace.viisemprep.w;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.widget.RemoteViews;

import java.util.Calendar;

import io.github.notmymeritbutbygrace.viisemprep.MainActivity;

/** Shared plumbing: sizes, bitmap rendering, tap intents, refresh. */
public abstract class WBase extends AppWidgetProvider {
    public static final String ACT = "io.github.notmymeritbutbygrace.viisemprep.WIDGET_ACT";
    static final Class<?>[] ALL = {CountdownWidget.class, PanicWidget.class, TimetableWidget.class, TodayWidget.class,
            PyqWidget.class, CardWidget.class, ProgressWidget.class, FocusWidget.class};

    /** Default size in dp, used before the launcher reports one. */
    protected abstract int defW();
    protected abstract int defH();

    protected abstract RemoteViews build(Context ctx, int id, int wDp, int hDp);

    /** A tap with an action (what, arg) on widget id. */
    protected void onAction(Context ctx, int id, String what, int arg) {}

    interface Painter { void paint(Gfx g); }

    @Override
    public void onUpdate(Context ctx, AppWidgetManager m, int[] ids) {
        for (int id : ids) draw(ctx, m, id);
        WStore.refreshIfStale(ctx);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context ctx, AppWidgetManager m, int id, Bundle o) { draw(ctx, m, id); }

    @Override
    public void onReceive(Context ctx, Intent i) {
        super.onReceive(ctx, i);
        if (ACT.equals(i.getAction())) {
            int id = i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
            try { onAction(ctx, id, i.getStringExtra("what"), i.getIntExtra("arg", 0)); } catch (Exception e) { Log.e(WStore.TAG, "action", e); }
            AppWidgetManager m = AppWidgetManager.getInstance(ctx);
            if (id != AppWidgetManager.INVALID_APPWIDGET_ID) draw(ctx, m, id);
            else for (int x : m.getAppWidgetIds(new ComponentName(ctx, getClass()))) draw(ctx, m, x);
        }
    }

    void draw(Context ctx, AppWidgetManager m, int id) {
        try {
            WStore.fonts(ctx);
            Bundle o = m.getAppWidgetOptions(id);
            boolean land = ctx.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
            int w = o.getInt(land ? AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH : AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
            int h = o.getInt(land ? AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT : AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
            if (w < 40) w = defW();
            if (h < 40) h = defH();
            m.updateAppWidget(id, build(ctx, id, w, h));
        } catch (Exception e) {
            Log.e(WStore.TAG, "draw " + getClass().getSimpleName(), e);
        }
    }

    /* ---------------- helpers for subclasses */
    static boolean night(Context ctx) {
        return (ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    static Calendar now() { return Calendar.getInstance(); }

    static Bitmap render(Context ctx, int wDp, int hDp, Painter p) {
        float dens = ctx.getResources().getDisplayMetrics().density;
        float u = (float) Math.min(dens, Math.sqrt(520000.0 / (wDp * (double) hDp)));
        int W = Math.max(1, Math.round(wDp * u)), H = Math.max(1, Math.round(hDp * u));
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        p.paint(new Gfx(c, u, W, H, night(ctx)));
        return b;
    }

    static RemoteViews views(Context ctx, int layout, Bitmap b) {
        RemoteViews v = new RemoteViews(ctx.getPackageName(), layout);
        v.setImageViewBitmap(io.github.notmymeritbutbygrace.viisemprep.R.id.img, b);
        return v;
    }

    /** Opens the study app at a route such as "#/home". */
    static PendingIntent open(Context ctx, String route) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(WStore.data(ctx).site + route), ctx, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(ctx, route.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    PendingIntent act(Context ctx, int id, String what, int arg) {
        Intent i = new Intent(ctx, getClass());
        i.setAction(ACT);
        i.setData(Uri.parse("viiw://" + getClass().getSimpleName() + "/" + id + "/" + what + "/" + arg));
        i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        i.putExtra("what", what);
        i.putExtra("arg", arg);
        return PendingIntent.getBroadcast(ctx, (getClass().getSimpleName() + id + what + arg).hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Re-render every placed widget of the app. */
    public static void refreshAll(Context ctx) {
        AppWidgetManager m = AppWidgetManager.getInstance(ctx);
        for (Class<?> cls : ALL) {
            int[] ids = m.getAppWidgetIds(new ComponentName(ctx, cls));
            if (ids == null || ids.length == 0) continue;
            Intent i = new Intent(ctx, cls);
            i.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
            i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
            ctx.sendBroadcast(i);
        }
    }

    static void refresh(Context ctx, Class<?>... classes) {
        AppWidgetManager m = AppWidgetManager.getInstance(ctx);
        for (Class<?> cls : classes) {
            int[] ids = m.getAppWidgetIds(new ComponentName(ctx, cls));
            if (ids == null || ids.length == 0) continue;
            Intent i = new Intent(ctx, cls);
            i.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
            i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
            ctx.sendBroadcast(i);
        }
    }
}
