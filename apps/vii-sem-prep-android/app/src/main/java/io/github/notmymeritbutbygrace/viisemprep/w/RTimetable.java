package io.github.notmymeritbutbygrace.viisemprep.w;

import android.graphics.Color;
import android.text.TextPaint;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Exam timetable – midnight card, one row per paper, the next one lit. */
public final class RTimetable {
    static final int BG1 = Gfx.col("#221C52"), BG2 = Gfx.col("#100E26"), HOT1 = Gfx.col("#7C3AED"), HOT2 = Gfx.col("#DB2777"), MINT = Gfx.col("#6EE7B7");

    static final class Row { String day, wd, name, shortName, meta, chip; boolean next, done; }

    public static void draw(Gfx g, WData data, Calendar now) {
        g.card(BG1, BG2, 24);
        g.glow(g.W, 0, g.d(170), Gfx.a(HOT1, 0.35f));
        String today = WData.iso(now);
        WData.Next n = data.next(now);
        float P = g.d(g.w < 200 ? 14 : 18);
        boolean wide = g.w >= 250;

        TextPaint pt = g.text(g.w < 200 ? 15 : 17, Color.WHITE, Gfx.BOLD);
        TextPaint pr = g.text(12, Gfx.a(Color.WHITE, 0.6f), Gfx.SEMI);
        float y = P + g.asc(pt);
        g.t(g.w < 200 ? "Exams" : "Exam timetable", P, y, pt);
        WData.Exam nm0 = data.nextModel(now);
        boolean modelFirst = nm0 != null && (n.phase != 0 || nm0.date.compareTo(n.date) <= 0);
        if (g.w >= 170) g.tR(nm0 != null ? (wide ? "Model 1–3 PM · Univ 10–1" : "Model 1 PM") : (wide ? "FN · 10 AM – 1 PM" : "10 AM"), g.W - P, y, pr);
        float top = y + g.d(12);

        List<Row> rows = new ArrayList<>();
        if (nm0 != null) for (WData.Exam e : data.model) {
            Row r = new Row(); int dd = WData.days(today, e.date);
            r.day = String.valueOf(WData.dom(e.date)); r.wd = WData.wd(e.date).toUpperCase();
            r.name = "Model · " + data.shortOf(e.subj); r.shortName = "Model " + data.shortOf(e.subj);
            r.meta = "Revision exam · 1–3 PM · all units"; r.next = modelFirst && e == nm0; r.done = !r.next && WData.days(today, e.date) < 0 || (dd == 0 && e != nm0);
            r.chip = r.done ? "Done" : dd == 0 ? "Today" : dd == 1 ? (wide ? "Tomorrow" : "Tmrw") : (wide ? "in " + dd + " d" : dd + " d");
            rows.add(r);
        }
        for (WData.Exam e : data.exams) {
            Row r = new Row(); int dd = WData.days(today, e.date);
            r.day = String.valueOf(WData.dom(e.date)); r.wd = WData.wd(e.date).toUpperCase(); r.name = e.name; r.shortName = data.shortOf(e.subj);
            r.meta = e.code; r.next = !modelFirst && n.phase == 0 && n.exam == e; r.done = !r.next && dd <= 0;
            r.chip = r.done ? "Done" : dd == 0 ? "Today" : dd == 1 ? (wide ? "Tomorrow" : "Tmrw") : (wide ? "in " + dd + " d" : dd + " d");
            rows.add(r);
        }
        Row pr2 = new Row(); int dp = WData.days(today, data.pFrom), dEnd = WData.days(today, data.pTo);
        pr2.day = String.valueOf(WData.dom(data.pFrom)); pr2.wd = WData.wd(data.pFrom).toUpperCase(); pr2.name = "Practical exams"; pr2.shortName = "Practicals";
        pr2.meta = "CHN II & OBG · " + WData.dom(data.pFrom) + "–" + WData.dm(data.pTo);
        pr2.next = n.phase == 1; pr2.done = dEnd < 0; pr2.chip = pr2.done ? "Done" : dp <= 0 ? "On now" : dp == 1 ? (wide ? "Tomorrow" : "Tmrw") : (wide ? "in " + dp + " d" : dp + " d");
        rows.add(pr2);

        float gap = g.d(6), avail = g.H - P - top;
        int fit = Math.max(1, Math.min(rows.size(), (int) ((avail + gap) / (g.d(38) + gap))));
        int first = 0;
        if (fit < rows.size()) { // keep the next paper in view
            int ni = 0; for (int i = 0; i < rows.size(); i++) if (rows.get(i).next) { ni = i; break; }
            first = Math.max(0, Math.min(ni, rows.size() - fit));
        }
        float rh = Math.min(g.d(64), (avail - gap * (fit - 1)) / fit);
        boolean two = rh >= g.d(44) && wide;
        TextPaint pn = g.text(15, Color.WHITE, Gfx.SEMI), pm = g.text(12, Gfx.a(Color.WHITE, 0.6f), Gfx.MED);
        TextPaint pd = g.text(two ? 17 : 15, Color.WHITE, Gfx.BOLD), pw = g.text(9.5f, Gfx.a(Color.WHITE, 0.75f), Gfx.BOLD);
        TextPaint pc = g.text(12, Color.WHITE, Gfx.SEMI);
        for (int k = 0; k < fit; k++) {
            Row r = rows.get(first + k);
            float t = top + k * (rh + gap), b = t + rh, cy = (t + b) / 2;
            if (r.next) g.rr(P - g.d(6), t, g.W - P + g.d(6), b, 16, g.lin(P, t, g.W - P, b, HOT1, HOT2));
            else g.rr(P - g.d(6), t, g.W - P + g.d(6), b, 16, g.fill(Gfx.a(Color.WHITE, r.done ? 0.04f : 0.08f)));
            float alpha = r.done ? 0.5f : 1f;
            // date tile
            float tw = g.d(two ? 42 : 34), tt = t + g.d(5), tb = b - g.d(5);
            g.rr(P, tt, P + tw, tb, 11, g.fill(Gfx.a(Color.WHITE, r.next ? 0.22f : 0.1f * alpha + 0.02f)));
            TextPaint d1 = new TextPaint(pd); d1.setColor(Gfx.a(Color.WHITE, alpha));
            if (two) {
                g.tC(r.day, P + tw / 2, (tt + tb) / 2 + g.d(1), d1);
                TextPaint w1 = new TextPaint(pw); w1.setColor(Gfx.a(Color.WHITE, 0.75f * alpha));
                g.tC(r.wd, P + tw / 2, (tt + tb) / 2 + g.d(1) + g.d(12), w1);
            } else g.tC(r.day, P + tw / 2, cy + g.cap(d1) / 2, d1);
            // chip
            TextPaint c1 = new TextPaint(pc); c1.setColor(r.done ? MINT : Color.WHITE);
            float cw = c1.measureText(r.chip) + g.d(r.done ? 34 : 20), ch = g.d(24);
            float cr = g.W - P, cl = cr - cw;
            g.rr(cl, cy - ch / 2, cr, cy + ch / 2, 12, g.fill(Gfx.a(Color.WHITE, r.next ? 0.24f : 0.1f)));
            if (r.done) { g.check(cl + g.d(13), cy, g.d(11), MINT, 2f); g.t(r.chip, cl + g.d(22), cy + g.cap(c1) / 2, c1); }
            else g.tC(r.chip, (cl + cr) / 2, cy + g.cap(c1) / 2, c1);
            // name + meta
            float x = P + tw + g.d(12), mw = cl - g.d(8) - x;
            TextPaint n1 = new TextPaint(pn); n1.setColor(Gfx.a(Color.WHITE, alpha));
            String nm = r.name;
            g.fitSize(nm, n1, mw, 13.5f);
            if (n1.measureText(nm) > mw) { nm = r.shortName; n1.setTextSize(g.d(15)); }
            if (two) {
                g.tFit(nm, x, cy - g.d(2), mw, n1);
                TextPaint m1 = new TextPaint(pm); m1.setColor(Gfx.a(Color.WHITE, 0.6f * alpha));
                g.tFit(r.meta, x, cy + g.d(14), mw, m1);
            } else g.tFit(nm, x, cy + g.cap(n1) / 2, mw, n1);
        }
    }
}
