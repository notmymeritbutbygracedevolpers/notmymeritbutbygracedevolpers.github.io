package io.github.notmymeritbutbygrace.viisemprep.w;

import android.content.Context;
import android.widget.RemoteViews;

import io.github.notmymeritbutbygrace.viisemprep.R;

/** Progress synced from the study app (topics learned, streak, XP, subject rings). */
public class ProgressWidget extends WBase {
    protected int defW() { return 320; }
    protected int defH() { return 160; }

    protected RemoteViews build(Context ctx, int id, int w, int h) {
        WData d = WStore.data(ctx);
        WData.Prog p = WStore.prog(ctx);
        RemoteViews v = views(ctx, R.layout.w_simple, render(ctx, w, h, g -> RProgress.draw(g, d, p)));
        v.setOnClickPendingIntent(R.id.root, open(ctx, "#/home"));
        v.setContentDescription(R.id.img, p.pct + " percent prepared, " + p.streak + " day streak");
        return v;
    }
}
