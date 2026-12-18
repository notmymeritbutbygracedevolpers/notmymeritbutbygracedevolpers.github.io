package io.github.notmymeritbutbygrace.viisemprep.w;

import android.app.PendingIntent;
import android.content.Context;
import android.widget.RemoteViews;

import io.github.notmymeritbutbygrace.viisemprep.R;

/** Panic meter: hourglass, days to the next exam, today's three tasks (tick them here). */
public class PanicWidget extends WBase {
    protected int defW() { return 320; }
    protected int defH() { return 250; }

    static final int[] L = {R.id.l0, R.id.l1, R.id.l2}, T = {R.id.t0, R.id.t1, R.id.t2};

    protected RemoteViews build(Context ctx, int id, int w, int h) {
        WData d = WStore.data(ctx);
        String today = WData.iso(now());
        boolean[] ticks = WStore.ticks(ctx, today);
        RemoteViews v = views(ctx, R.layout.w_rows_split, render(ctx, w, h, g -> RPanic.draw(g, d, now(), ticks)));
        PendingIntent level = open(ctx, "#/level/" + today);
        v.setOnClickPendingIntent(R.id.top, level);
        v.setOnClickPendingIntent(R.id.foot, level);
        boolean rows = RPanic.rows(w, h);
        int n = d.day(today).tasks.size();
        for (int i = 0; i < 3; i++) {
            v.setOnClickPendingIntent(L[i], level);
            v.setOnClickPendingIntent(T[i], rows && i < n ? act(ctx, id, "tick", i) : level);
        }
        v.setContentDescription(R.id.img, "Panic meter");
        return v;
    }

    @Override
    protected void onAction(Context ctx, int id, String what, int arg) {
        if ("tick".equals(what)) {
            WStore.toggle(ctx, WData.iso(now()), arg);
            refresh(ctx, TodayWidget.class, PanicWidget.class);
        }
    }
}
