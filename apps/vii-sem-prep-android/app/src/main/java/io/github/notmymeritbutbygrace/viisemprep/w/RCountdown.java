package io.github.notmymeritbutbygrace.viisemprep.w;

import android.graphics.Color;
import android.text.TextPaint;

import java.util.Calendar;

/** "Exam in 31 days" – raspberry card with a dot calendar up to the exams (style of the user's template). */
public final class RCountdown {
    static final int BG1 = Gfx.col("#D12A68"), BG2 = Gfx.col("#A5124F");
    static final int PEACH = Gfx.col("#FBC9A6"), GOLD = Gfx.col("#FFD86B"), INK = Gfx.col("#7A0E3A"), MINT = Gfx.col("#B8F2D6");

    /** Compact sizes: the three exam days as chips along the bottom. */
    static void chips(Gfx g, WData data, WData.Next n, String today, float P) {
        float dia = g.d(24), cy = g.H - P - dia / 2;
        TextPaint pt = g.text(13, Gfx.a(Color.WHITE, 0.9f), Gfx.SEMI);
        TextPaint pi = g.text(11, INK, Gfx.BOLD);
        float avail = g.W - 2 * P, gap = g.d(14), tw = 0;
        for (WData.Exam e : data.exams) tw += dia + g.d(6) + pt.measureText(WData.dm(e.date));
        boolean withText = tw + gap * (data.exams.size() - 1) <= avail;
        float x = P;
        if (!withText) gap = (avail - dia * data.exams.size()) / Math.max(1, data.exams.size() - 1);
        for (WData.Exam e : data.exams) {
            boolean done = e.date.compareTo(today) < 0 || (n.phase != 0) || (e.date.equals(today) && n.exam != null && !e.subj.equals(n.exam.subj));
            float cx = x + dia / 2;
            g.c.drawCircle(cx, cy, dia / 2, g.fill(done ? Gfx.a(GOLD, 0.45f) : GOLD));
            g.tC("CHN".equals(e.subj) ? "C" : "NR".equals(e.subj) ? "N" : "O", cx, cy + g.cap(pi) / 2, pi);
            if (n.phase == 0 && e == n.exam) g.c.drawCircle(cx, cy, dia / 2 + g.d(3), g.stroke(Color.WHITE, 1.6f));
            x += dia;
            if (withText) { x += g.d(6); x += g.t(WData.dm(e.date), x, cy + g.cap(pt) / 2, pt); }
            x += gap;
        }
    }

    public static void draw(Gfx g, WData data, Calendar now) {
        g.card(BG1, BG2, 24);
        g.glow(g.W * 0.92f, g.H * 0.02f, g.d(150), Gfx.a(Color.WHITE, 0.10f));
        String today = WData.iso(now);
        WData.Next n = data.next(now);
        float P = g.d(g.w < 200 || g.h < 150 ? 14 : 18);
        boolean wide = g.w >= 250, grid = g.h >= 186 && n.phase != 2;

        String label, hero, sub;
        if (n.phase == 0) {
            if (n.today) { label = n.running ? "In the exam hall" : "Exam today"; hero = n.title; sub = "10:00 AM – 1:00 PM"; }
            else { label = n.title + " exam in"; hero = n.days + (n.days == 1 ? " day" : " days"); sub = WData.fmt(n.date); }
        } else if (n.phase == 1) {
            if (n.today) { label = "Practical exams"; hero = "On now"; sub = WData.dm(data.pFrom) + " – " + WData.dm(data.pTo); }
            else { label = "Practicals in"; hero = n.days + (n.days == 1 ? " day" : " days"); sub = WData.fmt(data.pFrom); }
        } else { label = "Semester VII"; hero = "All done"; sub = "Theory and practicals complete"; }
        WData.Exam nm = data.nextModel(now); boolean model = false;
        if (nm != null && (n.phase != 0 || nm.date.compareTo(n.date) < 0)) {
            int dm = WData.days(today, nm.date); model = true;
            if (dm == 0) { label = "Model exam today"; hero = data.shortOf(nm.subj); sub = "1:00 – 3:00 PM · all units"; }
            else { label = "Model exam · " + data.shortOf(nm.subj) + " in"; hero = dm + (dm == 1 ? " day" : " days"); sub = WData.fmt(nm.date) + "  ·  1 PM"; }
        }

        TextPaint pl = g.text(g.w < 200 ? 14 : 15, Gfx.a(Color.WHITE, 0.88f), Gfx.MED);
        TextPaint ph = g.text(g.h < 150 ? 34 : 38, Color.WHITE, Gfx.BOLD);
        TextPaint ps = g.text(14, Gfx.a(Color.WHITE, 0.85f), Gfx.MED);

        // right block: weekdays + weeks
        float rightW = 0;
        if (!model && wide && g.h >= 150 && n.phase != 2 && !n.today && n.days > 0) {
            int wk = 0;
            for (int i = 1; i < n.days; i++) if (WData.weekday(WData.addDays(today, i)) < 5) wk++;
            String r1 = wk + (wk == 1 ? " weekday" : " weekdays");
            String r2 = n.days >= 7 ? (n.days / 7) + (n.days / 7 == 1 ? " week" : " weeks") + (n.days % 7 > 0 ? ", " + (n.days % 7) + (n.days % 7 == 1 ? " day" : " days") : "") : "Final stretch";
            TextPaint a = g.text(17, Color.WHITE, Gfx.SEMI), b = g.text(14, Gfx.a(Color.WHITE, 0.78f), Gfx.MED);
            float y1 = P + g.asc(pl);
            rightW = Math.max(a.measureText(r1), b.measureText(r2));
            g.tR(r1, g.W - P, y1, a);
            g.tR(r2, g.W - P, y1 + g.d(22), b);
        }

        float textW = g.W - 2 * P - (rightW > 0 ? rightW + g.d(12) : 0);
        float y = P + g.asc(pl);
        g.tFit(label, P, y, textW, pl);
        g.fitSize(hero, ph, (rightW > 0 && g.h >= 186 ? textW : g.W - 2 * P), 22);
        y += g.d(8) + g.cap(ph);
        g.t(hero, P, y, ph);
        y += g.d(8) + g.asc(ps);
        String subLine = sub + (!model && n.phase == 0 && !n.today && wide ? "  ·  10 AM" : "");
        g.tFit(subLine, P, y, g.W - 2 * P, ps);

        if (!grid) { if (n.phase != 2 && g.h >= 140) chips(g, data, n, today, P); return; }

        // ---------------- dot calendar
        float top = y + g.d(16), bottom = g.H - P;
        float labelW = wide ? g.d(46) : 0;
        float x0 = P + labelW, x1 = g.W - P, colW = (x1 - x0) / 7f;
        TextPaint pd = g.text(11, Gfx.a(Color.WHITE, 0.7f), Gfx.SEMI);
        String[] L = {"M", "T", "W", "T", "F", "S", "S"};
        float ly = top + g.asc(pd);
        for (int i = 0; i < 7; i++) g.tC(L[i], x0 + colW * (i + 0.5f), ly, pd);
        float rowsTop = ly + g.d(8), avail = bottom - rowsTop;

        String startMon = WData.addDays(today, -WData.weekday(today));
        String last = data.exams.isEmpty() ? data.pTo : data.exams.get(data.exams.size() - 1).date;
        if (n.phase == 1 || WData.days(today, last) < 7) last = data.pTo;
        int rows = WData.days(startMon, last) / 7 + 1;
        int maxRows = Math.max(1, (int) (avail / g.d(15)));
        rows = Math.min(rows, maxRows);
        float rowH = Math.min(avail / rows, g.d(40));
        float dot = Math.min(Math.min(colW, rowH) * 0.66f, g.d(24));
        TextPaint pm = g.text(11.5f, Gfx.a(Color.WHITE, 0.72f), Gfx.MED);
        TextPaint pi = g.text(1, INK, Gfx.BOLD);
        pi.setTextSize(dot * 0.52f);

        for (int r = 0; r < rows; r++) {
            float cy = rowsTop + rowH * (r + 0.5f);
            String mon = WData.addDays(startMon, r * 7);
            if (labelW > 0) g.t(WData.dm(mon), P, cy + g.cap(pm) / 2, pm);
            for (int i = 0; i < 7; i++) {
                String dIso = WData.addDays(startMon, r * 7 + i);
                float cx = x0 + colW * (i + 0.5f), rad = dot / 2;
                String examSubj = null;
                for (WData.Exam e : data.exams) if (e.date.equals(dIso)) examSubj = e.subj;
                boolean prac = dIso.compareTo(data.pFrom) >= 0 && dIso.compareTo(data.pTo) <= 0;
                int cmp = dIso.compareTo(today);
                boolean modelDay = false;
                for (WData.Exam e : data.model) if (e.date.equals(dIso)) modelDay = true;
                if (modelDay && examSubj == null) {
                    int lav = Gfx.col("#C4B5FD");
                    g.c.drawCircle(cx, cy, rad, g.fill(cmp < 0 ? Gfx.a(lav, 0.45f) : lav));
                    TextPaint pmx = g.text(1, Gfx.col("#3B0764"), Gfx.BOLD); pmx.setTextSize(dot * 0.5f);
                    g.tC("M", cx, cy + g.cap(pmx) / 2, pmx);
                } else if (examSubj != null) {
                    boolean done = cmp < 0 || (cmp == 0 && n.phase == 0 && !examSubj.equals(n.exam.subj));
                    g.c.drawCircle(cx, cy, rad * 1.12f, g.fill(done ? Gfx.a(GOLD, 0.45f) : GOLD));
                    String ch = "CHN".equals(examSubj) ? "C" : "NR".equals(examSubj) ? "N" : "O";
                    g.tC(ch, cx, cy + g.cap(pi) / 2, pi);
                    if (n.phase == 0 && dIso.equals(n.date)) g.c.drawCircle(cx, cy, rad * 1.12f + g.d(3.2f), g.stroke(Color.WHITE, 1.8f));
                } else if (prac) {
                    g.c.drawCircle(cx, cy, rad, g.fill(cmp < 0 ? Gfx.a(MINT, 0.4f) : MINT));
                    TextPaint pp = g.text(1, Gfx.col("#065F46"), Gfx.BOLD); pp.setTextSize(dot * 0.5f);
                    g.tC("P", cx, cy + g.cap(pp) / 2, pp);
                } else if (cmp < 0) {
                    g.c.drawCircle(cx, cy, rad, g.fill(Gfx.a(Color.WHITE, 0.16f)));
                } else if (dIso.compareTo(last) > 0) {
                    g.c.drawCircle(cx, cy, rad, g.fill(Gfx.a(Color.WHITE, 0.07f)));
                } else {
                    g.c.drawCircle(cx, cy, rad, g.fill(PEACH));
                }
                if (cmp == 0) g.c.drawCircle(cx, cy, rad + g.d(3.2f), g.stroke(Color.WHITE, 1.8f));
            }
        }
    }
}
