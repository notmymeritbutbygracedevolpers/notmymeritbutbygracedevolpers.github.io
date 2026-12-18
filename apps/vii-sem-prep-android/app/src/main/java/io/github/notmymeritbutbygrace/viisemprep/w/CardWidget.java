package io.github.notmymeritbutbygrace.viisemprep.w;

import android.content.Context;
import android.content.SharedPreferences;
import android.widget.RemoteViews;

import java.util.List;

import io.github.notmymeritbutbygrace.viisemprep.R;

/** Flashcards: recall questions and memory tricks; flip and next. */
public class CardWidget extends WBase {
    protected int defW() { return 320; }
    protected int defH() { return 160; }

    protected RemoteViews build(Context ctx, int id, int w, int h) {
        WData d = WStore.data(ctx);
        List<Integer> list = d.cardIdx(d.focusSubject(now()));
        if (list.isEmpty()) list = d.cardIdx(null);
        SharedPreferences p = WStore.prefs(ctx);
        String today = WData.iso(now());
        if (!today.equals(p.getString("cardDay:" + id, ""))) {
            int seed = (int) Math.floorMod(WData.epochDay(today) * 13L + id, (long) Math.max(1, list.size()));
            p.edit().putString("cardDay:" + id, today).putInt("card:" + id, seed).putBoolean("flip:" + id, false).apply();
        }
        int pos = Math.floorMod(p.getInt("card:" + id, 0), Math.max(1, list.size()));
        boolean back = p.getBoolean("flip:" + id, false);
        WData.Card k = list.isEmpty() ? null : d.cards.get(list.get(pos));
        final int n = list.size();
        RemoteViews v = views(ctx, R.layout.w_buttons, render(ctx, w, h, g -> RCard.draw(g, d, k, back, pos, n)));
        v.setOnClickPendingIntent(R.id.top, act(ctx, id, "flip", 0));
        v.setOnClickPendingIntent(R.id.b0, act(ctx, id, "flip", 0));
        v.setOnClickPendingIntent(R.id.b1, act(ctx, id, "next", 0));
        v.setContentDescription(R.id.img, k == null ? "Flashcard" : (back ? k.b : k.f));
        return v;
    }

    @Override
    protected void onAction(Context ctx, int id, String what, int arg) {
        SharedPreferences p = WStore.prefs(ctx);
        if ("flip".equals(what)) p.edit().putBoolean("flip:" + id, !p.getBoolean("flip:" + id, false)).apply();
        if ("next".equals(what)) p.edit().putInt("card:" + id, p.getInt("card:" + id, 0) + 1).putBoolean("flip:" + id, false).putString("cardDay:" + id, WData.iso(now())).apply();
    }
}
