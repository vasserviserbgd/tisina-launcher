package rs.tisina.launcher;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Razgovori: sve poruke (SMS, Viber, WhatsApp, Messenger…) spojene po osobi.
 * Lista osoba → razgovor sa poljem za pisanje i izborom kanala.
 */
final class MessagesPanel implements MainActivity.Side {
    private final MainActivity a;
    private final int tc, ac;
    private final LinearLayout root;

    // lista
    private final ScrollView listScroll;
    private final LinearLayout listCol, list;
    private final EditText search;

    // razgovor
    private final LinearLayout threadBox, msgs;
    private final ScrollView threadScroll;
    private final TextView tName, tCall, chan;
    private final EditText compose;
    private String curKey, curName, curNumber, curPkg;

    private int insTop, insBottom;

    MessagesPanel(MainActivity act) {
        a = act;
        tc = Ui.textColor(a);
        ac = Ui.accent(a);
        root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);

        // ---------- lista ----------
        listScroll = new ScrollView(a);
        listScroll.setVerticalScrollBarEnabled(false);
        listScroll.setClipToPadding(false);
        listScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        listCol = new LinearLayout(a);
        listCol.setOrientation(LinearLayout.VERTICAL);
        listScroll.addView(listCol, new ScrollView.LayoutParams(-1, -2));
        LinearLayout th = new LinearLayout(a);
        th.setOrientation(LinearLayout.HORIZONTAL);
        th.setGravity(Gravity.CENTER_VERTICAL);
        th.setPadding(0, 0, 0, a.dp(10));
        TextView title = Ui.text(a, "Razgovori", 28, tc);
        title.setTypeface(Ui.font(a));
        title.setPadding(a.dp(4), 0, a.dp(4), 0);
        th.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView nw = Ui.text(a, "+ Nova poruka", 14, ac);
        nw.setPadding(a.dp(14), a.dp(8), a.dp(14), a.dp(8));
        nw.setBackground(Ui.ripple(Ui.round(0x14FFFFFF, a.dp(50)), a.dp(50)));
        nw.setOnClickListener(v -> {
            Ui.haptic(v);
            newMessage();
        });
        th.addView(nw);
        listCol.addView(th);
        search = new EditText(a);
        search.setHint("Traži osobu ili započni razgovor…");
        search.setSingleLine();
        search.setTextSize(15);
        search.setTextColor(tc);
        search.setHintTextColor(Ui.alpha(tc, 0.45f));
        search.setBackground(Ui.round(0x1AFFFFFF, a.dp(50)));
        search.setPadding(a.dp(18), a.dp(11), a.dp(18), a.dp(11));
        search.addTextChangedListener(watcher(this::renderList));
        listCol.addView(search, new LinearLayout.LayoutParams(-1, -2));
        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = a.dp(12);
        listCol.addView(list, lp);

        // ---------- razgovor ----------
        threadBox = new LinearLayout(a);
        threadBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout head = new LinearLayout(a);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = pill("‹", 22);
        back.setOnClickListener(v -> closeThread());
        head.addView(back, new LinearLayout.LayoutParams(a.dp(44), a.dp(40)));
        tName = Ui.text(a, "", 20, tc);
        tName.setTypeface(Ui.font(a));
        tName.setSingleLine();
        tName.setEllipsize(TextUtils.TruncateAt.END);
        tName.setPadding(a.dp(12), 0, a.dp(8), 0);
        head.addView(tName, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView read = pill("✓", 16);
        read.setContentDescription("Označi kao pročitano");
        read.setOnClickListener(v -> {
            Ui.haptic(v);
            for (NotifService.Item it : Convos.activeFor(curKey)) NotifService.markRead(a, it);
            Toast.makeText(a, "Označeno kao pročitano", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(a.dp(44), a.dp(40));
        rp.rightMargin = a.dp(8);
        head.addView(read, rp);
        TextView del = pill("🗑", 16);
        del.setContentDescription("Obriši razgovor");
        del.setOnClickListener(v -> {
            Ui.haptic(v);
            final String k = curKey;
            confirm("Obrisati razgovor?", curName + " — poruke nestaju odavde. SMS poruke ostaju u telefonu. "
                    + "Nove poruke ponovo otvaraju razgovor.", () -> {
                Convos.clear(a, k);
                closeThread();
            });
        });
        LinearLayout.LayoutParams dp2 = new LinearLayout.LayoutParams(a.dp(44), a.dp(40));
        dp2.rightMargin = a.dp(8);
        head.addView(del, dp2);
        tCall = pill("☎", 16);
        tCall.setOnClickListener(v -> {
            if (curNumber != null) Apps.start(a, new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(curNumber))));
        });
        head.addView(tCall, new LinearLayout.LayoutParams(a.dp(44), a.dp(40)));
        threadBox.addView(head, new LinearLayout.LayoutParams(-1, -2));

        threadScroll = new ScrollView(a);
        threadScroll.setVerticalScrollBarEnabled(false);
        threadScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        threadScroll.setFillViewport(true);
        msgs = new LinearLayout(a);
        msgs.setOrientation(LinearLayout.VERTICAL);
        msgs.setGravity(Gravity.BOTTOM);
        msgs.setPadding(0, a.dp(8), 0, a.dp(8));
        threadScroll.addView(msgs, new ScrollView.LayoutParams(-1, -1));
        threadBox.addView(threadScroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.BOTTOM);
        chan = Ui.text(a, "", 13, ac);
        chan.setGravity(Gravity.CENTER);
        chan.setSingleLine();
        chan.setPadding(a.dp(12), 0, a.dp(12), 0);
        chan.setBackground(Ui.ripple(Ui.round(0x1AFFFFFF, a.dp(50)), a.dp(50)));
        chan.setOnClickListener(this::pickChannel);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, a.dp(46));
        cp.rightMargin = a.dp(8);
        bar.addView(chan, cp);
        compose = new EditText(a);
        compose.setHint("Poruka…");
        compose.setTextSize(16);
        compose.setTextColor(tc);
        compose.setHintTextColor(Ui.alpha(tc, 0.45f));
        compose.setMaxLines(5);
        compose.setMinHeight(a.dp(46));
        compose.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        compose.setBackground(Ui.round(0x1AFFFFFF, a.dp(23)));
        compose.setPadding(a.dp(16), a.dp(11), a.dp(16), a.dp(11));
        bar.addView(compose, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView send = Ui.text(a, "➤", 18, 0xFF000000);
        send.setGravity(Gravity.CENTER);
        send.setBackground(Ui.ripple(Ui.oval(ac, 0, 0), a.dp(23)));
        send.setOnClickListener(v -> send());
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(a.dp(46), a.dp(46));
        sp.leftMargin = a.dp(8);
        bar.addView(send, sp);
        threadBox.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        root.addView(listScroll, new LinearLayout.LayoutParams(-1, -1));
        renderList();
    }

    private void newMessage() {
        search.setText("");
        search.setHint("Upiši ime ili broj telefona…");
        Ui.showKb(search);
    }

    private TextView pill(String s, int sp) {
        TextView t = Ui.text(a, s, sp, tc);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.ripple(Ui.round(0x14FFFFFF, a.dp(50)), a.dp(50)));
        return t;
    }

    private static TextWatcher watcher(Runnable r) {
        return new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {
            }

            @Override
            public void onTextChanged(CharSequence s, int st, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                r.run();
            }
        };
    }

    @Override
    public View view() {
        return root;
    }

    @Override
    public void insets(int top, int bottom) {
        insTop = top;
        insBottom = bottom;
        listScroll.setPadding(a.dp(18), top + a.dp(18), a.dp(18), bottom + a.dp(28));
        threadBox.setPadding(a.dp(14), top + a.dp(12), a.dp(14), bottom + a.dp(12));
    }

    @Override
    public void refresh() {
        update();
    }

    @Override
    public void onNotifs() {
        update();
    }

    @Override
    public void onShown() {
        update();
    }

    @Override
    public void onHidden() {
        View f = a.getCurrentFocus();
        if (f == compose || f == search) Ui.hideKb(a);
    }

    @Override
    public void tick() {
    }

    /** Nazad: iz razgovora u listu. Vraća false ako je već na listi. */
    boolean back() {
        if (curKey == null) return false;
        closeThread();
        return true;
    }

    private void update() {
        if (curKey != null) renderThread(false);
        else renderList();
    }

    // ======================= lista =======================

    private void renderList() {
        list.removeAllViews();
        boolean notif = NotifService.enabled(a), sms = Convos.canSms(a);
        if (!notif) list.addView(Rows.hint(a, "Uključi pristup obaveštenjima da se ovde skupljaju poruke iz Vibera, WhatsAppa, Messengera… "
                + "Ako je opcija siva: Informacije o aplikaciji → ⋮ → Dozvoli ograničena podešavanja.", v -> NotifService.openSettings(a)), Rows.gap(a, 8));
        if (!sms || a.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED)
            list.addView(Rows.hint(a, "Dozvoli SMS i kontakte da ovde vidiš i šalješ SMS poruke i da se razgovori spoje po imenu.",
                    v -> a.requestPermissions(new String[]{Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS,
                            Manifest.permission.READ_CONTACTS}, 13)), Rows.gap(a, 8));

        String q = search.getText().toString().trim();
        String nq = Convos.key(q);
        List<Convos.Conv> all = Convos.list(a);
        LinkedHashSet<String> shownKeys = new LinkedHashSet<>();
        int n = 0;
        for (Convos.Conv cv : all) {
            if (!q.isEmpty() && !Convos.key(cv.name).contains(nq) && !cv.key.contains(nq)) continue;
            list.addView(convRow(cv), Rows.gap(a, 4));
            shownKeys.add(cv.key);
            if (++n >= 80) break;
        }
        // upisan broj telefona → nova poruka na taj broj
        if (q.matches("[+0-9 ()/-]{3,}")) {
            list.addView(Rows.header(a, "Novi razgovor", null, null));
            final String num = q.replaceAll("[ ()/-]", "");
            String nm = Convos.nameFor(a, num);
            LinearLayout r = simpleRow(nm != null ? nm : num, nm != null ? num : "Nova poruka na ovaj broj");
            r.setOnClickListener(v -> openThread(nm != null ? Convos.key(nm) : Convos.key(num), nm != null ? nm : num, num));
            list.addView(r, Rows.gap(a, 4));
        }
        if (!q.isEmpty() && q.length() >= 2 && !q.matches("[+0-9 ()/-]+")) {
            boolean head = false;
            for (String[] ct : Convos.contacts(a, q)) {
                if (shownKeys.contains(Convos.key(ct[0]))) continue;
                if (!head) {
                    list.addView(Rows.header(a, "Novi razgovor", null, null));
                    head = true;
                }
                final String name = ct[0], num = ct[1];
                LinearLayout r = simpleRow(name, num);
                r.setOnClickListener(v -> openThread(Convos.key(name), name, num));
                list.addView(r, Rows.gap(a, 4));
            }
        }
        if (n == 0 && q.isEmpty())
            list.addView(Rows.empty(a, "Još nema razgovora. Nove poruke iz Vibera, WhatsAppa i Messengera skupljaju se ovde od sada."));
    }

    private View avatar(String name, boolean unread) {
        String ini = name == null || name.trim().isEmpty() ? "?" : name.trim().substring(0, 1).toUpperCase(Ui.LOCALE);
        TextView t = Ui.text(a, ini, 18, tc);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.oval(Ui.alpha(ac, unread ? 0.45f : 0.2f), 0, 0));
        return t;
    }

    private LinearLayout simpleRow(String title, String sub) {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(a.dp(8), a.dp(10), a.dp(8), a.dp(10));
        r.setBackground(Ui.ripple(null, a.dp(18)));
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(a.dp(46), a.dp(46));
        ap.rightMargin = a.dp(14);
        r.addView(avatar(title, false), ap);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(a, title, 16, tc);
        t.setSingleLine();
        t.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(t);
        if (sub != null) col.addView(Ui.text(a, sub, 13, Ui.alpha(tc, 0.55f)));
        r.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        return r;
    }

    private View convRow(final Convos.Conv cv) {
        boolean unread = cv.unread > 0;
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(a.dp(8), a.dp(10), a.dp(8), a.dp(10));
        r.setBackground(Ui.ripple(null, a.dp(18)));
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(a.dp(46), a.dp(46));
        ap.rightMargin = a.dp(14);
        r.addView(avatar(cv.name, unread), ap);

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout top = new LinearLayout(a);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView nm = Ui.text(a, cv.name, 16, tc);
        nm.setTypeface(Typeface.create(unread ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        nm.setSingleLine();
        nm.setEllipsize(TextUtils.TruncateAt.END);
        top.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView tm = Ui.text(a, Rows.ago(cv.lastTime), 12, unread ? ac : Ui.alpha(tc, 0.45f));
        top.addView(tm);
        col.addView(top);

        LinearLayout bottom = new LinearLayout(a);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        if (!Convos.SMS.equals(cv.lastPkg)) {
            ImageView ic = new ImageView(a);
            ic.setImageDrawable(Apps.appIcon(a, cv.lastPkg));
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(a.dp(15), a.dp(15));
            ip.rightMargin = a.dp(6);
            bottom.addView(ic, ip);
        } else {
            TextView s = Ui.text(a, "SMS", 10, Ui.alpha(tc, 0.5f));
            s.setPadding(0, 0, a.dp(6), 0);
            bottom.addView(s);
        }
        String prev = (cv.lastOut ? "Ti: " : "") + (cv.lastText == null ? "" : cv.lastText.replace('\n', ' '));
        TextView pv = Ui.text(a, prev, 14, Ui.alpha(tc, unread ? 0.9f : 0.6f));
        pv.setSingleLine();
        pv.setEllipsize(TextUtils.TruncateAt.END);
        bottom.addView(pv, new LinearLayout.LayoutParams(0, -2, 1f));
        if (unread) {
            TextView badge = Ui.text(a, String.valueOf(cv.unread), 11, 0xFF000000);
            badge.setGravity(Gravity.CENTER);
            badge.setMinWidth(a.dp(20));
            badge.setPadding(a.dp(5), a.dp(1), a.dp(5), a.dp(1));
            badge.setBackground(Ui.round(ac, a.dp(10)));
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, -2);
            bp.leftMargin = a.dp(8);
            bottom.addView(badge, bp);
        }
        col.addView(bottom);
        r.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));

        r.setOnClickListener(v -> {
            Ui.haptic(v);
            openThread(cv.key, cv.name, cv.number);
        });
        r.setOnLongClickListener(v -> {
            Ui.longHaptic(v);
            PopupMenu pm = new PopupMenu(a, v, Gravity.END);
            pm.getMenu().add(0, 1, 0, "Označi kao pročitano");
            pm.getMenu().add(0, 2, 1, "Obriši razgovor");
            pm.getMenu().add(0, 3, 2, "Obriši sve razgovore");
            pm.setOnMenuItemClickListener(it -> {
                if (it.getItemId() == 1) {
                    Convos.markSeen(a, cv.key);
                    for (NotifService.Item ni : Convos.activeFor(cv.key)) NotifService.markRead(a, ni);
                    renderList();
                } else if (it.getItemId() == 2) {
                    confirm("Obrisati razgovor?", cv.name + " — poruke nestaju odavde. SMS poruke ostaju u telefonu. "
                            + "Nove poruke ponovo otvaraju razgovor.", () -> {
                        Convos.clear(a, cv.key);
                        renderList();
                    });
                } else {
                    confirm("Obrisati sve razgovore?", "Sve poruke nestaju iz ovog panela. SMS poruke ostaju u telefonu.", () -> {
                        Convos.clearAll(a);
                        renderList();
                    });
                }
                return true;
            });
            pm.show();
            return true;
        });
        return r;
    }

    // ======================= razgovor =======================

    private void openThread(String key, String name, String number) {
        curKey = key;
        curName = name;
        curNumber = number != null ? number : Convos.numberFor(a, name);
        curPkg = null;
        compose.setText("");
        search.setText("");
        search.setHint("Traži osobu ili započni razgovor…");
        Ui.hideKb(a);
        root.removeAllViews();
        root.addView(threadBox, new LinearLayout.LayoutParams(-1, -1));
        tName.setText(name);
        tCall.setVisibility(curNumber != null ? View.VISIBLE : View.GONE);
        renderThread(true);
    }

    private void closeThread() {
        Ui.hideKb(a);
        curKey = null;
        root.removeAllViews();
        root.addView(listScroll, new LinearLayout.LayoutParams(-1, -1));
        renderList();
    }

    /** Kanali kojima se može pisati ovoj osobi; prvi je onaj kojim ste se poslednji put dopisivali. */
    private List<String> channels(List<Convos.Msg> th) {
        LinkedHashSet<String> s = new LinkedHashSet<>();
        for (int i = th.size() - 1; i >= 0; i--) s.add(th.get(i).pkg);
        if (curNumber != null) {
            s.add(Convos.SMS);
            if (Convos.installed(a, "com.whatsapp")) s.add("com.whatsapp");
            if (Convos.installed(a, "com.viber.voip")) s.add("com.viber.voip");
        }
        if (s.isEmpty()) s.add(Convos.SMS);
        return new ArrayList<>(s);
    }

    private void renderThread(boolean scrollEnd) {
        Convos.markSeen(a, curKey);
        List<Convos.Msg> th = Convos.thread(a, curKey);
        List<String> chs = channels(th);
        if (curPkg == null || !chs.contains(curPkg)) curPkg = chs.get(0);
        chan.setText(Convos.channelName(a, curPkg) + " ▾");
        compose.setHint(Convos.channelName(a, curPkg) + " poruka…");

        boolean atEnd = scrollEnd || threadScroll.getScrollY() + threadScroll.getHeight() >= msgs.getHeight() - a.dp(40);
        msgs.removeAllViews();
        if (th.isEmpty())
            msgs.addView(Rows.empty(a, "Nema sačuvanih poruka sa ovom osobom. Napiši prvu poruku ispod."));
        String lastDay = "";
        SimpleDateFormat dayF = new SimpleDateFormat("EEEE, d. MMMM", Ui.LOCALE), hm = new SimpleDateFormat("HH:mm", Ui.LOCALE);
        for (final Convos.Msg m : th) {
            String day = dayLabel(m.time, dayF);
            if (!day.equals(lastDay)) {
                lastDay = day;
                TextView d = Ui.text(a, day, 12, Ui.alpha(tc, 0.45f));
                d.setGravity(Gravity.CENTER);
                d.setPadding(0, a.dp(12), 0, a.dp(6));
                msgs.addView(d, new LinearLayout.LayoutParams(-1, -2));
            }
            LinearLayout wrap = new LinearLayout(a);
            wrap.setOrientation(LinearLayout.VERTICAL);
            wrap.setGravity(m.out ? Gravity.END : Gravity.START);
            TextView b = Ui.text(a, m.text, 15, tc);
            b.setTextIsSelectable(false);
            b.setMaxWidth((int) (a.getResources().getDisplayMetrics().widthPixels * 0.78f));
            b.setPadding(a.dp(14), a.dp(9), a.dp(14), a.dp(9));
            b.setBackground(Ui.round(m.out ? Ui.alpha(ac, 0.28f) : Ui.CARD, a.dp(18)));
            b.setOnLongClickListener(v -> {
                Ui.longHaptic(v);
                PopupMenu pm = new PopupMenu(a, v, Gravity.START);
                pm.getMenu().add(0, 1, 0, "Kopiraj");
                pm.getMenu().add(0, 2, 1, "Obriši poruku");
                pm.setOnMenuItemClickListener(it -> {
                    if (it.getItemId() == 1) {
                        copy(m.text);
                        Toast.makeText(a, "Kopirano", Toast.LENGTH_SHORT).show();
                    } else {
                        Convos.hide(a, m);
                        renderThread(false);
                    }
                    return true;
                });
                pm.show();
                return true;
            });
            wrap.addView(b, new LinearLayout.LayoutParams(-2, -2));
            TextView meta = Ui.text(a, Convos.channelName(a, m.pkg) + " · " + hm.format(new Date(m.time)), 10, Ui.alpha(tc, 0.4f));
            meta.setPadding(a.dp(6), a.dp(2), a.dp(6), 0);
            wrap.addView(meta);
            LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(-1, -2);
            wp.bottomMargin = a.dp(6);
            msgs.addView(wrap, wp);
        }
        if (atEnd) threadScroll.post(() -> threadScroll.fullScroll(View.FOCUS_DOWN));
    }

    private static String dayLabel(long t, SimpleDateFormat f) {
        Calendar now = Calendar.getInstance(), c = Calendar.getInstance();
        c.setTimeInMillis(t);
        if (now.get(Calendar.YEAR) == c.get(Calendar.YEAR)) {
            int d = now.get(Calendar.DAY_OF_YEAR) - c.get(Calendar.DAY_OF_YEAR);
            if (d == 0) return "Danas";
            if (d == 1) return "Juče";
        }
        return Ui.cap(f.format(new Date(t)));
    }

    private void pickChannel(View v) {
        final List<String> chs = channels(Convos.thread(a, curKey));
        PopupMenu pm = new PopupMenu(a, v, Gravity.START);
        for (int i = 0; i < chs.size(); i++) {
            String p = chs.get(i);
            String extra = Convos.SMS.equals(p) || Convos.replyItem(curKey, p) != null ? "" : "  (otvara aplikaciju)";
            pm.getMenu().add(0, i, i, Convos.channelName(a, p) + extra);
        }
        pm.setOnMenuItemClickListener(it -> {
            curPkg = chs.get(it.getItemId());
            chan.setText(Convos.channelName(a, curPkg) + " ▾");
            compose.setHint(Convos.channelName(a, curPkg) + " poruka…");
            return true;
        });
        pm.show();
    }

    private void send() {
        final String text = compose.getText().toString().trim();
        if (text.isEmpty() || curKey == null) return;
        if (Convos.SMS.equals(curPkg)) {
            if (curNumber == null) {
                Toast.makeText(a, "Nema broja telefona za ovu osobu", Toast.LENGTH_LONG).show();
                return;
            }
            if (a.checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
                a.requestPermissions(new String[]{Manifest.permission.SEND_SMS, Manifest.permission.READ_SMS}, 13);
                return;
            }
            if (Convos.sendSms(a, curNumber, text)) {
                Toast.makeText(a, "SMS poslat", Toast.LENGTH_SHORT).show();
                compose.setText("");
                if (!Convos.canSms(a)) Convos.logOut(a, curKey, curName, Convos.SMS, text);
                msgs.postDelayed(() -> {
                    if (curKey != null) renderThread(true);
                }, 900);
            } else {
                // npr. dva SIM-a bez podrazumevanog za SMS — otvori aplikaciju za poruke sa tekstom
                Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(curNumber))).putExtra("sms_body", text);
                if (Apps.start(a, i)) compose.setText("");
                else Toast.makeText(a, "SMS nije poslat", Toast.LENGTH_LONG).show();
            }
            return;
        }
        NotifService.Item it = Convos.replyItem(curKey, curPkg);
        if (it != null && NotifService.reply(a, it, text)) {
            compose.setText("");
            Convos.logOut(a, curKey, curName, curPkg, text);
            renderThread(true);
            return;
        }
        // nema aktivnog obaveštenja — otvori razgovor u aplikaciji sa tekstom
        copy(text);
        String d = curNumber == null ? null : Convos.digits(curNumber);
        boolean ok = false;
        if (d != null && curPkg.startsWith("com.whatsapp")) {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone=" + d + "&text=" + Uri.encode(text)));
            i.setPackage(curPkg);
            ok = Apps.start(a, i);
        } else if (d != null && curPkg.equals("com.viber.voip")) {
            ok = Apps.start(a, new Intent(Intent.ACTION_VIEW, Uri.parse("viber://chat?number=%2B" + d)));
            if (ok) Toast.makeText(a, "Tekst je kopiran — nalepi ga u Viberu", Toast.LENGTH_LONG).show();
        }
        if (!ok) {
            Intent li = a.getPackageManager().getLaunchIntentForPackage(curPkg);
            if (li != null) {
                Apps.start(a, li);
                Toast.makeText(a, "Tekst je kopiran — nalepi ga u razgovoru", Toast.LENGTH_LONG).show();
                ok = true;
            }
        }
        if (ok) {
            Convos.logOut(a, curKey, curName, curPkg, text);
            compose.setText("");
        } else Toast.makeText(a, "Aplikacija nije pronađena", Toast.LENGTH_SHORT).show();
    }

    private void confirm(String title, String msg, Runnable ok) {
        Pickers.dialog(a).setTitle(title).setMessage(msg)
                .setPositiveButton("Obriši", (d, w) -> ok.run())
                .setNegativeButton("Otkaži", null).show();
    }

    private void copy(String t) {
        ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("poruka", t));
    }
}
