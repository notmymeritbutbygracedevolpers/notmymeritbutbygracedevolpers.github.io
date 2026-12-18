package io.github.notmymeritbutbygrace.viisemprep.w;

import android.content.Context;
import android.widget.RemoteViews;

import io.github.notmymeritbutbygrace.viisemprep.R;

/** Exam countdown with dot calendar. */
public class CountdownWidget extends WBase {
    protected int defW() { return 320; }
    protected int defH() { return 250; }

    protected RemoteViews build(Context ctx, int id, int w, int h) {
        WData d = WStore.data(ctx);
        RemoteViews v = views(ctx, R.layout.w_simple, render(ctx, w, h, g -> RCountdown.draw(g, d, now())));
        v.setOnClickPendingIntent(R.id.root, open(ctx, "#/home"));
        v.setContentDescription(R.id.img, d.next(now()).title + " exam countdown");
        return v;
    }
}
