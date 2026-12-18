package io.github.notmymeritbutbygrace.viisemprep.w;

import android.graphics.Color;
import android.text.TextPaint;

/** Progress synced from the study app: % prepared, streak, XP and a ring per subject. */
public final class RProgress {
    static final int BG1 = Gfx.col("#2A2470"), BG2 = Gfx.col("#130F36");
    static final String[] S = {"CHN", "NR", "OBG"};

    public static void draw(Gfx g, WData data, WData.Prog p) {
        g.card(BG1, BG2, 24);
        g.glow(g.W * 0.9f, g.H * 0.1f, g.d(160), Gfx.a(Gfx.col("#A855F7"), 0.30f));
        g.glow(g.W * 0.1f, g.H, g.d(140), Gfx.a(Gfx.col("#06B6D4"), 0.18f));
        float P = g.d(g.w < 200 ? 14 : 18);
        boolean wide = g.w >= 250;
        int total = p.total > 0 ? p.total : 0;
        if (total == 0) for (WData.Subj s : data.subj.values()) total += s.topics;

        float leftW = wide ? g.W * 0.44f : g.W;
        TextPaint pk = g.text(13, Gfx.a(Color.WHITE, 0.72f), Gfx.SEMI);
        TextPaint ph = g.text(g.h < 150 ? 34 : 42, Color.WHITE, Gfx.BLACK);
        TextPaint pm = g.text(12.5f, Gfx.a(Color.WHITE, 0.72f), Gfx.MED);
        TextPaint pb = g.text(13, Color.WHITE, Gfx.SEMI);
        float block = g.cap(pk) + g.d(8) + g.cap(ph) + g.d(6) + g.asc(pm) + (g.h >= 150 ? g.d(38) : 0);
        float y = P + (wide ? Math.max(0, (g.H - 2 * P - block) / 2.2f) : 0) + g.cap(pk);
        g.t("Prepared", P, y, pk);
        y += g.d(8) + g.cap(ph);
        g.t(p.pct + "%", P, y, ph);
        y += g.d(6) + g.asc(pm);
        g.tFit(p.learned + " of " + total + " topics", P, y, leftW - P, pm);
        boolean extra = g.h >= 150;
        if (extra) {
            float r = y + g.d(16);
            if (r + g.d(10) < g.H - P + g.d(4)) {
                g.flame(P + g.d(7), r - g.d(4), g.d(15), Gfx.col("#FB923C"), Gfx.col("#FDE68A"));
                g.tFit(p.streak + "-day streak", P + g.d(20), r + g.d(1), leftW - P - g.d(20), pb);
            }
            float r2 = r + g.d(22);
            if (r2 < g.H - P + g.d(4)) {
                g.star(P + g.d(7), r2 - g.d(4.5f), g.d(7.5f), Gfx.col("#FDE047"));
                TextPaint px = new TextPaint(pb); px.setColor(Gfx.a(Color.WHITE, 0.88f));
                g.tFit(p.xp + " XP · " + p.rank, P + g.d(20), r2 + g.d(1), leftW - P - g.d(20), px);
            }
        }
        if (!p.has && g.h >= 150 && !wide) return;

        if (wide) {
            float x0 = leftW, x1 = g.W - P, colW = (x1 - x0) / 3f;
            TextPaint pl = g.text(12, Gfx.a(Color.WHITE, 0.8f), Gfx.SEMI);
            float labelH = g.d(20);
            float dia = Math.min(colW - g.d(10), g.H - 2 * P - labelH);
            float cy = P + (g.H - 2 * P - labelH - dia) / 2 + dia / 2;
            for (int i = 0; i < 3; i++) {
                int[] v = p.per.get(S[i]);
                int l = v != null ? v[0] : 0, t = v != null && v[1] > 0 ? v[1] : (data.subj.get(S[i]) != null ? data.subj.get(S[i]).topics : 1);
                float frac = t > 0 ? l / (float) t : 0;
                float cx = x0 + colW * (i + 0.5f);
                g.ring(cx, cy, dia / 2 - g.d(4), 7, frac, Gfx.a(Color.WHITE, 0.12f), Z.subj(S[i]));
                TextPaint pc = g.text(dia > g.d(60) ? 15 : 13, Color.WHITE, Gfx.BOLD);
                g.tC(Math.round(frac * 100) + "%", cx, cy + g.cap(pc) / 2, pc);
                g.tC(data.shortOf(S[i]), cx, cy + dia / 2 + g.d(15), pl);
            }
        } else if (g.h >= 230) {
            float top = y + g.d(58), bh = g.d(6);
            TextPaint pl = g.text(12, Gfx.a(Color.WHITE, 0.85f), Gfx.SEMI);
            for (int i = 0; i < 3; i++) {
                int[] v = p.per.get(S[i]);
                int l = v != null ? v[0] : 0, t = v != null && v[1] > 0 ? v[1] : (data.subj.get(S[i]) != null ? data.subj.get(S[i]).topics : 1);
                float frac = t > 0 ? l / (float) t : 0, yy = top + i * g.d(30);
                if (yy + g.d(12) > g.H - P) break;
                g.t(data.shortOf(S[i]), P, yy, pl);
                g.tR(Math.round(frac * 100) + "%", g.W - P, yy, pl);
                g.rr(P, yy + g.d(6), g.W - P, yy + g.d(6) + bh, 3, g.fill(Gfx.a(Color.WHITE, 0.12f)));
                if (frac > 0) g.rr(P, yy + g.d(6), P + (g.W - 2 * P) * frac, yy + g.d(6) + bh, 3, g.fill(Z.subj(S[i])));
            }
        }
    }
}
