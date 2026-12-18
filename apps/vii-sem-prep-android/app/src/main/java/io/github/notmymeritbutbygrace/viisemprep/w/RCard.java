package io.github.notmymeritbutbygrace.viisemprep.w;

import android.graphics.Color;
import android.text.TextPaint;

import java.util.List;

/** Flashcard – sunset card; recall questions and memory tricks, flip to see the answer. */
public final class RCard {
    static final int BG1 = Gfx.col("#E4572E"), BG2 = Gfx.col("#A5194F"), INK = Gfx.col("#9F1239");

    public static void draw(Gfx g, WData data, WData.Card k, boolean back, int pos, int count) {
        g.card(BG1, BG2, 24);
        g.glow(g.W * 0.1f, 0, g.d(170), Gfx.a(Gfx.col("#FFD08A"), 0.28f));
        float P = g.d(g.w < 200 ? 14 : 18);
        float bodyBot = g.H * Z.BTN_TOP - g.d(4);
        if (k == null) return;
        TextPaint pc = g.text(11.5f, Color.WHITE, Gfx.SEMI);
        String chip = k.kind + " · " + data.shortOf(k.s);
        float cw = pc.measureText(chip) + g.d(18), ch = g.d(22), cy = P + ch / 2 - g.d(2);
        g.rr(P, cy - ch / 2, P + cw, cy + ch / 2, 11, g.fill(Gfx.a(Color.WHITE, 0.22f)));
        g.t(chip, P + g.d(9), cy + g.cap(pc) / 2, pc);
        TextPaint ps = g.text(12, Gfx.a(Color.WHITE, 0.8f), Gfx.SEMI);
        if (g.w >= 220) g.tR(back ? "Answer" : (pos + 1) + " / " + count, g.W - P, cy + g.cap(ps) / 2, ps);

        float top = cy + ch / 2 + g.d(12), W2 = g.W - 2 * P;
        TextPaint pt = g.text(12, Gfx.a(Color.WHITE, 0.65f), Gfx.MED);
        boolean topic = bodyBot - top > g.d(80);
        float bot = bodyBot - (topic ? g.d(20) : 0);
        if (!back) {
            TextPaint pq = g.text(g.w < 200 ? 16 : 19, Color.WHITE, Gfx.BOLD);
            int lines = Math.max(1, (int) ((bot - top) / (g.lineH(pq) + g.d(2))));
            List<String> L = g.wrap(k.f, pq, W2, lines);
            float blockH = L.size() * (g.lineH(pq) + g.d(2)) - g.d(2);
            g.para(L, P, top + Math.max(0, (bot - top - blockH) / 2.4f), pq, 2);
        } else {
            boolean roomy = bot - top > g.d(96);
            float y = top;
            if (roomy) {
                TextPaint pq = g.text(12.5f, Gfx.a(Color.WHITE, 0.78f), Gfx.MED);
                List<String> Q = g.wrap(k.f, pq, W2, 1);
                y = g.para(Q, P, top, pq, 0) + g.d(8);
            }
            TextPaint pa = g.text(g.w < 200 ? 14 : 16, INK, Gfx.SEMI);
            float pad = g.d(roomy ? 12 : 9);
            int lines = Math.max(1, (int) ((bot - y - 2 * pad) / (g.lineH(pa) + g.d(2))));
            List<String> L = g.wrap(k.b, pa, W2 - 2 * pad, lines);
            float ph = L.size() * (g.lineH(pa) + g.d(2)) - g.d(2) + 2 * pad;
            g.rr(P, y, g.W - P, Math.min(bot, y + ph), 16, g.fill(Gfx.a(Color.WHITE, 0.94f)));
            g.para(L, P + pad, y + pad, pa, 2);
        }
        if (topic) g.tFit(k.topic, P, bodyBot - g.d(4), W2, pt);
        RPyq.buttons(g, P, g.w < 230 ? (back ? "Hide" : "Answer") : (back ? "Hide answer" : "Show answer"), Color.WHITE, INK, "Next");
    }
}
