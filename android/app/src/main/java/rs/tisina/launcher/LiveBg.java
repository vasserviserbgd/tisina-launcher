package rs.tisina.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

import java.util.Calendar;
import java.util.Random;

/**
 * Žive (animirane) pozadine. „Vreme uživo“ prati prognozu i doba dana:
 * sunce, oblaci, kiša, sneg, magla, grmljavina, mesec i zvezde. Raspored se menja svakog sata.
 */
final class LiveBg {
    private LiveBg() {}

    static boolean is(String id) {
        return "weather".equals(id) || "stars".equals(id) || "drift".equals(id) || "aurora_live".equals(id);
    }

    private static final Paint P = new Paint(Paint.ANTI_ALIAS_FLAG);

    // ---------- nasumični elementi, isti tokom jednog sata ----------
    private static int seedFor = -1;
    private static float[] sx, sy, sr, sp; // zvezde
    private static float[] dx, dy, ds, dp; // čestice (kiša, sneg, tačke)
    private static float[] cx, cy, cs, cv; // oblaci

    private static void seed() {
        Calendar c = Calendar.getInstance();
        int s = c.get(Calendar.DAY_OF_YEAR) * 24 + c.get(Calendar.HOUR_OF_DAY);
        if (s == seedFor) return;
        seedFor = s;
        Random r = new Random(s * 7919L);
        sx = new float[90];
        sy = new float[90];
        sr = new float[90];
        sp = new float[90];
        for (int i = 0; i < 90; i++) {
            sx[i] = r.nextFloat();
            sy[i] = r.nextFloat() * 0.75f;
            sr[i] = 0.5f + r.nextFloat() * 1.1f;
            sp[i] = r.nextFloat() * 6.28f;
        }
        dx = new float[110];
        dy = new float[110];
        ds = new float[110];
        dp = new float[110];
        for (int i = 0; i < 110; i++) {
            dx[i] = r.nextFloat();
            dy[i] = r.nextFloat();
            ds[i] = 0.6f + r.nextFloat() * 0.8f;
            dp[i] = r.nextFloat() * 6.28f;
        }
        cx = new float[8];
        cy = new float[8];
        cs = new float[8];
        cv = new float[8];
        for (int i = 0; i < 8; i++) {
            cx[i] = r.nextFloat();
            cy[i] = 0.06f + r.nextFloat() * 0.38f;
            cs[i] = 0.7f + r.nextFloat() * 0.7f;
            cv[i] = 0.004f + r.nextFloat() * 0.008f;
        }
    }

    static void draw(Context c, Canvas cvs, int w, int h, String id, float t, int accent) {
        seed();
        float d = c.getResources().getDisplayMetrics().density;
        P.setShader(null);
        P.setStyle(Paint.Style.FILL);
        switch (id) {
            case "stars":
                cvs.drawColor(0xFF03040A);
                P.setShader(new LinearGradient(0, 0, 0, h, 0xFF060A18, 0xFF020205, Shader.TileMode.CLAMP));
                cvs.drawRect(0, 0, w, h, P);
                P.setShader(null);
                stars(cvs, w, h, d, t, 1f, 1f);
                shootingStar(cvs, w, h, d, t);
                break;
            case "drift":
                cvs.drawColor(0xFF040507);
                for (int i = 0; i < 46; i++) {
                    float x = (dx[i] * w + (float) Math.sin(t * 0.07f * ds[i] + dp[i]) * d * 40) % w;
                    float y = ((dy[i] - t * 0.006f * ds[i]) % 1f + 1f) % 1f * h;
                    float a = 0.10f + 0.12f * (0.5f + 0.5f * (float) Math.sin(t * 0.5f + dp[i]));
                    P.setColor(i % 5 == 0 ? Ui.alpha(accent, a * 2.2f) : Ui.alpha(Color.WHITE, a));
                    cvs.drawCircle(x, y, d * (1f + ds[i] * 1.4f), P);
                }
                break;
            case "aurora_live": {
                cvs.drawColor(0xFF040507);
                float[] hsv = new float[3];
                Color.colorToHSV(accent, hsv);
                hsv[0] = (hsv[0] + 70) % 360;
                int second = Color.HSVToColor(hsv);
                float ax = w * (0.75f + 0.2f * (float) Math.sin(t * 0.05f)), ay = h * (0.12f + 0.08f * (float) Math.cos(t * 0.04f));
                P.setShader(new RadialGradient(ax, ay, w * 1.0f, Ui.alpha(accent, 0.34f), 0, Shader.TileMode.CLAMP));
                cvs.drawRect(0, 0, w, h, P);
                float bx = w * (0.15f + 0.2f * (float) Math.cos(t * 0.035f)), by = h * (0.78f + 0.06f * (float) Math.sin(t * 0.05f));
                P.setShader(new RadialGradient(bx, by, w * 0.95f, Ui.alpha(second, 0.24f), 0, Shader.TileMode.CLAMP));
                cvs.drawRect(0, 0, w, h, P);
                P.setShader(null);
                break;
            }
            default:
                weather(c, cvs, w, h, d, t);
                break;
        }
        P.setShader(null);
    }

    // ======================= vreme uživo =======================

    private static void weather(Context c, Canvas cvs, int w, int h, float d, float t) {
        Weather.Scene sc = Weather.scene(c);
        int code = sc.code;
        boolean rain = (code >= 51 && code <= 67) || (code >= 80 && code <= 82) || code >= 95;
        boolean snow = (code >= 71 && code <= 77) || code == 85 || code == 86;
        boolean fog = code == 45 || code == 48;
        boolean storm = code >= 95;
        int clouds = code == 0 ? 0 : code == 1 ? 2 : code == 2 ? 4 : 7;
        boolean overcast = code >= 3;

        // doba dana: 0 noć, 1 svitanje, 2 dan, 3 sumrak
        int now = sc.now, rise = sc.rise, set = sc.set;
        int phase;
        if (now < rise - 40 || now > set + 50) phase = 0;
        else if (now < rise + 50) phase = 1;
        else if (now > set - 50) phase = 3;
        else phase = 2;

        int top, bottom;
        switch (phase) {
            case 1: top = 0xFF141A33; bottom = 0xFF3B2836; break;
            case 2: top = overcast ? 0xFF1A1F27 : 0xFF0F2540; bottom = overcast ? 0xFF2A3039 : 0xFF23466A; break;
            case 3: top = 0xFF15112A; bottom = 0xFF43222C; break;
            default: top = 0xFF03050C; bottom = overcast ? 0xFF10141B : 0xFF0B1226; break;
        }
        if (rain || storm) {
            top = mix(top, 0xFF0D1116, 0.5f);
            bottom = mix(bottom, 0xFF1A2027, 0.5f);
        }
        P.setShader(new LinearGradient(0, 0, 0, h, top, bottom, Shader.TileMode.CLAMP));
        cvs.drawRect(0, 0, w, h, P);
        P.setShader(null);

        // sunce ili mesec, putuje lukom kroz dan / noć
        if (phase == 0) {
            if (!overcast) stars(cvs, w, h, d, t, 0.9f, clouds > 0 ? 0.6f : 1f);
            float nightLen = (24 * 60 - set) + rise;
            float f = ((now - set + 24 * 60) % (24 * 60)) / nightLen;
            f = Math.max(0f, Math.min(1f, f));
            float mx = w * (0.18f + 0.64f * f), my = h * (0.30f - 0.14f * (float) Math.sin(Math.PI * f));
            moon(cvs, w, mx, my, overcast ? 0.35f : 1f);
        } else {
            float f = (now - rise) / (float) Math.max(60, set - rise);
            f = Math.max(0f, Math.min(1f, f));
            float sx0 = w * (0.15f + 0.70f * f), sy0 = h * (0.34f - 0.20f * (float) Math.sin(Math.PI * f));
            sun(cvs, w, sx0, sy0, phase == 2 ? 1f : 0.75f, overcast ? 0.25f : 1f, t);
        }

        // oblaci
        int cloudCol = phase == 0 ? 0xFF8C96AA : 0xFFFFFFFF;
        float ca = phase == 0 ? 0.07f : overcast ? 0.10f : 0.12f;
        if (rain) ca += 0.03f;
        for (int i = 0; i < clouds; i++) {
            float x = ((cx[i] + t * cv[i] * 0.25f) % 1.3f) * w * 1.0f - w * 0.15f;
            cloud(cvs, x, cy[i] * h, w * 0.16f * cs[i], Ui.alpha(cloudCol, ca));
        }

        if (fog) {
            for (int i = 0; i < 5; i++) {
                float y = h * (0.35f + i * 0.13f);
                float off = (float) Math.sin(t * 0.05f + i) * w * 0.15f;
                P.setShader(new LinearGradient(0, y - d * 30, 0, y + d * 30,
                        new int[]{0, 0x16FFFFFF, 0}, null, Shader.TileMode.CLAMP));
                cvs.drawRect(-w * 0.2f + off, y - d * 30, w * 1.2f + off, y + d * 30, P);
            }
            P.setShader(null);
        }

        if (rain) {
            boolean drizzle = code >= 51 && code <= 57;
            int n = drizzle ? 40 : storm || code == 65 || code == 82 ? 110 : 75;
            P.setStrokeWidth(Math.max(1f, d * 1.1f));
            P.setStyle(Paint.Style.STROKE);
            P.setColor(phase == 0 ? 0x30B8C6DA : 0x40C8D6EA);
            float len = d * (drizzle ? 8 : 16);
            for (int i = 0; i < n; i++) {
                float y = ((dy[i] + t * 0.9f * ds[i]) % 1f) * (h + len) - len;
                float x = dx[i] * w + y * 0.12f;
                cvs.drawLine(x, y, x + len * 0.12f, y + len, P);
            }
            P.setStyle(Paint.Style.FILL);
        }

        if (snow) {
            int n = code == 75 || code == 86 ? 100 : 60;
            P.setColor(0xB0FFFFFF);
            for (int i = 0; i < n; i++) {
                float y = ((dy[i] + t * 0.06f * ds[i]) % 1f) * h;
                float x = dx[i] * w + (float) Math.sin(t * 0.8f * ds[i] + dp[i]) * d * 14;
                cvs.drawCircle(x, y, d * (1f + ds[i] * 1.2f), P);
            }
        }

        if (storm) {
            // povremeni bljesak munje
            float cyc = t % 9f;
            if (cyc < 0.12f || (cyc > 0.25f && cyc < 0.32f)) cvs.drawColor(0x22FFFFFF);
        }

        // blago zatamnjenje dna da prečice i tekst ostanu čitljivi
        P.setShader(new LinearGradient(0, h * 0.45f, 0, h, 0, 0x66000000, Shader.TileMode.CLAMP));
        cvs.drawRect(0, h * 0.45f, w, h, P);
        P.setShader(null);
    }

    private static void stars(Canvas cvs, int w, int h, float d, float t, float alpha, float frac) {
        int n = (int) (90 * frac);
        for (int i = 0; i < n; i++) {
            float a = alpha * (0.25f + 0.5f * (0.5f + 0.5f * (float) Math.sin(t * (0.6f + sr[i] * 0.5f) + sp[i])));
            P.setColor(Ui.alpha(Color.WHITE, a));
            cvs.drawCircle(sx[i] * w, sy[i] * h, d * sr[i] * 0.9f, P);
        }
    }

    private static void shootingStar(Canvas cvs, int w, int h, float d, float t) {
        float cyc = t % 14f;
        if (cyc > 1.1f) return;
        int k = (int) (t / 14f);
        Random r = new Random(k * 31L);
        float x0 = w * (0.2f + r.nextFloat() * 0.6f), y0 = h * (0.05f + r.nextFloat() * 0.25f);
        float f = cyc / 1.1f;
        float x = x0 + f * w * 0.35f, y = y0 + f * h * 0.12f;
        P.setStyle(Paint.Style.STROKE);
        P.setStrokeWidth(d * 1.3f);
        P.setShader(new LinearGradient(x, y, x - w * 0.12f, y - h * 0.04f, Ui.alpha(Color.WHITE, 0.8f * (1 - f)), 0, Shader.TileMode.CLAMP));
        cvs.drawLine(x, y, x - w * 0.12f, y - h * 0.04f, P);
        P.setShader(null);
        P.setStyle(Paint.Style.FILL);
    }

    private static void sun(Canvas cvs, int w, float x, float y, float strength, float visible, float t) {
        float r = w * 0.075f;
        float pulse = 1f + 0.03f * (float) Math.sin(t * 0.6f);
        P.setShader(new RadialGradient(x, y, w * 0.6f * pulse, Ui.alpha(0xFFFFD58A, 0.30f * strength * visible), 0, Shader.TileMode.CLAMP));
        cvs.drawCircle(x, y, w * 0.6f * pulse, P);
        P.setShader(null);
        P.setColor(Ui.alpha(0xFFFFEBC4, 0.92f * visible));
        cvs.drawCircle(x, y, r, P);
    }

    private static void moon(Canvas cvs, int w, float x, float y, float visible) {
        float r = w * 0.065f;
        P.setShader(new RadialGradient(x, y, w * 0.45f, Ui.alpha(0xFFB9C6E6, 0.14f * visible), 0, Shader.TileMode.CLAMP));
        cvs.drawCircle(x, y, w * 0.45f, P);
        P.setShader(null);
        Path full = new Path(), cut = new Path();
        full.addCircle(x, y, r, Path.Direction.CW);
        cut.addCircle(x + r * 0.45f, y - r * 0.25f, r * 0.95f, Path.Direction.CW);
        full.op(cut, Path.Op.DIFFERENCE);
        P.setColor(Ui.alpha(0xFFEDEAE2, 0.9f * visible));
        cvs.drawPath(full, P);
    }

    private static void cloud(Canvas cvs, float x, float y, float s, int col) {
        P.setColor(col);
        cvs.drawCircle(x, y, s * 0.55f, P);
        cvs.drawCircle(x + s * 0.55f, y - s * 0.18f, s * 0.68f, P);
        cvs.drawCircle(x + s * 1.15f, y, s * 0.5f, P);
        cvs.drawRect(x, y, x + s * 1.15f, y + s * 0.5f, P);
    }

    private static int mix(int a, int b, float f) {
        int r = (int) (Color.red(a) * (1 - f) + Color.red(b) * f);
        int g = (int) (Color.green(a) * (1 - f) + Color.green(b) * f);
        int bl = (int) (Color.blue(a) * (1 - f) + Color.blue(b) * f);
        return Color.rgb(r, g, bl);
    }
}
