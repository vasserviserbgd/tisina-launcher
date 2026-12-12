package rs.tisina.launcher;

import android.Manifest;
import android.app.SearchManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.Settings;
import android.provider.ContactsContract;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/** Desni panel: pretraga (aplikacije, kontakti, računanje, web) i poruke. */
final class SearchPanel implements MainActivity.Side {
    private final MainActivity a;
    private final boolean withMessages;
    private final LinearLayout root, results;
    private final EditText input;
    private final ScrollView sv;
    /** Vreme po satima (iznad rezultata). */
    private final LinearLayout wxBox, wxRow;
    private final TextView wxNow;
    private final int tc, ac;
    /** Polje za pretragu na dnu ekrana (bliže palcu). */
    private final boolean bottom;
    private Runnable first;
    /** Da se jedini rezultat ne otvara ponovo dok se upit ne promeni. */
    private String autoDone = "";

    SearchPanel(MainActivity act, boolean messages) {
        a = act;
        withMessages = messages;
        tc = Ui.textColor(a);
        ac = Ui.accent(a);
        bottom = !"top".equals(Prefs.s(a, "search_pos"));
        root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);

        input = new EditText(a);
        input.setHint(messages ? "Pretraži aplikacije, kontakte, web…" : "Pretraži…");
        input.setSingleLine();
        input.setTextSize(18);
        input.setTextColor(tc);
        input.setHintTextColor(Ui.alpha(tc, 0.45f));
        input.setTypeface(Ui.font(a));
        input.setBackground(Ui.round(0x1AFFFFFF, a.dp(50)));
        input.setPadding(a.dp(22), a.dp(15), a.dp(22), a.dp(15));
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {
            }

            @Override
            public void onTextChanged(CharSequence s, int st, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                render();
            }
        });
        input.setOnEditorActionListener((v, id, e) -> {
            if (first != null) first.run();
            else web(input.getText().toString());
            return true;
        });
        sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        results = new LinearLayout(a);
        results.setOrientation(LinearLayout.VERTICAL);
        wxBox = new LinearLayout(a);
        wxBox.setOrientation(LinearLayout.VERTICAL);
        wxBox.setPadding(a.dp(4), a.dp(6), a.dp(4), a.dp(6));
        wxBox.setBackground(Ui.ripple(null, a.dp(16)));
        wxBox.setOnClickListener(v -> {
            Ui.haptic(v);
            a.openWeather(v);
        });
        wxNow = Ui.text(a, "", 15, Ui.alpha(tc, 0.85f));
        wxNow.setSingleLine();
        wxNow.setEllipsize(TextUtils.TruncateAt.END);
        wxNow.setPadding(a.dp(6), 0, a.dp(6), a.dp(10));
        wxBox.addView(wxNow);
        wxRow = new LinearLayout(a);
        wxRow.setOrientation(LinearLayout.HORIZONTAL);
        wxBox.addView(wxRow, new LinearLayout.LayoutParams(-1, -2));
        wxBox.setVisibility(View.GONE);

        if (bottom) {
            root.addView(wxBox, new LinearLayout.LayoutParams(-1, -2));
            // sadržaj se slaže odozdo, odmah iznad polja za pretragu
            sv.setFillViewport(true);
            results.setGravity(Gravity.BOTTOM);
            sv.addView(results, new ScrollView.LayoutParams(-1, -1));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1f);
            lp.bottomMargin = a.dp(8);
            root.addView(sv, lp);
            root.addView(input, new LinearLayout.LayoutParams(-1, -2));
        } else {
            root.addView(input, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(-1, -2);
            wp.topMargin = a.dp(10);
            root.addView(wxBox, wp);
            sv.addView(results, new ScrollView.LayoutParams(-1, -2));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1f);
            lp.topMargin = a.dp(6);
            root.addView(sv, lp);
        }
        render();
    }

    @Override
    public View view() {
        return root;
    }

    @Override
    public void insets(int top, int bot) {
        if (bottom) {
            // donji uvlak uključuje i tastaturu, pa se polje podiže iznad nje
            root.setPadding(a.dp(18), top + a.dp(18), a.dp(18), bot + a.dp(16));
            sv.setPadding(0, 0, 0, 0);
        } else {
            root.setPadding(a.dp(18), top + a.dp(18), a.dp(18), 0);
            sv.setPadding(0, 0, 0, bot + a.dp(24));
        }
    }

    @Override
    public void refresh() {
        render();
    }

    @Override
    public void onNotifs() {
        if (input.getText().toString().trim().isEmpty()) render();
    }

    @Override
    public void onShown() {
        render();
        if (Prefs.b(a, "search_weather")) a.refreshWeather(false);
        if (Prefs.b(a, "search_kb")) Ui.showKb(input);
    }

    @Override
    public void onHidden() {
        if (input.hasFocus()) Ui.hideKb(a);
        if (input.getText().length() > 0) input.setText("");
    }

    @Override
    public void tick() {
    }

    /** Iscrta vreme po satima; skriveno dok se kuca. */
    void showWeather() {
        boolean on = Prefs.b(a, "search_weather") && Prefs.b(a, "weather_on")
                && input.getText().toString().trim().isEmpty();
        // samo onoliko sati koliko stane u širinu ekrana, bez skrolovanja
        int w = a.getResources().getDisplayMetrics().widthPixels - a.dp(44);
        int fit = Math.max(4, Math.min(8, w / a.dp(52)));
        List<Weather.Hour> hs = on ? Weather.hours(a, fit) : new ArrayList<>();
        if (hs.isEmpty()) {
            wxBox.setVisibility(View.GONE);
            return;
        }
        wxBox.setVisibility(View.VISIBLE);
        wxNow.setText(Weather.line(a));
        wxRow.removeAllViews();
        for (Weather.Hour h : hs) {
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.setPadding(0, 0, 0, 0);
            TextView tm = Ui.text(a, h.time, 12, Ui.alpha(tc, h.time.equals("Sad") ? 0.95f : 0.55f));
            tm.setGravity(Gravity.CENTER);
            col.addView(tm, new LinearLayout.LayoutParams(-1, -2));
            TextView ic = Ui.text(a, h.icon, 20, tc);
            ic.setGravity(Gravity.CENTER);
            ic.setPadding(0, a.dp(4), 0, a.dp(2));
            col.addView(ic, new LinearLayout.LayoutParams(-1, -2));
            TextView tp = Ui.text(a, h.temp + "°", 16, tc);
            tp.setGravity(Gravity.CENTER);
            col.addView(tp, new LinearLayout.LayoutParams(-1, -2));
            TextView rn = Ui.text(a, h.rain >= 20 ? h.rain + "%" : " ", 11, ac);
            rn.setGravity(Gravity.CENTER);
            col.addView(rn, new LinearLayout.LayoutParams(-1, -2));
            wxRow.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        }
    }

    private void render() {
        results.removeAllViews();
        first = null;
        final String q = input.getText().toString().trim();
        showWeather();
        if (q.isEmpty()) {
            autoDone = "";
            boolean any = false;
            if (Prefs.b(a, "search_recent")) {
                any = renderRecent();
            }
            if (Prefs.b(a, "search_fav")) {
                renderFavorites();
                any = true;
            }
            if (!any) results.addView(Rows.empty(a, "Počni da kucaš — aplikacije, kontakti, računanje (npr. 12*7) ili web."));
            return;
        }

        // računanje
        Double calc = Calc.eval(q);
        if (calc != null) {
            final String res = Calc.format(calc);
            TextView t = Ui.text(a, "= " + res, 30, tc);
            t.setTypeface(Ui.font("light"));
            t.setPadding(a.dp(8), a.dp(16), a.dp(8), a.dp(4));
            t.setOnClickListener(v -> {
                input.setText(res);
                input.setSelection(res.length());
            });
            results.addView(t);
        }

        // aplikacije
        List<Apps.App> apps = boostRecent(Apps.search(Apps.all(a), q), q);
        if (!apps.isEmpty()) {
            results.addView(Rows.header(a, "Aplikacije", null, null));
            for (int n = 0; n < Math.min(8, apps.size()); n++) {
                final Apps.App app = apps.get(n);
                View row = row(app.label, null, true, app, v -> {
                    Ui.haptic(v);
                    Apps.launch(a, app.key(), v);
                });
                row.setOnLongClickListener(v -> {
                    Ui.longHaptic(v);
                    appMenu(app, v, false);
                    return true;
                });
                if (first == null) first = () -> Apps.launch(a, app.key(), null);
                results.addView(row);
            }
        }

        // samo jedna aplikacija odgovara upitu — otvori je odmah (ako je uključeno)
        if (apps.size() == 1 && calc == null && q.length() >= 2 && Prefs.b(a, "search_auto") && !q.equals(autoDone)) {
            autoDone = q;
            final Apps.App only = apps.get(0);
            input.postDelayed(() -> {
                if (input.getText().toString().trim().equals(q)) {
                    Ui.hideKb(a);
                    Apps.launch(a, only.key(), null);
                }
            }, 250);
        }

        // kontakti
        if (Prefs.b(a, "search_contacts") && q.length() >= 2) {
            if (a.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) contacts(q);
            else {
                results.addView(Rows.header(a, "Kontakti", null, null));
                results.addView(Rows.hint(a, "Dozvoli pristup kontaktima da ih pretražuješ ovde",
                        v -> a.requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, 12)));
            }
        }

        // broj telefona
        if (q.matches("[+0-9 ()/-]{3,}") && calc == null) {
            results.addView(Rows.header(a, "Broj", null, null));
            results.addView(row("Pozovi " + q, null, false, null, v -> Apps.start(a, new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(q))))));
            results.addView(row("Pošalji SMS na " + q, null, false, null, v -> Apps.start(a, new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(q))))));
        }

        // web
        results.addView(Rows.header(a, "Internet", null, null));
        results.addView(row("Pretraži web: „" + q + "“", null, false, null, v -> web(q)));
        results.addView(row("Traži u Play prodavnici", null, false, null,
                v -> Apps.start(a, new Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + Uri.encode(q))))));
    }

    /** Nedavno korišćene aplikacije: dodir = otvori, dugi dodir = meni. */
    private boolean renderRecent() {
        int max = Math.max(4, Prefs.i(a, "search_recent_n"));
        List<Apps.App> rec = Apps.recent(a, max);
        if (rec.isEmpty()) return false;
        results.addView(Rows.header(a, "Nedavno korišćene", "Obriši", v -> {
            Apps.clearRecent(a);
            render();
        }));
        GridLayout grid = new GridLayout(a);
        grid.setColumnCount(4);
        int w = a.getResources().getDisplayMetrics().widthPixels - a.dp(36);
        boolean labels = Prefs.b(a, "search_recent_labels");
        for (final Apps.App app : rec) {
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.setPadding(a.dp(4), a.dp(10), a.dp(4), a.dp(10));
            col.setBackground(Ui.ripple(null, a.dp(16)));
            ImageView ic = new ImageView(a);
            ic.setImageDrawable(Apps.icon(a, app));
            col.addView(ic, new LinearLayout.LayoutParams(a.dp(44), a.dp(44)));
            if (labels) {
                TextView nm = Ui.text(a, app.label, 12, Ui.alpha(tc, 0.8f));
                nm.setSingleLine();
                nm.setEllipsize(TextUtils.TruncateAt.END);
                nm.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
                np.topMargin = a.dp(6);
                col.addView(nm, np);
            }
            col.setContentDescription(app.label);
            col.setOnClickListener(v -> {
                Ui.haptic(v);
                Apps.launch(a, app.key(), v);
            });
            col.setOnLongClickListener(v -> {
                Ui.longHaptic(v);
                appMenu(app, v, true);
                return true;
            });
            GridLayout.LayoutParams gp = new GridLayout.LayoutParams();
            gp.width = w / 4;
            grid.addView(col, gp);
        }
        results.addView(grid, Rows.gap(a, 4));
        return true;
    }

    /** Nedavno korišćene koje počinju upitom idu na vrh rezultata. */
    private List<Apps.App> boostRecent(List<Apps.App> apps, String q) {
        if (apps.size() < 2) return apps;
        String nq = Apps.norm(q).trim();
        List<Apps.App> rec = Apps.recent(a, Apps.MAX_RECENT);
        ArrayList<Apps.App> top = new ArrayList<>();
        for (Apps.App r : rec)
            for (Apps.App x : apps)
                if (x.key().equals(r.key()) && x.norm.startsWith(nq)) top.add(x);
        if (top.isEmpty()) return apps;
        ArrayList<Apps.App> out = new ArrayList<>(top);
        for (Apps.App x : apps) if (!top.contains(x)) out.add(x);
        return out;
    }

    private void appMenu(final Apps.App app, View anchor, boolean inRecent) {
        PopupMenu pm = new PopupMenu(a, anchor, Gravity.END);
        final boolean has = Prefs.hasShortcut(a, app.key());
        pm.getMenu().add(0, 1, 0, has ? "Ukloni sa početnog ekrana" : "Dodaj na početni ekran");
        if (inRecent) pm.getMenu().add(0, 2, 1, "Ukloni iz nedavnih");
        if (!app.isShortcut()) {
            pm.getMenu().add(0, 3, 2, "Informacije o aplikaciji");
            pm.getMenu().add(0, 4, 3, "Deinstaliraj");
        }
        pm.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1:
                    if (has) Prefs.removeShortcut(a, app.key());
                    else if (!Prefs.addShortcut(a, app.key(), ""))
                        Toast.makeText(a, "Najviše 10 prečica — ukloni neku u podešavanjima", Toast.LENGTH_LONG).show();
                    else Toast.makeText(a, "Dodato na početni ekran", Toast.LENGTH_SHORT).show();
                    a.onResumeRebuild();
                    return true;
                case 2:
                    Apps.forget(a, app.key());
                    render();
                    return true;
                case 3:
                    Apps.start(a, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + app.pkg)));
                    return true;
                case 4:
                    Apps.start(a, new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + app.pkg)));
                    return true;
                default:
                    return false;
            }
        });
        pm.show();
    }

    private void contacts(String q) {
        String[] proj = {ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER};
        int n = 0;
        try (Cursor c = a.getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, proj,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?", new String[]{"%" + q + "%"},
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC")) {
            String lastName = null;
            while (c != null && c.moveToNext() && n < 6) {
                final String name = c.getString(0), num = c.getString(1);
                if (name == null || num == null) continue;
                if (name.equals(lastName)) continue;
                lastName = name;
                if (n == 0) results.addView(Rows.header(a, "Kontakti", null, null));
                LinearLayout r = row(name, num, false, null, v -> Apps.start(a, new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(num)))));
                TextView sms = Ui.text(a, "SMS", 13, ac);
                sms.setPadding(a.dp(12), a.dp(6), a.dp(12), a.dp(6));
                sms.setBackground(Ui.ripple(Ui.round(0x14FFFFFF, a.dp(50)), a.dp(50)));
                sms.setOnClickListener(v -> Apps.start(a, new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(num)))));
                r.addView(sms);
                results.addView(r);
                n++;
            }
        } catch (Exception ignored) {
        }
    }

    /** Omiljeni kontakti (zvezdica u Kontaktima): dodir = poziv, dugi dodir = SMS. */
    private void renderFavorites() {
        results.addView(Rows.header(a, "Omiljeni kontakti", null, null));
        if (a.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            results.addView(Rows.hint(a, "Dozvoli pristup kontaktima da ovde vidiš omiljene",
                    v -> a.requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, 12)));
            return;
        }
        String[] proj = {ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI};
        GridLayout grid = new GridLayout(a);
        grid.setColumnCount(4);
        int cell = 0;
        int w = a.getResources().getDisplayMetrics().widthPixels - a.dp(36);
        try (Cursor c = a.getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, proj,
                ContactsContract.CommonDataKinds.Phone.STARRED + "=1", null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC")) {
            HashSet<String> seen = new HashSet<>();
            while (c != null && c.moveToNext() && cell < 12) {
                final String name = c.getString(0), num = c.getString(1), photo = c.getString(2);
                if (name == null || num == null || !seen.add(name)) continue;
                LinearLayout col = new LinearLayout(a);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setGravity(Gravity.CENTER_HORIZONTAL);
                col.setPadding(a.dp(4), a.dp(10), a.dp(4), a.dp(10));
                col.setBackground(Ui.ripple(null, a.dp(16)));
                int sz = a.dp(54);
                View av;
                ImageView img = null;
                if (photo != null) {
                    img = new ImageView(a);
                    img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    img.setClipToOutline(true);
                    img.setBackground(Ui.oval(0x22FFFFFF, 0, 0));
                    try {
                        img.setImageURI(Uri.parse(photo));
                    } catch (Exception e) {
                        img = null;
                    }
                }
                if (img != null) av = img;
                else {
                    String ini = name.trim().isEmpty() ? "?" : name.trim().substring(0, 1).toUpperCase(Ui.LOCALE);
                    TextView t = Ui.text(a, ini, 22, tc);
                    t.setGravity(Gravity.CENTER);
                    t.setBackground(Ui.oval(Ui.alpha(ac, 0.22f), 0, 0));
                    av = t;
                }
                col.addView(av, new LinearLayout.LayoutParams(sz, sz));
                TextView nm = Ui.text(a, name.trim().split("\\s+")[0], 13, Ui.alpha(tc, 0.85f));
                nm.setSingleLine();
                nm.setEllipsize(TextUtils.TruncateAt.END);
                nm.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
                np.topMargin = a.dp(6);
                col.addView(nm, np);
                col.setOnClickListener(v -> {
                    Ui.haptic(v);
                    Apps.start(a, new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(num))));
                });
                col.setOnLongClickListener(v -> {
                    Ui.longHaptic(v);
                    Apps.start(a, new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(num))));
                    return true;
                });
                GridLayout.LayoutParams gp = new GridLayout.LayoutParams();
                gp.width = w / 4;
                grid.addView(col, gp);
                cell++;
            }
        } catch (Exception ignored) {
        }
        if (cell == 0) results.addView(Rows.empty(a, "Nema omiljenih — označi kontakt zvezdicom u aplikaciji Kontakti."));
        else results.addView(grid, Rows.gap(a, 10));
    }

    private void web(String q) {
        if (q.trim().isEmpty()) return;
        Intent i = new Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q);
        if (!Apps.start(a, i))
            Apps.start(a, new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))));
    }

    private LinearLayout row(String title, String sub, boolean icon, Apps.App app, View.OnClickListener click) {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(a.dp(10), a.dp(10), a.dp(10), a.dp(10));
        r.setBackground(Ui.ripple(null, a.dp(16)));
        if (icon && app != null) {
            ImageView ic = new ImageView(a);
            ic.setImageDrawable(Apps.icon(a, app));
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(a.dp(34), a.dp(34));
            ip.rightMargin = a.dp(14);
            r.addView(ic, ip);
        }
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(a, title, 16, tc);
        t.setSingleLine();
        t.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(t);
        if (sub != null) col.addView(Ui.text(a, sub, 13, Ui.alpha(tc, 0.55f)));
        r.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        r.setOnClickListener(click);
        return r;
    }

    /** Mali kalkulator: + − × ÷ ^ %, zagrade, decimalni zarez. */
    static final class Calc {
        private final String s;
        private int p;

        private Calc(String s) {
            this.s = s;
        }

        static Double eval(String in) {
            if (in.trim().matches("[+0][0-9 ()/-]{5,}")) return null; // liči na broj telefona
            String e = in.replace(" ", "").replace(',', '.').replace('×', '*').replace('x', '*').replace('÷', '/').replace(':', '/').replace('−', '-');
            if (!e.matches("[0-9.+\\-*/^%()]+")) return null;
            if (!e.matches(".*[0-9].*") || !e.matches(".*[+\\-*/^%].*")) return null;
            if (e.matches("[+]?[0-9 ]+")) return null;
            try {
                Calc c = new Calc(e);
                double v = c.expr();
                if (c.p != e.length() || Double.isNaN(v) || Double.isInfinite(v)) return null;
                return v;
            } catch (Exception ex) {
                return null;
            }
        }

        static String format(double v) {
            if (Math.abs(v - Math.rint(v)) < 1e-9 && Math.abs(v) < 1e15) return String.valueOf((long) Math.rint(v));
            String r = String.format(Locale.US, "%.8f", v).replaceAll("0+$", "").replaceAll("\\.$", "");
            return r.replace('.', ',');
        }

        private double expr() {
            double v = term();
            while (p < s.length()) {
                char c = s.charAt(p);
                if (c == '+') {
                    p++;
                    v += term();
                } else if (c == '-') {
                    p++;
                    v -= term();
                } else break;
            }
            return v;
        }

        private double term() {
            double v = power();
            while (p < s.length()) {
                char c = s.charAt(p);
                if (c == '*') {
                    p++;
                    v *= power();
                } else if (c == '/') {
                    p++;
                    v /= power();
                } else break;
            }
            return v;
        }

        private double power() {
            double v = unary();
            if (p < s.length() && s.charAt(p) == '^') {
                p++;
                v = Math.pow(v, power());
            }
            return v;
        }

        private double unary() {
            if (p < s.length() && s.charAt(p) == '-') {
                p++;
                return -unary();
            }
            if (p < s.length() && s.charAt(p) == '+') {
                p++;
                return unary();
            }
            double v = atom();
            if (p < s.length() && s.charAt(p) == '%') {
                p++;
                v /= 100.0;
            }
            return v;
        }

        private double atom() {
            if (p < s.length() && s.charAt(p) == '(') {
                p++;
                double v = expr();
                if (p >= s.length() || s.charAt(p) != ')') throw new IllegalArgumentException();
                p++;
                return v;
            }
            int st = p;
            while (p < s.length() && (Character.isDigit(s.charAt(p)) || s.charAt(p) == '.')) p++;
            if (st == p) throw new IllegalArgumentException();
            return Double.parseDouble(s.substring(st, p));
        }
    }
}
