package rs.tisina.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/** Sva podešavanja i podaci launchera. Sve ostaje na telefonu. */
final class Prefs {
    private static SharedPreferences sp;
    private static final HashMap<String, Object> D = new HashMap<>();

    /** Ključevi koji su podaci (zadaci, beleške…), a ne podešavanja. */
    static final String[] DATA_KEYS = {"tasks", "reminders", "note", "focus_end", "focus_total", "focus_dnd_set", "timer_end", "timer_total",
            "w_json", "w_time", "w_key", "w_err", "w_geo", "w_lat", "w_lon", "w_place", "w_place_now", "w_loc_lat", "w_loc_lon", "recent_apps"};

    static final String DEFAULT_MSG_APPS = "[\"com.viber.voip\",\"com.whatsapp\",\"com.whatsapp.w4b\","
            + "\"com.google.android.apps.messaging\",\"com.samsung.android.messaging\",\"com.android.mms\","
            + "\"com.facebook.orca\",\"org.telegram.messenger\",\"org.thoughtcrime.securesms\",\"com.instagram.android\","
            + "\"com.discord\",\"com.microsoft.teams\",\"com.skype.raider\",\"ch.threema.app\",\"com.facebook.mlite\"]";

    static {
        // Izgled
        D.put("bg", "black");
        D.put("bg_color", 0xFF0E1116);
        D.put("bg_image", "");
        D.put("bg_dim", 35);
        D.put("bg_shade", 30);
        D.put("bg_blur", 0);
        D.put("accent", 0xFF4FD1C5);
        D.put("text_color", 0xFFFFFFFF);
        D.put("theme", "custom");
        D.put("bg_anim", "on");
        D.put("font", "light");
        D.put("layout", "split");
        D.put("align", "left");
        D.put("blur", true);
        D.put("status_bar", true);
        D.put("haptics", true);
        D.put("anim", true);
        D.put("night_dim", false);
        // Sat i datum
        D.put("clock_on", true);
        D.put("clock_style", "line");
        D.put("clock_font", "thin");
        D.put("clock_size", 76);
        D.put("clock_24", true);
        D.put("clock_seconds", false);
        D.put("date_on", true);
        D.put("date_fmt", "EEEE, d. MMMM");
        D.put("date_size", 18);
        D.put("clock_app", "");
        D.put("date_app", "");
        // Prognoza
        D.put("weather_on", true);
        D.put("weather_city", "");
        D.put("weather_unit", "c");
        D.put("weather_minmax", true);
        D.put("weather_app", "");
        // Dodatno ispod sata
        D.put("greet_on", false);
        D.put("weather_tips", true);
        D.put("info_alarm", false);
        D.put("info_battery", false);
        // Prečice
        D.put("shortcuts", "[]");
        D.put("sc_size", 24);
        D.put("sc_gap", 14);
        D.put("sc_upper", false);
        D.put("sc_icons", false);
        D.put("sc_font", "light");
        D.put("sc_dots", false);
        // Pokreti
        D.put("g_up", "drawer");
        D.put("g_down", "notifications");
        D.put("g_down_split", true);
        D.put("swipe_back", true);
        D.put("g_left", "day");
        D.put("g_right", "searchmsg");
        D.put("g_double", "none");
        D.put("g_up_app", "");
        D.put("g_down_app", "");
        D.put("g_left_app", "");
        D.put("g_right_app", "");
        D.put("g_double_app", "");
        // Lista aplikacija i pretraga
        D.put("drawer_icons", true);
        D.put("drawer_kb", false);
        D.put("drawer_size", 18);
        D.put("hidden", "[]");
        D.put("search_kb", false);
        D.put("quick_reply", true);
        D.put("conv_store", true);
        D.put("conv_days", 60);
        D.put("conv_seen", "");
        D.put("conv_cleared", "");
        D.put("conv_hidden", "");
        D.put("home_google", true);
        D.put("search_pos", "bottom");
        D.put("search_weather", true);
        D.put("search_contacts", true);
        D.put("search_fav", true);
        D.put("search_recent", true);
        D.put("search_recent_n", 8);
        D.put("search_recent_labels", false);
        D.put("search_auto", false);
        // Pregled dana
        D.put("day_name", "");
        D.put("day_quote", true);
        D.put("day_order", "");
        D.put("day_tools", true);
        D.put("day_cal", true);
        D.put("day_focus", true);
        D.put("day_timer", true);
        D.put("day_tasks", true);
        D.put("day_rem", true);
        D.put("day_msgs", true);
        D.put("day_notifs", true);
        D.put("day_note", true);
        D.put("msg_apps", DEFAULT_MSG_APPS);
        D.put("focus_min", 25);
        D.put("focus_dnd", false);
    }

    private Prefs() {}

    static SharedPreferences get(Context c) {
        if (sp == null) sp = c.getApplicationContext().getSharedPreferences("tisina", Context.MODE_PRIVATE);
        return sp;
    }

    static String s(Context c, String k) {
        Object d = D.get(k);
        return get(c).getString(k, d instanceof String ? (String) d : "");
    }

    static int i(Context c, String k) {
        Object d = D.get(k);
        try {
            return get(c).getInt(k, d instanceof Integer ? (Integer) d : 0);
        } catch (ClassCastException e) {
            return d instanceof Integer ? (Integer) d : 0;
        }
    }

    static boolean b(Context c, String k) {
        Object d = D.get(k);
        try {
            return get(c).getBoolean(k, d instanceof Boolean && (Boolean) d);
        } catch (ClassCastException e) {
            return d instanceof Boolean && (Boolean) d;
        }
    }

    static long l(Context c, String k) {
        try {
            return get(c).getLong(k, 0L);
        } catch (ClassCastException e) {
            return 0L;
        }
    }

    /** Menja podešavanje — početni ekran se posle toga ponovo iscrta. */
    static void put(Context c, String k, Object v) {
        SharedPreferences.Editor e = get(c).edit();
        write(e, k, v);
        e.putLong("_ver", System.currentTimeMillis());
        e.apply();
    }

    /** Čuva podatak (zadatak, beleška…) bez ponovnog iscrtavanja ekrana. */
    static void data(Context c, String k, Object v) {
        SharedPreferences.Editor e = get(c).edit();
        write(e, k, v);
        e.apply();
    }

    private static void write(SharedPreferences.Editor e, String k, Object v) {
        if (v == null) e.remove(k);
        else if (v instanceof Boolean) e.putBoolean(k, (Boolean) v);
        else if (v instanceof Integer) e.putInt(k, (Integer) v);
        else if (v instanceof Long) e.putLong(k, (Long) v);
        else e.putString(k, v.toString());
    }

    static long ver(Context c) {
        return get(c).getLong("_ver", 0L);
    }

    static JSONArray arr(Context c, String k) {
        try {
            return new JSONArray(s(c, k));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    static Set<String> set(Context c, String k) {
        HashSet<String> out = new HashSet<>();
        JSONArray a = arr(c, k);
        for (int n = 0; n < a.length(); n++) out.add(a.optString(n));
        return out;
    }

    static void putSet(Context c, String k, Set<String> v) {
        JSONArray a = new JSONArray();
        for (String s : v) a.put(s);
        put(c, k, a.toString());
    }

    // ---------------- Prečice ----------------

    static final int MAX_SHORTCUTS = 10;

    static boolean hasShortcut(Context c, String key) {
        JSONArray a = arr(c, "shortcuts");
        for (int n = 0; n < a.length(); n++) {
            JSONObject o = a.optJSONObject(n);
            if (o != null && key.equals(o.optString("k"))) return true;
        }
        return false;
    }

    /** @return false ako je već 10 prečica */
    static boolean addShortcut(Context c, String key, String label) {
        JSONArray a = arr(c, "shortcuts");
        if (a.length() >= MAX_SHORTCUTS) return false;
        if (hasShortcut(c, key)) return true;
        try {
            JSONObject o = new JSONObject();
            o.put("k", key);
            o.put("l", label == null ? "" : label);
            a.put(o);
        } catch (JSONException ignored) {
        }
        put(c, "shortcuts", a.toString());
        return true;
    }

    static void removeShortcut(Context c, String key) {
        JSONArray a = arr(c, "shortcuts"), out = new JSONArray();
        for (int n = 0; n < a.length(); n++) {
            JSONObject o = a.optJSONObject(n);
            if (o != null && !key.equals(o.optString("k"))) out.put(o);
        }
        put(c, "shortcuts", out.toString());
    }

    // ---------------- Rezervna kopija ----------------

    static String export(Context c) throws JSONException {
        JSONObject p = new JSONObject();
        for (Map.Entry<String, ?> e : get(c).getAll().entrySet()) {
            Object v = e.getValue();
            JSONObject x = new JSONObject();
            if (v instanceof Boolean) x.put("b", v);
            else if (v instanceof Integer) x.put("i", v);
            else if (v instanceof Long) x.put("l", v);
            else if (v instanceof String) x.put("s", v);
            else continue;
            p.put(e.getKey(), x);
        }
        JSONObject root = new JSONObject();
        root.put("app", "tisina-launcher");
        root.put("v", 1);
        root.put("prefs", p);
        return root.toString(2);
    }

    static void importJson(Context c, String json) throws JSONException {
        JSONObject root = new JSONObject(json);
        // prima i kopije iz ranije verzije launchera (isti format podešavanja)
        String app = root.optString("app");
        if (!app.endsWith("-launcher") || root.optJSONObject("prefs") == null)
            throw new JSONException("Ovo nije fajl sa podešavanjima launchera");
        JSONObject p = root.getJSONObject("prefs");
        SharedPreferences.Editor e = get(c).edit().clear();
        Iterator<String> it = p.keys();
        while (it.hasNext()) {
            String k = it.next();
            JSONObject x = p.optJSONObject(k);
            if (x == null) continue;
            if (x.has("b")) e.putBoolean(k, x.getBoolean("b"));
            else if (x.has("i")) e.putInt(k, x.getInt("i"));
            else if (x.has("l")) e.putLong(k, x.getLong("l"));
            else if (x.has("s")) e.putString(k, x.getString("s"));
        }
        e.putLong("_ver", System.currentTimeMillis());
        e.commit();
    }

    /** Vraća podrazumevana podešavanja, a zadržava zadatke, beleške i podsetnike. */
    static void resetSettings(Context c) {
        SharedPreferences.Editor e = get(c).edit();
        HashSet<String> keep = new HashSet<>();
        for (String k : DATA_KEYS) keep.add(k);
        keep.add("_init");
        for (String k : get(c).getAll().keySet()) if (!keep.contains(k)) e.remove(k);
        e.putLong("_ver", System.currentTimeMillis());
        e.commit();
    }
}
