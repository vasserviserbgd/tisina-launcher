package rs.tisina.launcher;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.TextView;

import java.util.Locale;

final class Ui {
    static final Locale LOCALE = Locale.forLanguageTag("sr-Latn-RS");

    static final int[] ACCENTS = {0xFF4FD1C5, 0xFF60A5FA, 0xFF818CF8, 0xFFA78BFA, 0xFFF472B6, 0xFFF87171,
            0xFFFB923C, 0xFFFACC15, 0xFF4ADE80, 0xFFA3E635, 0xFFE5E7EB};
    static final int[] TEXT_COLORS = {0xFFFFFFFF, 0xFFF5EBDD, 0xFFE2E8F0, 0xFFA1A1AA, 0xFFBFE9E4, 0xFFC7D2FE, 0xFFFDE68A};
    static final int[] SOLIDS = {0xFF0E1116, 0xFF111827, 0xFF0F172A, 0xFF1E1B2E, 0xFF14221E, 0xFF231A17, 0xFF2A2A2A,
            0xFF3B0D11, 0xFF0B2A3C, 0xFF1F2937, 0xFF2E1065, 0xFF052E16};

    static final String[] FONT_IDS = {"thin", "light", "regular", "medium", "bold", "condensed", "serif", "mono"};
    static final String[] FONT_NAMES = {"Tanak", "Lagan", "Običan", "Srednji", "Debeo", "Uzak", "Serif", "Mono"};

    static final int CARD = 0x12FFFFFF;
    static final int CARD_SOLID = 0xFF15181D;

    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    // ---------------- Teme ----------------
    static final String[] THEME_IDS = {"custom", "colorful", "time", "weather", "neon", "sunset", "ocean", "forest", "candy", "mono"};
    static final String[] THEME_NAMES = {"Moje boje", "Šareno (svaka prečica druge boje)", "Prati doba dana", "Prati vreme napolju",
            "Neon", "Zalazak", "Okean", "Šuma", "Bombona", "Monohrom"};

    /** {tekst, akcenat} za temu. */
    private static int[] theme(Context c) {
        String t = Prefs.s(c, "theme");
        switch (t) {
            case "neon": return new int[]{0xFFE9FBFF, 0xFFFF3DCB};
            case "sunset": return new int[]{0xFFFFE6D3, 0xFFFF7A59};
            case "ocean": return new int[]{0xFFDDF3FF, 0xFF38B6FF};
            case "forest": return new int[]{0xFFE6F2E1, 0xFF7BC67B};
            case "candy": return new int[]{0xFFFFE9F4, 0xFFB98CFF};
            case "mono": return new int[]{0xFFEDEDED, 0xFF9A9A9A};
            case "time": {
                int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
                if (h >= 5 && h < 10) return new int[]{0xFFFFF3DD, 0xFFFFB547};   // jutro
                if (h >= 10 && h < 17) return new int[]{0xFFFFFFFF, 0xFF4FC3F7};  // dan
                if (h >= 17 && h < 21) return new int[]{0xFFFFE6DC, 0xFFFF7E67};  // veče
                return new int[]{0xFFE3E1F7, 0xFF9D8CFF};                         // noć
            }
            case "weather": {
                int code = Weather.scene(c).code;
                if (code >= 95) return new int[]{0xFFEDE7FF, 0xFFB388FF};
                if ((code >= 71 && code <= 77) || code == 85 || code == 86) return new int[]{0xFFF2F8FF, 0xFFA8D8FF};
                if (code >= 51) return new int[]{0xFFE1EEF8, 0xFF5AA9E6};
                if (code == 45 || code == 48) return new int[]{0xFFE8E8E8, 0xFFA7B4C2};
                if (code == 3) return new int[]{0xFFEEF1F4, 0xFF8FA8BF};
                return new int[]{0xFFFFF6E5, 0xFFFFC145};
            }
            default: return null;
        }
    }

    /** Menja se kad tema „pređe“ u drugo doba dana ili vreme — tada se ekran ponovo iscrta. */
    static String themeKey(Context c) {
        int[] t = theme(c);
        return Prefs.s(c, "theme") + (t == null ? "" : Integer.toHexString(t[1]));
    }

    private static final int[] RAINBOW = {0xFFFF6B6B, 0xFFFFB347, 0xFFFFE066, 0xFF7BE495, 0xFF4FD1C5, 0xFF5AA9E6, 0xFF9D8CFF, 0xFFFF8AD8,
            0xFFFF9F6B, 0xFF6BE3FF};

    /** Boja i-te prečice: u šarenoj temi svaka druge boje. */
    static int shortcutColor(Context c, int i) {
        if ("colorful".equals(Prefs.s(c, "theme"))) return RAINBOW[i % RAINBOW.length];
        return textColor(c);
    }

    static int accent(Context c) {
        int[] t = theme(c);
        return t != null ? t[1] : Prefs.i(c, "accent");
    }

    static int textColor(Context c) {
        int[] t = theme(c);
        return t != null ? t[0] : Prefs.i(c, "text_color");
    }

    static int alpha(int color, float a) {
        int al = Math.max(0, Math.min(255, Math.round(a * 255)));
        return (al << 24) | (color & 0x00FFFFFF);
    }

    static Typeface font(Context c) {
        return font(Prefs.s(c, "font"));
    }

    static Typeface font(String f) {
        if (f == null) f = "";
        switch (f) {
            case "thin": return Typeface.create("sans-serif-thin", Typeface.NORMAL);
            case "light": return Typeface.create("sans-serif-light", Typeface.NORMAL);
            case "medium": return Typeface.create("sans-serif-medium", Typeface.NORMAL);
            case "bold": return Typeface.create("sans-serif", Typeface.BOLD);
            case "condensed": return Typeface.create("sans-serif-condensed", Typeface.NORMAL);
            case "serif": return Typeface.create(Typeface.SERIF, Typeface.NORMAL);
            case "mono": return Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL);
            default: return Typeface.create("sans-serif", Typeface.NORMAL);
        }
    }

    static GradientDrawable round(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    static GradientDrawable outline(int fill, int stroke, int strokePx, float radiusPx) {
        GradientDrawable g = round(fill, radiusPx);
        g.setStroke(strokePx, stroke);
        return g;
    }

    static GradientDrawable oval(int fill, int stroke, int strokePx) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(fill);
        if (strokePx > 0) g.setStroke(strokePx, stroke);
        return g;
    }

    static Drawable ripple(Drawable content, float radiusPx) {
        return new RippleDrawable(ColorStateList.valueOf(0x30FFFFFF), content, round(Color.WHITE, radiusPx));
    }

    static TextView text(Context c, CharSequence s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    static void haptic(View v) {
        if (v != null && Prefs.b(v.getContext(), "haptics"))
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }

    static void longHaptic(View v) {
        if (v != null && Prefs.b(v.getContext(), "haptics"))
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
    }

    static String cap(String s) {
        if (s == null || s.isEmpty()) return s;
        return s.substring(0, 1).toUpperCase(LOCALE) + s.substring(1);
    }

    static void showKb(View v) {
        v.requestFocus();
        v.postDelayed(() -> {
            InputMethodManager im = (InputMethodManager) v.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (im != null) im.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT);
        }, 120);
    }

    static void hideKb(Activity a) {
        View f = a.getCurrentFocus();
        if (f == null) f = a.getWindow().getDecorView();
        InputMethodManager im = (InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(f.getWindowToken(), 0);
        View cur = a.getCurrentFocus();
        if (cur != null) cur.clearFocus();
    }
}
