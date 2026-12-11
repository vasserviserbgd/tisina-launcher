package rs.tisina.launcher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.net.Uri;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.animation.PathInterpolator;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

/** Lista svih aplikacija (prevlačenje nagore). */
final class AppDrawer extends FrameLayout {
    private final MainActivity a;
    private final LinearLayout box;
    private final EditText search;
    private final TextView count;
    private final ListView list;
    private final IndexBar index;
    private final TextView bubble;
    private final Adapter adapter = new Adapter();
    private List<Apps.App> visible = new ArrayList<>();
    private List<Apps.App> shown = new ArrayList<>();
    private boolean open, icons;
    private int textSize, tc;
    private float downY;

    @SuppressLint("ClickableViewAccessibility")
    AppDrawer(MainActivity act) {
        super(act);
        a = act;
        setVisibility(GONE);
        setClickable(true);
        box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        addView(box, new LayoutParams(-1, -1));

        LinearLayout top = new LinearLayout(a);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        search = new EditText(a);
        search.setHint("Pretraži aplikacije");
        search.setSingleLine();
        search.setTextSize(17);
        search.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        search.setPadding(a.dp(20), a.dp(14), a.dp(20), a.dp(14));
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {
            }

            @Override
            public void onTextChanged(CharSequence s, int st, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                filter();
            }
        });
        search.setOnEditorActionListener((v, id, e) -> {
            if (!shown.isEmpty()) launch(shown.get(0), null);
            return true;
        });
        top.addView(search, new LinearLayout.LayoutParams(0, -2, 1f));
        count = new TextView(a);
        count.setTextSize(12);
        count.setPadding(a.dp(12), 0, a.dp(4), 0);
        top.addView(count);
        box.addView(top, new LinearLayout.LayoutParams(-1, -2));

        list = new ListView(a);
        list.setDivider(null);
        list.setSelector(android.R.color.transparent);
        list.setVerticalScrollBarEnabled(false);
        list.setFastScrollEnabled(false);
        list.setClipToPadding(false);
        list.setOverScrollMode(OVER_SCROLL_NEVER);
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> {
            Ui.haptic(v);
            launch(shown.get(pos), v);
        });
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            Ui.longHaptic(v);
            menu(shown.get(pos), v);
            return true;
        });
        list.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downY = e.getY();
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (list.canScrollVertically(-1)) downY = e.getY();
                    else if (e.getY() - downY > a.dp(110)) {
                        close();
                        return true;
                    }
                    break;
                default:
                    break;
            }
            return false;
        });
        FrameLayout wrap = new FrameLayout(a);
        FrameLayout.LayoutParams listLp = new FrameLayout.LayoutParams(-1, -1);
        listLp.rightMargin = a.dp(26);
        wrap.addView(list, listLp);
        index = new IndexBar(a);
        wrap.addView(index, new FrameLayout.LayoutParams(a.dp(30), -1, Gravity.END));
        bubble = new TextView(a);
        bubble.setGravity(Gravity.CENTER);
        bubble.setTextSize(34);
        bubble.setAlpha(0f);
        bubble.setVisibility(GONE);
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(a.dp(76), a.dp(76), Gravity.CENTER);
        wrap.addView(bubble, bp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1f);
        lp.topMargin = a.dp(6);
        box.addView(wrap, lp);
        // polje za pretragu ne dobija fokus samo od sebe — tastatura se otvara tek na dodir
        box.setFocusable(true);
        box.setFocusableInTouchMode(true);
    }

    void insets(int top, int bottom) {
        box.setPadding(a.dp(18), top + a.dp(14), a.dp(18), 0);
        list.setPadding(0, a.dp(6), 0, bottom + a.dp(20));
        index.setPadding(0, a.dp(8), 0, bottom + a.dp(20));
    }

    void reload() {
        icons = Prefs.b(a, "drawer_icons");
        textSize = Prefs.i(a, "drawer_size");
        tc = Ui.textColor(a);
        search.setTextColor(tc);
        search.setHintTextColor(Ui.alpha(tc, 0.45f));
        search.setTypeface(Ui.font(a));
        search.setBackground(Ui.round(0x1AFFFFFF, a.dp(50)));
        count.setTextColor(Ui.alpha(tc, 0.4f));
        bubble.setTextColor(tc);
        bubble.setTypeface(Ui.font(a));
        bubble.setBackground(Ui.oval(Ui.alpha(Ui.accent(a), 0.92f), 0, 0));
        visible = Apps.visible(a);
        filter();
    }

    private void filter() {
        String q = search.getText().toString();
        if (q.trim().isEmpty()) shown = new ArrayList<>(visible);
        else shown = Apps.search(Apps.all(a), q); // pri pretrazi se vide i skrivene
        count.setText(String.valueOf(shown.size()));
        adapter.notifyDataSetChanged();
        index.setLetters(q.trim().isEmpty() ? letters(shown) : new LinkedHashMap<>());
    }

    boolean isOpen() {
        return open;
    }

    void open(boolean keyboard) {
        if (open) return;
        open = true;
        if (visible.isEmpty()) reload();
        search.setText("");
        search.clearFocus();
        box.requestFocus();
        list.setSelection(0);
        setVisibility(VISIBLE);
        boolean anim = Prefs.b(a, "anim");
        setTranslationY(anim ? a.dp(48) : 0);
        setScaleX(anim ? 0.97f : 1f);
        setScaleY(anim ? 0.97f : 1f);
        setAlpha(anim ? 0f : 1f);
        animate().cancel();
        animate().translationY(0).scaleX(1f).scaleY(1f).alpha(1f).setDuration(anim ? 300 : 0).setInterpolator(EMPH)
                .setUpdateListener(v -> a.setDrawerF(v.getAnimatedFraction()))
                .withEndAction(() -> a.setDrawerF(1f)).start();
        // tastatura samo ako je uključena u podešavanjima; inače se otvara dodirom na polje za pretragu
        if (Prefs.b(a, "drawer_kb")) Ui.showKb(search);
    }

    void close() {
        if (!open) return;
        open = false;
        Ui.hideKb(a);
        boolean anim = Prefs.b(a, "anim");
        animate().cancel();
        animate().translationY(a.dp(48)).scaleX(0.97f).scaleY(0.97f).alpha(0f).setDuration(anim ? 200 : 0).setInterpolator(ACCEL)
                .setUpdateListener(v -> a.setDrawerF(1f - v.getAnimatedFraction()))
                .withEndAction(() -> {
                    setVisibility(GONE);
                    a.setDrawerF(0f);
                }).start();
    }

    void closeNow() {
        open = false;
        animate().cancel();
        setVisibility(GONE);
        setScaleX(1f);
        setScaleY(1f);
        a.setDrawerF(0f);
        search.setText("");
    }

    private static final PathInterpolator EMPH = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final PathInterpolator ACCEL = new PathInterpolator(0.3f, 0f, 0.8f, 0.15f);

    /** Prvo slovo → prva aplikacija na tom slovu (Č, Ć, Š, Ž, Đ i DŽ kao posebna slova). */
    private static LinkedHashMap<String, Integer> letters(List<Apps.App> apps) {
        LinkedHashMap<String, Integer> m = new LinkedHashMap<>();
        for (int i = 0; i < apps.size(); i++) {
            String l = letter(apps.get(i).label);
            if (!m.containsKey(l)) m.put(l, i);
        }
        return m;
    }

    private static String letter(String label) {
        if (label == null || label.isEmpty()) return "#";
        String u = label.trim().toUpperCase(Ui.LOCALE);
        if (u.isEmpty()) return "#";
        if (u.startsWith("DŽ")) return "DŽ";
        int cp = u.codePointAt(0);
        if (!Character.isLetter(cp)) return "#";
        return new String(Character.toChars(cp));
    }

    private void jump(String l, int pos) {
        list.setSelectionFromTop(pos, 0);
        bubble.setText(l);
        if (bubble.getVisibility() != VISIBLE) {
            bubble.setVisibility(VISIBLE);
            bubble.setScaleX(0.6f);
            bubble.setScaleY(0.6f);
        }
        bubble.animate().cancel();
        bubble.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(0).setDuration(120).setInterpolator(EMPH).withEndAction(null).start();
    }

    private void jumpEnd() {
        bubble.animate().cancel();
        bubble.animate().alpha(0f).scaleX(0.8f).scaleY(0.8f).setStartDelay(250).setDuration(180)
                .withEndAction(() -> bubble.setVisibility(GONE)).start();
    }

    /** Uska traka sa slovima uz desnu ivicu: dodir ili prevlačenje skače na to slovo. */
    private final class IndexBar extends View {
        private final ArrayList<String> keys = new ArrayList<>();
        private final ArrayList<Integer> pos = new ArrayList<>();
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int active = -1;

        IndexBar(Context c) {
            super(c);
            p.setTextAlign(Paint.Align.CENTER);
        }

        void setLetters(LinkedHashMap<String, Integer> m) {
            keys.clear();
            pos.clear();
            for (java.util.Map.Entry<String, Integer> e : m.entrySet()) {
                keys.add(e.getKey());
                pos.add(e.getValue());
            }
            setVisibility(keys.size() > 1 ? VISIBLE : GONE);
            invalidate();
        }

        private int at(float y) {
            int top = getPaddingTop(), h = getHeight() - top - getPaddingBottom();
            if (keys.isEmpty() || h <= 0) return -1;
            int i = (int) ((y - top) / h * keys.size());
            return Math.max(0, Math.min(keys.size() - 1, i));
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_MOVE: {
                    getParent().requestDisallowInterceptTouchEvent(true);
                    if (search.hasFocus()) Ui.hideKb(a);
                    int i = at(e.getY());
                    if (i >= 0 && i != active) {
                        active = i;
                        Ui.haptic(this);
                        jump(keys.get(i), pos.get(i));
                        invalidate();
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    active = -1;
                    invalidate();
                    jumpEnd();
                    return true;
                default:
                    return true;
            }
        }

        @Override
        protected void onDraw(Canvas c) {
            int n = keys.size();
            if (n == 0) return;
            int top = getPaddingTop(), h = getHeight() - top - getPaddingBottom();
            float step = (float) h / n;
            float size = Math.min(step * 0.78f, a.dp(13));
            p.setTextSize(size);
            p.setTypeface(Ui.font(a));
            for (int i = 0; i < n; i++) {
                boolean on = i == active;
                p.setColor(on ? Ui.accent(a) : Ui.alpha(tc, 0.55f));
                p.setFakeBoldText(on);
                float y = top + step * i + step / 2f + size / 3f;
                c.drawText(keys.get(i), getWidth() / 2f, y, p);
            }
        }
    }

    private void launch(Apps.App app, View v) {
        Apps.launch(a, app.key(), v);
        postDelayed(this::closeNow, 350);
    }

    private void menu(final Apps.App app, View anchor) {
        PopupMenu pm = new PopupMenu(a, anchor, Gravity.END);
        boolean has = Prefs.hasShortcut(a, app.key());
        Set<String> hidden = Prefs.set(a, "hidden");
        final boolean isHidden = hidden.contains(app.key());
        pm.getMenu().add(0, 1, 0, has ? "Ukloni sa početnog ekrana" : "Dodaj na početni ekran");
        pm.getMenu().add(0, 2, 1, isHidden ? "Prikaži u listi" : "Sakrij iz liste");
        if (app.isShortcut()) {
            pm.getMenu().add(0, 5, 2, "Ukloni prečicu");
        } else {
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
                    Set<String> h = Prefs.set(a, "hidden");
                    if (isHidden) h.remove(app.key());
                    else h.add(app.key());
                    Prefs.putSet(a, "hidden", h);
                    reload();
                    return true;
                case 3:
                    Apps.start(a, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + app.pkg)));
                    return true;
                case 4:
                    Apps.start(a, new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + app.pkg)));
                    return true;
                case 5:
                    if (Prefs.hasShortcut(a, app.key())) Prefs.removeShortcut(a, app.key());
                    if (Apps.unpin(a, app)) Toast.makeText(a, "Prečica je uklonjena", Toast.LENGTH_SHORT).show();
                    else Toast.makeText(a, "Prečica nije uklonjena", Toast.LENGTH_SHORT).show();
                    visible = Apps.visible(a);
                    filter();
                    a.onResumeRebuild();
                    return true;
                default:
                    return false;
            }
        });
        pm.show();
    }

    private final class Adapter extends BaseAdapter {
        @Override
        public int getCount() {
            return shown.size();
        }

        @Override
        public Object getItem(int p) {
            return shown.get(p);
        }

        @Override
        public long getItemId(int p) {
            return p;
        }

        @Override
        public View getView(int p, View cv, ViewGroup parent) {
            LinearLayout row;
            ImageView ic;
            TextView tv;
            if (cv == null) {
                row = new LinearLayout(a);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(a.dp(10), a.dp(9), a.dp(10), a.dp(9));
                row.setBackground(Ui.ripple(null, a.dp(16)));
                ic = new ImageView(a);
                LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(a.dp(38), a.dp(38));
                ip.rightMargin = a.dp(16);
                row.addView(ic, ip);
                tv = new TextView(a);
                tv.setSingleLine();
                tv.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(tv, new LinearLayout.LayoutParams(0, -2, 1f));
                row.setTag(new Object[]{ic, tv});
            } else {
                row = (LinearLayout) cv;
                Object[] h = (Object[]) row.getTag();
                ic = (ImageView) h[0];
                tv = (TextView) h[1];
            }
            Apps.App app = shown.get(p);
            tv.setText(app.label);
            tv.setTextSize(textSize);
            tv.setTextColor(tc);
            tv.setTypeface(Ui.font(a));
            if (icons) {
                ic.setVisibility(VISIBLE);
                ic.setImageDrawable(Apps.icon(a, app));
            } else {
                ic.setVisibility(GONE);
            }
            return row;
        }
    }
}
