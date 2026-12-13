package rs.tisina.launcher;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity implements Pager.Listener {

    /** Panel levo ili desno od početnog ekrana. */
    interface Side {
        View view();

        void insets(int top, int bottom);

        void refresh();

        void onNotifs();

        void onShown();

        void onHidden();

        void tick();
    }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private FrameLayout root;
    private BgView bg;
    /** Razgovori preko celog ekrana (iz Pregleda dana ili pokretom). */
    private MessagesPanel convo;
    private FrameLayout convoWrap;
    private View scrim, shade;
    private View headerRef;
    private Pager pager;
    private AppDrawer drawer;
    private LinearLayout homeView;
    private TextView clock, date, weather, info, greet;
    private int greetSlot = -1;
    private String greetTip = "";
    private final java.util.HashMap<View, String> dots = new java.util.HashMap<>();
    private int battery = -1;
    private boolean charging, nightDim, dimmed;
    private Side leftSide, rightSide;
    private long builtVer = -1;
    private int insetTop, insetBottom;
    private boolean resumed, blur;
    private float pagerF, drawerF;
    private SimpleDateFormat clockFmt, dateFmt;
    private boolean clockStack;
    private String clockStyle = "line", lastClock = "";
    private AnalogClock analog;
    private int clockColor;
    private String lastDateKey = "";

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            updateClock();
            int pg = pager.page();
            if (leftSide != null && pg == 0) leftSide.tick();
            if (rightSide != null && pg == 2) rightSide.tick();
            long now = System.currentTimeMillis();
            // Štednja baterije: svake sekunde samo kad se sekunde stvarno vide, inače jednom u minuti
            long step = needSeconds() ? 1000 : 60000;
            ui.postDelayed(this, step - now % step + 10);
        }
    };

    private boolean notifsPending;

    /** Da li nešto na ekranu prikazuje sekunde (sat sa sekundama, fokus ili tajmer na otvorenom panelu). */
    private boolean needSeconds() {
        int pg = pager.page();
        if (pg != 1) return true;
        if (drawer.isOpen()) return false;
        if (!Prefs.b(this, "clock_on") || !Prefs.b(this, "clock_seconds")) return false;
        String cs = Prefs.s(this, "clock_style");
        return !"stack".equals(cs) && !"words".equals(cs);
    }

    private void restartTick() {
        ui.removeCallbacks(tick);
        if (resumed) ui.post(tick);
    }

    private final BroadcastReceiver infoRx = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_BATTERY_CHANGED.equals(i.getAction())) {
                int lvl = i.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1);
                int sc = i.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100);
                battery = lvl < 0 || sc <= 0 ? -1 : Math.round(lvl * 100f / sc);
                int st = i.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1);
                charging = st == android.os.BatteryManager.BATTERY_STATUS_CHARGING || st == android.os.BatteryManager.BATTERY_STATUS_FULL;
            }
            updateInfo();
        }
    };

    private final BroadcastReceiver pkgRx = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            Apps.invalidate();
            builtVer = -1;
            if (resumed) build();
            else drawer.reload();
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Window w = getWindow();
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) {
            w.setNavigationBarContrastEnforced(false);
            w.setStatusBarContrastEnforced(false);
        }

        root = new FrameLayout(this);
        bg = new BgView(this, null);
        root.addView(bg, new FrameLayout.LayoutParams(-1, -1));
        shade = new View(this);
        shade.setVisibility(View.GONE);
        root.addView(shade, new FrameLayout.LayoutParams(-1, 0));
        scrim = new View(this);
        scrim.setBackgroundColor(Color.BLACK);
        scrim.setAlpha(0f);
        root.addView(scrim, new FrameLayout.LayoutParams(-1, -1));
        pager = new Pager(this, this);
        root.addView(pager, new FrameLayout.LayoutParams(-1, -1));
        drawer = new AppDrawer(this);
        root.addView(drawer, new FrameLayout.LayoutParams(-1, -1));
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            insetTop = ins.getSystemWindowInsetTop();
            insetBottom = ins.getSystemWindowInsetBottom();
            applyInsets();
            return ins;
        });
        setContentView(root);

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addAction(Intent.ACTION_PACKAGE_REPLACED);
        f.addDataScheme("package");
        registerReceiver(pkgRx, f);

        NotifService.listener = () -> ui.post(this::onNotifs);
        firstRun();
        build();
    }

    @Override
    protected void onDestroy() {
        NotifService.listener = null;
        try {
            unregisterReceiver(pkgRx);
        } catch (Exception ignored) {
        }
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        if (bg != null) bg.setRunning(true);
        if (Prefs.ver(this) != builtVer) build();
        else {
            if (leftSide != null && pager.page() == 0) leftSide.refresh();
            if (rightSide != null && pager.page() == 2) rightSide.refresh();
        }
        if (NotifService.enabled(this) && !NotifService.connected()) NotifService.rebind(this);
        onNotifs();
        updateClock();
        showWeather();
        refreshWeather(false);
        if (info != null) {
            IntentFilter f = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            f.addAction(android.app.AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED);
            try {
                registerReceiver(infoRx, f);
            } catch (Exception ignored) {
            }
            updateInfo();
        }
        ui.removeCallbacks(tick);
        ui.post(tick);
    }

    @Override
    protected void onPause() {
        resumed = false;
        if (bg != null) bg.setRunning(false);
        ui.removeCallbacks(tick);
        try {
            unregisterReceiver(infoRx);
        } catch (Exception ignored) {
        }
        super.onPause();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (!Intent.ACTION_MAIN.equals(intent.getAction())) return;
        Ui.hideKb(this);
        if (convoWrap != null && convoWrap.getParent() != null) {
            closeConversations();
            return;
        }
        if (drawer.isOpen()) {
            if (resumed) drawer.close();
            else drawer.closeNow();
        } else if (pager.page() != 1) {
            if (resumed) pager.animateTo(1);
            else pager.jumpHome();
        }
    }

    // Povratak prevlačenjem levo/desno u razgovorima i listi aplikacija —
    // neki telefoni (npr. Honor) ne šalju pokret „nazad“ početnom ekranu.
    private float bx, by;
    private boolean bTrack, bDone;

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        boolean overlay = (convoWrap != null && convoWrap.getParent() != null) || (drawer != null && drawer.isOpen());
        if (overlay && Prefs.b(this, "swipe_back")) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    bx = ev.getRawX();
                    by = ev.getRawY();
                    bTrack = true;
                    bDone = false;
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (bTrack && !bDone) {
                        float dx = ev.getRawX() - bx, dy = ev.getRawY() - by;
                        if (Math.abs(dy) > dp(36) && Math.abs(dy) > Math.abs(dx)) bTrack = false;
                        else if (Math.abs(dx) > dp(90) && Math.abs(dx) > 2 * Math.abs(dy)) {
                            bDone = true;
                            MotionEvent c = MotionEvent.obtain(ev);
                            c.setAction(MotionEvent.ACTION_CANCEL);
                            super.dispatchTouchEvent(c);
                            c.recycle();
                            Ui.haptic(root);
                            onBackPressed();
                            return true;
                        }
                    }
                    break;
            }
            if (bDone) return true;
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override
    public void onBackPressed() {
        if (convoWrap != null && convoWrap.getParent() != null) {
            if (!convo.back()) closeConversations();
        } else if (drawer.isOpen()) drawer.close();
        else if (pager.page() != 1) pager.animateTo(1);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (leftSide != null) leftSide.refresh();
        if (rightSide != null) rightSide.refresh();
        refreshWeather(true);
    }

    /** Prvo pokretanje: nekoliko osnovnih prečica da ekran ne bude prazan. */
    private void firstRun() {
        if (Prefs.b(this, "_init")) return;
        Prefs.data(this, "_init", true);
        Object[][] defs = {
                {new Intent(Intent.ACTION_DIAL), "Telefon"},
                {Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING), "Poruke"},
                {new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "Kamera"},
                {Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER), "Internet"},
                {Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY), "Galerija"},
        };
        for (Object[] d : defs) {
            try {
                android.content.pm.ResolveInfo ri = getPackageManager().resolveActivity((Intent) d[0], 0);
                if (ri == null || ri.activityInfo == null) continue;
                Apps.App app = Apps.firstOfPackage(this, ri.activityInfo.packageName);
                if (app != null && !Prefs.hasShortcut(this, app.key())) Prefs.addShortcut(this, app.key(), (String) d[1]);
            } catch (Exception ignored) {
            }
        }
    }

    // ======================================================================
    // Izgradnja ekrana
    // ======================================================================

    private void build() {
        closeConversations();
        convo = null;
        convoWrap = null;
        builtVer = Prefs.ver(this);
        Window w = getWindow();
        if (Prefs.b(this, "status_bar")) w.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        else w.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        blur = Prefs.b(this, "blur");
        bg.reload();
        bg.setBlur(0);

        boolean h24 = Prefs.b(this, "clock_24"), sec = Prefs.b(this, "clock_seconds");
        clockStyle = Prefs.s(this, "clock_style");
        clockStack = "stack".equals(clockStyle);
        String sep = "dot".equals(clockStyle) ? "·" : ":";
        String pat = clockStack ? (h24 ? "HH\nmm" : "hh\nmm") : (h24 ? "HH" + sep + "mm" : "h" + sep + "mm");
        if (sec && !clockStack) pat += sep + "ss";
        if (!h24 && !clockStack) pat += " a";
        clockFmt = new SimpleDateFormat(pat, h24 ? Ui.LOCALE : Locale.US);
        dateFmt = new SimpleDateFormat(Prefs.s(this, "date_fmt"), Ui.LOCALE);
        nightDim = Prefs.b(this, "night_dim");
        dimmed = false;

        if (leftSide != null) leftSide.onHidden();
        if (rightSide != null) rightSide.onHidden();
        View home = buildHome();
        String gl = Prefs.s(this, "g_left"), gr = Prefs.s(this, "g_right");
        leftSide = makeSide(gl);
        rightSide = makeSide(gr);
        pager.setPages(leftSide == null ? null : leftSide.view(), home, rightSide == null ? null : rightSide.view(),
                leftSide == null && !"none".equals(gl), rightSide == null && !"none".equals(gr));
        drawer.reload();
        applyInsets();
        placeShade();
        lastDateKey = "";
        updateClock();
        showWeather();
        updateInfo();
        updateDots();
    }

    private Side makeSide(String id) {
        switch (id) {
            case "day": return new DayPanel(this);
            case "messages": return new MessagesPanel(this);
            case "search": return new SearchPanel(this, false);
            case "searchmsg": return new SearchPanel(this, true);
            default: return null;
        }
    }

    private void applyInsets() {
        int top = insetTop, bottom = insetBottom;
        if (homeView != null) {
            boolean split = "split".equals(Prefs.s(this, "layout"));
            homeView.setPadding(dp(30), top + dp(split ? 48 : 28), dp(30), bottom + dp(36));
        }
        if (leftSide != null) leftSide.insets(top, bottom);
        if (rightSide != null) rightSide.insets(top, bottom);
        drawer.insets(top, bottom);
        if (convo != null) convo.insets(top, bottom);
    }

    void openConversations() {
        if (convoWrap == null) {
            convo = new MessagesPanel(this);
            convoWrap = new FrameLayout(this);
            convoWrap.setBackgroundColor(0xFF000000);
            convoWrap.setClickable(true);
            convoWrap.addView(convo.view(), new FrameLayout.LayoutParams(-1, -1));
        }
        if (convoWrap.getParent() == null) root.addView(convoWrap, new FrameLayout.LayoutParams(-1, -1));
        convo.insets(insetTop, insetBottom);
        convo.onShown();
        convoWrap.setAlpha(0f);
        convoWrap.animate().alpha(1f).setDuration(160).start();
    }

    private void closeConversations() {
        if (convoWrap == null || convoWrap.getParent() == null) return;
        convo.onHidden();
        Ui.hideKb(this);
        root.removeView(convoWrap);
    }

    private View buildHome() {
        int tc = Ui.textColor(this);
        String align = Prefs.s(this, "align");
        int g = "center".equals(align) ? Gravity.CENTER_HORIZONTAL : "right".equals(align) ? Gravity.END : Gravity.START;

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        homeView = col;

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setGravity(g);
        headerRef = header;
        header.addOnLayoutChangeListener((v, x1, x2, x3, x4, x5, x6, x7, x8) -> v.post(this::placeShade));
        clock = date = weather = info = greet = null;
        greetSlot = -1;
        if (Prefs.b(this, "greet_on")) {
            greet = new TextView(this);
            greet.setTextColor(Ui.alpha(tc, 0.7f));
            greet.setTypeface(Ui.font(this));
            greet.setTextSize(Math.max(13, Prefs.i(this, "date_size") - 2));
            greet.setGravity(g);
            LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(-2, -2);
            gp.bottomMargin = dp(6);
            header.addView(greet, gp);
        }
        analog = null;
        lastClock = "";
        clockColor = tc;

        boolean isAnalog = clockStyle.startsWith("analog");
        if (Prefs.b(this, "clock_on") && isAnalog) {
            analog = new AnalogClock(this, "analog".equals(clockStyle), Prefs.b(this, "clock_seconds"), tc, Ui.accent(this));
            analog.setOnClickListener(v -> {
                Ui.haptic(v);
                openClock(v);
            });
            int sz = dp(Prefs.i(this, "clock_size") * 2.2f);
            LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(sz, sz);
            ap.bottomMargin = dp(6);
            header.addView(analog, ap);
        } else if (Prefs.b(this, "clock_on")) {
            clock = new TextView(this);
            clock.setTextColor(tc);
            clock.setTypeface(Ui.font(Prefs.s(this, "clock_font")));
            boolean words = "words".equals(clockStyle);
            clock.setTextSize(words ? Math.max(28, Prefs.i(this, "clock_size") * 0.5f) : Prefs.i(this, "clock_size"));
            if (words) clock.setMaxWidth(getResources().getDisplayMetrics().widthPixels - dp(60));
            clock.setIncludeFontPadding(false);
            clock.setGravity(g);
            clock.setLineSpacing(0, 0.86f);
            clock.setLetterSpacing(-0.02f);
            clock.setOnClickListener(v -> {
                Ui.haptic(v);
                openClock(v);
            });
            header.addView(clock, new LinearLayout.LayoutParams(-2, -2));
        }
        if (Prefs.b(this, "date_on")) {
            date = new TextView(this);
            date.setTextColor(Ui.alpha(tc, 0.85f));
            date.setTypeface(Ui.font(this));
            date.setTextSize(Prefs.i(this, "date_size"));
            date.setLetterSpacing(0.02f);
            date.setGravity(g);
            date.setOnClickListener(v -> {
                Ui.haptic(v);
                openCalendar(v);
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.topMargin = dp(8);
            header.addView(date, p);
        }
        if (Prefs.b(this, "weather_on")) {
            weather = new TextView(this);
            weather.setTextColor(Ui.alpha(tc, 0.7f));
            weather.setTypeface(Ui.font(this));
            weather.setTextSize(Math.max(12, Prefs.i(this, "date_size") - 3));
            weather.setGravity(g);
            weather.setOnClickListener(v -> {
                Ui.haptic(v);
                openWeather(v);
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.topMargin = dp(4);
            header.addView(weather, p);
        }

        if (Prefs.b(this, "info_alarm") || Prefs.b(this, "info_battery")) {
            info = new TextView(this);
            info.setTextColor(Ui.alpha(tc, 0.6f));
            info.setTypeface(Ui.font(this));
            info.setTextSize(Math.max(12, Prefs.i(this, "date_size") - 4));
            info.setGravity(g);
            info.setOnClickListener(v -> {
                Ui.haptic(v);
                openClock(v);
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.topMargin = dp(4);
            header.addView(info, p);
        }

        LinearLayout sc = shortcutsView(g, tc);
        LinearLayout.LayoutParams mw = new LinearLayout.LayoutParams(-1, -2);
        // Prečice (a kod nekih rasporeda i sat) idu u deo koji se skroluje kad sve ne stane na ekran
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setVerticalFadingEdgeEnabled(true);
        scroll.setFadingEdgeLength(dp(28));
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(inner, new android.widget.ScrollView.LayoutParams(-1, -2));
        LinearLayout.LayoutParams fill = new LinearLayout.LayoutParams(-1, 0, 1f);
        switch (Prefs.s(this, "layout")) {
            case "top":
                col.addView(header, mw);
                col.addView(new Space(this), new LinearLayout.LayoutParams(1, dp(44)));
                inner.setGravity(Gravity.TOP);
                inner.addView(sc, new LinearLayout.LayoutParams(-1, -2));
                col.addView(scroll, fill);
                break;
            case "center":
                inner.setGravity(Gravity.CENTER_VERTICAL);
                inner.addView(header, mw);
                inner.addView(new Space(this), new LinearLayout.LayoutParams(1, dp(40)));
                inner.addView(sc, new LinearLayout.LayoutParams(-1, -2));
                col.addView(scroll, fill);
                break;
            case "bottom":
                inner.setGravity(Gravity.BOTTOM);
                inner.addView(header, mw);
                inner.addView(new Space(this), new LinearLayout.LayoutParams(1, dp(36)));
                inner.addView(sc, new LinearLayout.LayoutParams(-1, -2));
                col.addView(scroll, fill);
                break;
            default: // split: sat gore, prečice dole
                col.addView(header, mw);
                inner.setGravity(Gravity.BOTTOM);
                LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
                sp.topMargin = dp(16);
                inner.addView(sc, sp);
                col.addView(scroll, fill);
                break;
        }
        if (Prefs.b(this, "home_google")) {
            // diskretna Google pretraga na dnu: dodir = pretraga, dugi dodir = glasovna
            TextView gs = new TextView(this);
            gs.setText("G   Pretraži Google");
            gs.setTextSize(14);
            gs.setTextColor(Ui.alpha(tc, 0.45f));
            gs.setTypeface(Ui.font(this));
            gs.setGravity(Gravity.CENTER_VERTICAL);
            gs.setPadding(dp(20), 0, dp(20), 0);
            gs.setBackground(Ui.ripple(Ui.outline(0x0DFFFFFF, Ui.alpha(tc, 0.12f), dp(1), dp(50)), dp(50)));
            gs.setOnClickListener(v -> {
                Ui.haptic(v);
                googleSearch(false);
            });
            gs.setOnLongClickListener(v -> {
                Ui.longHaptic(v);
                googleSearch(true);
                return true;
            });
            LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(-1, dp(44));
            gp.topMargin = dp(14);
            col.addView(gs, gp);
        }
        pager.setScrollChild(scroll);
        return col;
    }

    private void googleSearch(boolean voice) {
        String g = "com.google.android.googlequicksearchbox";
        if (voice) {
            Intent v = new Intent("android.speech.action.WEB_SEARCH").setPackage(g);
            if (Apps.start(this, v) || Apps.start(this, new Intent("android.speech.action.WEB_SEARCH"))) return;
        }
        if (Apps.start(this, new Intent("android.search.action.GLOBAL_SEARCH").setPackage(g))) return;
        Apps.start(this, new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/")));
    }

    private LinearLayout shortcutsView(int g, int tc) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(g);
        JSONArray a = Prefs.arr(this, "shortcuts");
        int size = Prefs.i(this, "sc_size"), gap = Prefs.i(this, "sc_gap");
        boolean icons = Prefs.b(this, "sc_icons"), upper = Prefs.b(this, "sc_upper");
        Typeface tf = Ui.font(Prefs.s(this, "sc_font"));
        boolean withDots = Prefs.b(this, "sc_dots");
        dots.clear();
        int shown = 0;
        for (int n = 0; n < a.length(); n++) {
            JSONObject o = a.optJSONObject(n);
            if (o == null) continue;
            final String key = o.optString("k");
            Apps.App app = Apps.find(this, key);
            if (app == null) continue;
            String label = o.optString("l", "");
            if (label.isEmpty()) label = app.label;
            TextView t = new TextView(this);
            t.setText(upper ? label.toUpperCase(Ui.LOCALE) : label);
            if (upper) t.setLetterSpacing(0.08f);
            t.setTextSize(size);
            t.setTextColor(Ui.shortcutColor(this, shown));
            t.setTypeface(tf);
            t.setSingleLine();
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setPadding(dp(6), dp(gap / 2f), dp(6), dp(gap / 2f));
            if (icons) {
                Drawable d = Apps.icon(this, app);
                int s = Math.round(size * getResources().getDisplayMetrics().scaledDensity * 1.25f);
                d.setBounds(0, 0, s, s);
                if (g == Gravity.END) t.setCompoundDrawables(null, null, d, null);
                else t.setCompoundDrawables(d, null, null, null);
                t.setCompoundDrawablePadding(dp(14));
            }
            t.setBackground(Ui.ripple(null, dp(14)));
            t.setOnClickListener(v -> {
                Ui.haptic(v);
                Apps.launch(this, key, v);
            });
            if (withDots) {
                LinearLayout line = new LinearLayout(this);
                line.setOrientation(LinearLayout.HORIZONTAL);
                line.setGravity(Gravity.CENTER_VERTICAL);
                View dot = new View(this);
                dot.setBackground(Ui.oval(Ui.accent(this), 0, 0));
                dot.setVisibility(View.INVISIBLE);
                int ds = dp(Math.max(5, size / 4f));
                LinearLayout.LayoutParams dp_ = new LinearLayout.LayoutParams(ds, ds);
                if (g == Gravity.END) {
                    dp_.rightMargin = dp(2);
                    line.addView(dot, dp_);
                    line.addView(t, new LinearLayout.LayoutParams(-2, -2));
                } else {
                    line.addView(t, new LinearLayout.LayoutParams(-2, -2));
                    dp_.leftMargin = dp(2);
                    line.addView(dot, dp_);
                }
                dots.put(dot, app.pkg);
                box.addView(line, new LinearLayout.LayoutParams(-2, -2));
            } else box.addView(t, new LinearLayout.LayoutParams(-2, -2));
            shown++;
        }
        if (shown == 0) {
            TextView hint = Ui.text(this, "Dugo pritisni ekran da dodaš prečice", 16, Ui.alpha(tc, 0.5f));
            hint.setPadding(dp(6), dp(8), dp(6), dp(8));
            hint.setOnClickListener(v -> openSettings());
            box.addView(hint, new LinearLayout.LayoutParams(-2, -2));
        }
        return box;
    }

    private String themeKey = "";

    private void updateClock() {
        // teme „doba dana“ i „vreme napolju“ menjaju boje — tada iscrtaj ponovo
        String tk = Ui.themeKey(this);
        if (!themeKey.isEmpty() && !tk.equals(themeKey) && resumed) {
            themeKey = tk;
            build();
            return;
        }
        themeKey = tk;
        Date now = new Date();
        if (homeView != null) {
            boolean d = false;
            if (nightDim) {
                int hr = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
                d = hr >= 22 || hr < 6;
            }
            if (d != dimmed) {
                dimmed = d;
                homeView.animate().alpha(d ? 0.45f : 1f).setDuration(600).start();
            }
        }
        if (analog != null) analog.invalidate();
        if (greet != null) {
            int hr = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
            int slot = hr < 5 ? 0 : hr < 10 ? 1 : hr < 12 ? 2 : hr < 17 ? 3 : hr < 19 ? 4 : hr < 22 ? 5 : 6;
            String tip = Prefs.b(this, "weather_tips") ? Weather.tip(this) : "";
            int key = slot * 100 + hr;
            if (key != greetSlot || !tip.equals(greetTip)) {
                greetSlot = key;
                greetTip = tip;
                greet.setText(tip.isEmpty() ? greeting(slot) : greeting(slot) + "\n" + tip);
            }
        }
        if (clock != null && clockFmt != null) {
            String s = "words".equals(clockStyle) ? Ui.cap(words(now)) : clockFmt.format(now);
            if (!s.equals(lastClock)) {
                lastClock = s;
                clock.setText(styled(s));
            }
        }
        if (date != null && dateFmt != null) {
            String k = dateFmt.format(now);
            if (!k.equals(lastDateKey)) {
                lastDateKey = k;
                date.setText(Ui.cap(k));
            }
        }
    }

    private static final String[][] GREET = {
            {"Kasno je — odmori malo", "Noć je, vreme je za san"},
            {"Dobro jutro", "Dobro jutro, srećan dan"},
            {"Lepo prepodne", "Dobar dan"},
            {"Dobar dan", "Prijatno popodne"},
            {"Dobar dan", "Lepo popodne"},
            {"Dobro veče", "Prijatno veče"},
            {"Laku noć — vreme je za spavanje", "Laku noć, odmori se"},
    };

    /** Pozdrav prema dobu dana (varijanta se menja iz dana u dan). */
    private String greeting(int slot) {
        String[] v = GREET[slot];
        String s = v[java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR) % v.length];
        String name = Prefs.s(this, "day_name").trim();
        if (name.isEmpty()) return s;
        int dash = s.indexOf(" — ");
        return dash > 0 ? s.substring(0, dash) + ", " + name + s.substring(dash) : s + ", " + name;
    }

    /** Sati i minuti različito obojeni ili podebljani (zavisno od stila). */
    private CharSequence styled(String s) {
        int cut = 0;
        while (cut < s.length() && Character.isDigit(s.charAt(cut))) cut++;
        if (cut == 0 || cut >= s.length()) return s;
        android.text.SpannableString sp = new android.text.SpannableString(s);
        int f = android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;
        switch (clockStyle) {
            case "bold": {
                // sati uvek primetno deblji od minuta, bez obzira na izabrani font
                String fid = Prefs.s(this, "clock_font");
                boolean sans = !"serif".equals(fid) && !"mono".equals(fid);
                Typeface base = Ui.font(fid);
                Typeface heavy = sans ? Typeface.create("sans-serif-black", Typeface.NORMAL) : Typeface.create(base, Typeface.BOLD);
                Typeface light = sans ? Typeface.create("sans-serif-thin", Typeface.NORMAL) : Typeface.create(base, Typeface.NORMAL);
                sp.setSpan(new TfSpan(heavy), 0, cut, f);
                sp.setSpan(new TfSpan(light), cut, s.length(), f);
                break;
            }
            case "dim":
                sp.setSpan(new android.text.style.ForegroundColorSpan(Ui.alpha(clockColor, 0.4f)), cut, s.length(), f);
                break;
            case "accent":
                sp.setSpan(new android.text.style.ForegroundColorSpan(Ui.accent(this)), cut + 1, s.length(), f);
                break;
            default:
                return s;
        }
        return sp;
    }

    /** Span sa konkretnim fontom (TypefaceSpan(Typeface) postoji tek od Androida 9). */
    private static final class TfSpan extends android.text.style.MetricAffectingSpan {
        private final Typeface tf;

        TfSpan(Typeface tf) {
            this.tf = tf;
        }

        @Override
        public void updateDrawState(android.text.TextPaint p) {
            p.setTypeface(tf);
            p.setFakeBoldText(false);
        }

        @Override
        public void updateMeasureState(android.text.TextPaint p) {
            p.setTypeface(tf);
        }
    }

    private static final String[] HOURS = {"dvanaest", "jedan", "dva", "tri", "četiri", "pet", "šest", "sedam", "osam",
            "devet", "deset", "jedanaest", "dvanaest"};

    /** Sat rečima, zaokruženo na 5 minuta: „pola tri“, „deset do pet“… */
    static String words(Date d) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTime(d);
        int m = Math.round(c.get(java.util.Calendar.MINUTE) / 5f) * 5;
        int h = c.get(java.util.Calendar.HOUR);
        if (m == 60) {
            m = 0;
            h++;
        }
        String now = HOURS[h % 12], next = HOURS[(h + 1) % 12];
        switch (m) {
            case 0: return "tačno " + now;
            case 5: return now + " i pet";
            case 10: return now + " i deset";
            case 15: return now + " i petnaest";
            case 20: return now + " i dvadeset";
            case 25: return "pet do pola " + next;
            case 30: return "pola " + next;
            case 35: return "pola " + next + " i pet";
            case 40: return "dvadeset do " + next;
            case 45: return "petnaest do " + next;
            case 50: return "deset do " + next;
            default: return "pet do " + next;
        }
    }

    /** Sledeći alarm i baterija — mali red ispod prognoze. */
    private void updateInfo() {
        if (info == null) return;
        StringBuilder sb = new StringBuilder();
        if (Prefs.b(this, "info_alarm")) {
            android.app.AlarmManager am = (android.app.AlarmManager) getSystemService(ALARM_SERVICE);
            android.app.AlarmManager.AlarmClockInfo ac = am == null ? null : am.getNextAlarmClock();
            if (ac != null) {
                long t = ac.getTriggerTime();
                boolean h24 = Prefs.b(this, "clock_24");
                String hm = new SimpleDateFormat(h24 ? "HH:mm" : "h:mm a", h24 ? Ui.LOCALE : Locale.US).format(new Date(t));
                java.util.Calendar a = java.util.Calendar.getInstance(), b = java.util.Calendar.getInstance();
                b.setTimeInMillis(t);
                String day;
                if (a.get(java.util.Calendar.DAY_OF_YEAR) == b.get(java.util.Calendar.DAY_OF_YEAR)
                        && a.get(java.util.Calendar.YEAR) == b.get(java.util.Calendar.YEAR)) day = "";
                else if (t - System.currentTimeMillis() < 36L * 3600 * 1000) day = "sutra ";
                else day = new SimpleDateFormat("EEE ", Ui.LOCALE).format(new Date(t));
                sb.append("Alarm ").append(day).append(hm);
            }
        }
        if (Prefs.b(this, "info_battery") && battery >= 0) {
            if (sb.length() > 0) sb.append("  ·  ");
            sb.append(battery).append('%');
            if (charging) sb.append(battery >= 100 ? " · puna" : " · puni se");
        }
        info.setText(sb);
        info.setVisibility(sb.length() == 0 ? View.GONE : View.VISIBLE);
    }

    /** Tačkica pored prečice kad aplikacija ima obaveštenje. */
    private void updateDots() {
        if (dots.isEmpty()) return;
        java.util.HashSet<String> pk = new java.util.HashSet<>();
        for (NotifService.Item it : NotifService.items) pk.add(it.pkg);
        for (java.util.Map.Entry<View, String> e : dots.entrySet())
            e.getKey().setVisibility(pk.contains(e.getValue()) ? View.VISIBLE : View.INVISIBLE);
    }

    private void showWeather() {
        if (bg != null) bg.invalidate();
        if (leftSide instanceof SearchPanel) ((SearchPanel) leftSide).showWeather();
        if (rightSide instanceof SearchPanel) ((SearchPanel) rightSide).showWeather();
        if (weather == null) return;
        String s = Weather.line(this);
        weather.setText(s);
        weather.setVisibility(s.isEmpty() ? View.GONE : View.VISIBLE);
    }

    void refreshWeather(boolean force) {
        Weather.refresh(this, force, () -> ui.post(this::showWeather));
    }

    private void onNotifs() {
        // dok je ekran u pozadini ništa se ne iscrtava — osveži tek kad se vratiš
        if (!resumed) {
            notifsPending = true;
            return;
        }
        notifsPending = false;
        updateDots();
        if (leftSide != null) leftSide.onNotifs();
        if (rightSide != null) rightSide.onNotifs();
        if (convo != null && convoWrap.getParent() != null) convo.onNotifs();
    }

    // ======================================================================
    // Radnje
    // ======================================================================

    /** Ponovo iscrta početni ekran posle izmene (npr. dodata prečica). */
    void onResumeRebuild() {
        build();
    }

    void openSettings() {
        Apps.start(this, new Intent(this, SettingsActivity.class));
    }

    void openDrawer(boolean keyboard) {
        if (pager.page() != 1) pager.jumpHome();
        drawer.open(keyboard);
    }

    void openClock(View v) {
        String k = Prefs.s(this, "clock_app");
        if (!k.isEmpty() && Apps.launch(this, k, v)) return;
        if (!Apps.start(this, new Intent(AlarmClock.ACTION_SHOW_ALARMS)))
            Toast.makeText(this, "Aplikacija za sat nije pronađena", Toast.LENGTH_SHORT).show();
    }

    void openCalendar(View v) {
        String k = Prefs.s(this, "date_app");
        if (!k.isEmpty() && Apps.launch(this, k, v)) return;
        Intent g = getPackageManager().getLaunchIntentForPackage("com.google.android.calendar");
        if (g != null && Apps.start(this, g)) return;
        Uri.Builder b = CalendarContract.CONTENT_URI.buildUpon().appendPath("time");
        ContentUris.appendId(b, System.currentTimeMillis());
        if (!Apps.start(this, new Intent(Intent.ACTION_VIEW).setData(b.build())))
            Toast.makeText(this, "Kalendar nije pronađen", Toast.LENGTH_SHORT).show();
    }

    void openWeather(View v) {
        String k = Prefs.s(this, "weather_app");
        if (!k.isEmpty() && Apps.launch(this, k, v)) return;
        List<String> days = Weather.days(this);
        String place = Weather.place(this);
        android.app.AlertDialog.Builder b = Pickers.dialog(this)
                .setTitle(place.isEmpty() ? "Vremenska prognoza" : place)
                .setPositiveButton("Osveži", (d, w) -> refreshWeather(true))
                .setNegativeButton("Zatvori", null);
        if (days.isEmpty()) b.setMessage(Weather.line(this).isEmpty() ? "Prognoza se učitava…" : Weather.line(this));
        else b.setItems(days.toArray(new String[0]), null);
        b.show();
    }

    private void gesture(String key, View from) {
        String id = Prefs.s(this, key);
        if ("none".equals(id)) return;
        Ui.haptic(pager);
        Actions.run(this, id, Prefs.s(this, key + "_app"), from);
    }

    // ======================================================================
    // Pager.Listener
    // ======================================================================

    @Override
    public void onVertical(boolean up) {
        if (!up && Prefs.b(this, "g_down_split")) {
            // leva polovina → obaveštenja, desna → brza podešavanja
            Ui.haptic(pager);
            Actions.run(this, pager.startFrac < 0.5f ? "notifications" : "quick", "", null);
            return;
        }
        gesture(up ? "g_up" : "g_down", null);
    }

    @Override
    public void onSideAction(boolean leftSideAction) {
        gesture(leftSideAction ? "g_left" : "g_right", null);
    }

    @Override
    public void onDoubleTap() {
        gesture("g_double", null);
    }

    @Override
    public void onLongPress() {
        Ui.longHaptic(pager);
        String[] items = {"Podešavanja pokretača", "Podešavanja telefona"};
        Pickers.dialog(this).setItems(items, (d, w) -> {
            if (w == 1) Apps.start(this, new Intent(android.provider.Settings.ACTION_SETTINGS));
            else openSettings();
        }).show();
    }

    @Override
    public void onPage(int page) {
        if (page == 0 && leftSide != null) leftSide.onShown();
        else if (leftSide != null) leftSide.onHidden();
        if (page == 2 && rightSide != null) rightSide.onShown();
        else if (rightSide != null) rightSide.onHidden();
        if (page == 1) Ui.hideKb(this);
        restartTick();
    }

    @Override
    public void onPos(float pos) {
        pagerF = Math.min(1f, Math.abs(1f - pos));
        updateScrim();
    }

    void setDrawerF(float f) {
        drawerF = f;
        if (f <= 0f || f >= 1f) restartTick();
        updateScrim();
    }

    /** Tamna traka iza sata/datuma, da se sat ne gubi na živoj pozadini. */
    private void placeShade() {
        int pct = Prefs.i(this, "bg_shade");
        if (shade == null || headerRef == null || pct <= 0 || headerRef.getHeight() == 0) {
            if (shade != null) shade.setVisibility(View.GONE);
            return;
        }
        int[] h = new int[2], r = new int[2];
        headerRef.getLocationInWindow(h);
        root.getLocationInWindow(r);
        int top = h[1] - r[1], bottom = top + headerRef.getHeight();
        int a = Math.round(255 * Math.min(90, pct) / 100f);
        int dark = Color.argb(a, 0, 0, 0), none = Color.argb(0, 0, 0, 0);
        GradientDrawable gd;
        int from;
        if (top < dp(160)) {
            from = 0;
            gd = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{dark, dark, none});
        } else {
            from = Math.max(0, top - dp(56));
            gd = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{none, dark, none});
        }
        int to = Math.min(root.getHeight(), bottom + dp(72));
        shade.setBackground(gd);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) shade.getLayoutParams();
        lp.topMargin = from;
        lp.height = Math.max(0, to - from);
        shade.setLayoutParams(lp);
        shade.setVisibility(View.VISIBLE);
    }

    private void updateScrim() {
        float f = Math.max(pagerF, drawerF);
        // početni ekran se ne sme videti ispod liste aplikacija
        pager.setAlpha(1f - drawerF);
        pager.setVisibility(drawerF >= 0.999f ? View.INVISIBLE : View.VISIBLE);
        scrim.setAlpha(Math.max(f * (blur ? 0.45f : 0.6f), drawerF * 0.85f));
        if (shade != null) shade.setAlpha(1f - f);
        if (blur) bg.setBlur(f * dp(28));
    }

    int dp(float v) {
        return Ui.dp(this, v);
    }

    static void removeFromParent(View v) {
        if (v != null && v.getParent() instanceof ViewGroup) ((ViewGroup) v.getParent()).removeView(v);
    }
}
