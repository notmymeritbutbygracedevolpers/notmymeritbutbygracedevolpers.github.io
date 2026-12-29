package io.github.notmymeritbutbygrace.viisemprep;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;

/**
 * Study reminders that ring even when the app is closed.
 * The study page sends {rem:[{t:"06:00",l:"…"}], exams:[{d:"2027-01-04",t:"13:00",l:"…"}]} through VIIApp.setReminders.
 * Each alarm is one-shot and re-arms itself after it fires (and after a reboot), so no exact-alarm permission is needed.
 */
public final class Reminders extends BroadcastReceiver {
    static final String CH = "study", PREF = "vii_reminders", ACT = "io.github.notmymeritbutbygrace.viisemprep.REMIND";
    static final int BASE = 4100, MAX = 40;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREF, Context.MODE_PRIVATE); }

    public static void save(Context c, String json) {
        if (json == null || json.length() > 20000 || !json.startsWith("{")) return;
        prefs(c).edit().putString("json", json).apply();
        schedule(c);
    }

    static PendingIntent pi(Context c, int i, String title, String text) {
        Intent in = new Intent(c, Reminders.class).setAction(ACT).putExtra("title", title).putExtra("text", text).putExtra("i", i);
        return PendingIntent.getBroadcast(c, BASE + i, in, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static long nextAt(String hhmm, Calendar from) {
        Calendar c = (Calendar) from.clone();
        String[] p = hhmm.split(":");
        c.set(Calendar.HOUR_OF_DAY, Integer.parseInt(p[0])); c.set(Calendar.MINUTE, Integer.parseInt(p[1])); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() <= from.getTimeInMillis() + 30000) c.add(Calendar.DAY_OF_YEAR, 1);
        return c.getTimeInMillis();
    }

    static long dayAt(String iso, int addDays, int h, int m) {
        String[] p = iso.split("-");
        Calendar c = Calendar.getInstance();
        c.set(Integer.parseInt(p[0]), Integer.parseInt(p[1]) - 1, Integer.parseInt(p[2]), h, m, 0); c.set(Calendar.MILLISECOND, 0);
        c.add(Calendar.DAY_OF_YEAR, addDays);
        return c.getTimeInMillis();
    }

    static void set(AlarmManager am, long when, PendingIntent p) {
        if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p);
        else am.set(AlarmManager.RTC_WAKEUP, when, p);
    }

    public static void schedule(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        for (int i = 0; i < MAX; i++) am.cancel(pi(c, i, "", ""));
        String json = prefs(c).getString("json", null);
        if (json == null) return;
        try {
            JSONObject o = new JSONObject(json);
            Calendar now = Calendar.getInstance();
            long t = now.getTimeInMillis();
            int i = 0;
            JSONArray rem = o.optJSONArray("rem");
            for (int k = 0; rem != null && k < rem.length() && i < 12; k++, i++) {
                JSONObject r = rem.getJSONObject(k);
                String hhmm = r.optString("t", "");
                if (!hhmm.matches("\\d\\d:\\d\\d")) continue;
                set(am, nextAt(hhmm, now), pi(c, i, "Study reminder · " + hhmm, r.optString("l", "Time to study")));
            }
            i = 12;
            JSONArray ex = o.optJSONArray("exams");
            for (int k = 0; ex != null && k < ex.length() && i < MAX - 1; k++) {
                JSONObject e = ex.getJSONObject(k);
                String d = e.optString("d", ""), lab = e.optString("l", "Exam");
                if (!d.matches("\\d{4}-\\d\\d-\\d\\d")) continue;
                long eve = dayAt(d, -1, 20, 0), morn = dayAt(d, 0, 6, 30);
                if (eve > t) set(am, eve, pi(c, i, lab + " tomorrow", "Light revision only tonight. Keep hall ticket, pens, pencil, eraser and scale ready. Sleep by 10:30."));
                i++;
                if (morn > t) set(am, morn, pi(c, i, lab + " today", "Revise headings and definitions only. Reach early. You are prepared – stay calm."));
                i++;
            }
        } catch (Exception ignored) { }
    }

    static void show(Context c, int id, String title, String text) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH) == null) {
            NotificationChannel ch = new NotificationChannel(CH, "Study reminders", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Daily study alarms and exam-day reminders");
            ch.enableVibration(true);
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(c, MainActivity.class).setAction(Intent.ACTION_VIEW)
                .setData(Uri.parse(MainActivity.START + "#/home")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent tap = PendingIntent.getActivity(c, 7000 + id, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_stat_study).setContentTitle(title).setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text)).setAutoCancel(true).setContentIntent(tap);
        if (Build.VERSION.SDK_INT < 26) b.setDefaults(Notification.DEFAULT_ALL).setPriority(Notification.PRIORITY_HIGH);
        try { nm.notify(5000 + id, b.build()); } catch (SecurityException ignored) { }
    }

    @Override
    public void onReceive(Context c, Intent in) {
        String a = in != null ? in.getAction() : null;
        if (ACT.equals(a)) {
            show(c, in.getIntExtra("i", 0), in.getStringExtra("title"), in.getStringExtra("text"));
        }
        schedule(c); // re-arm daily alarms (also after boot / app update)
    }
}
