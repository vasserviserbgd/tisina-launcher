package rs.tisina.launcher;

import android.app.ActivityOptions;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ShortcutInfo;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Process;
import android.provider.AlarmClock;
import android.util.LruCache;
import android.view.View;
import android.widget.Toast;

import org.json.JSONArray;

import java.text.Collator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Spisak instaliranih aplikacija i pokretanje. */
final class Apps {
    static final class App {
        final String pkg, cls, label;
        final String norm;
        /** Dodatne reči za pretragu (npr. „kalkulator“, „sat“, „clock“). */
        String kw = "";
        /** Ako aplikacija nema klasičnu ikonicu u launcheru — kako je otvoriti. */
        Intent intent;
        /** Prečica koju je dodao pregledač ili druga aplikacija („Dodaj na početni ekran“, veb-aplikacije). */
        ShortcutInfo sc;

        App(String pkg, String cls, String label) {
            this.pkg = pkg;
            this.cls = cls;
            this.label = label;
            this.norm = Apps.norm(label);
        }

        String key() {
            return sc != null ? SC + pkg + "/" + sc.getId() : pkg + "/" + cls;
        }

        boolean isShortcut() {
            return sc != null;
        }
    }

    static final String SC = "sc:";
    private static List<App> cache;
    private static final LruCache<String, Drawable> ICONS = new LruCache<>(250);

    private Apps() {}

    static synchronized List<App> all(Context c) {
        if (cache == null) cache = load(c.getApplicationContext());
        return cache;
    }

    static synchronized void invalidate() {
        cache = null;
        ICONS.evictAll();
    }

    private static final String KW_CALC = "kalkulator digitron racunar racunanje calculator calc";
    private static final String KW_CLOCK = "sat satovi clock alarm alarmi budilnik stoperica stopwatch tajmer timer";

    private static List<App> load(Context c) {
        PackageManager pm = c.getPackageManager();
        LinkedHashMap<String, App> map = new LinkedHashMap<>();

        // 1) zvanični spisak za launchere
        try {
            LauncherApps la = (LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE);
            if (la != null) {
                for (LauncherActivityInfo li : la.getActivityList(null, Process.myUserHandle())) {
                    ComponentName cn = li.getComponentName();
                    CharSequence l = li.getLabel();
                    add(map, cn.getPackageName(), cn.getClassName(), l);
                }
            }
        } catch (Exception ignored) {
        }

        // 2) klasičan upit (neki telefoni gore ne vrate sve)
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        try {
            for (ResolveInfo ri : pm.queryIntentActivities(i, PackageManager.MATCH_ALL)) {
                ActivityInfo ai = ri.activityInfo;
                if (ai == null) continue;
                add(map, ai.packageName, ai.name, ri.loadLabel(pm));
            }
        } catch (Exception ignored) {
        }

        // 3) kalkulator i sat — na nekim telefonima (Xiaomi, Samsung…) nisu u gornjim spiskovima
        special(c, pm, map, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR), KW_CALC,
                "com.miui.calculator", "com.google.android.calculator", "com.sec.android.app.popupcalculator",
                "com.android.calculator2", "com.oneplus.calculator", "com.coloros.calculator", "com.huawei.calculator");
        special(c, pm, map, new Intent(AlarmClock.ACTION_SHOW_ALARMS), KW_CLOCK,
                "com.android.deskclock", "com.google.android.deskclock", "com.sec.android.app.clockpackage",
                "com.oneplus.deskclock", "com.coloros.alarmclock", "com.huawei.deskclock");

        ArrayList<App> out = new ArrayList<>(map.values());
        out.addAll(pinned(c));
        for (App a : out) {
            String pn = a.pkg.toLowerCase(Locale.ROOT);
            if (a.kw.isEmpty() && pn.contains("calculator")) a.kw = KW_CALC;
            else if (a.kw.isEmpty() && (pn.contains("deskclock") || pn.contains("alarmclock") || pn.contains("clockpackage")))
                a.kw = KW_CLOCK;
        }
        final Collator col = Collator.getInstance(Ui.LOCALE);
        col.setStrength(Collator.PRIMARY);
        Collections.sort(out, (a, b) -> col.compare(a.label, b.label));
        return out;
    }

    /** Prečice zakačene za ovaj launcher (veb-aplikacije iz Chrome-a / Brave-a, kontakti…). */
    private static List<App> pinned(Context c) {
        ArrayList<App> out = new ArrayList<>();
        try {
            LauncherApps la = (LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE);
            if (la == null || !la.hasShortcutHostPermission()) return out;
            LauncherApps.ShortcutQuery q = new LauncherApps.ShortcutQuery();
            q.setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED);
            List<ShortcutInfo> list = la.getShortcuts(q, Process.myUserHandle());
            if (list == null) return out;
            for (ShortcutInfo si : list) {
                if (!si.isEnabled()) continue;
                CharSequence l = si.getShortLabel();
                if (l == null || l.length() == 0) l = si.getLongLabel();
                App a = new App(si.getPackage(), SC + si.getId(), l == null ? si.getPackage() : l.toString().trim());
                a.sc = si;
                out.add(a);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /** Uklanja zakačenu prečicu (ostale prečice iste aplikacije ostaju). */
    static boolean unpin(Context c, App app) {
        if (app == null || app.sc == null) return false;
        try {
            LauncherApps la = (LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE);
            LauncherApps.ShortcutQuery q = new LauncherApps.ShortcutQuery();
            q.setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED);
            q.setPackage(app.pkg);
            ArrayList<String> keep = new ArrayList<>();
            List<ShortcutInfo> list = la.getShortcuts(q, Process.myUserHandle());
            if (list != null) for (ShortcutInfo si : list) if (!si.getId().equals(app.sc.getId())) keep.add(si.getId());
            la.pinShortcuts(app.pkg, keep, Process.myUserHandle());
            invalidate();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static void add(Map<String, App> map, String pkg, String cls, CharSequence l) {
        String k = pkg + "/" + cls;
        if (map.containsKey(k)) return;
        String label = l == null ? "" : l.toString().trim();
        map.put(k, new App(pkg, cls, label.isEmpty() ? pkg : label));
    }

    private static boolean hasPkg(Map<String, App> map, String pkg) {
        for (App a : map.values()) if (a.pkg.equals(pkg)) return true;
        return false;
    }

    /** Dodaje kalkulator / sat ako ih nema u spisku i obeležava ih rečima za pretragu. */
    private static void special(Context c, PackageManager pm, Map<String, App> map, Intent intent, String kw, String... pkgs) {
        ArrayList<String> cand = new ArrayList<>();
        try {
            ResolveInfo ri = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
            if (ri != null && ri.activityInfo != null && !"android".equals(ri.activityInfo.packageName))
                cand.add(ri.activityInfo.packageName);
        } catch (Exception ignored) {
        }
        Collections.addAll(cand, pkgs);
        for (String pkg : cand) {
            boolean found = false;
            for (App a : map.values()) {
                if (a.pkg.equals(pkg)) {
                    a.kw = kw;
                    found = true;
                }
            }
            if (found) continue;
            Intent li = pm.getLaunchIntentForPackage(pkg);
            Intent use = li;
            if (use == null && pkg.equals(cand.get(0)) && intent.getSelector() == null) use = new Intent(intent).setPackage(pkg);
            if (use == null) continue;
            try {
                ResolveInfo r = pm.resolveActivity(use, 0);
                if (r == null || r.activityInfo == null) continue;
                String label = String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0))).trim();
                App app = new App(pkg, r.activityInfo.name, label.isEmpty() ? pkg : label);
                app.kw = kw;
                app.intent = use;
                if (!hasPkg(map, pkg)) map.put(app.key(), app);
            } catch (Exception ignored) {
            }
        }
    }

    static List<App> visible(Context c) {
        Set<String> hidden = Prefs.set(c, "hidden");
        ArrayList<App> out = new ArrayList<>();
        for (App a : all(c)) if (!hidden.contains(a.key())) out.add(a);
        return out;
    }

    static App find(Context c, String key) {
        if (key == null || key.isEmpty()) return null;
        for (App a : all(c)) if (a.key().equals(key)) return a;
        if (key.startsWith(SC)) return null;
        // aplikacija je možda promenila glavnu aktivnost — traži po paketu
        int s = key.indexOf('/');
        String pkg = s > 0 ? key.substring(0, s) : key;
        for (App a : all(c)) if (a.pkg.equals(pkg)) return a;
        return null;
    }

    static App firstOfPackage(Context c, String pkg) {
        if (pkg == null) return null;
        for (App a : all(c)) if (a.sc == null && a.pkg.equals(pkg)) return a;
        return null;
    }

    static String label(Context c, String key) {
        App a = find(c, key);
        return a == null ? "" : a.label;
    }

    static Drawable icon(Context c, App a) {
        Drawable d = ICONS.get(a.key());
        if (d == null) {
            PackageManager pm = c.getPackageManager();
            if (a.sc != null) {
                try {
                    LauncherApps la = (LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE);
                    d = la.getShortcutIconDrawable(a.sc, c.getResources().getDisplayMetrics().densityDpi);
                } catch (Exception ignored) {
                }
                if (d == null) {
                    try {
                        d = pm.getApplicationIcon(a.pkg);
                    } catch (Exception e) {
                        d = pm.getDefaultActivityIcon();
                    }
                }
            } else try {
                d = pm.getActivityIcon(new ComponentName(a.pkg, a.cls));
            } catch (Exception e) {
                d = pm.getDefaultActivityIcon();
            }
            ICONS.put(a.key(), d);
        }
        Drawable.ConstantState cs = d.getConstantState();
        return cs != null ? cs.newDrawable(c.getResources()).mutate() : d;
    }

    static Drawable appIcon(Context c, String pkg) {
        String k = "pkg:" + pkg;
        Drawable d = ICONS.get(k);
        if (d == null) {
            try {
                d = c.getPackageManager().getApplicationIcon(pkg);
            } catch (Exception e) {
                d = c.getPackageManager().getDefaultActivityIcon();
            }
            ICONS.put(k, d);
        }
        Drawable.ConstantState cs = d.getConstantState();
        return cs != null ? cs.newDrawable(c.getResources()).mutate() : d;
    }

    static boolean launch(Context c, String key, View from) {
        if (key == null || key.isEmpty()) return false;
        App app = find(c, key);
        if (key.startsWith(SC)) {
            if (app != null && app.sc != null) {
                try {
                    LauncherApps la = (LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE);
                    Bundle o = null;
                    if (from != null && from.getWidth() > 0 && Prefs.b(c, "anim"))
                        o = ActivityOptions.makeClipRevealAnimation(from, 0, 0, from.getWidth(), from.getHeight()).toBundle();
                    la.startShortcut(app.sc, null, o);
                    remember(c, key);
                    return true;
                } catch (Exception ignored) {
                }
            }
            Toast.makeText(c, "Prečica više ne postoji", Toast.LENGTH_SHORT).show();
            return false;
        }
        if (app != null && app.intent != null && start(c, new Intent(app.intent))) {
            remember(c, key);
            return true;
        }
        String pkg, cls;
        if (app != null) {
            pkg = app.pkg;
            cls = app.cls;
        } else {
            int s = key.indexOf('/');
            if (s <= 0) return false;
            pkg = key.substring(0, s);
            cls = key.substring(s + 1);
        }
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(new ComponentName(pkg, cls))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        Bundle opts = null;
        if (from != null && from.getWidth() > 0 && Prefs.b(c, "anim"))
            opts = ActivityOptions.makeClipRevealAnimation(from, 0, 0, from.getWidth(), from.getHeight()).toBundle();
        try {
            c.startActivity(i, opts);
            remember(c, key);
            return true;
        } catch (Exception e) {
            Intent li = c.getPackageManager().getLaunchIntentForPackage(pkg);
            if (li != null && start(c, li)) {
                remember(c, key);
                return true;
            }
        }
        Toast.makeText(c, "Aplikacija nije pronađena", Toast.LENGTH_SHORT).show();
        return false;
    }

    // ---------------- Nedavno korišćene ----------------

    static final int MAX_RECENT = 12;

    /** Pamti otvorenu aplikaciju na vrhu liste nedavnih (samo na telefonu). */
    static void remember(Context c, String key) {
        if (key == null || key.isEmpty()) return;
        JSONArray old = Prefs.arr(c, "recent_apps");
        JSONArray out = new JSONArray();
        out.put(key);
        for (int n = 0; n < old.length() && out.length() < MAX_RECENT; n++) {
            String k = old.optString(n);
            if (!k.isEmpty() && !k.equals(key)) out.put(k);
        }
        Prefs.data(c, "recent_apps", out.toString());
    }

    static void forget(Context c, String key) {
        JSONArray old = Prefs.arr(c, "recent_apps");
        JSONArray out = new JSONArray();
        for (int n = 0; n < old.length(); n++) if (!old.optString(n).equals(key)) out.put(old.optString(n));
        Prefs.data(c, "recent_apps", out.toString());
    }

    static void clearRecent(Context c) {
        Prefs.data(c, "recent_apps", "[]");
    }

    /** Nedavno otvorene aplikacije koje su još instalirane, najnovija prva. */
    static List<App> recent(Context c, int max) {
        ArrayList<App> out = new ArrayList<>();
        JSONArray keys = Prefs.arr(c, "recent_apps");
        HashSet<String> seen = new HashSet<>();
        for (int n = 0; n < keys.length() && out.size() < max; n++) {
            App a = find(c, keys.optString(n));
            if (a != null && seen.add(a.key())) out.add(a);
        }
        return out;
    }

    static boolean start(Context c, Intent i) {
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Mala slova, bez kvačica (č→c, đ→dj…) — za pretragu. */
    static String norm(String s) {
        if (s == null) return "";
        String n = s.toLowerCase(Ui.LOCALE).replace("đ", "dj");
        n = Normalizer.normalize(n, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n;
    }

    /** Pretraga po nazivu: prvo oni koji počinju upitom, pa oni koji ga sadrže. */
    static List<App> search(List<App> src, String q) {
        String nq = norm(q).trim();
        if (nq.isEmpty()) return new ArrayList<>(src);
        ArrayList<App> starts = new ArrayList<>(), words = new ArrayList<>(), contains = new ArrayList<>();
        for (App a : src) {
            if (a.norm.startsWith(nq)) starts.add(a);
            else if (a.norm.contains(" " + nq)) words.add(a);
            else if (a.norm.contains(nq)) contains.add(a);
            else if (nq.length() >= 2 && (a.kw.startsWith(nq) || a.kw.contains(" " + nq))) words.add(a);
        }
        starts.addAll(words);
        starts.addAll(contains);
        return starts;
    }
}
