package rs.tisina.launcher;

import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;

/** Zajednički elementi panela. */
final class Rows {
    private Rows() {}

    static int dp(Context c, float v) {
        return Ui.dp(c, v);
    }

    static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    /** Naslov sekcije, opciono sa radnjom desno (npr. „+ Dodaj"). */
    static LinearLayout header(Context c, String title, String action, View.OnClickListener onAction) {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(c, 4), dp(c, 22), dp(c, 4), dp(c, 10));
        TextView t = Ui.text(c, title.toUpperCase(Ui.LOCALE), 12, Ui.alpha(Ui.textColor(c), 0.55f));
        t.setLetterSpacing(0.14f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        if (action != null) {
            TextView a = Ui.text(c, action, 13, Ui.accent(c));
            a.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            a.setPadding(dp(c, 10), dp(c, 4), dp(c, 10), dp(c, 4));
            a.setBackground(Ui.ripple(null, dp(c, 12)));
            a.setOnClickListener(onAction);
            r.addView(a);
        }
        return r;
    }

    static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(Ui.round(Ui.CARD, dp(c, 22)));
        l.setPadding(dp(c, 16), dp(c, 12), dp(c, 16), dp(c, 12));
        return l;
    }

    static TextView chip(Context c, String s, View.OnClickListener click) {
        TextView t = Ui.text(c, s, 14, Ui.textColor(c));
        t.setPadding(dp(c, 16), dp(c, 9), dp(c, 16), dp(c, 9));
        t.setBackground(Ui.ripple(Ui.round(0x1AFFFFFF, dp(c, 50)), dp(c, 50)));
        t.setOnClickListener(click);
        t.setSingleLine();
        return t;
    }

    static TextView accentChip(Context c, String s, View.OnClickListener click) {
        TextView t = chip(c, s, click);
        int ac = Ui.accent(c);
        t.setTextColor(0xFF0B0D10);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setBackground(Ui.ripple(Ui.round(ac, dp(c, 50)), dp(c, 50)));
        return t;
    }

    static HorizontalScrollView chipRow(Context c, View... chips) {
        HorizontalScrollView hs = new HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (View v : chips) {
            LinearLayout.LayoutParams p = lp(-2, -2);
            p.rightMargin = dp(c, 8);
            row.addView(v, p);
        }
        hs.addView(row);
        return hs;
    }

    /** Red sa kratkim tekstom kao poziv na radnju (npr. dozvola). */
    static TextView hint(Context c, String s, View.OnClickListener click) {
        TextView t = Ui.text(c, s, 14, Ui.alpha(Ui.textColor(c), 0.75f));
        t.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
        t.setLineSpacing(0, 1.15f);
        if (click != null) {
            t.setBackground(Ui.ripple(Ui.outline(0x0DFFFFFF, Ui.alpha(Ui.accent(c), 0.5f), dp(c, 1), dp(c, 18)), dp(c, 18)));
            t.setOnClickListener(click);
        } else {
            t.setBackground(Ui.round(0x0DFFFFFF, dp(c, 18)));
        }
        return t;
    }

    static TextView empty(Context c, String s) {
        TextView t = Ui.text(c, s, 14, Ui.alpha(Ui.textColor(c), 0.45f));
        t.setPadding(dp(c, 4), dp(c, 6), dp(c, 4), dp(c, 6));
        return t;
    }

    /** Obaveštenje ili poruka. Dodir otvara, dugi dodir uklanja. */
    static View notif(final MainActivity a, final NotifService.Item it, int maxLines) {
        Context c = a;
        int tc = Ui.textColor(c);
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
        row.setBackground(Ui.ripple(Ui.round(Ui.CARD, dp(c, 20)), dp(c, 20)));
        ImageView ic = new ImageView(c);
        ic.setImageDrawable(Apps.appIcon(c, it.pkg));
        LinearLayout.LayoutParams ip = lp(dp(c, 36), dp(c, 36));
        ip.rightMargin = dp(c, 12);
        ip.topMargin = dp(c, 2);
        row.addView(ic, ip);
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout top = new LinearLayout(c);
        top.setOrientation(LinearLayout.HORIZONTAL);
        TextView app = Ui.text(c, it.app, 12, Ui.accent(c));
        app.setSingleLine();
        app.setEllipsize(TextUtils.TruncateAt.END);
        top.addView(app, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView time = Ui.text(c, ago(it.time), 12, Ui.alpha(tc, 0.45f));
        top.addView(time);
        col.addView(top);
        TextView title = Ui.text(c, it.title, 15, tc);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setSingleLine();
        title.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(title);
        if (!it.text.isEmpty()) {
            TextView tx = Ui.text(c, it.text, 14, Ui.alpha(tc, 0.72f));
            tx.setMaxLines(maxLines);
            tx.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(tx);
        }
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        row.setOnClickListener(v -> {
            Ui.haptic(v);
            NotifService.open(a, it);
        });
        row.setOnLongClickListener(v -> {
            Ui.longHaptic(v);
            NotifService.dismiss(it.key);
            return true;
        });
        SwipeDismiss.attach(row, () -> NotifService.dismiss(it.key));
        return row;
    }

    static LinearLayout.LayoutParams gap(Context c, int bottomDp) {
        LinearLayout.LayoutParams p = lp(-1, -2);
        p.bottomMargin = dp(c, bottomDp);
        return p;
    }

    static String ago(long t) {
        long d = System.currentTimeMillis() - t;
        if (d < 60000) return "sada";
        if (d < 3600000) return (d / 60000) + " min";
        Calendar now = Calendar.getInstance(), then = Calendar.getInstance();
        then.setTimeInMillis(t);
        if (now.get(Calendar.YEAR) == then.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR))
            return new SimpleDateFormat("HH:mm", Ui.LOCALE).format(new Date(t));
        return new SimpleDateFormat("d. MMM", Ui.LOCALE).format(new Date(t));
    }
}
