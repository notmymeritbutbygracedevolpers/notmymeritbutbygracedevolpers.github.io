package io.github.notmymeritbutbygrace.viisemprep.w;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Data for the widgets (data/widget-data.json of the study site) + date logic. No Android APIs here. */
public final class WData {

    public static final class Exam { public String subj, name, code, date; }
    public static final class Task { public String subj, slot, label, sub; public String[] tids; }
    public static final class Day { public String date, kind, title; public List<Task> tasks = new ArrayList<>(); }
    public static final class Pyq { public String s, tid, topic, q, cat; public int c, m; public boolean dr; }
    public static final class Card { public String s, tid, topic, kind, f, b; }
    public static final class Subj { public String name, shortName; public int topics; }

    public final List<Exam> exams = new ArrayList<>();
    public final List<Exam> model = new ArrayList<>();   // revision (model) exams, 1–3 PM
    public final List<Day> plan = new ArrayList<>();
    public final List<Pyq> pyq = new ArrayList<>();
    public final List<Card> cards = new ArrayList<>();
    public final Map<String, Subj> subj = new HashMap<>();
    public String pFrom = "2027-01-27", pTo = "2027-01-30", pName = "Practicals", pCode = "", site = "", built = "", start = "2026-12-12";

    public static WData parse(String json) throws JSONException {
        JSONObject o = new JSONObject(json);
        WData w = new WData();
        w.site = o.optString("site", "https://notmymeritbutbygracedevolpers.github.io/vii-sem-prep/");
        w.built = o.optString("built", "");
        w.start = o.optString("start", w.start);
        JSONArray ex = o.getJSONArray("exams");
        for (int i = 0; i < ex.length(); i++) {
            JSONObject e = ex.getJSONObject(i); Exam x = new Exam();
            x.subj = e.optString("subj"); x.name = e.optString("name"); x.code = e.optString("code"); x.date = e.optString("date");
            w.exams.add(x);
        }
        JSONArray me = o.optJSONArray("model");
        for (int i = 0; me != null && i < me.length(); i++) {
            JSONObject e = me.getJSONObject(i); Exam x = new Exam();
            x.subj = e.optString("subj"); x.name = e.optString("name"); x.code = e.optString("code"); x.date = e.optString("date");
            w.model.add(x);
        }
        JSONObject pr = o.optJSONObject("practical");
        if (pr != null) { w.pFrom = pr.optString("from", w.pFrom); w.pTo = pr.optString("to", w.pTo); w.pName = pr.optString("name", w.pName); w.pCode = pr.optString("code", ""); }
        JSONObject ss = o.optJSONObject("subjects");
        if (ss != null) {
            java.util.Iterator<String> it = ss.keys();
            while (it.hasNext()) {
                String k = it.next(); JSONObject s = ss.getJSONObject(k); Subj x = new Subj();
                x.name = s.optString("name", k); x.shortName = s.optString("short", k); x.topics = s.optInt("topics", 0);
                w.subj.put(k, x);
            }
        }
        JSONArray pl = o.getJSONArray("plan");
        for (int i = 0; i < pl.length(); i++) {
            JSONObject p = pl.getJSONObject(i); Day d = new Day();
            d.date = p.optString("date"); d.kind = p.optString("kind"); d.title = p.optString("title");
            JSONArray ts = p.optJSONArray("tasks");
            for (int j = 0; ts != null && j < ts.length(); j++) {
                JSONObject t = ts.getJSONObject(j); Task k = new Task();
                k.subj = t.optString("subj"); k.slot = t.optString("slot"); k.label = t.optString("label"); k.sub = t.optString("sub");
                JSONArray ids = t.optJSONArray("tids");
                k.tids = new String[ids == null ? 0 : ids.length()];
                for (int q = 0; q < k.tids.length; q++) k.tids[q] = ids.optString(q);
                d.tasks.add(k);
            }
            w.plan.add(d);
        }
        JSONArray pq = o.optJSONArray("pyq");
        for (int i = 0; pq != null && i < pq.length(); i++) {
            JSONObject p = pq.getJSONObject(i); Pyq x = new Pyq();
            x.s = p.optString("s"); x.tid = p.optString("tid"); x.topic = p.optString("topic"); x.q = p.optString("q"); x.cat = p.optString("cat");
            x.c = p.optInt("c", 1); x.m = p.optInt("m", 5); x.dr = p.optInt("dr", 0) == 1;
            w.pyq.add(x);
        }
        JSONArray cs = o.optJSONArray("cards");
        for (int i = 0; cs != null && i < cs.length(); i++) {
            JSONObject p = cs.getJSONObject(i); Card x = new Card();
            x.s = p.optString("s"); x.tid = p.optString("tid"); x.topic = p.optString("topic"); x.kind = p.optString("kind"); x.f = p.optString("f"); x.b = p.optString("b");
            w.cards.add(x);
        }
        return w;
    }

    public String shortOf(String s) { Subj x = subj.get(s); return x != null ? x.shortName : (s == null || s.isEmpty() ? "Study" : s); }

    /* ---------------------------------------------------------------- dates */
    public static long epochDay(int y, int m, int d) { // m 1..12, proleptic Gregorian
        y -= m <= 2 ? 1 : 0;
        long era = (y >= 0 ? y : y - 399) / 400;
        long yoe = y - era * 400;
        long doy = (153L * (m + (m > 2 ? -3 : 9)) + 2) / 5 + d - 1;
        long doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
        return era * 146097 + doe - 719468;
    }

    public static long epochDay(String iso) {
        return epochDay(Integer.parseInt(iso.substring(0, 4)), Integer.parseInt(iso.substring(5, 7)), Integer.parseInt(iso.substring(8, 10)));
    }

    public static String iso(Calendar c) {
        return String.format(java.util.Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    public static String isoOfEpoch(long ed) {
        long z = ed + 719468, era = (z >= 0 ? z : z - 146096) / 146097, doe = z - era * 146097;
        long yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365, y = yoe + era * 400;
        long doy = doe - (365 * yoe + yoe / 4 - yoe / 100), mp = (5 * doy + 2) / 153;
        long d = doy - (153 * mp + 2) / 5 + 1, m = mp + (mp < 10 ? 3 : -9);
        if (m <= 2) y++;
        return String.format(java.util.Locale.US, "%04d-%02d-%02d", y, m, d);
    }

    public static int days(String a, String b) { return (int) (epochDay(b) - epochDay(a)); }

    public static String addDays(String iso, int n) { return isoOfEpoch(epochDay(iso) + n); }

    /** 0 = Monday … 6 = Sunday. */
    public static int weekday(String iso) { return (int) Math.floorMod(epochDay(iso) + 3, 7L); }

    static final String[] WD = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
    static final String[] MO = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};

    public static String wd(String iso) { return WD[weekday(iso)]; }
    public static String mon(String iso) { return MO[Integer.parseInt(iso.substring(5, 7)) - 1]; }
    public static int dom(String iso) { return Integer.parseInt(iso.substring(8, 10)); }
    /** "Tue, 19 Jan" */
    public static String fmt(String iso) { return wd(iso) + ", " + dom(iso) + " " + mon(iso); }
    /** "19 Jan" */
    public static String dm(String iso) { return dom(iso) + " " + mon(iso); }

    /** Minutes since midnight of a Calendar. */
    static int mins(Calendar c) { return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE); }

    /* ---------------------------------------------------------------- what is next */
    public static final class Next {
        public int phase;          // 0 theory exam ahead or today, 1 practicals, 2 all done
        public Exam exam;          // phase 0
        public int days;           // calendar days until the event
        public boolean today, running;
        public int examsLeft;      // theory exams not yet finished
        public int examsTotal;
        public String date;        // event date
        public String title;       // "CHN II" / "Practicals"
    }

    public Next next(Calendar now) {
        String today = iso(now); int m = mins(now);
        Next n = new Next(); n.examsTotal = exams.size();
        for (Exam e : exams) {
            int dd = days(today, e.date);
            boolean over = dd < 0 || (dd == 0 && m >= 13 * 60);
            if (!over) n.examsLeft++;
        }
        for (Exam e : exams) {
            int dd = days(today, e.date);
            if (dd > 0 || (dd == 0 && m < 13 * 60)) {
                n.phase = 0; n.exam = e; n.days = dd; n.today = dd == 0; n.running = dd == 0 && m >= 10 * 60;
                n.date = e.date; n.title = shortOf(e.subj);
                return n;
            }
        }
        int toEnd = days(today, pTo);
        if (toEnd >= 0) {
            n.phase = 1; n.date = pFrom; n.days = Math.max(0, days(today, pFrom)); n.today = days(today, pFrom) <= 0; n.title = "Practicals";
            return n;
        }
        n.phase = 2; n.title = "All done"; n.date = pTo;
        return n;
    }

    /** Next model (revision) exam that is not over (they run 1–3 PM), else null. */
    public Exam nextModel(Calendar now) {
        String today = iso(now); int m = mins(now);
        for (Exam e : model) { int dd = days(today, e.date); if (dd > 0 || (dd == 0 && m < 15 * 60)) return e; }
        return null;
    }
    public boolean anyModelLeft(Calendar now) { return nextModel(now) != null; }

    /** Subject to focus on (next exam within 3 days), else null. */
    public String focusSubject(Calendar now) {
        Next n = next(now);
        return n.phase == 0 && n.days <= 3 ? n.exam.subj : null;
    }

    /** The plan for a date, with sensible fallbacks before/after the plan. */
    public Day day(String iso) {
        for (Day d : plan) if (d.date.equals(iso)) return d;
        Day d = new Day(); d.date = iso;
        if (!plan.isEmpty() && iso.compareTo(plan.get(0).date) < 0) {
            d.kind = "prep"; d.title = "Get ready – plan starts " + fmt(plan.get(0).date);
            d.tasks.add(task("", "Today", "Skim the syllabus units", "All three subjects"));
            d.tasks.add(task("", "Today", "Set up 1-page note sheets", "One per topic"));
            d.tasks.add(task("", "21:00", "Night recall", "5 minutes"));
        } else if (iso.compareTo(pTo) <= 0) {
            d.kind = "practical"; d.title = iso.compareTo(pFrom) >= 0 ? "Practical exams" : "Practical prep";
            d.tasks.add(task("OBG", "Morning", "Rehearse procedure demos", "Steps + rationale aloud"));
            d.tasks.add(task("CHN", "Afternoon", "Records & care plans", "Family folder, bag technique"));
            d.tasks.add(task("", "Evening", "Viva: definitions + drugs", "Doses, actions, nursing care"));
        } else {
            d.kind = "done"; d.title = "Exams complete";
            d.tasks.add(task("", "Today", "Rest and recharge", "You earned it"));
        }
        return d;
    }

    static Task task(String s, String slot, String label, String sub) {
        Task t = new Task(); t.subj = s; t.slot = slot; t.label = label; t.sub = sub; t.tids = new String[0]; return t;
    }

    public int levelNo(String iso) {
        for (int i = 0; i < plan.size(); i++) if (plan.get(i).date.equals(iso)) return i + 1;
        return 0;
    }

    /** Indices into pyq/cards for a subject (or all when s == null). */
    public List<Integer> pyqIdx(String s) {
        List<Integer> o = new ArrayList<>();
        for (int i = 0; i < pyq.size(); i++) if (s == null || s.equals(pyq.get(i).s)) o.add(i);
        return o;
    }

    public List<Integer> cardIdx(String s) {
        List<Integer> o = new ArrayList<>();
        for (int i = 0; i < cards.size(); i++) if (s == null || s.equals(cards.get(i).s)) o.add(i);
        return o;
    }

    /* ---------------------------------------------------------------- progress synced from the study app */
    public static final class Prog {
        public boolean has;
        public int learned, total, pct, hyPct, streak, xp, levelNo, levelPct, due;
        public String rank = "Fresher", synced = "";
        public final Map<String, int[]> per = new HashMap<>();
        public final List<String> days = new ArrayList<>();

        public static Prog parse(String json, int defTotal) {
            Prog p = new Prog(); p.total = defTotal;
            if (json == null || json.isEmpty()) return p;
            try {
                JSONObject o = new JSONObject(json);
                p.has = true;
                p.learned = o.optInt("learned"); p.total = o.optInt("total", defTotal); p.pct = o.optInt("pct");
                p.hyPct = o.optInt("hyPct"); p.streak = o.optInt("streak"); p.xp = o.optInt("xp"); p.rank = o.optString("rank", "Fresher");
                p.levelNo = o.optInt("level"); p.levelPct = o.optInt("levelPct"); p.due = o.optInt("due"); p.synced = o.optString("at", "");
                JSONObject per = o.optJSONObject("per");
                if (per != null) {
                    java.util.Iterator<String> it = per.keys();
                    while (it.hasNext()) { String k = it.next(); JSONArray a = per.optJSONArray(k); if (a != null) p.per.put(k, new int[]{a.optInt(0, 0), a.optInt(1, 0)}); }
                }
                JSONArray ds = o.optJSONArray("days");
                for (int i = 0; ds != null && i < ds.length(); i++) p.days.add(ds.optString(i));
            } catch (JSONException e) { p.has = false; }
            return p;
        }
    }
}
