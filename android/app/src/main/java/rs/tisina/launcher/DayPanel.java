package rs.tisina.launcher;

import android.Manifest;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.ContentUris;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.content.Context;
import android.widget.Toast;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Levi panel: pregled dana — kalendar, fokus, zadaci, podsetnici, poruke, obaveštenja, beleška, alatke. */
final class DayPanel implements MainActivity.Side {
    private final MainActivity a;
    private final ScrollView scroll;
    private final LinearLayout col;
    private TextView greet, tipLine, dateLine, summary;
    private LinearLayout calBox, focusBox, tasksBox, remBox, msgBox, notifBox;
    private TextView focusTime, timerTime;
    private LinearLayout timerBox;
    private ProgressBar timerBar;
    private ProgressBar focusBar;
    private int events, openTasks;
    private final int tc, ac;

    DayPanel(MainActivity act) {
        a = act;
        tc = Ui.textColor(a);
        ac = Ui.accent(a);
        scroll = new ScrollView(a);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(col, new ScrollView.LayoutParams(-1, -2));
        build();
    }

    private int dp(float v) {
        return a.dp(v);
    }

    @Override
    public View view() {
        return scroll;
    }

    @Override
    public void insets(int top, int bottom) {
        scroll.setPadding(dp(18), top + dp(18), dp(18), bottom + dp(28));
    }

    private void build() {
        greet = Ui.text(a, "", 28, tc);
        greet.setTypeface(Ui.font(a));
        greet.setPadding(dp(4), 0, dp(4), 0);
        col.addView(greet);
        tipLine = Ui.text(a, "", 15, Ui.alpha(ac, 0.95f));
        tipLine.setPadding(dp(4), dp(2), dp(4), dp(2));
        tipLine.setVisibility(View.GONE);
        col.addView(tipLine);
        dateLine = Ui.text(a, "", 15, Ui.alpha(tc, 0.7f));
        dateLine.setPadding(dp(4), dp(2), dp(4), 0);
        col.addView(dateLine);
        summary = Ui.text(a, "", 13, Ui.alpha(ac, 0.95f));
        summary.setPadding(dp(4), dp(6), dp(4), 0);
        col.addView(summary);

        for (String id : order(a)) {
            if (Prefs.b(a, "day_" + id)) section(id);
        }
        refresh();
    }

    /** Sekcije levog panela (ključ podešavanja je "day_" + id). */
    static final String[] IDS = {"quote", "tools", "cal", "focus", "timer", "tasks", "msgs", "notifs", "note"};
    static final String[] NAMES = {"Citat dana", "Alatke", "Kalendar za danas", "Fokus tajmer", "Tajmer", "Zadaci",
            "Poruke", "Ostala obaveštenja", "Beleška"};

    static String name(String id) {
        for (int n = 0; n < IDS.length; n++) if (IDS[n].equals(id)) return NAMES[n];
        return id;
    }

    /** Redosled sekcija koji je korisnik namestio (nove sekcije idu na kraj). */
    static List<String> order(Context c) {
        ArrayList<String> out = new ArrayList<>();
        for (String id : Prefs.s(c, "day_order").split(",")) {
            id = id.trim();
            if (!id.isEmpty() && !out.contains(id) && java.util.Arrays.asList(IDS).contains(id)) out.add(id);
        }
        for (String id : IDS) if (!out.contains(id)) out.add(id);
        return out;
    }

    private void section(String id) {
        switch (id) {
            case "quote": {
                quoteIdx = Quotes.today();
                LinearLayout qc = Rows.card(a);
                qc.setPadding(dp(16), dp(14), dp(16), dp(14));
                quote = Ui.text(a, "", 16, Ui.alpha(tc, 0.92f));
                quote.setTypeface(android.graphics.Typeface.create(Ui.font(a), android.graphics.Typeface.ITALIC));
                quote.setLineSpacing(0, 1.15f);
                qc.addView(quote);
                quoteBy = Ui.text(a, "", 13, Ui.alpha(ac, 0.9f));
                quoteBy.setPadding(0, dp(6), 0, 0);
                qc.addView(quoteBy);
                qc.setOnClickListener(v -> {
                    Ui.haptic(v);
                    quoteIdx++;
                    showQuote();
                });
                LinearLayout.LayoutParams qp = new LinearLayout.LayoutParams(-1, -2);
                qp.topMargin = dp(14);
                col.addView(qc, qp);
                showQuote();
                break;
            }
            case "tools":
                col.addView(Rows.header(a, "Alatke", null, null));
                col.addView(toolRow(
                        tool(R.drawable.ic_t_flash, "Lampa", v -> Actions.Torch.toggle(a)),
                        tool(R.drawable.ic_t_camera, "Kamera", v -> startOr(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "Kamera nije pronađena")),
                        tool(R.drawable.ic_t_calc, "Kalkulator", v -> calculator()),
                        tool(R.drawable.ic_t_settings, "Podešavanja", v -> startOr(new Intent(Settings.ACTION_SETTINGS), ""))));
                break;
            case "cal":
                col.addView(Rows.header(a, "Danas u kalendaru", "+ Događaj", v ->
                        startOr(new Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI), "Kalendar nije pronađen")));
                calBox = vbox();
                col.addView(calBox);
                break;
            case "focus":
                col.addView(Rows.header(a, "Fokus", null, null));
                focusBox = Rows.card(a);
                col.addView(focusBox);
                break;
            case "timer":
                col.addView(Rows.header(a, "Tajmer", null, null));
                timerBox = Rows.card(a);
                col.addView(timerBox);
                break;
            case "tasks": {
                col.addView(Rows.header(a, "Zadaci", null, null));
                LinearLayout card = Rows.card(a);
                tasksBox = vbox();
                card.addView(tasksBox);
                card.addView(taskInput());
                col.addView(card);
                break;
            }
            case "rem":
                col.addView(Rows.header(a, "Podsetnici", "+ Podsetnik", v -> addReminder()));
                remBox = vbox();
                col.addView(remBox);
                break;
            case "msgs":
                col.addView(Rows.header(a, "Poruke", "Razgovori ›", v -> a.openConversations()));
                msgBox = vbox();
                col.addView(msgBox);
                break;
            case "notifs":
                col.addView(Rows.header(a, "Obaveštenja", "Obriši sve", v -> NotifService.dismissAll(false)));
                notifBox = vbox();
                col.addView(notifBox);
                break;
            case "note":
                col.addView(Rows.header(a, "Beleška", null, null));
                col.addView(noteView());
                break;
            default:
                break;
        }
    }

    /** Okrugla crno-bela ikonica; dugi dodir pokazuje naziv. */
    private View tool(int icon, String name, View.OnClickListener click) {
        ImageView iv = new ImageView(a);
        iv.setImageResource(icon);
        iv.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.alpha(tc, 0.9f)));
        iv.setScaleType(ImageView.ScaleType.CENTER);
        iv.setBackground(Ui.ripple(Ui.oval(0x1AFFFFFF, 0, 0), dp(28)));
        iv.setContentDescription(name);
        iv.setOnClickListener(v -> {
            Ui.haptic(v);
            click.onClick(v);
        });
        iv.setOnLongClickListener(v -> {
            Ui.longHaptic(v);
            Toast.makeText(a, name, Toast.LENGTH_SHORT).show();
            return true;
        });
        return iv;
    }

    private LinearLayout toolRow(View... tools) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (View t : tools) {
            FrameLayout cell = new FrameLayout(a);
            cell.addView(t, new FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER));
            row.addView(cell, new LinearLayout.LayoutParams(0, dp(56), 1f));
        }
        return row;
    }

    private void calculator() {
        for (Apps.App app : Apps.all(a)) {
            if (app.kw.startsWith("kalkulator")) {
                Apps.launch(a, app.key(), null);
                return;
            }
        }
        startOr(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR), "Kalkulator nije pronađen");
    }

    private LinearLayout vbox() {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private void startOr(Intent i, String err) {
        if (!Apps.start(a, i) && !err.isEmpty()) Actions.toast(a, err);
    }

    private TextView quote, quoteBy;
    private int quoteIdx;
    private int quoteDay = -1;

    private void showQuote() {
        if (quote == null) return;
        quote.setText("„" + Quotes.text(quoteIdx) + "“");
        quoteBy.setText("— " + Quotes.author(quoteIdx));
    }

    @Override
    public void refresh() {
        int td = Quotes.today();
        if (quote != null && td != quoteDay) {
            quoteDay = td;
            quoteIdx = td;
            showQuote();
        }
        Calendar now = Calendar.getInstance();
        int h = now.get(Calendar.HOUR_OF_DAY);
        String g = h < 5 ? "Laku noć" : h < 12 ? "Dobro jutro" : h < 18 ? "Dobar dan" : h < 23 ? "Dobro veče" : "Laku noć";
        String name = Prefs.s(a, "day_name").trim();
        greet.setText(name.isEmpty() ? g : g + ", " + name);
        String tip = Prefs.b(a, "weather_tips") ? Weather.tip(a) : "";
        tipLine.setText(tip);
        tipLine.setVisibility(tip.isEmpty() ? View.GONE : View.VISIBLE);
        dateLine.setText(Ui.cap(new SimpleDateFormat("EEEE, d. MMMM", Ui.LOCALE).format(now.getTime())) + "   ·   " + battery());
        refreshCal();
        refreshFocus();
        refreshTimer();
        refreshTasks();
        refreshRem();
        onNotifs();
    }

    private String battery() {
        try {
            Intent b = a.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (b == null) return "";
            int lvl = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), sc = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int st = b.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            boolean ch = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
            return "Baterija " + Math.round(lvl * 100f / Math.max(1, sc)) + "%" + (ch ? " ⚡︎" : "");
        } catch (Exception e) {
            return "";
        }
    }

    private void updateSummary() {
        ArrayList<String> p = new ArrayList<>();
        if (calBox != null) p.add(events == 0 ? "nema obaveza" : events + (events == 1 ? " događaj" : " događaja"));
        if (tasksBox != null && openTasks > 0) p.add(openTasks + (openTasks == 1 ? " zadatak" : " zadataka"));
        int m = NotifService.messages().size();
        if (m > 0) p.add(m + (m == 1 ? " nova poruka" : " novih poruka"));
        summary.setText(Ui.cap(TextUtils.join("  ·  ", p)));
        summary.setVisibility(p.isEmpty() ? View.GONE : View.VISIBLE);
    }

    // ---------------- Kalendar ----------------

    private void refreshCal() {
        if (calBox == null) return;
        calBox.removeAllViews();
        events = 0;
        if (a.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            calBox.addView(Rows.hint(a, "Dozvoli pristup kalendaru da ovde vidiš današnje obaveze",
                    v -> a.requestPermissions(new String[]{Manifest.permission.READ_CALENDAR}, 11)));
            return;
        }
        Calendar st = Calendar.getInstance();
        st.set(Calendar.HOUR_OF_DAY, 0);
        st.set(Calendar.MINUTE, 0);
        st.set(Calendar.SECOND, 0);
        st.set(Calendar.MILLISECOND, 0);
        long start = st.getTimeInMillis(), end = start + 86400000L;
        Uri.Builder b = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(b, start);
        ContentUris.appendId(b, end);
        String[] proj = {CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.DISPLAY_COLOR};
        SimpleDateFormat hm = new SimpleDateFormat("HH:mm", Ui.LOCALE);
        LinearLayout card = Rows.card(a);
        try (Cursor cur = a.getContentResolver().query(b.build(), proj, null, null, CalendarContract.Instances.BEGIN + " ASC")) {
            while (cur != null && cur.moveToNext() && events < 8) {
                final long id = cur.getLong(0);
                String title = cur.getString(1);
                final long bg = cur.getLong(2), en = cur.getLong(3);
                boolean allDay = cur.getInt(4) == 1;
                int color = cur.getInt(5);
                if (allDay) {
                    // događaji „ceo dan" su u UTC — proveri da li su zaista danas
                    Calendar u = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
                    u.setTimeInMillis(bg);
                    if (u.get(Calendar.DAY_OF_YEAR) != st.get(Calendar.DAY_OF_YEAR) || u.get(Calendar.YEAR) != st.get(Calendar.YEAR))
                        continue;
                }
                events++;
                LinearLayout row = new LinearLayout(a);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(2), dp(8), dp(2), dp(8));
                View dot = new View(a);
                dot.setBackground(Ui.oval(color == 0 ? ac : (color | 0xFF000000), 0, 0));
                LinearLayout.LayoutParams dp8 = new LinearLayout.LayoutParams(dp(8), dp(8));
                dp8.rightMargin = dp(12);
                row.addView(dot, dp8);
                TextView time = Ui.text(a, allDay ? "Ceo dan" : hm.format(new Date(bg)), 14, Ui.alpha(tc, 0.6f));
                time.setMinWidth(dp(64));
                row.addView(time);
                TextView t = Ui.text(a, title == null || title.isEmpty() ? "(bez naslova)" : title, 15, tc);
                t.setSingleLine();
                t.setEllipsize(TextUtils.TruncateAt.END);
                boolean past = !allDay && en < System.currentTimeMillis();
                if (past) {
                    t.setAlpha(0.45f);
                    time.setAlpha(0.6f);
                }
                row.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
                row.setBackground(Ui.ripple(null, dp(12)));
                row.setOnClickListener(v -> startOr(new Intent(Intent.ACTION_VIEW)
                        .setData(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id))
                        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, bg)
                        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, en), "Kalendar nije pronađen"));
                card.addView(row);
            }
        } catch (Exception ignored) {
        }
        if (events == 0) card.addView(Rows.empty(a, "Nema obaveza za danas — uživaj."));
        calBox.addView(card);
    }

    // ---------------- Fokus ----------------

    private void refreshFocus() {
        if (focusBox == null) return;
        focusBox.removeAllViews();
        focusTime = null;
        focusBar = null;
        long end = Prefs.l(a, "focus_end");
        if (end > System.currentTimeMillis()) {
            focusTime = Ui.text(a, "", 44, tc);
            focusTime.setTypeface(Ui.font("thin"));
            focusTime.setIncludeFontPadding(false);
            focusBox.addView(focusTime);
            focusBar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
            focusBar.setMax(1000);
            focusBar.setProgressTintList(ColorStateList.valueOf(ac));
            focusBar.setProgressBackgroundTintList(ColorStateList.valueOf(0x33FFFFFF));
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(6));
            bp.topMargin = dp(8);
            bp.bottomMargin = dp(12);
            focusBox.addView(focusBar, bp);
            focusBox.addView(Rows.chipRow(a,
                    Rows.accentChip(a, "Zaustavi", v -> {
                        Reminders.focusStop(a, false);
                        refreshFocus();
                    }),
                    Rows.chip(a, "+5 min", v -> {
                        Reminders.focusExtend(a, 5);
                        tick();
                    })));
            tick();
        } else {
            TextView t = Ui.text(a, "Isključi ometanja i radi u miru. Telefon te obaveštava kad vreme istekne"
                    + (Prefs.b(a, "focus_dnd") ? ", a za to vreme uključuje „Ne uznemiravaj“." : "."), 14, Ui.alpha(tc, 0.7f));
            t.setPadding(0, dp(2), 0, dp(12));
            focusBox.addView(t);
            int def = Prefs.i(a, "focus_min");
            int[] mins = {15, 25, 45, 60, 90};
            ArrayList<View> chips = new ArrayList<>();
            for (final int m : mins) {
                View.OnClickListener l = v -> {
                    Ui.haptic(v);
                    Reminders.focusStart(a, m);
                    refreshFocus();
                };
                chips.add(m == def ? Rows.accentChip(a, m + " min", l) : Rows.chip(a, m + " min", l));
            }
            focusBox.addView(chipGrid(chips, 3));
        }
    }

    // ---------------- Tajmer ----------------

    private void refreshTimer() {
        if (timerBox == null) return;
        timerBox.removeAllViews();
        timerTime = null;
        timerBar = null;
        if (Prefs.l(a, "timer_end") > System.currentTimeMillis()) {
            timerTime = Ui.text(a, "", 44, tc);
            timerTime.setTypeface(Ui.font("thin"));
            timerTime.setIncludeFontPadding(false);
            timerBox.addView(timerTime);
            timerBar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
            timerBar.setMax(1000);
            timerBar.setProgressTintList(ColorStateList.valueOf(ac));
            timerBar.setProgressBackgroundTintList(ColorStateList.valueOf(0x33FFFFFF));
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(6));
            bp.topMargin = dp(8);
            bp.bottomMargin = dp(12);
            timerBox.addView(timerBar, bp);
            timerBox.addView(Rows.chipRow(a,
                    Rows.accentChip(a, "Zaustavi", v -> {
                        Reminders.timerStop(a, false);
                        refreshTimer();
                    }),
                    Rows.chip(a, "+1 min", v -> {
                        Reminders.timerExtend(a, 1);
                        tick();
                    }),
                    Rows.chip(a, "+5 min", v -> {
                        Reminders.timerExtend(a, 5);
                        tick();
                    })));
            tick();
        } else {
            TextView t = Ui.text(a, "Odbrojavanje — telefon te obaveštava kad vreme istekne.", 14, Ui.alpha(tc, 0.7f));
            t.setPadding(0, dp(2), 0, dp(12));
            timerBox.addView(t);
            int[] mins = {1, 3, 5, 10, 15, 30};
            ArrayList<View> chips = new ArrayList<>();
            for (final int m : mins) {
                chips.add(Rows.chip(a, m + " min", v -> {
                    Ui.haptic(v);
                    startTimer(m);
                }));
            }
            chips.add(Rows.accentChip(a, "Drugo…", v -> Pickers.input(a, "Koliko minuta?", "", "npr. 20", s -> {
                try {
                    int m = Integer.parseInt(s.trim());
                    if (m > 0 && m <= 1440) startTimer(m);
                } catch (Exception ignored) {
                }
            })));
            timerBox.addView(chipGrid(chips, 4));
        }
    }

    /** Dugmad u redovima jednake širine — sve opcije se vide bez pomeranja. */
    private LinearLayout chipGrid(List<View> chips, int cols) {
        LinearLayout box = vbox();
        LinearLayout row = null;
        for (int n = 0; n < chips.size(); n++) {
            if (n % cols == 0) {
                row = new LinearLayout(a);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
                if (n > 0) rp.topMargin = dp(8);
                box.addView(row, rp);
            }
            View c = chips.get(n);
            if (c instanceof TextView) {
                ((TextView) c).setGravity(Gravity.CENTER);
                c.setPadding(dp(4), c.getPaddingTop(), dp(4), c.getPaddingBottom());
            }
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1f);
            if (n % cols != cols - 1) p.rightMargin = dp(8);
            row.addView(c, p);
        }
        // poslednji red popuni praznim mestima da dugmad ostanu iste širine
        int rest = chips.size() % cols;
        if (rest != 0 && row != null) {
            for (int n = rest; n < cols; n++) {
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, 1, 1f);
                if (n != cols - 1) p.rightMargin = dp(8);
                row.addView(new View(a), p);
            }
        }
        return box;
    }

    private void startTimer(int m) {
        if (a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && Build.VERSION.SDK_INT >= 33)
            a.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 14);
        Reminders.timerStart(a, m);
        refreshTimer();
    }

    private void tickTimer() {
        if (timerTime == null) return;
        long rem = Prefs.l(a, "timer_end") - System.currentTimeMillis();
        if (rem <= 0) {
            refreshTimer();
            return;
        }
        long s = (rem + 999) / 1000;
        timerTime.setText(s >= 3600 ? String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format(Locale.US, "%d:%02d", s / 60, s % 60));
        long total = Math.max(1, Prefs.l(a, "timer_total"));
        if (timerBar != null) timerBar.setProgress((int) (1000 - rem * 1000 / total));
    }

    @Override
    public void tick() {
        tickTimer();
        if (focusTime == null) return;
        long end = Prefs.l(a, "focus_end"), now = System.currentTimeMillis();
        long rem = end - now;
        if (rem <= 0) {
            refreshFocus();
            return;
        }
        long s = (rem + 999) / 1000;
        focusTime.setText(String.format(Locale.US, "%d:%02d", s / 60, s % 60));
        long total = Math.max(1, Prefs.l(a, "focus_total"));
        if (focusBar != null) focusBar.setProgress((int) (1000 - rem * 1000 / total));
    }

    // ---------------- Zadaci ----------------

    private View taskInput() {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        final EditText e = new EditText(a);
        e.setHint("Novi zadatak…");
        e.setSingleLine();
        e.setTextSize(15);
        e.setTextColor(tc);
        e.setHintTextColor(Ui.alpha(tc, 0.4f));
        e.setBackground(null);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setImeOptions(EditorInfo.IME_ACTION_DONE);
        e.setPadding(dp(4), dp(10), dp(4), dp(10));
        Runnable add = () -> {
            String s = e.getText().toString().trim();
            if (s.isEmpty()) return;
            JSONArray t = Prefs.arr(a, "tasks");
            try {
                JSONObject o = new JSONObject();
                o.put("id", System.currentTimeMillis());
                o.put("t", s);
                o.put("d", false);
                t.put(o);
            } catch (JSONException ignored) {
            }
            Prefs.data(a, "tasks", t.toString());
            e.setText("");
            refreshTasks();
            updateSummary();
        };
        e.setOnEditorActionListener((v, id, ev) -> {
            add.run();
            return true;
        });
        r.addView(e, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView plus = Ui.text(a, "Dodaj", 14, ac);
        plus.setPadding(dp(12), dp(8), dp(4), dp(8));
        plus.setOnClickListener(v -> add.run());
        r.addView(plus);
        return r;
    }

    private void refreshTasks() {
        if (tasksBox == null) return;
        tasksBox.removeAllViews();
        final JSONArray t = Prefs.arr(a, "tasks");
        openTasks = 0;
        boolean anyDone = false;
        for (int n = 0; n < t.length(); n++) {
            final JSONObject o = t.optJSONObject(n);
            if (o == null) continue;
            final boolean done = o.optBoolean("d");
            if (done) anyDone = true;
            else openTasks++;
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(2), dp(9), dp(2), dp(9));
            TextView box = new TextView(a);
            box.setGravity(Gravity.CENTER);
            box.setTextSize(11);
            box.setText(done ? "✓" : "");
            box.setTextColor(0xFF0B0D10);
            box.setBackground(done ? Ui.oval(ac, 0, 0) : Ui.oval(0, Ui.alpha(tc, 0.5f), dp(1.5f)));
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dp(20), dp(20));
            bp.rightMargin = dp(14);
            row.addView(box, bp);
            TextView tx = Ui.text(a, o.optString("t"), 15, tc);
            if (done) {
                tx.setPaintFlags(tx.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
                tx.setAlpha(0.45f);
            }
            row.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
            row.setBackground(Ui.ripple(null, dp(12)));
            row.setOnClickListener(v -> {
                Ui.haptic(v);
                try {
                    o.put("d", !done);
                } catch (JSONException ignored) {
                }
                Prefs.data(a, "tasks", t.toString());
                refreshTasks();
                updateSummary();
            });
            row.setOnLongClickListener(v -> {
                Ui.longHaptic(v);
                Pickers.dialog(a).setMessage("Obrisati zadatak „" + o.optString("t") + "“?")
                        .setPositiveButton("Obriši", (d, w) -> {
                            removeTask(o.optLong("id"));
                            refreshTasks();
                            updateSummary();
                        })
                        .setNeutralButton("Izmeni", (d, w) -> Pickers.input(a, "Izmeni zadatak", o.optString("t"), "", s -> {
                            if (s.isEmpty()) return;
                            try {
                                o.put("t", s);
                            } catch (JSONException ignored) {
                            }
                            Prefs.data(a, "tasks", t.toString());
                            refreshTasks();
                        }))
                        .setNegativeButton("Otkaži", null).show();
                return true;
            });
            tasksBox.addView(row);
        }
        if (anyDone) {
            TextView clr = Ui.text(a, "Obriši završene", 13, Ui.alpha(tc, 0.5f));
            clr.setPadding(dp(4), dp(6), dp(4), dp(4));
            clr.setOnClickListener(v -> {
                JSONArray out = new JSONArray();
                for (int n = 0; n < t.length(); n++) {
                    JSONObject o = t.optJSONObject(n);
                    if (o != null && !o.optBoolean("d")) out.put(o);
                }
                Prefs.data(a, "tasks", out.toString());
                refreshTasks();
            });
            tasksBox.addView(clr);
        }
    }

    private void removeTask(long id) {
        JSONArray t = Prefs.arr(a, "tasks"), out = new JSONArray();
        for (int n = 0; n < t.length(); n++) {
            JSONObject o = t.optJSONObject(n);
            if (o != null && o.optLong("id") != id) out.put(o);
        }
        Prefs.data(a, "tasks", out.toString());
    }

    // ---------------- Podsetnici ----------------

    private void refreshRem() {
        if (remBox == null) return;
        remBox.removeAllViews();
        JSONArray r = Reminders.list(a);
        List<JSONObject> l = new ArrayList<>();
        for (int n = 0; n < r.length(); n++) if (r.optJSONObject(n) != null) l.add(r.optJSONObject(n));
        l.sort((x, y) -> Long.compare(x.optLong("at"), y.optLong("at")));
        if (l.isEmpty()) {
            remBox.addView(Rows.hint(a, "Nema podsetnika. Dodirni „+ Podsetnik“ da dodaš jedan.", v -> addReminder()));
            return;
        }
        LinearLayout card = Rows.card(a);
        for (final JSONObject o : l) {
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(2), dp(8), dp(2), dp(8));
            TextView when = Ui.text(a, whenText(o.optLong("at")), 14, ac);
            when.setMinWidth(dp(92));
            row.addView(when);
            TextView t = Ui.text(a, o.optString("t"), 15, tc);
            t.setMaxLines(2);
            t.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView x = Ui.text(a, "✕", 15, Ui.alpha(tc, 0.45f));
            x.setPadding(dp(12), dp(4), dp(6), dp(4));
            x.setOnClickListener(v -> {
                Reminders.remove(a, o.optInt("id"));
                refreshRem();
            });
            row.addView(x);
            card.addView(row);
        }
        remBox.addView(card);
    }

    private String whenText(long at) {
        Calendar c = Calendar.getInstance(), now = Calendar.getInstance();
        c.setTimeInMillis(at);
        String hm = new SimpleDateFormat("HH:mm", Ui.LOCALE).format(c.getTime());
        int dd = c.get(Calendar.DAY_OF_YEAR) - now.get(Calendar.DAY_OF_YEAR) + (c.get(Calendar.YEAR) - now.get(Calendar.YEAR)) * 365;
        if (dd == 0) return "Danas " + hm;
        if (dd == 1) return "Sutra " + hm;
        return new SimpleDateFormat("d.M.", Ui.LOCALE).format(c.getTime()) + " " + hm;
    }

    private void addReminder() {
        Pickers.input(a, "Novi podsetnik", "", "Na šta da te podsetim?", s -> {
            if (s.isEmpty()) return;
            final Calendar when = Calendar.getInstance();
            String[] opts = {"Danas / sutra (izaberi vreme)", "Drugi dan…", "Za 30 minuta", "Za 1 sat", "Za 3 sata"};
            Pickers.dialog(a).setTitle("Kada?").setItems(opts, (d, w) -> {
                if (w >= 2) {
                    long add = w == 2 ? 30 : w == 3 ? 60 : 180;
                    Reminders.add(a, s, System.currentTimeMillis() + add * 60000L);
                    refreshRem();
                } else if (w == 1) {
                    new DatePickerDialog(a, android.R.style.Theme_Material_Dialog_Alert, (picker, y, m, day) -> {
                        when.set(y, m, day);
                        pickTime(s, when, false);
                    }, when.get(Calendar.YEAR), when.get(Calendar.MONTH), when.get(Calendar.DAY_OF_MONTH)).show();
                } else {
                    pickTime(s, when, true);
                }
            }).show();
        });
    }

    private void pickTime(final String text, final Calendar when, final boolean autoDay) {
        new TimePickerDialog(a, android.R.style.Theme_Material_Dialog_Alert, (tp, h, m) -> {
            when.set(Calendar.HOUR_OF_DAY, h);
            when.set(Calendar.MINUTE, m);
            when.set(Calendar.SECOND, 0);
            when.set(Calendar.MILLISECOND, 0);
            if (autoDay && when.getTimeInMillis() <= System.currentTimeMillis()) when.add(Calendar.DAY_OF_YEAR, 1);
            if (when.getTimeInMillis() <= System.currentTimeMillis()) {
                Actions.toast(a, "To vreme je prošlo");
                return;
            }
            Reminders.add(a, text, when.getTimeInMillis());
            Actions.toast(a, "Podsetnik: " + whenText(when.getTimeInMillis()));
            refreshRem();
        }, when.get(Calendar.HOUR_OF_DAY), when.get(Calendar.MINUTE), DateFormat.is24HourFormat(a)).show();
    }

    // ---------------- Poruke i obaveštenja ----------------

    @Override
    public void onNotifs() {
        boolean on = NotifService.enabled(a);
        if (msgBox != null) {
            msgBox.removeAllViews();
            if (!on) msgBox.addView(accessHint());
            else {
                List<NotifService.Item> m = NotifService.messages();
                if (m.isEmpty()) msgBox.addView(Rows.empty(a, "Nema novih poruka."));
                for (int n = 0; n < Math.min(5, m.size()); n++) msgBox.addView(Rows.notif(a, m.get(n), 2), Rows.gap(a, 8));
            }
        }
        if (notifBox != null) {
            notifBox.removeAllViews();
            if (!on) {
                if (msgBox == null) notifBox.addView(accessHint());
                else notifBox.addView(Rows.empty(a, "Uključi pristup obaveštenjima (iznad)."));
            } else {
                List<NotifService.Item> o = NotifService.others();
                if (o.isEmpty()) notifBox.addView(Rows.empty(a, "Sve je pročitano."));
                for (int n = 0; n < Math.min(8, o.size()); n++) notifBox.addView(Rows.notif(a, o.get(n), 2), Rows.gap(a, 8));
            }
        }
        updateSummary();
    }

    private View accessHint() {
        return Rows.hint(a, "Uključi pristup obaveštenjima da ovde vidiš poruke (Viber, WhatsApp, SMS…). "
                + "Ako je opcija siva: Informacije o aplikaciji → ⋮ → Dozvoli ograničena podešavanja.",
                v -> NotifService.openSettings(a));
    }

    // ---------------- Beleška ----------------

    private View noteView() {
        final EditText e = new EditText(a);
        e.setText(Prefs.s(a, "note"));
        e.setHint("Zapiši nešto…");
        e.setTextSize(15);
        e.setTextColor(tc);
        e.setHintTextColor(Ui.alpha(tc, 0.4f));
        e.setGravity(Gravity.TOP | Gravity.START);
        e.setMinLines(4);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setBackground(Ui.round(Ui.CARD, dp(22)));
        e.setPadding(dp(16), dp(14), dp(16), dp(14));
        e.setLineSpacing(0, 1.15f);
        e.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        e.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {
            }

            @Override
            public void onTextChanged(CharSequence s, int st, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                Prefs.data(a, "note", s.toString());
            }
        });
        return e;
    }

    @Override
    public void onShown() {
        refresh();
    }

    @Override
    public void onHidden() {
        View f = a.getCurrentFocus();
        if (f != null && isChild(f)) Ui.hideKb(a);
    }

    private boolean isChild(View v) {
        Object p = v.getParent();
        while (p instanceof View) {
            if (p == scroll) return true;
            p = ((View) p).getParent();
        }
        return false;
    }
}
