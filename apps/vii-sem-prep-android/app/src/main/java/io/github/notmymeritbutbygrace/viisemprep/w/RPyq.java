package io.github.notmymeritbutbygrace.viisemprep.w;

import android.graphics.Color;
import android.graphics.RectF;
import android.text.TextPaint;

import java.util.List;

/** Most-asked past question – ink card with amber accent; Open answer / Next. */
public final class RPyq {
    static final int BG1 = Gfx.col("#221C36"), BG2 = Gfx.col("#121019"), AMBER = Gfx.col("#FBBF24"), AMBER_INK = Gfx.col("#3A2500");

    public static void draw(Gfx g, WData data, WData.Pyq q, int pos, int count) {
        g.card(BG1, BG2, 24);
        g.glow(g.W * 0.95f, g.H * 0.05f, g.d(160), Gfx.a(AMBER, 0.16f));
        float P = g.d(g.w < 200 ? 14 : 18);
        float bodyBot = g.H * Z.BTN_TOP - g.d(4);
        TextPaint pk = g.text(12.5f, Gfx.a(Color.WHITE, 0.7f), Gfx.SEMI);
        TextPaint pa = g.text(12.5f, AMBER, Gfx.BOLD);
        float y = P + g.cap(pk);
        String kick = g.w < 200 ? "PYQ" : "Most-asked PYQ";
        g.t(kick, P, y, pk);
        if (q == null) return;
        String asked = "Asked " + q.c + "×";
        g.tR(asked, g.W - P, y, pa);
        // chips
        float cy = y + g.d(18);
        float x = P;
        x = chip(g, x, cy, data.shortOf(q.s), Gfx.a(Z.subj(q.s), 0.25f), Z.subj(q.s), true) + g.d(6);
        String cat = q.cat + " · " + q.m + (q.m == 1 ? " mark" : " marks");
        if (x + g.d(90) < g.W - P) x = chip(g, x, cy, g.w < 300 && q.m > 0 ? q.m + " marks" : cat, Gfx.a(Color.WHITE, 0.25f), Gfx.a(Color.WHITE, 0.85f), false) + g.d(6);
        if (q.dr && x + g.d(70) < g.W - P) chip(g, x, cy, "DRMGR-ERI", Gfx.a(Gfx.col("#34D399"), 0.5f), Gfx.col("#6EE7B7"), false);
        // question
        float qt = cy + g.d(16);
        TextPaint pt = g.text(g.w < 200 ? 15 : 17, Color.WHITE, Gfx.SEMI);
        TextPaint pp = g.text(12, Gfx.a(Color.WHITE, 0.5f), Gfx.MED);
        boolean topic = bodyBot - qt > g.d(70);
        float qb = bodyBot - (topic ? g.d(20) : 0);
        int lines = Math.max(1, (int) ((qb - qt) / (g.lineH(pt) + g.d(2))));
        List<String> L = g.wrap(q.q, pt, g.W - 2 * P, lines);
        if (L.size() == 1 && lines >= 2 && pt.measureText(q.q) < (g.W - 2 * P) * 0.6f) { pt.setTextSize(g.d(g.w < 200 ? 18 : 22)); pt.setTypeface(Gfx.BOLD); L = g.wrap(q.q, pt, g.W - 2 * P, 1); }
        float blockH = L.size() * (g.lineH(pt) + g.d(2)) - g.d(2);
        g.para(L, P, qt + Math.max(0, (qb - qt - blockH) / 2.4f), pt, 2);
        if (topic) g.tFit((count > 0 ? (pos + 1) + "/" + count + "  ·  " : "") + q.topic, P, bodyBot - g.d(4), g.W - 2 * P, pp);
        // buttons
        buttons(g, P, g.w < 230 ? "Answer" : "Open answer", AMBER, AMBER_INK, "Next");
    }

    static float chip(Gfx g, float x, float cy, String s, int bg, int fg, boolean filled) {
        TextPaint p = g.text(11.5f, fg, Gfx.SEMI);
        float w = p.measureText(s) + g.d(16), h = g.d(22);
        if (filled) g.rr(x, cy - h / 2, x + w, cy + h / 2, 11, g.fill(bg));
        else g.rr(x + g.d(0.6f), cy - h / 2 + g.d(0.6f), x + w - g.d(0.6f), cy + h / 2 - g.d(0.6f), 11, g.stroke(bg, 1.2f));
        g.t(s, x + g.d(8), cy + g.cap(p) / 2, p);
        return x + w;
    }

    /** Two pill buttons centred inside the bottom tap zone (left half / right half). */
    static void buttons(Gfx g, float P, String left, int bg, int ink, String right) {
        float zt = g.H * Z.BTN_TOP, zh = g.H - zt;
        float ph = Math.min(g.d(40), zh - g.d(12)), cy = zt + zh / 2 - g.d(2);
        RectF a = new RectF(P, cy - ph / 2, g.W / 2 - g.d(5), cy + ph / 2);
        RectF b = new RectF(g.W / 2 + g.d(5), cy - ph / 2, g.W - P, cy + ph / 2);
        float ts = g.w < 200 ? 12.5f : 14;
        g.button(a, left, bg, ink, true, ts, false);
        g.button(b, right, Gfx.a(Color.WHITE, 0.4f), Color.WHITE, false, ts, true);
    }
}
