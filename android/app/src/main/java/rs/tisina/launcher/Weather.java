package rs.tisina.launcher;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Vremenska prognoza sa Open-Meteo (bez naloga i ključa).
 * Šalje se samo upisani grad ili približna lokacija zaokružena na 0,01° (~1 km). Ništa drugo.
 */
final class Weather {
    interface Done {
        void done();
    }

    private static volatile boolean busy;
    private static Done pending;

    private Weather() {}

    private static String key(Context c) {
        return Prefs.s(c, "weather_city").trim().toLowerCase(Locale.ROOT) + "|" + Prefs.s(c, "weather_unit") + "|h2";
    }

    static void refresh(Context ctx, boolean force, Done done) {
        final Context c = ctx.getApplicationContext();
        if (!Prefs.b(c, "weather_on") || busy) return;
        if (!force && System.currentTimeMillis() - Prefs.l(c, "w_time") < 60 * 60000L && Prefs.s(c, "w_key").equals(key(c)))
            return;
        busy = true;
        new Thread(() -> {
            try {
                fetch(c, done);
            } catch (Exception e) {
                Prefs.data(c, "w_err", "Prognoza trenutno nije dostupna");
            } finally {
                busy = false;
            }
            if (done != null) done.done();
        }).start();
    }

    private static void fetch(Context c, Done done) throws Exception {
        String city = Prefs.s(c, "weather_city").trim();
        double lat, lon;
        String place;
        if (!city.isEmpty()) {
            if (city.equalsIgnoreCase(Prefs.s(c, "w_geo")) && !Prefs.s(c, "w_lat").isEmpty()) {
                lat = Double.parseDouble(Prefs.s(c, "w_lat"));
                lon = Double.parseDouble(Prefs.s(c, "w_lon"));
                place = Prefs.s(c, "w_place");
            } else {
                JSONObject g = get("https://geocoding-api.open-meteo.com/v1/search?count=1&language=sr&format=json&name="
                        + URLEncoder.encode(city, "UTF-8"));
                JSONArray r = g.optJSONArray("results");
                if (r == null || r.length() == 0) {
                    Prefs.data(c, "w_err", "Grad „" + city + "“ nije pronađen");
                    Prefs.data(c, "w_json", "");
                    return;
                }
                JSONObject o = r.getJSONObject(0);
                lat = o.getDouble("latitude");
                lon = o.getDouble("longitude");
                place = o.optString("name", city);
                Prefs.data(c, "w_geo", city);
                Prefs.data(c, "w_lat", String.valueOf(lat));
                Prefs.data(c, "w_lon", String.valueOf(lon));
                Prefs.data(c, "w_place", place);
            }
        } else {
            double[] ll = location(c, done);
            if (ll == null) {
                Prefs.data(c, "w_err", "Upiši grad u podešavanjima ili dozvoli lokaciju");
                return;
            }
            lat = ll[0];
            lon = ll[1];
            place = "";
        }
        lat = Math.round(lat * 100) / 100.0;
        lon = Math.round(lon * 100) / 100.0;
        String u = String.format(Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f&current=temperature_2m,weather_code,is_day"
                        + "&hourly=temperature_2m,weather_code,is_day,precipitation_probability"
                        + "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset&timezone=auto&forecast_days=6%s",
                lat, lon, "f".equals(Prefs.s(c, "weather_unit")) ? "&temperature_unit=fahrenheit" : "");
        JSONObject w = get(u);
        Prefs.data(c, "w_json", w.toString());
        Prefs.data(c, "w_place_now", place);
        Prefs.data(c, "w_time", System.currentTimeMillis());
        Prefs.data(c, "w_key", key(c));
        Prefs.data(c, "w_err", "");
    }

    private static double[] location(Context c, Done done) {
        if (c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return cached(c);
        LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return cached(c);
        Location best = null;
        try {
            for (String p : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
        } catch (SecurityException ignored) {
        }
        if (best != null) {
            Prefs.data(c, "w_loc_lat", String.valueOf(best.getLatitude()));
            Prefs.data(c, "w_loc_lon", String.valueOf(best.getLongitude()));
            return new double[]{best.getLatitude(), best.getLongitude()};
        }
        // nema poslednje lokacije — zatraži jednu, pa osveži ponovo
        pending = done;
        try {
            final LocationManager flm = lm;
            new android.os.Handler(Looper.getMainLooper()).post(() -> {
                try {
                    if (!flm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) return;
                    flm.requestSingleUpdate(LocationManager.NETWORK_PROVIDER, new LocationListener() {
                        @Override
                        public void onLocationChanged(Location l) {
                            Prefs.data(c, "w_loc_lat", String.valueOf(l.getLatitude()));
                            Prefs.data(c, "w_loc_lon", String.valueOf(l.getLongitude()));
                            refresh(c, true, pending);
                        }

                        @Override
                        public void onStatusChanged(String p, int s, Bundle b) {
                        }

                        @Override
                        public void onProviderEnabled(String p) {
                        }

                        @Override
                        public void onProviderDisabled(String p) {
                        }
                    }, Looper.getMainLooper());
                } catch (Exception ignored) {
                }
            });
        } catch (Exception ignored) {
        }
        return cached(c);
    }

    private static double[] cached(Context c) {
        String a = Prefs.s(c, "w_loc_lat"), b = Prefs.s(c, "w_loc_lon");
        if (a.isEmpty() || b.isEmpty()) return null;
        try {
            return new double[]{Double.parseDouble(a), Double.parseDouble(b)};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static JSONObject get(String url) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(8000);
        h.setReadTimeout(8000);
        h.setUseCaches(false);
        try (InputStream in = h.getInputStream()) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return new JSONObject(bo.toString("UTF-8"));
        } finally {
            h.disconnect();
        }
    }

    // ---------------- Prikaz ----------------

    private static JSONObject json(Context c) {
        String s = Prefs.s(c, "w_json");
        if (s.isEmpty()) return null;
        try {
            return new JSONObject(s);
        } catch (Exception e) {
            return null;
        }
    }

    static String line(Context c) {
        JSONObject w = json(c);
        if (w == null) return Prefs.s(c, "w_err");
        JSONObject cur = w.optJSONObject("current");
        if (cur == null) return "";
        int code = cur.optInt("weather_code");
        boolean day = cur.optInt("is_day", 1) == 1;
        StringBuilder sb = new StringBuilder();
        sb.append(icon(code, day)).append("  ").append(Math.round(cur.optDouble("temperature_2m"))).append('°');
        sb.append("  ").append(desc(code));
        if (Prefs.b(c, "weather_minmax")) {
            JSONObject d = w.optJSONObject("daily");
            if (d != null) {
                JSONArray mx = d.optJSONArray("temperature_2m_max"), mn = d.optJSONArray("temperature_2m_min");
                if (mx != null && mn != null && mx.length() > 0 && mn.length() > 0)
                    sb.append("   ↑").append(Math.round(mx.optDouble(0))).append("°  ↓").append(Math.round(mn.optDouble(0))).append('°');
            }
        }
        String place = Prefs.s(c, "w_place_now");
        if (!place.isEmpty()) sb.append("   ·  ").append(place);
        return sb.toString();
    }

    static String place(Context c) {
        return Prefs.s(c, "w_place_now");
    }

    static List<String> days(Context c) {
        ArrayList<String> out = new ArrayList<>();
        JSONObject w = json(c);
        if (w == null) return out;
        JSONObject d = w.optJSONObject("daily");
        if (d == null) return out;
        JSONArray t = d.optJSONArray("time"), code = d.optJSONArray("weather_code"),
                mx = d.optJSONArray("temperature_2m_max"), mn = d.optJSONArray("temperature_2m_min");
        if (t == null || code == null || mx == null || mn == null) return out;
        SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        SimpleDateFormat name = new SimpleDateFormat("EEEE", Ui.LOCALE);
        for (int n = 0; n < t.length(); n++) {
            String label;
            if (n == 0) label = "Danas";
            else if (n == 1) label = "Sutra";
            else {
                try {
                    Date dt = in.parse(t.optString(n));
                    label = Ui.cap(name.format(dt));
                } catch (Exception e) {
                    label = t.optString(n);
                }
            }
            int cd = code.optInt(n);
            out.add(label + "   " + icon(cd, true) + "  " + desc(cd) + "   " + Math.round(mx.optDouble(n)) + "° / " + Math.round(mn.optDouble(n)) + "°");
        }
        return out;
    }

    /** Za živu pozadinu: trenutno vreme i dan. */
    static final class Scene {
        int code = 0;
        boolean known;
        /** minuti od ponoći: sada, izlazak, zalazak (mesno vreme prognoze) */
        int now, rise = 7 * 60, set = 17 * 60;
    }

    static Scene scene(Context c) {
        Scene sc = new Scene();
        java.util.Calendar cal = java.util.Calendar.getInstance();
        sc.now = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE);
        JSONObject w = json(c);
        if (w == null) return sc;
        JSONObject cur = w.optJSONObject("current");
        if (cur != null) {
            sc.code = cur.optInt("weather_code");
            sc.known = true;
        }
        JSONObject d = w.optJSONObject("daily");
        if (d != null) {
            sc.rise = minutes(d.optJSONArray("sunrise"), sc.rise);
            sc.set = minutes(d.optJSONArray("sunset"), sc.set);
        }
        return sc;
    }

    private static int minutes(JSONArray a, int def) {
        if (a == null || a.length() == 0) return def;
        String s = a.optString(0);
        try {
            return Integer.parseInt(s.substring(11, 13)) * 60 + Integer.parseInt(s.substring(14, 16));
        } catch (Exception e) {
            return def;
        }
    }

    /** Kratki saveti prema prognozi („ponesi kišobran“…), smenjuju se svakog sata. */
    static String tip(Context c) {
        List<String> t = tips(c);
        if (t.isEmpty()) return "";
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        return t.get(h % t.size());
    }

    static List<String> tips(Context c) {
        ArrayList<String> out = new ArrayList<>();
        if (!Prefs.b(c, "weather_on")) return out;
        JSONObject w = json(c);
        if (w == null) return out;
        int hr = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        List<Hour> next = hours(c, 14);
        // šta nas čeka u narednih ~12 sati
        int rainAt = -1, snowAt = -1, stormAt = -1, maxRain = 0;
        JSONObject hj = w.optJSONObject("hourly");
        JSONArray codes = hj == null ? null : hj.optJSONArray("weather_code");
        JSONArray times = hj == null ? null : hj.optJSONArray("time");
        if (codes != null && times != null && !next.isEmpty()) {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:00", Locale.US);
            f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
            String now = f.format(new Date(System.currentTimeMillis() + w.optLong("utc_offset_seconds") * 1000L));
            int k = 0;
            for (int n = 0; n < times.length() && k < 14; n++) {
                String ts = times.optString(n);
                if (ts.compareTo(now) < 0) continue;
                int cd = codes.optInt(n);
                int hh = ts.length() >= 13 ? Integer.parseInt(ts.substring(11, 13)) : 0;
                int pr = next.size() > k ? next.get(k).rain : 0;
                if (cd >= 95 && stormAt < 0) stormAt = hh;
                else if (((cd >= 71 && cd <= 77) || cd == 85 || cd == 86) && snowAt < 0) snowAt = hh;
                else if (((cd >= 51 && cd <= 67) || (cd >= 80 && cd <= 82)) && rainAt < 0 && pr >= 35) rainAt = hh;
                maxRain = Math.max(maxRain, pr);
                k++;
            }
        }
        JSONObject cur = w.optJSONObject("current");
        int code = cur == null ? 0 : cur.optInt("weather_code");
        long temp = cur == null ? 0 : Math.round(cur.optDouble("temperature_2m"));
        JSONObject d = w.optJSONObject("daily");
        long mx = Long.MIN_VALUE, mn = Long.MIN_VALUE;
        if (d != null) {
            JSONArray a = d.optJSONArray("temperature_2m_max"), b = d.optJSONArray("temperature_2m_min");
            if (a != null && a.length() > 0) mx = Math.round(a.optDouble(0));
            if (b != null && b.length() > 0) mn = Math.round(b.optDouble(0));
        }
        boolean now0 = true;
        if (stormAt >= 0) out.add(stormAt == hr ? "Grmljavina je u blizini — bolje ostani unutra." : "Moguća grmljavina oko " + stormAt + "h.");
        if (snowAt >= 0) {
            out.add(snowAt == hr ? "Pada sneg — vozi i hodaj pažljivo." : "Očekuje se sneg oko " + snowAt + "h — pripremi zimsku opremu.");
            out.add("Sneg i niske temperature — moguća poledica.");
        }
        if (rainAt >= 0) {
            out.add(rainAt == hr ? "Pada kiša — ne zaboravi kišobran." : "Kiša se očekuje oko " + rainAt + "h — ponesi kišobran.");
        } else if (maxRain >= 25 && snowAt < 0) out.add("Moguća je kiša (" + maxRain + "%) — kišobran neće škoditi.");
        if (mn != Long.MIN_VALUE && mn <= 0 && hr < 11) out.add("Jutros je mraz (" + mn + "°) — pazi na poledicu.");
        else if (temp <= 1 && (rainAt >= 0 || code >= 51)) out.add("Temperatura oko nule i padavine — moguća poledica.");
        if (code == 45 || code == 48) out.add("Magla — vozi sporije i upali svetla.");
        if (mx != Long.MIN_VALUE) {
            if (mx >= 30) out.add("Biće vruće, do " + mx + "° — pij dosta vode.");
            else if (mx <= 3) out.add("Hladan dan, najviše " + mx + "° — obuci se toplo.");
        }
        if (rainAt < 0 && snowAt < 0 && stormAt < 0 && maxRain < 25) {
            if (code <= 1 && hr >= 7 && hr < 18) out.add("Vedro je i suvo — lep dan za šetnju.");
            else if (code <= 1 && (hr >= 18 || hr < 5)) out.add("Vedra noć — pogledaj u zvezde.");
            else if (code <= 3) out.add("Bez padavina danas — kišobran može da ostane kod kuće.");
        }
        if (hr >= 18 && d != null) {
            JSONArray tc = d.optJSONArray("weather_code"), a = d.optJSONArray("temperature_2m_max"), b = d.optJSONArray("temperature_2m_min");
            if (tc != null && a != null && b != null && tc.length() > 1)
                out.add("Sutra: " + desc(tc.optInt(1)).toLowerCase(Ui.LOCALE) + ", " + Math.round(b.optDouble(1)) + "° do " + Math.round(a.optDouble(1)) + "°.");
        }
        if (out.isEmpty() && cur != null) out.add("Napolju je " + temp + "°, " + desc(code).toLowerCase(Ui.LOCALE) + ".");
        return out;
    }

    /** Jedan sat prognoze. */
    static final class Hour {
        final String time, icon;
        final long temp;
        final int rain;

        Hour(String time, String icon, long temp, int rain) {
            this.time = time;
            this.icon = icon;
            this.temp = temp;
            this.rain = rain;
        }
    }

    /** Prognoza po satima od tekućeg sata (prvi je „Sad“). */
    static List<Hour> hours(Context c, int max) {
        ArrayList<Hour> out = new ArrayList<>();
        JSONObject w = json(c);
        if (w == null) return out;
        JSONObject h = w.optJSONObject("hourly");
        if (h == null) return out;
        JSONArray t = h.optJSONArray("time"), tmp = h.optJSONArray("temperature_2m"),
                code = h.optJSONArray("weather_code"), day = h.optJSONArray("is_day"),
                rain = h.optJSONArray("precipitation_probability");
        if (t == null || tmp == null || code == null) return out;
        // tekući sat u vremenskoj zoni mesta prognoze
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:00", Locale.US);
        f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
        String now = f.format(new Date(System.currentTimeMillis() + w.optLong("utc_offset_seconds") * 1000L));
        for (int n = 0; n < t.length() && out.size() < max; n++) {
            String ts = t.optString(n);
            if (ts.compareTo(now) < 0) continue;
            String label = out.isEmpty() ? "Sad" : ts.length() >= 13 ? ts.substring(11, 13) + "h" : ts;
            boolean d = day == null || day.optInt(n, 1) == 1;
            int r = rain == null ? 0 : rain.optInt(n, 0);
            out.add(new Hour(label, icon(code.optInt(n), d), Math.round(tmp.optDouble(n)), r));
        }
        return out;
    }

    /** Jednostavni simboli (tekst, ne emoji) — da ostane minimalistički. */
    static String icon(int code, boolean day) {
        String vs = "︎";
        if (code == 0) return day ? "☀" + vs : "☾";
        if (code <= 2) return day ? "☀" + vs : "☾";
        if (code == 3) return "☁" + vs;
        if (code == 45 || code == 48) return "≋";
        if (code >= 51 && code <= 67) return "☂" + vs;
        if (code >= 71 && code <= 77) return "❄" + vs;
        if (code >= 80 && code <= 82) return "☂" + vs;
        if (code == 85 || code == 86) return "❄" + vs;
        if (code >= 95) return "ϟ";
        return "☁" + vs;
    }

    static String desc(int code) {
        if (code == 0) return "Vedro";
        if (code == 1) return "Pretežno vedro";
        if (code == 2) return "Delimično oblačno";
        if (code == 3) return "Oblačno";
        if (code == 45 || code == 48) return "Magla";
        if (code >= 51 && code <= 57) return "Rosulja";
        if (code >= 61 && code <= 67) return "Kiša";
        if (code >= 71 && code <= 77) return "Sneg";
        if (code >= 80 && code <= 82) return "Pljuskovi";
        if (code == 85 || code == 86) return "Snežni pljuskovi";
        if (code >= 95) return "Grmljavina";
        return "";
    }
}
