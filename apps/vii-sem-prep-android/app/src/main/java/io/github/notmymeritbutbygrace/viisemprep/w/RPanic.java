package io.github.notmymeritbutbygrace.viisemprep.w;

import android.graphics.Color;
import android.graphics.Path;
import android.text.TextPaint;

import java.util.Calendar;

/** "Panic meter" – violet card, gold hourglass that drains towards the next exam, 5-step meter, today's 3 tasks. */
public final class RPanic {
    static final int BG1 = Gfx.col("#7E5EF2"), BG2 = Gfx.col("#5B3CD4");
    static final int GOLD1 = Gfx.col("#FCE38A"), GOLD2 = Gfx.col("#E2A436"), SAND1 = Gfx.col("#FFCF86"), SAND2 = Gfx.col("#F5965A");
    static final int[] SEG = {Gfx.col("#FEF08A"), Gfx.col("#FDE047"), Gfx.col("#FDBA74"), Gfx.col("#FB923C"), Gfx.col("#F87171")};
    static final String[] LEVEL = {"Chill", "Steady", "Focused", "Sweating", "Go time"};

    /** Whether the task rows are shown (else the row tap zones should just open the app). */
    public static boolean rows(float wDp, float hDp) { return wDp >= 250 && hDp >= 200; }

    public static int level(int days) { return days > 21 ? 0 : days > 14 ? 1 : days > 7 ? 2 : days > 3 ? 3 : 4; }

    public static void draw(Gfx g, WData data, Calendar now, boolean[] ticks) {
        g.card(BG1, BG2, 24);
        g.glow(g.W * 0.2f, g.H * 0.45f, g.d(140), Gfx.a(Color.WHITE, 0.10f));
        String today = WData.iso(now);
        WData.Next n = data.next(now);
        WData.Day day = data.day(today);
        boolean rows = rows(g.w, g.h);
        float P = g.d(g.w < 200 ? 14 : 18);
        float split = rows ? g.W * Z.PANIC_SPLIT : g.W * (g.w < 200 ? 0.40f : 0.38f);

        // ---------- hourglass
        float span = Math.max(1, WData.days(data.start, n.phase == 0 ? n.date : data.pFrom));
        float left = n.phase == 2 ? 0 : Math.max(0, Math.min(1, n.days / span));
        if (n.phase == 0 && n.today) left = 0.03f;
        float hbTop = P, hbBot = rows ? g.H * 0.90f - g.d(4) : g.H - P;
        float hbW = Math.min(split - P - g.d(6), (hbBot - hbTop) * 0.62f);
        float hbX = P + (split - P - g.d(6) - hbW) / 2;
        hourglass(g, hbX, hbTop, hbW, hbBot - hbTop, left);

        // ---------- right column
        float xR = split + g.d(6), maxW = g.W - P - xR;
        String num, cap1, cap2;
        int lv;
        if (n.phase == 0) {
            num = n.today ? "Today" : String.valueOf(n.days);
            cap1 = n.today ? n.title + " exam" : (n.days == 1 ? "day to " : "days to ") + n.title;
            cap2 = n.today ? "10 AM – 1 PM" : WData.fmt(n.date);
            lv = n.today ? 4 : level(n.days);
        } else if (n.phase == 1) {
            num = n.today ? "Now" : String.valueOf(n.days);
            cap1 = n.today ? "Practical exams" : (n.days == 1 ? "day to practicals" : "days to practicals");
            cap2 = WData.dm(data.pFrom) + " – " + WData.dm(data.pTo);
            lv = n.today ? 4 : level(n.days);
        } else { num = "Done"; cap1 = "All exams over"; cap2 = "Well done"; lv = -1; }

        if (maxW < g.d(150) && n.phase == 0 && !n.today) { cap1 = n.days == 1 ? "day left" : "days left"; cap2 = n.title + " · " + WData.dm(n.date); }
        TextPaint p1 = g.text(g.w < 200 ? 15 : 18, Color.WHITE, Gfx.BOLD);
        TextPaint p2 = g.text(g.w < 200 ? 12.5f : 14, Gfx.a(Color.WHITE, 0.8f), Gfx.MED);
        TextPaint p3 = g.text(g.w < 200 ? 13 : 15, Color.WHITE, Gfx.SEMI);
        TextPaint p4 = g.text(g.w < 200 ? 13 : 15, Gfx.a(Color.WHITE, 0.85f), Gfx.MED);
        float regionTop = P, regionBot = rows ? g.H * Z.PANIC_TOP - g.d(8) : g.H - P, room = regionBot - regionTop;
        boolean showCap2 = true, showLabel = true;
        float fixed = g.d(8) + g.lineH(p1) + g.lineH(p2) + g.d(12) + g.d(6) + g.d(9) + g.cap(p3);
        if (room - fixed < g.d(30)) { showCap2 = false; fixed -= g.lineH(p2); }
        if (room - fixed < g.d(24)) { showLabel = false; fixed -= g.d(9) + g.cap(p3); }
        if (!showCap2 && n.phase == 0 && !n.today) cap1 = (n.days == 1 ? "day to " : "days to ") + n.title;
        float heroCap = Math.max(g.d(20), Math.min(g.d(70), room - fixed));
        TextPaint ph = g.text(1, Color.WHITE, Gfx.BLACK);
        ph.setTextSize(heroCap / 0.72f);
        g.fitSize(num, ph, maxW, 20);
        float block = g.cap(ph) + fixed;
        float y = regionTop + Math.max(0, (room - block) / (rows ? 3f : 2f)) + g.cap(ph);
        g.t(num, xR, y, ph);
        y += g.d(8) + g.asc(p1);
        g.tFit(cap1, xR, y, maxW, p1);
        if (showCap2) { y += g.lineH(p2) - g.d(1); g.tFit(cap2, xR, y, maxW, p2); }
        y += g.d(12);
        float gap = g.d(5), segW = (maxW - gap * 4) / 5f;
        for (int i = 0; i < 5; i++) {
            float x = xR + i * (segW + gap);
            g.rr(x, y, x + segW, y + g.d(6), 3, g.fill(i <= lv ? SEG[i] : Gfx.a(Color.WHITE, 0.22f)));
        }
        if (showLabel) {
            y += g.d(6) + g.d(9) + g.cap(p3);
            if (lv >= 0) g.t(LEVEL[lv], xR, y, p3);
            String leftTxt = n.phase == 0 ? n.examsLeft + " left" : n.phase == 1 ? "Practicals" : "";
            if (!leftTxt.isEmpty() && g.w >= 200) g.tR(leftTxt, g.W - P, y, p4);
        }

        if (!rows) return;

        // ---------- today's three tasks
        float rowH = g.H * Z.PANIC_ROW;
        boolean two = rowH >= g.d(34);
        TextPaint pl = g.text(15, Color.WHITE, Gfx.SEMI);
        TextPaint ps = g.text(12, Gfx.a(Color.WHITE, 0.7f), Gfx.MED);
        for (int i = 0; i < 3 && i < day.tasks.size(); i++) {
            WData.Task t = day.tasks.get(i);
            boolean done = ticks != null && i < ticks.length && ticks[i];
            float top = g.H * (Z.PANIC_TOP + i * Z.PANIC_ROW), cy = top + rowH / 2;
            float r = g.d(10), cx = xR + r;
            if (done) { g.c.drawCircle(cx, cy, r, g.fill(GOLD1)); g.check(cx, cy, r * 1.1f, BG2, 2.2f); }
            else g.c.drawCircle(cx, cy, r - g.d(0.9f), g.stroke(Gfx.a(Color.WHITE, 0.85f), 1.8f));
            float tx = cx + r + g.d(10), tw = g.W - P - tx;
            TextPaint a = new TextPaint(pl); a.setColor(done ? Gfx.a(Color.WHITE, 0.55f) : Color.WHITE);
            String sub = (t.subj.isEmpty() ? "" : data.shortOf(t.subj) + " · ") + t.slot + (t.tids.length > 1 ? " · +" + (t.tids.length - 1) + " more" : "");
            if (two) {
                float by = cy - g.d(1);
                float w = g.tFit(t.label, tx, by, tw, a);
                if (done) g.strike(tx, by, w, a, Gfx.a(Color.WHITE, 0.6f));
                g.tFit(sub, tx, by + g.d(16), tw, ps);
            } else {
                float by = cy + g.cap(a) / 2;
                float w = g.tFit(t.label, tx, by, tw, a);
                if (done) g.strike(tx, by, w, a, Gfx.a(Color.WHITE, 0.6f));
            }
        }
        TextPaint pf = g.text(12, Gfx.a(Color.WHITE, 0.72f), Gfx.MED);
        String lvl = data.levelNo(today) > 0 ? "Level " + data.levelNo(today) + " · " : "";
        g.tFit(lvl + "Plan for " + WData.fmt(today), P, g.H - g.d(11), g.W - 2 * P, pf);
    }

    static void hourglass(Gfx g, float x, float y, float w, float h, float left) {
        float capH = Math.max(g.d(7), h * 0.055f), cx = x + w / 2;
        // posts
        float postW = Math.max(g.d(4), w * 0.055f);
        float pTop = y + capH * 0.6f, pBot = y + h - capH * 0.6f;
        for (float px : new float[]{x + w * 0.08f, x + w * 0.92f - postW}) {
            g.rr(px, pTop, px + postW, pBot, postW / 2 / g.u, g.lin(px, 0, px + postW, 0, GOLD2, GOLD1));
        }
        // glass
        float gx0 = x + w * 0.20f, gx1 = x + w * 0.80f, gy0 = y + capH + g.d(1), gy1 = y + h - capH - g.d(1);
        float gh = gy1 - gy0, cy = gy0 + gh / 2, neck = Math.max(g.d(2.5f), (gx1 - gx0) * 0.07f);
        Path glass = new Path();
        glass.moveTo(gx0, gy0);
        glass.cubicTo(gx0, gy0 + gh * 0.30f, cx - neck, cy - gh * 0.16f, cx - neck, cy);
        glass.cubicTo(cx - neck, cy + gh * 0.16f, gx0, gy1 - gh * 0.30f, gx0, gy1);
        glass.lineTo(gx1, gy1);
        glass.cubicTo(gx1, gy1 - gh * 0.30f, cx + neck, cy + gh * 0.16f, cx + neck, cy);
        glass.cubicTo(cx + neck, cy - gh * 0.16f, gx1, gy0 + gh * 0.30f, gx1, gy0);
        glass.close();
        g.c.drawPath(glass, g.fill(Gfx.a(Color.WHITE, 0.13f)));
        g.c.save();
        g.c.clipPath(glass);
        float half = gh / 2;
        // top sand (remaining)
        if (left > 0.001f) {
            float ys = cy - half * 0.88f * left;
            g.c.drawRect(gx0, ys, gx1, cy, g.lin(0, ys, 0, cy, SAND1, SAND2));
        }
        // bottom heap (elapsed)
        float hb = half * 0.88f * (1 - left) + g.d(2);
        float yb = gy1 - hb;
        Path heap = new Path();
        heap.moveTo(gx0 - g.d(2), gy1 + g.d(2));
        heap.lineTo(gx0 - g.d(2), yb + hb * 0.35f);
        heap.quadTo(cx, yb - hb * 0.35f, gx1 + g.d(2), yb + hb * 0.35f);
        heap.lineTo(gx1 + g.d(2), gy1 + g.d(2));
        heap.close();
        g.c.drawPath(heap, g.lin(0, yb, 0, gy1, SAND1, SAND2));
        if (left > 0.001f && left < 0.999f) g.c.drawLine(cx, cy, cx, yb + hb * 0.05f, g.stroke(SAND1, 2f));
        g.c.restore();
        g.c.drawPath(glass, g.stroke(Gfx.a(Color.WHITE, 0.55f), 1.5f));
        // highlight
        Path hl = new Path();
        hl.moveTo(gx0 + (gx1 - gx0) * 0.14f, gy0 + gh * 0.06f);
        hl.quadTo(gx0 + (gx1 - gx0) * 0.10f, gy0 + gh * 0.22f, cx - neck - (gx1 - gx0) * 0.12f, cy - gh * 0.12f);
        g.c.drawPath(hl, g.stroke(Gfx.a(Color.WHITE, 0.55f), 2.2f));
        // caps
        for (float cyCap : new float[]{y, y + h - capH}) {
            g.rr(x, cyCap, x + w, cyCap + capH, capH / 2 / g.u, g.lin(0, cyCap, 0, cyCap + capH, GOLD1, GOLD2));
        }
    }
}
