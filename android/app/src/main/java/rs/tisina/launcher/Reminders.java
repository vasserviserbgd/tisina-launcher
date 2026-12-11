package rs.tisina.launcher;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Podsetnici i fokus tajmer — sve lokalno, preko alarma telefona. */
final class Reminders {
    static final String CH = "tisina_podsetnici";
    static final String ACT_REMIND = "rs.tisina.launcher.REMIND";
    static final String ACT_FOCUS = "rs.tisina.launcher.FOCUS";
    static final int FOCUS_ID = 777001;
    static final String ACT_TIMER = "rs.tisina.launcher.TIMER";
    static final int TIMER_ID = 777002;

    private Reminders() {}

    static JSONArray list(Context c) {
        return Prefs.arr(c, "reminders");
    }

    static void add(Context c, String text, long at) {
        ensureChannel(c);
        int id = (int) ((System.currentTimeMillis() / 1000) & 0x3FFFFFFF);
        JSONArray a = list(c);
        try {
            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("t", text);
            o.put("at", at);
            a.put(o);
        } catch (JSONException ignored) {
        }
        Prefs.data(c, "reminders", a.toString());
        schedule(c, ACT_REMIND, id, at);
    }

    static String text(Context c, int id) {
        JSONArray a = list(c);
        for (int n = 0; n < a.length(); n++) {
            JSONObject o = a.optJSONObject(n);
            if (o != null && o.optInt("id") == id) return o.optString("t");
        }
        return null;
    }

    static void remove(Context c, int id) {
        cancel(c, ACT_REMIND, id);
        JSONArray a = list(c), out = new JSONArray();
        for (int n = 0; n < a.length(); n++) {
            JSONObject o = a.optJSONObject(n);
            if (o != null && o.optInt("id") != id) out.put(o);
        }
        Prefs.data(c, "reminders", out.toString());
    }

    private static PendingIntent pi(Context c, String action, int id) {
        Intent i = new Intent(c, ReminderReceiver.class).setAction(action).putExtra("id", id);
        return PendingIntent.getBroadcast(c, id, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void schedule(Context c, String action, int id, long at) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent p = pi(c, action, id);
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms())
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
            else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
        }
    }

    private static void cancel(Context c, String action, int id) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(pi(c, action, id));
    }

    static void rescheduleAll(Context c) {
        JSONArray a = list(c);
        long now = System.currentTimeMillis();
        for (int n = 0; n < a.length(); n++) {
            JSONObject o = a.optJSONObject(n);
            if (o == null) continue;
            long at = o.optLong("at");
            schedule(c, ACT_REMIND, o.optInt("id"), Math.max(at, now + 5000));
        }
        long fe = Prefs.l(c, "focus_end");
        if (fe > now) schedule(c, ACT_FOCUS, FOCUS_ID, fe);
        else if (fe > 0) focusStop(c, false);
        long te = Prefs.l(c, "timer_end");
        if (te > now) schedule(c, ACT_TIMER, TIMER_ID, te);
        else if (te > 0) timerStop(c, false);
    }

    static void ensureChannel(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null || nm.getNotificationChannel(CH) != null) return;
        NotificationChannel ch = new NotificationChannel(CH, "Podsetnici i fokus", NotificationManager.IMPORTANCE_HIGH);
        ch.enableVibration(true);
        ch.setVibrationPattern(new long[]{0, 250, 150, 250});
        nm.createNotificationChannel(ch);
    }

    static void notify(Context c, int id, String title, String text) {
        ensureChannel(c);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        PendingIntent open = PendingIntent.getActivity(c, 0,
                new Intent(c, MainActivity.class).setAction(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = new Notification.Builder(c, CH)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setColor(Ui.accent(c))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(open)
                .build();
        try {
            nm.notify(id, n);
        } catch (SecurityException ignored) {
        }
    }

    // ---------------- Fokus ----------------

    static boolean focusRunning(Context c) {
        return Prefs.l(c, "focus_end") > System.currentTimeMillis();
    }

    static void focusStart(Context c, int minutes) {
        ensureChannel(c);
        long total = minutes * 60000L;
        long end = System.currentTimeMillis() + total;
        Prefs.data(c, "focus_end", end);
        Prefs.data(c, "focus_total", total);
        schedule(c, ACT_FOCUS, FOCUS_ID, end);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Prefs.b(c, "focus_dnd") && nm != null && nm.isNotificationPolicyAccessGranted()) {
            try {
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY);
                Prefs.data(c, "focus_dnd_set", true);
            } catch (Exception ignored) {
            }
        }
    }

    static void focusExtend(Context c, int minutes) {
        long end = Prefs.l(c, "focus_end");
        if (end <= System.currentTimeMillis()) return;
        end += minutes * 60000L;
        Prefs.data(c, "focus_end", end);
        Prefs.data(c, "focus_total", Prefs.l(c, "focus_total") + minutes * 60000L);
        schedule(c, ACT_FOCUS, FOCUS_ID, end);
    }

    static void focusStop(Context c, boolean finished) {
        cancel(c, ACT_FOCUS, FOCUS_ID);
        Prefs.data(c, "focus_end", 0L);
        if (Prefs.b(c, "focus_dnd_set")) {
            Prefs.data(c, "focus_dnd_set", false);
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            try {
                if (nm != null && nm.isNotificationPolicyAccessGranted())
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL);
            } catch (Exception ignored) {
            }
        }
        if (finished) notify(c, FOCUS_ID, "Fokus je završen", "Bravo! Vreme je za kratku pauzu.");
    }

    // ---------------- Tajmer ----------------

    static void timerStart(Context c, int minutes) {
        ensureChannel(c);
        long total = minutes * 60000L;
        long end = System.currentTimeMillis() + total;
        Prefs.data(c, "timer_end", end);
        Prefs.data(c, "timer_total", total);
        schedule(c, ACT_TIMER, TIMER_ID, end);
    }

    static void timerExtend(Context c, int minutes) {
        long end = Prefs.l(c, "timer_end");
        if (end <= System.currentTimeMillis()) return;
        end += minutes * 60000L;
        Prefs.data(c, "timer_end", end);
        Prefs.data(c, "timer_total", Prefs.l(c, "timer_total") + minutes * 60000L);
        schedule(c, ACT_TIMER, TIMER_ID, end);
    }

    static void timerStop(Context c, boolean finished) {
        cancel(c, ACT_TIMER, TIMER_ID);
        Prefs.data(c, "timer_end", 0L);
        if (finished) notify(c, TIMER_ID, "Tajmer je istekao", "Vreme je isteklo.");
    }
}
