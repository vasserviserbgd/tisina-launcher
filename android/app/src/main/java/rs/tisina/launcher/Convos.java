package rs.tisina.launcher;

import android.Manifest;
import android.app.Notification;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.net.Uri;
import android.os.Bundle;
import android.os.Parcelable;
import android.provider.ContactsContract;
import android.provider.Telephony;
import android.telephony.SmsManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Razgovori: SMS iz telefona + poruke iz obaveštenja (Viber, WhatsApp, Messenger…),
 * spojeni po osobi. Sve se čuva samo na telefonu.
 */
final class Convos {
    static final String SMS = "sms";

    static final class Msg {
        String pkg, text;
        long time;
        boolean out;
    }

    static final class Conv {
        String key, name, number, lastPkg, lastText;
        long lastTime;
        boolean lastOut;
        int unread;
    }

    private Convos() {}

    // ---------------- baza ----------------

    private static Db db;

    private static final class Db extends SQLiteOpenHelper {
        Db(Context c) {
            super(c, "razgovori.db", null, 1);
        }

        @Override
        public void onCreate(SQLiteDatabase d) {
            d.execSQL("CREATE TABLE m (id INTEGER PRIMARY KEY, person TEXT, name TEXT, pkg TEXT, text TEXT, time INTEGER, out INTEGER)");
            d.execSQL("CREATE UNIQUE INDEX m_u ON m(person, pkg, time, text)");
            d.execSQL("CREATE INDEX m_p ON m(person, time)");
        }

        @Override
        public void onUpgrade(SQLiteDatabase d, int o, int n) {
        }
    }

    private static synchronized SQLiteDatabase w(Context c) {
        if (db == null) db = new Db(c.getApplicationContext());
        return db.getWritableDatabase();
    }

    static String key(String name) {
        if (name == null) return "";
        String k = name.trim().toLowerCase(Ui.LOCALE).replaceAll("\\s+", " ");
        String digits = k.replaceAll("[^0-9+]", "");
        if (digits.length() >= 6 && digits.length() >= k.replaceAll("[ ()/-]", "").length()) return normNum(k);
        return k;
    }

    private static String normNum(String n) {
        String d = n.replaceAll("[^0-9+]", "");
        if (d.startsWith("00")) d = "+" + d.substring(2);
        if (d.startsWith("0")) d = "+381" + d.substring(1);
        return d;
    }

    private static boolean smsApp(Context c, String pkg) {
        String def = null;
        try {
            def = Telephony.Sms.getDefaultSmsPackage(c);
        } catch (Exception ignored) {
        }
        return pkg.equals(def) || pkg.equals("com.google.android.apps.messaging") || pkg.equals("com.samsung.android.messaging")
                || pkg.equals("com.android.mms");
    }

    static boolean canSms(Context c) {
        return c.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED;
    }

    /** Upiši poruke iz obaveštenja (zove NotifService). */
    static void log(Context c, String pkg, Notification n, String convName, long post) {
        if (!Prefs.b(c, "conv_store") || convName == null || convName.trim().isEmpty()) return;
        Bundle ex = n.extras;
        if (ex == null) return;
        String person = key(convName);
        ArrayList<Msg> list = new ArrayList<>();
        Parcelable[] msgs = ex.getParcelableArray(Notification.EXTRA_MESSAGES);
        boolean group = ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) != null;
        CharSequence self = ex.getCharSequence(Notification.EXTRA_SELF_DISPLAY_NAME);
        if (msgs != null && msgs.length > 0) {
            for (Parcelable p : msgs) {
                if (!(p instanceof Bundle)) continue;
                Bundle b = (Bundle) p;
                CharSequence t = b.getCharSequence("text");
                if (t == null) continue;
                CharSequence s = b.getCharSequence("sender");
                if (s == null && android.os.Build.VERSION.SDK_INT >= 28) {
                    android.app.Person pp = b.getParcelable("sender_person");
                    if (pp != null) s = pp.getName();
                }
                Msg m = new Msg();
                m.pkg = pkg;
                m.time = b.getLong("time", post);
                m.out = s == null || (self != null && self.toString().contentEquals(s));
                m.text = (!m.out && group && s != null && !s.toString().equalsIgnoreCase(convName)) ? s + ": " + t : t.toString();
                list.add(m);
            }
        } else {
            CharSequence t = ex.getCharSequence(Notification.EXTRA_BIG_TEXT);
            if (t == null) t = ex.getCharSequence(Notification.EXTRA_TEXT);
            if (t == null) return;
            Msg m = new Msg();
            m.pkg = pkg;
            m.time = post;
            m.text = t.toString();
            list.add(m);
        }
        try {
            SQLiteDatabase d = w(c);
            for (Msg m : list) {
                if (m.text.trim().isEmpty()) continue;
                // isti tekst u poslednjih 10 min (osveženo obaveštenje) — preskoči
                try (Cursor cu = d.rawQuery("SELECT 1 FROM m WHERE person=? AND pkg=? AND text=? AND out=? AND ABS(time-?)<600000 LIMIT 1",
                        new String[]{person, pkg, m.text, m.out ? "1" : "0", String.valueOf(m.time)})) {
                    if (cu.moveToFirst()) continue;
                }
                ContentValues v = new ContentValues();
                v.put("person", person);
                v.put("name", convName.trim());
                v.put("pkg", pkg);
                v.put("text", m.text);
                v.put("time", m.time);
                v.put("out", m.out ? 1 : 0);
                d.insertWithOnConflict("m", null, v, SQLiteDatabase.CONFLICT_IGNORE);
            }
            long keep = Math.max(7, Prefs.i(c, "conv_days")) * 86400000L;
            d.delete("m", "time<?", new String[]{String.valueOf(System.currentTimeMillis() - keep)});
        } catch (Exception ignored) {
        }
    }

    static void logOut(Context c, String person, String name, String pkg, String text) {
        try {
            ContentValues v = new ContentValues();
            v.put("person", person);
            v.put("name", name);
            v.put("pkg", pkg);
            v.put("text", text);
            v.put("time", System.currentTimeMillis());
            v.put("out", 1);
            w(c).insertWithOnConflict("m", null, v, SQLiteDatabase.CONFLICT_IGNORE);
        } catch (Exception ignored) {
        }
    }

    static void forget(Context c, String person) {
        try {
            w(c).delete("m", "person=?", new String[]{person});
        } catch (Exception ignored) {
        }
    }

    /** Id poruke za sakrivanje pojedinačne poruke. */
    static String mid(Msg m) {
        return m.pkg + "|" + m.time + "|" + (m.text == null ? 0 : m.text.hashCode());
    }

    private static JSONObject cleared(Context c) {
        try {
            String v = Prefs.s(c, "conv_cleared");
            return new JSONObject(v.isEmpty() ? "{}" : v);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private static HashSet<String> hiddenMsgs(Context c) {
        HashSet<String> out = new HashSet<>();
        JSONArray a = Prefs.arr(c, "conv_hidden");
        for (int i = 0; i < a.length(); i++) out.add(a.optString(i));
        return out;
    }

    /** Briše razgovor: poruke se više ne prikazuju, a novije poruke ga ponovo otvaraju. SMS ostaju u telefonu. */
    static void clear(Context c, String person) {
        forget(c, person);
        JSONObject j = cleared(c);
        try {
            j.put(person, System.currentTimeMillis());
        } catch (Exception ignored) {
        }
        Prefs.data(c, "conv_cleared", j.toString());
    }

    static void clearAll(Context c) {
        forgetAll(c);
        JSONObject j = cleared(c);
        try {
            j.put("*", System.currentTimeMillis());
        } catch (Exception ignored) {
        }
        Prefs.data(c, "conv_cleared", j.toString());
    }

    /** Briše jednu poruku iz prikaza. */
    static void hide(Context c, Msg m) {
        JSONArray a = Prefs.arr(c, "conv_hidden");
        a.put(mid(m));
        if (a.length() > 1000) {
            JSONArray n = new JSONArray();
            for (int i = a.length() - 1000; i < a.length(); i++) n.put(a.opt(i));
            a = n;
        }
        Prefs.data(c, "conv_hidden", a.toString());
    }

    private static boolean gone(JSONObject cl, HashSet<String> hid, String key, Msg m) {
        long t = Math.max(cl.optLong("*", 0), cl.optLong(key, 0));
        return m.time <= t || hid.contains(mid(m));
    }

    static void forgetAll(Context c) {
        try {
            w(c).delete("m", null, null);
        } catch (Exception ignored) {
        }
    }

    // ---------------- kontakti ----------------

    private static final HashMap<String, String> NAME_BY_NUM = new HashMap<>();

    static String nameFor(Context c, String number) {
        if (number == null) return null;
        if (NAME_BY_NUM.containsKey(number)) return NAME_BY_NUM.get(number);
        String name = null;
        if (c.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            try (Cursor cu = c.getContentResolver().query(Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
                    new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null)) {
                if (cu != null && cu.moveToFirst()) name = cu.getString(0);
            } catch (Exception ignored) {
            }
        }
        NAME_BY_NUM.put(number, name);
        return name;
    }

    static String numberFor(Context c, String name) {
        if (name == null || c.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null;
        try (Cursor cu = c.getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[]{ContactsContract.CommonDataKinds.Phone.NUMBER},
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + "=?", new String[]{name}, null)) {
            if (cu != null && cu.moveToFirst()) return cu.getString(0);
        } catch (Exception ignored) {
        }
        return null;
    }

    /** Kontakti čije ime sadrži upit (za novi razgovor). */
    static List<String[]> contacts(Context c, String q) {
        ArrayList<String[]> out = new ArrayList<>();
        if (c.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return out;
        try (Cursor cu = c.getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER},
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?", new String[]{"%" + q + "%"},
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC")) {
            String last = null;
            while (cu != null && cu.moveToNext() && out.size() < 8) {
                String n = cu.getString(0), num = cu.getString(1);
                if (n == null || n.equals(last)) continue;
                last = n;
                out.add(new String[]{n, num});
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    // ---------------- spajanje ----------------

    private static void smsRows(Context c, String onlyKey, List<Object[]> out) {
        if (!canSms(c)) return;
        long since = System.currentTimeMillis() - 120L * 86400000L;
        JSONObject cl = cleared(c);
        HashSet<String> hid = hiddenMsgs(c);
        try (Cursor cu = c.getContentResolver().query(Uri.parse("content://sms"),
                new String[]{"address", "body", "date", "type", "read"}, "date>?", new String[]{String.valueOf(since)}, "date DESC LIMIT 3000")) {
            while (cu != null && cu.moveToNext()) {
                String addr = cu.getString(0);
                if (addr == null) continue;
                int type = cu.getInt(3);
                if (type != 1 && type != 2) continue;
                String nm = nameFor(c, addr);
                String k = nm != null ? key(nm) : normNum(addr);
                if (onlyKey != null && !onlyKey.equals(k)) continue;
                Msg m = new Msg();
                m.pkg = SMS;
                m.text = cu.getString(1) == null ? "" : cu.getString(1);
                m.time = cu.getLong(2);
                m.out = type == 2;
                if (gone(cl, hid, k, m)) continue;
                out.add(new Object[]{k, nm != null ? nm : addr, addr, m, cu.getInt(4) == 0});
            }
        } catch (Exception ignored) {
        }
    }

    private static void appRows(Context c, String onlyKey, List<Object[]> out) {
        boolean skipSmsApps = canSms(c);
        JSONObject cl = cleared(c);
        HashSet<String> hid = hiddenMsgs(c);
        try (Cursor cu = onlyKey == null
                ? w(c).rawQuery("SELECT person,name,pkg,text,time,out FROM m ORDER BY time DESC LIMIT 4000", null)
                : w(c).rawQuery("SELECT person,name,pkg,text,time,out FROM m WHERE person=? ORDER BY time DESC LIMIT 500", new String[]{onlyKey})) {
            while (cu.moveToNext()) {
                String pkg = cu.getString(2);
                if (skipSmsApps && smsApp(c, pkg)) continue;
                Msg m = new Msg();
                m.pkg = pkg;
                m.text = cu.getString(3);
                m.time = cu.getLong(4);
                m.out = cu.getInt(5) == 1;
                if (gone(cl, hid, cu.getString(0), m)) continue;
                out.add(new Object[]{cu.getString(0), cu.getString(1), null, m, false});
            }
        } catch (Exception ignored) {
        }
    }

    private static JSONObject seen(Context c) {
        try {
            return new JSONObject(Prefs.s(c, "conv_seen").isEmpty() ? "{}" : Prefs.s(c, "conv_seen"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    static void markSeen(Context c, String key) {
        JSONObject j = seen(c);
        try {
            j.put(key, System.currentTimeMillis());
        } catch (Exception ignored) {
        }
        Prefs.data(c, "conv_seen", j.toString());
    }

    static List<Conv> list(Context c) {
        ArrayList<Object[]> rows = new ArrayList<>();
        smsRows(c, null, rows);
        appRows(c, null, rows);
        JSONObject seen = seen(c);
        LinkedHashMap<String, Conv> map = new LinkedHashMap<>();
        for (Object[] r : rows) {
            String k = (String) r[0];
            Msg m = (Msg) r[3];
            Conv cv = map.get(k);
            if (cv == null) {
                cv = new Conv();
                cv.key = k;
                cv.name = (String) r[1];
                map.put(k, cv);
            }
            if (r[2] != null && cv.number == null) cv.number = (String) r[2];
            if (m.time > cv.lastTime) {
                cv.lastTime = m.time;
                cv.lastText = m.text;
                cv.lastPkg = m.pkg;
                cv.lastOut = m.out;
            }
            if (!m.out && m.time > seen.optLong(k, 0) && (!SMS.equals(m.pkg) || (Boolean) r[4])) cv.unread++;
        }
        ArrayList<Conv> out = new ArrayList<>(map.values());
        Collections.sort(out, (x, y) -> Long.compare(y.lastTime, x.lastTime));
        return out;
    }

    static List<Msg> thread(Context c, String key) {
        ArrayList<Object[]> rows = new ArrayList<>();
        smsRows(c, key, rows);
        appRows(c, key, rows);
        ArrayList<Msg> out = new ArrayList<>();
        for (Object[] r : rows) out.add((Msg) r[3]);
        Collections.sort(out, (x, y) -> Long.compare(x.time, y.time));
        if (out.size() > 200) return new ArrayList<>(out.subList(out.size() - 200, out.size()));
        return out;
    }

    // ---------------- slanje ----------------

    /** Aktivno obaveštenje ove osobe iz date aplikacije koje ima „Odgovori“. */
    static NotifService.Item replyItem(String key, String pkg) {
        for (NotifService.Item it : NotifService.items)
            if (it.reply != null && it.pkg.equals(pkg) && key(it.title).equals(key)) return it;
        return null;
    }

    static List<NotifService.Item> activeFor(String key) {
        ArrayList<NotifService.Item> o = new ArrayList<>();
        for (NotifService.Item it : NotifService.items) if (it.msg && key(it.title).equals(key)) o.add(it);
        return o;
    }

    static boolean sendSms(Context c, String number, String text) {
        try {
            SmsManager sm;
            int sub = android.telephony.SubscriptionManager.getDefaultSmsSubscriptionId();
            if (sub != android.telephony.SubscriptionManager.INVALID_SUBSCRIPTION_ID)
                sm = SmsManager.getSmsManagerForSubscriptionId(sub);
            else return false; // nema podrazumevanog SIM-a za SMS
            ArrayList<String> parts = sm.divideMessage(text);
            if (parts.size() > 1) sm.sendMultipartTextMessage(number, null, parts, null, null);
            else sm.sendTextMessage(number, null, text, null, null);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static String channelName(Context c, String pkg) {
        if (SMS.equals(pkg)) return "SMS";
        switch (pkg) {
            case "com.viber.voip": return "Viber";
            case "com.whatsapp": return "WhatsApp";
            case "com.whatsapp.w4b": return "WA Business";
            case "com.facebook.orca": return "Messenger";
            case "org.telegram.messenger": return "Telegram";
            case "org.thoughtcrime.securesms": return "Signal";
        }
        try {
            PackageManager pm = c.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) {
            return pkg;
        }
    }

    static boolean installed(Context c, String pkg) {
        try {
            c.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static String digits(String number) {
        String d = normNum(number == null ? "" : number);
        return d.replace("+", "");
    }

}
