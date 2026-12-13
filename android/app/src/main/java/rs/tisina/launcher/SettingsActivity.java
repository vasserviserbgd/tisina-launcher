package rs.tisina.launcher;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Dialog;
import android.app.NotificationManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

public class SettingsActivity extends Activity {
    private static final int REQ_IMAGE = 1, REQ_EXPORT = 2, REQ_IMPORT = 3;
    private static final int BG = 0xFF0B0D10, TXT = 0xFFF1F5F9, SUB = 0x99FFFFFF;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private ScrollView sv;
    private LinearLayout col, card;
    private int accent;
    /** Otvorena stranica (null = glavni meni). */
    private String page, shownPage = "";
    private boolean direct;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.setClipToPadding(false);
        sv.setVerticalScrollBarEnabled(false);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(20), dp(16), dp(40));
        sv.addView(col, new ScrollView.LayoutParams(-1, -2));
        setContentView(sv);
        String sec = getIntent().getStringExtra("section");
        if (sec != null && !sec.isEmpty()) {
            page = sec;
            direct = true;
        }
        render();
    }

    /** Ponovno otvaranje iz launchera uvek kreće od glavnog menija (ili tražene strane). */
    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        String sec = i.getStringExtra("section");
        page = sec == null || sec.isEmpty() ? null : sec;
        direct = page != null;
        shownPage = "";
    }

    @Override
    protected void onResume() {
        super.onResume();
        Apps.invalidate();
        render();
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    @Override
    public void onBackPressed() {
        if (page != null && !direct) open(null);
        else super.onBackPressed();
    }

    private void open(String p) {
        page = p;
        direct = false;
        render();
    }

    // ======================================================================
    // Sadržaj
    // ======================================================================

    private static final String[][] PAGES = {
            {"look", "Izgled", "Pozadina, boje, font i raspored"},
            {"home", "Sat, datum i prognoza", "Šta se vidi iznad prečica"},
            {"shortcuts", "Prečice", ""},
            {"gestures", "Pokreti", "Prevlačenje i dupli dodir"},
            {"day", "Pregled dana", "Sekcije, fokus i poruke"},
            {"convos", "Razgovori", "SMS, Viber, WhatsApp, Messenger na jednom mestu"},
            {"drawer", "Aplikacije i pretraga", "Lista aplikacija, kontakti, skrivene"},
            {"perms", "Dozvole", ""},
            {"other", "Ostalo", "Ažuriranje, rezervna kopija, vraćanje"},
    };

    private void render() {
        final boolean same = String.valueOf(page).equals(shownPage);
        shownPage = String.valueOf(page);
        final int y = same ? sv.getScrollY() : 0;
        col.removeAllViews();
        accent = Ui.accent(this);

        if (page == null) menu();
        else {
            pageHeader();
            switch (page) {
                case "look": lookSection(); break;
                case "home": clockSection(); weatherSection(); infoSection(); break;
                case "shortcuts": shortcutsSection(); break;
                case "gestures": gesturesSection(); break;
                case "day": daySection(); break;
                case "convos": convosSection(); break;
                case "drawer": drawerSection(); break;
                case "perms": permissionsSection(); break;
                default: otherSection(); break;
            }
        }
        sv.post(() -> sv.scrollTo(0, y));
    }

    private String pageTitle(String id) {
        for (String[] p : PAGES) if (p[0].equals(id)) return p[1];
        return "Podešavanja";
    }

    private void pageHeader() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = Ui.text(this, "‹", 34, TXT);
        back.setGravity(Gravity.CENTER);
        back.setPadding(0, 0, 0, dp(4));
        back.setBackground(Ui.ripple(null, dp(24)));
        back.setOnClickListener(v -> onBackPressed());
        r.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView t = Ui.text(this, pageTitle(page), 24, TXT);
        t.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        t.setPadding(dp(4), 0, 0, 0);
        r.addView(t);
        col.addView(r);
    }

    private void menu() {
        TextView title = Ui.text(this, "Tišina Launcher", 30, TXT);
        title.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        title.setPadding(dp(6), dp(8), dp(6), 0);
        col.addView(title);
        TextView sub = Ui.text(this, "Podešavanja", 14, SUB);
        sub.setPadding(dp(6), dp(2), dp(6), dp(10));
        col.addView(sub);

        if (!isDefaultHome()) {
            TextView def = Ui.text(this, "Postavi Tišina Launcher kao početni ekran", 15, 0xFF0B0D10);
            def.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            def.setGravity(Gravity.CENTER);
            def.setPadding(dp(16), dp(16), dp(16), dp(16));
            def.setBackground(Ui.ripple(Ui.round(accent, dp(20)), dp(20)));
            def.setOnClickListener(v -> openHomeSettings());
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
            p.topMargin = dp(6);
            p.bottomMargin = dp(4);
            col.addView(def, p);
        }

        newCard(dp(12));
        for (final String[] p : PAGES) {
            String desc = p[2];
            if ("shortcuts".equals(p[0]))
                desc = Prefs.arr(this, "shortcuts").length() + " od " + Prefs.MAX_SHORTCUTS + " na početnom ekranu";
            else if ("perms".equals(p[0])) {
                int off = missingPerms();
                desc = off == 0 ? "Sve uključeno" : off + " isključeno — sve je opciono";
            } else if ("look".equals(p[0])) {
                String bgName = Prefs.s(this, "bg");
                for (int n = 0; n < BgView.IDS.length; n++) if (BgView.IDS[n].equals(bgName)) bgName = BgView.NAMES[n];
                desc = "Pozadina: " + bgName + " · boje, font, raspored";
            }
            row(p[1], desc, chevron(), v -> open(p[0]));
        }
        footer();
    }

    private int missingPerms() {
        int n = 0;
        if (!NotifService.enabled(this)) n++;
        if (!granted(Manifest.permission.READ_CALENDAR)) n++;
        if (!granted(Manifest.permission.READ_CONTACTS)) n++;
        if (!granted(Manifest.permission.ACCESS_COARSE_LOCATION)) n++;
        if (!LockService.enabled(this)) n++;
        return n;
    }

    // ---------------- Izgled ----------------

    private void lookSection() {
        section("Pozadina");
        backgroundPicker();
        String bgs = Prefs.s(this, "bg");
        if (LiveBg.is(bgs))
            choice("Animacija pozadine", "bg_anim", new String[]{"on", "slow", "off"},
                    new String[]{"Uključena", "Usporena (manje baterije)", "Isključena (miruje)"});
        if ("weather".equals(bgs))
            row("Vreme uživo", "Sunce, oblaci, kiša, sneg, magla, mesec i zvezde prema prognozi i dobu dana; raspored se menja svakog sata. Potrebna je uključena prognoza.", null, null);
        if ("image".equals(bgs) || "system".equals(bgs))
            slider("Zatamnjenje pozadine", "bg_dim", 0, 85, "%");
        slider("Zatamnjenje iza sata", "bg_shade", 0, 90, "%");
        if (Build.VERSION.SDK_INT >= 31) slider("Zamućenje pozadine", "bg_blur", 0, 25, "");
        else row("Zamućenje pozadine", "Radi na Androidu 12 i novijem. Zatamnjenje iza sata radi na svim verzijama.", null, null);
        section("Boje i slova");
        choice("Tema", "theme", Ui.THEME_IDS, Ui.THEME_NAMES);
        String th = Prefs.s(this, "theme");
        if ("custom".equals(th) || "colorful".equals(th)) {
            colors("Boja akcenta", "accent", Ui.ACCENTS);
            colors("Boja teksta", "text_color", Ui.TEXT_COLORS);
        }
        choice("Font", "font", Ui.FONT_IDS, Ui.FONT_NAMES);
        section("Raspored");
        choice("Raspored", "layout", new String[]{"split", "top", "center", "bottom"},
                new String[]{"Sat gore, prečice dole", "Sve gore", "Sve na sredini", "Sve dole"});
        choice("Poravnanje", "align", new String[]{"left", "center", "right"}, new String[]{"Levo", "Sredina", "Desno"});
        section("Ekran");
        sw("Prigušen ekran noću", "Od 22 do 6 h tekst je tamniji i ne bode oči", "night_dim");
        sw("Statusna traka", "Prikaži sat i ikonice sistema na vrhu", "status_bar");
        sw("Zamućenje iza panela", "Kad otvoriš panel ili listu (Android 12+)", "blur");
        sw("Animacije", "Glatki prelazi između ekrana", "anim");
    }

    private void backgroundPicker() {
        LinearLayout block = block();
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        String cur = Prefs.s(this, "bg");
        for (int n = 0; n < BgView.IDS.length; n++) {
            final String id = BgView.IDS[n];
            LinearLayout tileCol = new LinearLayout(this);
            tileCol.setOrientation(LinearLayout.VERTICAL);
            tileCol.setGravity(Gravity.CENTER_HORIZONTAL);
            FrameLayout tile = new FrameLayout(this);
            boolean sel = id.equals(cur);
            tile.setBackground(Ui.outline(0xFF000000, sel ? accent : 0x26FFFFFF, dp(sel ? 2.5f : 1), dp(14)));
            tile.setClipToOutline(true);
            tile.setPadding(dp(sel ? 2.5f : 1), dp(sel ? 2.5f : 1), dp(sel ? 2.5f : 1), dp(sel ? 2.5f : 1));
            if ("system".equals(id)) {
                TextView t = Ui.text(this, "Pozadina\ntelefona", 11, SUB);
                t.setGravity(Gravity.CENTER);
                tile.addView(t, new FrameLayout.LayoutParams(-1, -1));
            } else if ("image".equals(id) && Prefs.s(this, "bg_image").isEmpty()) {
                TextView t = Ui.text(this, "+\nslika", 13, SUB);
                t.setGravity(Gravity.CENTER);
                tile.addView(t, new FrameLayout.LayoutParams(-1, -1));
            } else {
                tile.addView(new BgView(this, id), new FrameLayout.LayoutParams(-1, -1));
            }
            tile.setOnClickListener(v -> {
                if ("image".equals(id)) pickImage();
                else if ("solid".equals(id)) pickSolid();
                else {
                    Prefs.put(this, "bg", id);
                    render();
                }
            });
            tileCol.addView(tile, new LinearLayout.LayoutParams(dp(64), dp(112)));
            TextView name = Ui.text(this, BgView.NAMES[n], 12, sel ? accent : SUB);
            name.setPadding(0, dp(6), 0, 0);
            tileCol.addView(name);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.rightMargin = dp(10);
            row.addView(tileCol, p);
        }
        hs.addView(row);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        block.addView(hs, hp);
        if ("system".equals(cur)) {
            TextView h = Ui.text(this, "Koristi se pozadina koju si izabrao u podešavanjima telefona.", 13, SUB);
            h.setPadding(0, dp(10), 0, 0);
            block.addView(h);
        }
    }

    private void pickImage() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
        try {
            startActivityForResult(i, REQ_IMAGE);
        } catch (Exception e) {
            toast("Nema aplikacije za izbor slike");
        }
    }

    private void pickSolid() {
        final int[] cs = Ui.SOLIDS;
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(dp(20), dp(12), dp(20), dp(4));
        final Dialog[] d = new Dialog[1];
        LinearLayout row = null;
        for (int n = 0; n < cs.length; n++) {
            if (n % 4 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                grid.addView(row);
            }
            final int c = cs[n];
            View dot = new View(this);
            dot.setBackground(Ui.outline(c, 0x40FFFFFF, dp(1), dp(14)));
            dot.setOnClickListener(v -> {
                Prefs.put(this, "bg_color", c);
                Prefs.put(this, "bg", "solid");
                if (d[0] != null) d[0].dismiss();
                render();
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(56), 1f);
            p.setMargins(dp(5), dp(5), dp(5), dp(5));
            row.addView(dot, p);
        }
        d[0] = Pickers.dialog(this).setTitle("Boja pozadine").setView(grid).setNegativeButton("Otkaži", null).show();
    }

    // ---------------- Sat i datum ----------------

    private void clockSection() {
        section("Sat");
        sw("Prikaži sat", null, "clock_on");
        if (Prefs.b(this, "clock_on")) {
            String cs = Prefs.s(this, "clock_style");
            boolean an = cs.startsWith("analog"), wd = "words".equals(cs);
            choice("Stil sata", "clock_style",
                    new String[]{"line", "stack", "dot", "bold", "dim", "accent", "words", "analog", "analog_min"},
                    new String[]{"U jednom redu — 12:30", "Sati iznad minuta", "Sa tačkom — 12·30", "Podebljani sati",
                            "Prigušeni minuti", "Minuti u boji akcenta", "Rečima — „pola tri“", "Analogni sa krugom",
                            "Analogni — samo kazaljke"});
            if (!an) choice("Font sata", "clock_font", Ui.FONT_IDS, Ui.FONT_NAMES);
            slider("Veličina sata", "clock_size", 36, 150, "");
            if (!an && !wd) sw("24-časovni format", null, "clock_24");
            if (!"stack".equals(cs) && !wd) sw(an ? "Sekundara" : "Prikaži sekunde", null, "clock_seconds");
            appRow("Dodir na sat otvara", "clock_app", "Budilnik / sat");
        }
        section("Datum");
        sw("Prikaži datum", null, "date_on");
        if (Prefs.b(this, "date_on")) {
            String[] fm = {"EEEE, d. MMMM", "EEE, d. MMM", "d. MMMM yyyy.", "EEEE d.M.", "dd.MM.yyyy.", "EEEE"};
            String[] names = new String[fm.length];
            java.text.SimpleDateFormat f;
            for (int n = 0; n < fm.length; n++) {
                f = new java.text.SimpleDateFormat(fm[n], Ui.LOCALE);
                names[n] = Ui.cap(f.format(new java.util.Date()));
            }
            choice("Format datuma", "date_fmt", fm, names);
            slider("Veličina datuma", "date_size", 12, 30, "");
            appRow("Dodir na datum otvara", "date_app", "Google kalendar");
        }
    }

    // ---------------- Prognoza ----------------

    private void weatherSection() {
        section("Prognoza");
        sw("Prikaži prognozu", "Podaci sa Open-Meteo — bez naloga i bez praćenja", "weather_on");
        if (!Prefs.b(this, "weather_on")) return;
        String city = Prefs.s(this, "weather_city");
        row("Grad", city.isEmpty() ? "Nije upisan — koristi se približna lokacija" : city, chevron(), v ->
                Pickers.input(this, "Grad za prognozu", city, "npr. Beograd (prazno = lokacija)", s -> {
                    Prefs.put(this, "weather_city", s);
                    Prefs.data(this, "w_time", 0L);
                    render();
                }));
        if (city.isEmpty() && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            row("Dozvoli približnu lokaciju", "Ili upiši grad iznad", chevron(),
                    v -> requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, 21));
        choice("Jedinice", "weather_unit", new String[]{"c", "f"}, new String[]{"Celzijus (°C)", "Farenhajt (°F)"});
        sw("Najviša i najniža temperatura", null, "weather_minmax");
        sw("Saveti prema prognozi", "„Ponesi kišobran“, „moguća poledica“… ispod pozdrava, menjaju se svakog sata", "weather_tips");
        appRow("Dodir na prognozu otvara", "weather_app", "Prognoza za narednih 6 dana");
        String line = Weather.line(this);
        row("Osveži sada", line.isEmpty() ? null : line, chevron(), v -> {
            Prefs.data(this, "w_time", 0L);
            Weather.refresh(this, true, () -> ui.post(this::render));
            toast("Osvežavam…");
        });
    }

    private void infoSection() {
        section("Pozdrav");
        sw("Poruka iznad sata", "„Dobro jutro“, „Dobro veče“, „Laku noć, vreme je za spavanje“… menja se tokom dana", "greet_on");
        if (Prefs.b(this, "greet_on")) {
            String gn = Prefs.s(this, "day_name");
            row("Ime u pozdravu", gn.isEmpty() ? "Bez imena" : gn, chevron(), v ->
                    Pickers.input(this, "Kako da te pozdravim?", gn, "npr. Željko (prazno = bez imena)", t -> {
                        Prefs.put(this, "day_name", t);
                        render();
                    }));
        }
        section("Mali red ispod");
        sw("Sledeći alarm", "npr. „Alarm sutra 07:00“ — dodir otvara sat", "info_alarm");
        sw("Baterija", "Procenat i da li se puni", "info_battery");
    }

    // ---------------- Prečice ----------------

    private void shortcutsSection() {
        final JSONArray a = Prefs.arr(this, "shortcuts");
        section("Na početnom ekranu (" + a.length() + "/" + Prefs.MAX_SHORTCUTS + ")");
        for (int n = 0; n < a.length(); n++) {
            final int idx = n;
            final JSONObject o = a.optJSONObject(n);
            if (o == null) continue;
            String appLabel = Apps.label(this, o.optString("k"));
            String label = o.optString("l");
            LinearLayout ctr = new LinearLayout(this);
            ctr.setOrientation(LinearLayout.HORIZONTAL);
            ctr.addView(small("↑", v -> move(a, idx, -1)));
            ctr.addView(small("↓", v -> move(a, idx, 1)));
            ctr.addView(small("✕", v -> {
                a.remove(idx);
                Prefs.put(this, "shortcuts", a.toString());
                render();
            }));
            row(label.isEmpty() ? (appLabel.isEmpty() ? "(aplikacija nije instalirana)" : appLabel) : label,
                    label.isEmpty() ? "Dodirni da promeniš naziv" : appLabel, ctr, v ->
                            Pickers.input(this, "Naziv prečice", label.isEmpty() ? appLabel : label, appLabel, s -> {
                                try {
                                    o.put("l", s.equals(appLabel) ? "" : s);
                                } catch (JSONException ignored) {
                                }
                                Prefs.put(this, "shortcuts", a.toString());
                                render();
                            }));
        }
        if (a.length() < Prefs.MAX_SHORTCUTS) {
            TextView plus = Ui.text(this, "+", 22, accent);
            row("Dodaj prečicu", "Izaberi aplikaciju", plus, v -> Pickers.pickApp(this, "Dodaj prečicu", app -> {
                Prefs.addShortcut(this, app.key(), "");
                render();
            }));
        }
        section("Izgled prečica");
        slider("Veličina teksta", "sc_size", 14, 44, "");
        slider("Razmak između prečica", "sc_gap", 0, 40, "");
        choice("Font prečica", "sc_font", Ui.FONT_IDS, Ui.FONT_NAMES);
        sw("Velika slova", null, "sc_upper");
        sw("Ikonice pored naziva", null, "sc_icons");
        sw("Tačkica za obaveštenje", "Mala tačka kad aplikacija ima novo obaveštenje (treba pristup obaveštenjima)", "sc_dots");
        if (Prefs.b(this, "sc_dots") && !NotifService.enabled(this))
            row("Dozvoli pristup obaveštenjima", "Bez toga tačkice se ne prikazuju", chevron(), v -> NotifService.openSettings(this));
    }

    private void move(JSONArray a, int idx, int dir) {
        int j = idx + dir;
        if (j < 0 || j >= a.length()) return;
        try {
            Object x = a.get(idx);
            a.put(idx, a.get(j));
            a.put(j, x);
        } catch (JSONException ignored) {
        }
        Prefs.put(this, "shortcuts", a.toString());
        render();
    }

    // ---------------- Pokreti ----------------

    private void gesturesSection() {
        section(null);
        gesture("Prevuci nagore", "g_up", false);
        sw("Nazad prevlačenjem levo ili desno", "U razgovorima i listi aplikacija — kao pokret „nazad“ na telefonu", "swipe_back");
        sw("Nadole: levo obaveštenja, desno brza podešavanja", "Zavisi od toga na kojoj polovini ekrana počneš prevlačenje", "g_down_split");
        if (!Prefs.b(this, "g_down_split")) gesture("Prevuci nadole", "g_down", false);
        gesture("Levi ekran (prevuci udesno)", "g_left", true);
        gesture("Desni ekran (prevuci ulevo)", "g_right", true);
        gesture("Dupli dodir", "g_double", false);
        row("Dugi dodir na ekran", "Otvara meni sa podešavanjima", null, null);
    }

    private void gesture(String title, final String key, boolean side) {
        final String[] ids = side ? Actions.SIDE_IDS : Actions.VERT_IDS;
        final String[] names = Actions.names(ids);
        String cur = Prefs.s(this, key);
        String subTxt = Actions.name(cur);
        if ("app".equals(cur)) {
            String l = Apps.label(this, Prefs.s(this, key + "_app"));
            subTxt = "Otvara: " + (l.isEmpty() ? "?" : l);
        }
        row(title, subTxt, chevron(), v -> {
            int sel = indexOf(ids, Prefs.s(this, key));
            Pickers.dialog(this).setTitle(title).setSingleChoiceItems(names, sel, (d, w) -> {
                d.dismiss();
                if ("app".equals(ids[w])) {
                    Pickers.pickApp(this, "Koja aplikacija?", app -> {
                        Prefs.put(this, key + "_app", app.key());
                        Prefs.put(this, key, "app");
                        render();
                    });
                } else {
                    Prefs.put(this, key, ids[w]);
                    if ("lock".equals(ids[w]) && !LockService.enabled(this)) lockInfo();
                    render();
                }
            }).show();
        });
    }

    /** Preuređivanje sekcija levog panela strelicama gore/dole. */
    private void reorderDay() {
        final java.util.ArrayList<String> ord = new java.util.ArrayList<>(DayPanel.order(this));
        final java.util.HashSet<String> onSet = new java.util.HashSet<>();
        for (String id : ord) if (Prefs.b(this, "day_" + id)) onSet.add(id);
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), dp(8));
        final Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            box.removeAllViews();
            for (int n = 0; n < ord.size(); n++) {
                final int i = n;
                final String id = ord.get(n);
                LinearLayout r = new LinearLayout(this);
                r.setOrientation(LinearLayout.HORIZONTAL);
                r.setGravity(Gravity.CENTER_VERTICAL);
                r.setPadding(dp(4), dp(2), 0, dp(2));
                final boolean on = onSet.contains(id);
                TextView chk = Ui.text(this, on ? "✓" : "", 18, accent);
                chk.setGravity(Gravity.CENTER);
                chk.setBackground(Ui.outline(0, on ? accent : 0x40FFFFFF, dp(1.5f), dp(6)));
                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(dp(24), dp(24));
                cp.rightMargin = dp(12);
                r.addView(chk, cp);
                TextView t = Ui.text(this, DayPanel.name(id), 16, on ? TXT : SUB);
                r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
                chk.setOnClickListener(v -> {
                    if (on) onSet.remove(id);
                    else onSet.add(id);
                    draw[0].run();
                });
                t.setOnClickListener(v -> chk.performClick());
                TextView up = Ui.text(this, "▲", 18, i > 0 ? accent : 0x33FFFFFF);
                TextView dn = Ui.text(this, "▼", 18, i < ord.size() - 1 ? accent : 0x33FFFFFF);
                for (TextView b : new TextView[]{up, dn}) {
                    b.setGravity(Gravity.CENTER);
                    b.setBackground(Ui.ripple(null, dp(22)));
                    r.addView(b, new LinearLayout.LayoutParams(dp(44), dp(44)));
                }
                up.setOnClickListener(v -> {
                    if (i == 0) return;
                    java.util.Collections.swap(ord, i, i - 1);
                    draw[0].run();
                });
                dn.setOnClickListener(v -> {
                    if (i >= ord.size() - 1) return;
                    java.util.Collections.swap(ord, i, i + 1);
                    draw[0].run();
                });
                box.addView(r);
            }
        };
        draw[0].run();
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(box);
        Pickers.dialog(this).setTitle("Sekcije pregleda dana").setView(sv)
                .setPositiveButton("Sačuvaj", (d, w) -> {
                    for (String id : DayPanel.IDS) Prefs.data(this, "day_" + id, onSet.contains(id));
                    Prefs.put(this, "day_order", android.text.TextUtils.join(",", ord));
                    render();
                })
                .setNeutralButton("Početni", (d, w) -> {
                    Prefs.put(this, "day_order", "");
                    render();
                })
                .setNegativeButton("Otkaži", null).show();
    }

    private void lockInfo() {
        Pickers.dialog(this).setTitle("Zaključavanje ekrana")
                .setMessage("Da bi launcher mogao da zaključa ekran, uključi „Tišina Launcher“ u Pristupačnosti.\n\n"
                        + "Ta usluga se koristi samo za zaključavanje — ne čita šta je na ekranu.\n\n"
                        + "Ako je opcija siva: Informacije o aplikaciji → ⋮ → Dozvoli ograničena podešavanja.")
                .setPositiveButton("Otvori", (d, w) -> Apps.start(this, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .setNegativeButton("Kasnije", null).show();
    }

    // ---------------- Pregled dana ----------------

    private void convosSection() {
        section(null);
        row("Kako se otvara", "Pregled dana → „Razgovori ›“ kod poruka, ili izaberi „Razgovori“ za neki pokret (Pokreti)", null, null);
        sw("Čuvaj poruke iz obaveštenja", "Viber, WhatsApp, Messenger… — samo na telefonu, za panel Razgovori", "conv_store");
        slider("Koliko dana čuvati", "conv_days", 7, 180, "");
        row("Obriši sačuvane poruke", null, null, v -> {
            Convos.forgetAll(this);
            Toast.makeText(this, "Obrisano", Toast.LENGTH_SHORT).show();
        });
    }

    private void daySection() {
        section(null);
        String name = Prefs.s(this, "day_name");
        row("Ime za pozdrav", name.isEmpty() ? "„Dobro jutro“ bez imena" : "„Dobro jutro, " + name + "“", chevron(), v ->
                Pickers.input(this, "Kako da te pozdravim?", name, "npr. Željko", s -> {
                    Prefs.put(this, "day_name", s);
                    render();
                }));
        int on = 0;
        StringBuilder names = new StringBuilder();
        for (String id : DayPanel.order(this))
            if (Prefs.b(this, "day_" + id)) {
                on++;
                if (names.length() > 0) names.append(", ");
                names.append(DayPanel.name(id));
            }
        row("Sekcije (" + on + "/" + DayPanel.IDS.length + ")", on == 0 ? "Sve isključeno" : names.toString(), chevron(), v -> reorderDay());
        if (Prefs.b(this, "day_focus")) {
            section("Fokus");
            choice("Podrazumevani fokus", "focus_min_s", new String[]{"15", "25", "45", "60", "90"},
                    new String[]{"15 minuta", "25 minuta", "45 minuta", "60 minuta", "90 minuta"});
            sw("„Ne uznemiravaj“ tokom fokusa", "Utišava obaveštenja dok fokus traje", "focus_dnd");
            if (Prefs.b(this, "focus_dnd")) {
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                if (nm != null && !nm.isNotificationPolicyAccessGranted())
                    row("Dozvoli „Ne uznemiravaj“", "Potrebno da bi fokus mogao da utiša telefon", chevron(),
                            v -> Apps.start(this, new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)));
            }
        }
        if (!Prefs.b(this, "day_msgs")) return;
        section("Poruke");
        Set<String> ma = Prefs.set(this, "msg_apps");
        int installed = 0;
        for (Apps.App app : Apps.all(this)) if (ma.contains(app.pkg)) installed++;
        row("Aplikacije za poruke", installed + " izabrano — njihova obaveštenja idu u „Poruke“", chevron(), v -> pickMsgApps());
        sw("Brzi odgovor", "Dugme „Odgovori“ na porukama — pišeš bez otvaranja aplikacije", "quick_reply");
    }

    private void pickMsgApps() {
        final List<Apps.App> all = Apps.all(this);
        // jedna stavka po paketu
        final java.util.ArrayList<Apps.App> uniq = new java.util.ArrayList<>();
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (Apps.App a : all) if (seen.add(a.pkg)) uniq.add(a);
        final Set<String> cur = Prefs.set(this, "msg_apps");
        String[] names = new String[uniq.size()];
        boolean[] checked = new boolean[uniq.size()];
        for (int n = 0; n < uniq.size(); n++) {
            names[n] = uniq.get(n).label;
            checked[n] = cur.contains(uniq.get(n).pkg);
        }
        Pickers.dialog(this).setTitle("Aplikacije za poruke")
                .setMultiChoiceItems(names, checked, (d, w, on) -> {
                    if (on) cur.add(uniq.get(w).pkg);
                    else cur.remove(uniq.get(w).pkg);
                })
                .setPositiveButton("Sačuvaj", (d, w) -> {
                    Prefs.putSet(this, "msg_apps", cur);
                    render();
                })
                .setNeutralButton("Podrazumevano", (d, w) -> {
                    Prefs.put(this, "msg_apps", Prefs.DEFAULT_MSG_APPS);
                    render();
                })
                .setNegativeButton("Otkaži", null).show();
    }

    // ---------------- Lista aplikacija ----------------

    private void drawerSection() {
        section("Lista aplikacija");
        sw("Ikonice u listi", null, "drawer_icons");
        slider("Veličina teksta u listi", "drawer_size", 13, 26, "");
        sw("Odmah otvori tastaturu", "Kad otvoriš listu aplikacija", "drawer_kb");
        Set<String> hidden = Prefs.set(this, "hidden");
        row("Skrivene aplikacije", hidden.isEmpty() ? "Nema — dugi dodir u listi → Sakrij" : hidden.size() + " skriveno (vide se samo u pretrazi)",
                chevron(), v -> pickHidden());
        section("Pretraga");
        sw("Google pretraga na početnom ekranu", "Diskretno polje na dnu — dugi dodir za glasovnu pretragu", "home_google");
        choice("Polje za pretragu", "search_pos", new String[]{"bottom", "top"}, new String[]{"Dole (bliže palcu)", "Gore"});
        sw("Vreme po satima u pretrazi", "Prikazuje se dok ne počneš da kucaš", "search_weather");
        sw("Tastatura u panelu pretrage", "Kad prevučeš do pretrage", "search_kb");
        sw("Pretraga kontakata", null, "search_contacts");
        sw("Omiljeni kontakti u panelu pretrage", "Kontakti sa zvezdicom — dodir poziva, dugi dodir šalje SMS", "search_fav");
        sw("Nedavno korišćene aplikacije", "Prikazuju se u pretrazi pre kucanja i idu prve u rezultatima", "search_recent");
        slider("Broj nedavnih aplikacija", "search_recent_n", 4, 12, "");
        sw("Nazivi ispod nedavnih", null, "search_recent_labels");
        sw("Odmah otvori jedini rezultat", "Kad samo jedna aplikacija odgovara upitu", "search_auto");
        row("Obriši nedavno korišćene", null, null, v -> {
            Apps.clearRecent(this);
            Toast.makeText(this, "Obrisano", Toast.LENGTH_SHORT).show();
        });
    }

    private void pickHidden() {
        final List<Apps.App> all = Apps.all(this);
        final Set<String> cur = Prefs.set(this, "hidden");
        String[] names = new String[all.size()];
        boolean[] checked = new boolean[all.size()];
        for (int n = 0; n < all.size(); n++) {
            names[n] = all.get(n).label;
            checked[n] = cur.contains(all.get(n).key());
        }
        Pickers.dialog(this).setTitle("Sakrij iz liste")
                .setMultiChoiceItems(names, checked, (d, w, on) -> {
                    if (on) cur.add(all.get(w).key());
                    else cur.remove(all.get(w).key());
                })
                .setPositiveButton("Sačuvaj", (d, w) -> {
                    Prefs.putSet(this, "hidden", cur);
                    render();
                })
                .setNegativeButton("Otkaži", null).show();
    }

    // ---------------- Dozvole ----------------

    private void permissionsSection() {
        section(null);
        TextView note = Ui.text(this, "Sve je opciono. Svaka dozvola služi samo za funkciju navedenu ispod.", 13, SUB);
        note.setPadding(dp(18), dp(14), dp(18), dp(4));
        card.addView(note);
        perm("Pristup obaveštenjima", "Poruke i obaveštenja u panelima", NotifService.enabled(this),
                v -> NotifService.openSettings(this));
        perm("Kalendar", "Današnje obaveze u pregledu dana", granted(Manifest.permission.READ_CALENDAR),
                v -> requestPermissions(new String[]{Manifest.permission.READ_CALENDAR}, 22));
        perm("Kontakti", "Pretraga kontakata", granted(Manifest.permission.READ_CONTACTS),
                v -> requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, 23));
        perm("Približna lokacija", "Prognoza kad grad nije upisan", granted(Manifest.permission.ACCESS_COARSE_LOCATION),
                v -> requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, 24));
        perm("Zaključavanje ekrana", "Pristupačnost — samo za dupli dodir", LockService.enabled(this), v -> lockInfo());
        row("Informacije o aplikaciji", "Ako je neka opcija siva: ⋮ → Dozvoli ograničena podešavanja", chevron(),
                v -> Apps.start(this, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))));
    }

    private boolean granted(String p) {
        return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }

    private void perm(String title, String desc, boolean on, View.OnClickListener click) {
        TextView st = Ui.text(this, on ? "Uključeno" : "Uključi", 13, on ? accent : 0xFF0B0D10);
        st.setPadding(dp(12), dp(6), dp(12), dp(6));
        st.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        st.setBackground(on ? Ui.outline(0, Ui.alpha(accent, 0.5f), dp(1), dp(50)) : Ui.round(accent, dp(50)));
        row(title, desc, st, click);
    }

    // ---------------- Ostalo ----------------

    private void otherSection() {
        section(null);
        String curVer = "";
        try {
            curVer = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
        }
        final String cv = curVer;
        row("Ažuriranje", "Verzija " + curVer + " — proveri i preuzmi samo najnoviju", chevron(), v -> Updater.check(this, cv));
        sw("Vibracija na dodir", null, "haptics");
        row("Početni ekran telefona", isDefaultHome() ? "Tišina Launcher je podrazumevani" : "Trenutno nije podrazumevani",
                chevron(), v -> openHomeSettings());
        section("Rezervna kopija");
        row("Izvezi podešavanja", "Sačuvaj sve u fajl (rezervna kopija)", chevron(), v -> {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/json").putExtra(Intent.EXTRA_TITLE, "tisina-launcher.json");
            try {
                startActivityForResult(i, REQ_EXPORT);
            } catch (Exception e) {
                toast("Nije moguće");
            }
        });
        row("Uvezi podešavanja", "Vrati iz ranije sačuvanog fajla", chevron(), v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            try {
                startActivityForResult(i, REQ_IMPORT);
            } catch (Exception e) {
                toast("Nije moguće");
            }
        });
        section(null);
        row("Vrati podrazumevano", "Zadaci, beleške i podsetnici ostaju", chevron(), v ->
                Pickers.dialog(this).setMessage("Vratiti sva podešavanja na početne vrednosti?")
                        .setPositiveButton("Vrati", (d, w) -> {
                            Prefs.resetSettings(this);
                            render();
                        })
                        .setNegativeButton("Otkaži", null).show());
    }

    private void footer() {
        LinearLayout c = Rows.card(this);
        c.setBackground(Ui.round(Ui.CARD_SOLID, dp(20)));
        c.setPadding(dp(18), dp(16), dp(18), dp(16));
        TextView h = Ui.text(this, "Privatnost", 15, TXT);
        h.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        c.addView(h);
        TextView t = Ui.text(this, "Tišina Launcher nema reklame ni praćenje i ne šalje tvoje podatke nikome. "
                + "Zadaci, beleške, podsetnici i podešavanja ostaju samo na telefonu. Poruke i obaveštenja se samo prikazuju — ne čuvaju se.\n\n"
                + "Internet se koristi samo za vremensku prognozu sa servisa Open-Meteo (šalje se samo upisani grad "
                + "ili približna lokacija, zaokružena na ~1 km) i za proveru ažuriranja na GitHub-u — samo kad sam dodirneš „Ažuriranje“.", 13, SUB);
        t.setLineSpacing(0, 1.2f);
        t.setPadding(0, dp(6), 0, 0);
        c.addView(t);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(26);
        col.addView(c, p);

        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.VERTICAL);
        foot.setGravity(Gravity.CENTER_HORIZONTAL);
        foot.setPadding(0, dp(22), 0, 0);
        TextView coffee = Rows.chip(this, "☕ Doniraj autoru", v -> donate());
        coffee.setTextColor(TXT);
        foot.addView(coffee);
        String ver = "";
        try {
            ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
        }
        TextView v = Ui.text(this, "Tišina Launcher " + ver + "  ·  zeljkoracunariborca", 12, 0x66FFFFFF);
        v.setPadding(0, dp(18), 0, 0);
        foot.addView(v);
        col.addView(foot);
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    private void donate() {
        final Dialog d = new Dialog(this, android.R.style.Theme_Translucent_NoTitleBar);
        WebView wv = new WebView(this);
        wv.setBackgroundColor(Color.TRANSPARENT);
        wv.getSettings().setJavaScriptEnabled(true);
        wv.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public void copy(String t) {
                ui.post(() -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Račun", t));
                });
            }

            @JavascriptInterface
            public void close() {
                ui.post(d::dismiss);
            }
        }, "Tisina");
        wv.loadUrl("file:///android_asset/donate.html");
        d.setContentView(wv, new ViewGroup.LayoutParams(-1, -1));
        d.show();
    }

    // ======================================================================
    // Rezultati (slika, izvoz, uvoz)
    // ======================================================================

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri u = data.getData();
        try {
            if (req == REQ_IMAGE) {
                try {
                    getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Exception ignored) {
                }
                Prefs.put(this, "bg_image", u.toString());
                Prefs.put(this, "bg", "image");
            } else if (req == REQ_EXPORT) {
                try (OutputStream out = getContentResolver().openOutputStream(u, "wt")) {
                    if (out == null) throw new IllegalStateException();
                    out.write(Prefs.export(this).getBytes(StandardCharsets.UTF_8));
                }
                toast("Podešavanja su sačuvana");
            } else if (req == REQ_IMPORT) {
                String s;
                try (InputStream in = getContentResolver().openInputStream(u)) {
                    if (in == null) throw new IllegalStateException();
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                    s = bo.toString("UTF-8");
                }
                Prefs.importJson(this, s);
                Reminders.rescheduleAll(this);
                toast("Podešavanja su vraćena");
            }
        } catch (Exception e) {
            toast(req == REQ_IMPORT ? "Fajl nije ispravan" + (e instanceof org.json.JSONException && e.getMessage() != null ? " — " + e.getMessage() : "") : "Greška: " + e.getMessage());
        }
        render();
    }

    // ======================================================================
    // Pomoćne
    // ======================================================================

    private boolean isDefaultHome() {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo ri = getPackageManager().resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
        return ri != null && ri.activityInfo != null && getPackageName().equals(ri.activityInfo.packageName);
    }

    private void openHomeSettings() {
        if (!Apps.start(this, new Intent(Settings.ACTION_HOME_SETTINGS)))
            Apps.start(this, new Intent(Settings.ACTION_SETTINGS));
    }

    /** Nova grupa (kartica) sa naslovom; null = kartica bez naslova. */
    private void section(String title) {
        if (title == null) {
            newCard(dp(18));
            return;
        }
        TextView h = Ui.text(this, title.toUpperCase(Ui.LOCALE), 12, accent);
        h.setLetterSpacing(0.12f);
        h.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        h.setPadding(dp(8), dp(22), dp(8), dp(10));
        col.addView(h);
        newCard(0);
    }

    private void newCard(int topMargin) {
        card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.round(Ui.CARD_SOLID, dp(20)));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = topMargin;
        col.addView(card, p);
    }

    private void addToCard(View v) {
        if (card.getChildCount() > 0) {
            View d = new View(this);
            d.setBackgroundColor(0x12FFFFFF);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, 1);
            p.leftMargin = dp(18);
            p.rightMargin = dp(18);
            card.addView(d, p);
        }
        card.addView(v, new LinearLayout.LayoutParams(-1, -2));
    }

    private LinearLayout block() {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setPadding(dp(18), dp(14), dp(18), dp(14));
        addToCard(b);
        return b;
    }

    private LinearLayout row(String title, String sub, View right, View.OnClickListener click) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(18), dp(13), dp(14), dp(13));
        r.setMinimumHeight(dp(56));
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.addView(Ui.text(this, title, 16, TXT));
        if (sub != null && !sub.isEmpty()) {
            TextView s = Ui.text(this, sub, 13, SUB);
            s.setPadding(0, dp(2), 0, 0);
            t.addView(s);
        }
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        if (right != null) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.leftMargin = dp(12);
            r.addView(right, p);
        }
        if (click != null) {
            r.setBackground(Ui.ripple(null, dp(20)));
            r.setOnClickListener(click);
        }
        addToCard(r);
        return r;
    }

    private TextView chevron() {
        TextView t = Ui.text(this, "›", 22, 0x66FFFFFF);
        t.setPadding(dp(4), 0, dp(4), dp(2));
        return t;
    }

    private TextView small(String s, View.OnClickListener l) {
        TextView t = Ui.text(this, s, 16, 0xCCFFFFFF);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.ripple(Ui.round(0x14FFFFFF, dp(50)), dp(50)));
        t.setOnClickListener(l);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(36), dp(36));
        p.leftMargin = dp(6);
        t.setLayoutParams(p);
        return t;
    }

    private void sw(String title, String sub, final String key) {
        final Switch s = new Switch(this);
        s.setChecked(Prefs.b(this, key));
        ColorStateList thumb = new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{accent, 0xFFB0B7C0});
        ColorStateList track = new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{Ui.alpha(accent, 0.45f), 0x40FFFFFF});
        s.setThumbTintList(thumb);
        s.setTrackTintList(track);
        s.setClickable(false);
        s.setFocusable(false);
        row(title, sub, s, v -> {
            boolean on = !s.isChecked();
            s.setChecked(on);
            Prefs.put(this, key, on);
            ui.postDelayed(this::render, 180);
        });
    }

    private void choice(String title, final String key, final String[] ids, final String[] names) {
        final boolean intKey = key.equals("focus_min_s");
        String cur = intKey ? String.valueOf(Prefs.i(this, "focus_min")) : Prefs.s(this, key);
        int sel = indexOf(ids, cur);
        row(title, sel >= 0 ? names[sel] : cur, chevron(), v ->
                Pickers.dialog(this).setTitle(title).setSingleChoiceItems(names, sel, (d, w) -> {
                    d.dismiss();
                    if (intKey) Prefs.put(this, "focus_min", Integer.parseInt(ids[w]));
                    else Prefs.put(this, key, ids[w]);
                    render();
                }).show());
    }

    private void slider(String title, final String key, final int min, final int max, final String unit) {
        LinearLayout b = block();
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.addView(Ui.text(this, title, 16, TXT), new LinearLayout.LayoutParams(0, -2, 1f));
        final TextView val = Ui.text(this, Prefs.i(this, key) + unit, 14, accent);
        top.addView(val);
        b.addView(top);
        SeekBar sb = new SeekBar(this);
        sb.setMax(max - min);
        sb.setProgress(Math.max(0, Math.min(max - min, Prefs.i(this, key) - min)));
        sb.setProgressTintList(ColorStateList.valueOf(accent));
        sb.setThumbTintList(ColorStateList.valueOf(accent));
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(0x40FFFFFF));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                val.setText((p + min) + unit);
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                Prefs.put(SettingsActivity.this, key, s.getProgress() + min);
            }
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(6);
        b.addView(sb, p);
    }

    private void colors(String title, final String key, int[] colors) {
        LinearLayout b = block();
        b.addView(Ui.text(this, title, 16, TXT));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(12), 0, dp(2));
        int cur = Prefs.i(this, key);
        for (final int c : colors) {
            View dot = new View(this);
            boolean sel = c == cur;
            dot.setBackground(Ui.oval(c, sel ? 0xFFFFFFFF : 0x30FFFFFF, dp(sel ? 3 : 1)));
            dot.setOnClickListener(v -> {
                Prefs.put(this, key, c);
                render();
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(38), dp(38));
            p.rightMargin = dp(12);
            row.addView(dot, p);
        }
        hs.addView(row);
        b.addView(hs);
    }

    private void appRow(String title, final String key, String defName) {
        String k = Prefs.s(this, key);
        String l = k.isEmpty() ? defName : Apps.label(this, k);
        row(title, l.isEmpty() ? defName : l, chevron(), v ->
                Pickers.dialog(this).setTitle(title).setItems(new String[]{"Podrazumevano (" + defName + ")", "Izaberi aplikaciju…"}, (d, w) -> {
                    if (w == 0) {
                        Prefs.put(this, key, "");
                        render();
                    } else Pickers.pickApp(this, title, app -> {
                        Prefs.put(this, key, app.key());
                        render();
                    });
                }).show());
    }

    private static int indexOf(String[] a, String v) {
        for (int n = 0; n < a.length; n++) if (a[n].equals(v)) return n;
        return -1;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
