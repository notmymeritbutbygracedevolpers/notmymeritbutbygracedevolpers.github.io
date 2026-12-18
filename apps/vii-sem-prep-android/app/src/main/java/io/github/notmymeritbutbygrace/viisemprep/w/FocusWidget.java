package io.github.notmymeritbutbygrace.viisemprep.w;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.util.TypedValue;
import android.widget.RemoteViews;

import java.text.DateFormat;
import java.util.Date;

import io.github.notmymeritbutbygrace.viisemprep.R;

/** Focus timer: 25 / 50 minute sessions and a 5 minute break, counting down on the home screen. */
public class FocusWidget extends WBase {
    protected int defW() { return 160; }
    protected int defH() { return 160; }

    static void settle(Context ctx) {
        SharedPreferences p = WStore.prefs(ctx);
        long end = p.getLong("focusEnd", 0);
        String today = WData.iso(now());
        if (!today.equals(p.getString("focusDay", ""))) p.edit().putString("focusDay", today).putInt("focusCount", 0).apply();
        if (end > 0 && System.currentTimeMillis() >= end - 1500) {
            int len = p.getInt("focusLen", 25);
            p.edit().putLong("focusEnd", 0).putInt("focusCount", p.getInt("focusCount", 0) + (len >= 25 ? 1 : 0)).apply();
        }
    }

    protected RemoteViews build(Context ctx, int id, int w, int h) {
        settle(ctx);
        SharedPreferences p = WStore.prefs(ctx);
        long end = p.getLong("focusEnd", 0);
        int len = end > 0 ? p.getInt("focusLen", 25) : 0;
        int count = p.getInt("focusCount", 0);
        String ends = end > 0 ? DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(end)) : null;
        RemoteViews v = views(ctx, R.layout.w_focus, render(ctx, w, h, g -> RFocus.draw(g, len, count, ends, null)));
        long base = end > 0 ? SystemClock.elapsedRealtime() + (end - System.currentTimeMillis()) : SystemClock.elapsedRealtime() + 25 * 60_000L + 900;
        v.setChronometer(R.id.chrono, base, null, end > 0);
        v.setChronometerCountDown(R.id.chrono, true);
        float band = h * (Z.FOCUS_B - Z.FOCUS_A);
        v.setTextViewTextSize(R.id.chrono, TypedValue.COMPLEX_UNIT_DIP, Math.max(22, Math.min(48, band * 0.56f)));
        v.setOnClickPendingIntent(R.id.top, open(ctx, "#/home"));
        v.setOnClickPendingIntent(R.id.b0, act(ctx, id, "start", 25));
        v.setOnClickPendingIntent(R.id.b1, act(ctx, id, "start", 50));
        v.setOnClickPendingIntent(R.id.b2, end > 0 ? act(ctx, id, "stop", 0) : act(ctx, id, "start", 5));
        return v;
    }

    @Override
    protected void onAction(Context ctx, int id, String what, int arg) {
        SharedPreferences p = WStore.prefs(ctx);
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        PendingIntent done = act(ctx, android.appwidget.AppWidgetManager.INVALID_APPWIDGET_ID, "end", 0);
        if ("start".equals(what)) {
            long end = System.currentTimeMillis() + arg * 60_000L;
            p.edit().putLong("focusEnd", end).putInt("focusLen", arg).apply();
            if (am != null) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, done);
        } else if ("stop".equals(what)) {
            p.edit().putLong("focusEnd", 0).apply();
            if (am != null) am.cancel(done);
        }
        refresh(ctx, FocusWidget.class);
    }
}
