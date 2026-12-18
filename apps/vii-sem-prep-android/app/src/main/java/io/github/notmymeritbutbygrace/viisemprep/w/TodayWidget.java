package io.github.notmymeritbutbygrace.viisemprep.w;

import android.app.PendingIntent;
import android.content.Context;
import android.widget.RemoteViews;

import io.github.notmymeritbutbygrace.viisemprep.R;

/** Today's study blocks from the 37-level plan, tick each one off. */
public class TodayWidget extends WBase {
    protected int defW() { return 320; }
    protected int defH() { return 250; }

    static final int[] T = {R.id.t0, R.id.t1, R.id.t2};

    protected RemoteViews build(Context ctx, int id, int w, int h) {
        WData d = WStore.data(ctx);
        String today = WData.iso(now());
        boolean[] ticks = WStore.ticks(ctx, today);
        RemoteViews v = views(ctx, R.layout.w_rows_full, render(ctx, w, h, g -> RToday.draw(g, d, now(), ticks)));
        PendingIntent level = open(ctx, "#/level/" + today);
        v.setOnClickPendingIntent(R.id.top, level);
        v.setOnClickPendingIntent(R.id.foot, level);
        int n = d.day(today).tasks.size();
        for (int i = 0; i < 3; i++) v.setOnClickPendingIntent(T[i], i < n ? act(ctx, id, "tick", i) : level);
        v.setContentDescription(R.id.img, "Today's study plan");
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
