package io.github.notmymeritbutbygrace.viisemprep.w;

import android.graphics.Color;
import android.text.TextPaint;

import java.util.Calendar;

/** Today's study blocks (A/B/C) with ticks – light card that turns dark at night. */
public final class RToday {
    public static void draw(Gfx g, WData data, Calendar now, boolean[] ticks) {
        boolean dk = g.night;
        int bg1 = Gfx.col(dk ? "#231F3A" : "#FFFFFF"), bg2 = Gfx.col(dk ? "#15132A" : "#F2EEFF");
        int ink = Gfx.col(dk ? "#F5F3FF" : "#1E1B3A"), muted = Gfx.col(dk ? "#A9A5C9" : "#6B6789"), accent = Gfx.col(dk ? "#C4B5FD" : "#6D28D9");
        g.card(bg1, bg2, 24);
        String today = WData.iso(now);
        WData.Day day = data.day(today);
        float P = g.d(g.w < 200 ? 14 : 18);
        int done = 0, total = Math.min(3, day.tasks.size());
        for (int i = 0; i < total; i++) if (ticks != null && i < ticks.length && ticks[i]) done++;

        // ----- header
        float ringD = g.d(g.h < 150 ? 32 : 40), ringCx = g.W - P - ringD / 2;
        float headBot = g.H * Z.TODAY_TOP;
        float ringCy = Math.min(P + ringD / 2, headBot / 2 + g.d(2));
        int ringCol = done == total && total > 0 ? Gfx.col("#10B981") : accent;
        g.ring(ringCx, ringCy, ringD / 2 - g.d(3), 4.5f, total == 0 ? 0 : done / (float) total, Gfx.a(accent, 0.16f), ringCol);
        TextPaint prc = g.text(g.h < 150 ? 11 : 12, ink, Gfx.BOLD);
        g.tC(done + "/" + total, ringCx, ringCy + g.cap(prc) / 2, prc);

        int lv = data.levelNo(today);
        String kicker = ((lv > 0 ? "LEVEL " + lv + " · " : "") + WData.fmt(today)).toUpperCase();
        TextPaint pk = g.text(11, accent, Gfx.BOLD); pk.setLetterSpacing(0.06f);
        TextPaint ph = g.text(g.w < 200 ? 14 : 16, ink, Gfx.BOLD);
        float tw = ringCx - ringD / 2 - g.d(10) - P;
        float blockH = g.cap(pk) + g.d(8) + g.cap(ph);
        float y = Math.max(P, (headBot - blockH) / 2 - g.d(1)) + g.cap(pk);
        g.tFit(kicker, P, y, tw, pk);
        y += g.d(8) + g.cap(ph);
        String title = day.title.replace("First pass – ", "").replace(" & make 1-page notes", " + 1-page notes");
        title = Character.toUpperCase(title.charAt(0)) + title.substring(1);
        g.tFit(title, P, y, tw, ph);

        // ----- rows
        float rowH = g.H * Z.TODAY_ROW;
        boolean two = rowH >= g.d(42) && g.w >= 200;
        TextPaint pl = g.text(g.w < 200 ? 13.5f : 15, ink, Gfx.SEMI);
        for (int i = 0; i < total; i++) {
            WData.Task t = day.tasks.get(i);
            boolean on = ticks != null && i < ticks.length && ticks[i];
            int sc = Z.subj(t.subj), sd = dk ? sc : Z.subjDeep(t.subj);
            float top = g.H * (Z.TODAY_TOP + i * Z.TODAY_ROW) + g.d(3), bot = top + rowH - g.d(6), cy = (top + bot) / 2;
            g.rr(P - g.d(4), top, g.W - P + g.d(4), bot, 14, g.fill(Gfx.a(sc, dk ? 0.17f : 0.13f)));
            g.rr(P - g.d(4), top + g.d(8), P, bot - g.d(8), 2, g.fill(sd));
            float r = g.d(11), cx = g.W - P - g.d(4) - r;
            if (on) { g.c.drawCircle(cx, cy, r, g.fill(sd)); g.check(cx, cy, r * 1.1f, Color.WHITE, 2.2f); }
            else g.c.drawCircle(cx, cy, r - g.d(1), g.stroke(sd, 2f));
            float x = P + g.d(10), mw = cx - r - g.d(10) - x;
            TextPaint a = new TextPaint(pl); a.setColor(on ? muted : ink);
            if (two) {
                TextPaint ps = g.text(11.5f, sd, Gfx.SEMI);
                String meta = t.slot + (t.subj.isEmpty() ? "" : " · " + data.shortOf(t.subj)) + (t.tids.length > 1 ? " · +" + (t.tids.length - 1) + " more" : "");
                g.tFit(meta, x, cy - g.d(4), mw, ps);
                float w = g.tFit(t.label, x, cy + g.d(14), mw, a);
                if (on) g.strike(x, cy + g.d(14), w, a, muted);
            } else {
                float w = g.tFit(t.label, x, cy + g.cap(a) / 2, mw, a);
                if (on) g.strike(x, cy + g.cap(a) / 2, w, a, muted);
            }
        }
    }
}
