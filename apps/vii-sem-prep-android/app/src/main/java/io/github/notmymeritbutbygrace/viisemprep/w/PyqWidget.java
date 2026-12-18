package io.github.notmymeritbutbygrace.viisemprep.w;

import android.content.Context;
import android.content.SharedPreferences;
import android.widget.RemoteViews;

import java.util.List;

import io.github.notmymeritbutbygrace.viisemprep.R;

/** Most-asked past question; near an exam it shows that subject only. */
public class PyqWidget extends WBase {
    protected int defW() { return 320; }
    protected int defH() { return 160; }

    static int pos(Context ctx, int id, int size) {
        SharedPreferences p = WStore.prefs(ctx);
        String today = WData.iso(now());
        if (!today.equals(p.getString("pyqDay:" + id, ""))) {
            int seed = (int) Math.floorMod(WData.epochDay(today) * 7L + id, (long) Math.max(1, size));
            p.edit().putString("pyqDay:" + id, today).putInt("pyq:" + id, seed).apply();
        }
        return Math.floorMod(p.getInt("pyq:" + id, 0), Math.max(1, size));
    }

    protected RemoteViews build(Context ctx, int id, int w, int h) {
        WData d = WStore.data(ctx);
        List<Integer> list = d.pyqIdx(d.focusSubject(now()));
        if (list.isEmpty()) list = d.pyqIdx(null);
        int pos = pos(ctx, id, list.size());
        WData.Pyq q = list.isEmpty() ? null : d.pyq.get(list.get(pos));
        final List<Integer> fl = list;
        RemoteViews v = views(ctx, R.layout.w_buttons, render(ctx, w, h, g -> RPyq.draw(g, d, q, pos, fl.size())));
        String route = q == null ? "#/home" : "#/topic/" + q.tid;
        v.setOnClickPendingIntent(R.id.top, open(ctx, q == null ? "#/home" : "#/topic/" + q.tid + "/pyq"));
        v.setOnClickPendingIntent(R.id.b0, open(ctx, route));
        v.setOnClickPendingIntent(R.id.b1, act(ctx, id, "next", 0));
        v.setContentDescription(R.id.img, q == null ? "Past question" : q.q);
        return v;
    }

    @Override
    protected void onAction(Context ctx, int id, String what, int arg) {
        if ("next".equals(what)) {
            SharedPreferences p = WStore.prefs(ctx);
            p.edit().putInt("pyq:" + id, p.getInt("pyq:" + id, 0) + 1).putString("pyqDay:" + id, WData.iso(now())).apply();
        }
    }
}
