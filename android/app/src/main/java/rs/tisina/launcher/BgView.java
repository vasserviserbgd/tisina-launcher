package rs.tisina.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.BitmapShader;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.net.Uri;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.View;

import java.io.InputStream;

/** Minimalističke pozadine, iscrtane u kodu (bez slika u aplikaciji). */
final class BgView extends View {
    static final String[] IDS = {"black", "weather", "stars", "drift", "aurora_live", "system", "graphite", "midnight", "fog", "dusk", "aurora", "horizon", "moon", "hills",
            "waves", "rings", "lines", "grid", "diagonal", "dots", "grain", "arc", "solid", "image"};
    static final String[] NAMES = {"Crna", "Vreme uživo", "Zvezde", "Lebdenje", "Živa aurora", "Sistemska", "Grafit", "Ponoć", "Magla", "Sumrak", "Aurora", "Horizont", "Mesec", "Planine",
            "Talasi", "Krugovi", "Linije", "Mreža", "Dijagonale", "Tačke", "Zrno", "Luk", "Boja", "Slika"};

    private static Bitmap noise;

    private final String forced;
    private String style = "black";
    private int accent, solid, dim;
    private Bitmap image;
    private String imageUri = "";
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float blur = -1, base, extra;
    private boolean running = true;

    /** Animacija radi samo dok je početni ekran vidljiv (štedi bateriju). */
    void setRunning(boolean r) {
        running = r;
        if (r) invalidate();
    }

    BgView(Context c, String forcedStyle) {
        super(c);
        forced = forcedStyle;
        reload();
    }

    void reload() {
        Context c = getContext();
        style = forced != null ? forced : Prefs.s(c, "bg");
        accent = Ui.accent(c);
        solid = Prefs.i(c, "bg_color");
        dim = Prefs.i(c, "bg_dim");
        base = forced == null && Build.VERSION.SDK_INT >= 31 ? Prefs.i(c, "bg_blur") * getResources().getDisplayMetrics().density : 0;
        if ("image".equals(style)) {
            String u = Prefs.s(c, "bg_image");
            if (!u.equals(imageUri) || image == null) {
                imageUri = u;
                image = null;
                if (!u.isEmpty()) loadImage(u);
            }
        } else {
            image = null;
            imageUri = "";
        }
        setBlur(extra);
        invalidate();
    }

    private void loadImage(final String uri) {
        final Context c = getContext().getApplicationContext();
        final boolean preview = forced != null;
        new Thread(() -> {
            Bitmap bm = null;
            try {
                DisplayMetrics dm = c.getResources().getDisplayMetrics();
                int target = Math.max(dm.widthPixels, dm.heightPixels) / (preview ? 5 : 1);
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                try (InputStream in = c.getContentResolver().openInputStream(Uri.parse(uri))) {
                    BitmapFactory.decodeStream(in, null, o);
                }
                int s = 1;
                while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= target) s *= 2;
                BitmapFactory.Options o2 = new BitmapFactory.Options();
                o2.inSampleSize = s;
                try (InputStream in = c.getContentResolver().openInputStream(Uri.parse(uri))) {
                    bm = BitmapFactory.decodeStream(in, null, o2);
                }
            } catch (Exception ignored) {
            }
            final Bitmap res = bm;
            post(() -> {
                if (uri.equals(imageUri)) {
                    image = res;
                    invalidate();
                }
            });
        }).start();
    }

    /** Zamućenje pozadine: stalno (podešavanje) i dodatno iza panela (Android 12+). */
    void setBlur(float px) {
        extra = px;
        if (Build.VERSION.SDK_INT < 31) return;
        px = Math.max(px, base);
        float r = px < 1f ? 0f : Math.round(px);
        if (r == blur) return;
        blur = r;
        setRenderEffect(r < 1f ? null : RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP));
    }

    /** Mala šara šuma (pravi se jednom), ponavlja se preko celog ekrana. */
    private static Bitmap noise() {
        if (noise != null) return noise;
        int n = 128;
        int[] px = new int[n * n];
        java.util.Random r = new java.util.Random(7);
        for (int i = 0; i < px.length; i++) {
            int a = r.nextInt(100) < 45 ? 6 + r.nextInt(16) : 0;
            px[i] = Color.argb(a, 255, 255, 255);
        }
        noise = Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888);
        return noise;
    }

    @Override
    protected void onDraw(Canvas cv) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        float d = getResources().getDisplayMetrics().density;
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        if (LiveBg.is(style)) {
            String mode = Prefs.s(getContext(), "bg_anim");
            boolean anim = forced == null && !"off".equals(mode);
            float t = anim ? android.os.SystemClock.uptimeMillis() / 1000f * ("slow".equals(mode) ? 0.5f : 1f) : 12.3f;
            LiveBg.draw(getContext(), cv, w, h, style, t, accent);
            if (anim && running) postInvalidateDelayed("slow".equals(mode) ? 66 : 40);
            return;
        }
        switch (style) {
            case "system":
                cv.drawColor(Ui.alpha(Color.BLACK, dim / 100f));
                break;
            case "graphite":
                p.setShader(new LinearGradient(0, 0, 0, h, 0xFF22262C, 0xFF060708, Shader.TileMode.CLAMP));
                cv.drawRect(0, 0, w, h, p);
                break;
            case "midnight":
                p.setShader(new LinearGradient(0, 0, w * 0.4f, h, 0xFF17233F, 0xFF03050A, Shader.TileMode.CLAMP));
                cv.drawRect(0, 0, w, h, p);
                break;
            case "fog":
                p.setShader(new LinearGradient(0, 0, 0, h, new int[]{0xFF1C2129, 0xFF0B0D11, 0xFF040506},
                        new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
                cv.drawRect(0, 0, w, h, p);
                break;
            case "moon": {
                cv.drawColor(0xFF040508);
                float cx = w * 0.70f, cy = h * 0.20f, r = w * 0.10f;
                p.setShader(new RadialGradient(cx, cy, w * 0.55f, Ui.alpha(accent, 0.20f), 0, Shader.TileMode.CLAMP));
                cv.drawRect(0, 0, w, h, p);
                p.setShader(null);
                Path full = new Path(), cut = new Path();
                full.addCircle(cx, cy, r, Path.Direction.CW);
                cut.addCircle(cx + r * 0.45f, cy - r * 0.25f, r * 0.95f, Path.Direction.CW);
                full.op(cut, Path.Op.DIFFERENCE);
                p.setColor(0xE6EDEAE2);
                cv.drawPath(full, p);
                break;
            }
            case "hills": {
                p.setShader(new LinearGradient(0, 0, 0, h, new int[]{0xFF040507, 0xFF07090D, Ui.alpha(accent, 0.22f)},
                        new float[]{0f, 0.5f, 0.78f}, Shader.TileMode.CLAMP));
                cv.drawColor(0xFF040507);
                cv.drawRect(0, 0, w, h, p);
                p.setShader(null);
                int[] cols = {0xFF14181F, 0xFF0B0E12, 0xFF050608};
                float[] base = {0.70f, 0.79f, 0.88f}, amp = {0.06f, 0.05f, 0.04f}, ph = {0.3f, 1.9f, 3.7f}, fr = {1.3f, 1.8f, 1.1f};
                for (int n = 0; n < 3; n++) {
                    Path path = new Path();
                    path.moveTo(0, h);
                    for (int x = 0; x <= 24; x++) {
                        float fx = x / 24f;
                        double y = Math.sin(fx * Math.PI * fr[n] + ph[n]) + 0.35 * Math.sin(fx * Math.PI * fr[n] * 3.1 + ph[n] * 2);
                        path.lineTo(fx * w, (float) (h * base[n] - y * h * amp[n]));
                    }
                    path.lineTo(w, h);
                    path.close();
                    p.setColor(cols[n]);
                    cv.drawPath(path, p);
                }
                break;
            }
            case "waves": {
                cv.drawColor(0xFF040507);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(1f, d * 1.1f));
                for (int n = 0; n < 7; n++) {
                    Path path = new Path();
                    float by = h * (0.62f + n * 0.05f), a = d * (10 + n * 3);
                    for (int x = 0; x <= 40; x++) {
                        float fx = x / 40f;
                        float y = by + (float) Math.sin(fx * Math.PI * 2.2 + n * 0.7) * a;
                        if (x == 0) path.moveTo(0, y);
                        else path.lineTo(fx * w, y);
                    }
                    p.setColor(n == 2 ? Ui.alpha(accent, 0.55f) : Ui.alpha(Color.WHITE, 0.05f + n * 0.012f));
                    cv.drawPath(path, p);
                }
                p.setStyle(Paint.Style.FILL);
                break;
            }
            case "rings": {
                cv.drawColor(0xFF040506);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(1f, d * 0.9f));
                float step = d * 34, max = (float) Math.hypot(w, h);
                int k = 0;
                for (float r = step; r < max; r += step, k++) {
                    p.setColor(k == 5 ? Ui.alpha(accent, 0.6f) : 0x12FFFFFF);
                    cv.drawCircle(0, h, r, p);
                }
                p.setStyle(Paint.Style.FILL);
                break;
            }
            case "grid": {
                cv.drawColor(0xFF050607);
                p.setColor(0x0DFFFFFF);
                p.setStrokeWidth(Math.max(1f, d * 0.7f));
                float step = d * 32;
                for (float y = step; y < h; y += step) cv.drawLine(0, y, w, y, p);
                for (float x = step; x < w; x += step) cv.drawLine(x, 0, x, h, p);
                break;
            }
            case "diagonal": {
                cv.drawColor(0xFF050607);
                p.setColor(0x0EFFFFFF);
                p.setStrokeWidth(Math.max(1f, d * 0.7f));
                float step = d * 20;
                for (float x = -h; x < w; x += step) cv.drawLine(x, h, x + h, 0, p);
                break;
            }
            case "grain":
                p.setShader(new LinearGradient(0, 0, 0, h, 0xFF16181C, 0xFF060708, Shader.TileMode.CLAMP));
                cv.drawRect(0, 0, w, h, p);
                p.setShader(new BitmapShader(noise(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
                cv.drawRect(0, 0, w, h, p);
                break;
            case "dusk":
                cv.drawColor(0xFF07080C);
                p.setShader(new RadialGradient(w * 0.1f, h * 1.02f, h * 0.75f, Ui.alpha(accent, 0.42f), 0x00000000, Shader.TileMode.CLAMP));
                cv.drawRect(0, 0, w, h, p);
                break;
            case "aurora": {
                cv.drawColor(0xFF040507);
                float[] hsv = new float[3];
                Color.colorToHSV(accent, hsv);
                hsv[0] = (hsv[0] + 70) % 360;
                int second = Color.HSVToColor(hsv);
                p.setShader(new RadialGradient(w * 0.9f, h * 0.1f, w * 1.0f, Ui.alpha(accent, 0.34f), 0, Shader.TileMode.CLAMP));
                cv.drawRect(0, 0, w, h, p);
                p.setShader(new RadialGradient(w * 0.05f, h * 0.78f, w * 0.95f, Ui.alpha(second, 0.24f), 0, Shader.TileMode.CLAMP));
                cv.drawRect(0, 0, w, h, p);
                break;
            }
            case "horizon":
                p.setShader(new LinearGradient(0, 0, 0, h, new int[]{0xFF020203, 0xFF050608, Ui.alpha(accent, 0.30f) | 0x00000000},
                        new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP));
                cv.drawColor(0xFF020203);
                cv.drawRect(0, 0, w, h, p);
                break;
            case "lines": {
                cv.drawColor(0xFF050607);
                p.setColor(0x0FFFFFFF);
                p.setStrokeWidth(Math.max(1f, d * 0.8f));
                float step = d * 26;
                for (float y = step; y < h; y += step) cv.drawLine(0, y, w, y, p);
                break;
            }
            case "dots": {
                cv.drawColor(0xFF050607);
                p.setColor(0x1CFFFFFF);
                float step = d * 22, r = d * 1.1f;
                for (float y = step / 2; y < h; y += step)
                    for (float x = step / 2; x < w; x += step) cv.drawCircle(x, y, r, p);
                break;
            }
            case "arc":
                cv.drawColor(0xFF030304);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(d * 1.6f);
                p.setColor(Ui.alpha(accent, 0.65f));
                cv.drawCircle(w * 1.08f, h * 0.36f, w * 0.78f, p);
                p.setStrokeWidth(d * 1f);
                p.setColor(0x22FFFFFF);
                cv.drawCircle(w * 1.08f, h * 0.36f, w * 0.92f, p);
                p.setStyle(Paint.Style.FILL);
                break;
            case "solid":
                cv.drawColor(solid);
                break;
            case "image":
                cv.drawColor(Color.BLACK);
                if (image != null) {
                    float sc = Math.max(w / (float) image.getWidth(), h / (float) image.getHeight());
                    Matrix m = new Matrix();
                    m.setScale(sc, sc);
                    m.postTranslate((w - image.getWidth() * sc) / 2f, (h - image.getHeight() * sc) / 2f);
                    cv.drawBitmap(image, m, p);
                    cv.drawColor(Ui.alpha(Color.BLACK, dim / 100f));
                }
                break;
            default:
                cv.drawColor(Color.BLACK);
                break;
        }
        p.setShader(null);
    }
}
