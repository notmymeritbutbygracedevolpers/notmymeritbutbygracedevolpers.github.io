package io.github.notmymeritbutbygrace.viisemprep.w;

import android.graphics.Color;
import android.graphics.RectF;
import android.text.TextPaint;

/** Focus timer – teal card. The ticking time is a real Chronometer laid over the middle band. */
public final class RFocus {
    static final int BG1 = Gfx.col("#0F8A80"), BG2 = Gfx.col("#0A4A47"), MINT = Gfx.col("#99F6E4"), MINT_INK = Gfx.col("#064E3B");

    /** runningMin: 0 idle, else the length running. sessions: finished today. ends: "7:45 PM" or null. preview: time text for previews only. */
    public static void draw(Gfx g, int runningMin, int sessions, String ends, String preview) {
        g.card(BG1, BG2, 24);
        g.glow(g.W * 0.5f, g.H * 0.5f, g.d(150), Gfx.a(MINT, 0.14f));
        float P = g.d(g.w < 200 ? 14 : 18);
        float za = g.H * Z.FOCUS_A, zb = g.H * Z.FOCUS_B;
        TextPaint pk = g.text(g.w < 200 ? 13 : 14, MINT, Gfx.SEMI);
        TextPaint ps = g.text(12, Gfx.a(Color.WHITE, 0.75f), Gfx.MED);
        float y = P + g.cap(pk);
        g.t(runningMin > 0 ? "Focusing" : "Focus", P, y, pk);
        // session dots
        int shown = Math.min(sessions, 6);
        float dr = g.d(3.5f), dx = g.W - P - dr;
        for (int i = 5; i >= 0 && g.w >= 160; i--) {
            g.c.drawCircle(dx, y - g.cap(pk) / 2, dr, i < shown ? g.fill(MINT) : g.stroke(Gfx.a(Color.WHITE, 0.4f), 1.2f));
            dx -= dr * 2 + g.d(4);
        }
        if (za - y > g.d(26)) {
            String s = runningMin > 0 ? (ends != null ? "Ends " + ends : runningMin + "-minute session") : (sessions == 0 ? "No sessions yet today" : sessions + (sessions == 1 ? " session" : " sessions") + " today");
            g.tFit(s, P, y + g.d(19), g.W - 2 * P, ps);
        }
        // middle plate
        g.rr(P - g.d(4), za + g.d(2), g.W - P + g.d(4), zb - g.d(2), 18, g.fill(Gfx.a(Color.WHITE, runningMin > 0 ? 0.13f : 0.08f)));
        if (preview != null) {
            TextPaint pt = g.text(Math.min(46, (zb - za) / g.u * 0.62f), Color.WHITE, Gfx.BOLD);
            g.tC(preview, g.W / 2, (za + zb) / 2 + g.cap(pt) / 2, pt);
        }
        // three buttons
        float zh = g.H - zb, ph = Math.min(g.d(40), zh - g.d(14)), cy = zb + zh / 2 - g.d(2);
        float gap = g.d(6), bw = (g.W - 2 * P - 2 * gap) / 3f;
        String[] L = g.w < 200 ? new String[]{"25m", "50m", runningMin > 0 ? "Stop" : "5m"} : new String[]{"25 min", "50 min", runningMin > 0 ? "Stop" : "Break 5"};
        int[] len = {25, 50, 5};
        for (int i = 0; i < 3; i++) {
            RectF r = new RectF(P + i * (bw + gap), cy - ph / 2, P + i * (bw + gap) + bw, cy + ph / 2);
            boolean stop = i == 2 && runningMin > 0;
            boolean on = !stop && runningMin == len[i];
            if (stop) g.button(r, L[i], Gfx.col("#FCA5A5"), Gfx.col("#FECACA"), false, 13, false);
            else if (on) g.button(r, L[i], MINT, MINT_INK, true, 13, false);
            else if (runningMin == 0 && i == 0) g.button(r, L[i], Color.WHITE, MINT_INK, true, 13, false);
            else g.button(r, L[i], Gfx.a(Color.WHITE, runningMin > 0 ? 0.35f : 0.55f), Color.WHITE, false, 13, false);
        }
    }
}
