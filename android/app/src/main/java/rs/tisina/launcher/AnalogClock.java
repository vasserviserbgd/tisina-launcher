package rs.tisina.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

import java.util.Calendar;

/** Minimalistički analogni sat: tanak krug ili samo tačke, dve kazaljke i tačka u boji akcenta. */
final class AnalogClock extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean ring, seconds;
    private final int color, accent;

    AnalogClock(Context c, boolean ring, boolean seconds, int color, int accent) {
        super(c);
        this.ring = ring;
        this.seconds = seconds;
        this.color = color;
        this.accent = accent;
        p.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override
    protected void onDraw(Canvas cv) {
        float w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        float d = getResources().getDisplayMetrics().density;
        float cx = w / 2f, cy = h / 2f, r = Math.min(w, h) / 2f - d * 2;

        p.setStyle(Paint.Style.FILL);
        if (ring) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(d * 1.4f);
            p.setColor(Ui.alpha(color, 0.35f));
            cv.drawCircle(cx, cy, r, p);
            p.setStyle(Paint.Style.FILL);
        } else {
            for (int n = 0; n < 12; n++) {
                double a = Math.PI * 2 * n / 12;
                float rr = r * 0.94f;
                p.setColor(Ui.alpha(color, n % 3 == 0 ? 0.8f : 0.35f));
                cv.drawCircle(cx + (float) Math.sin(a) * rr, cy - (float) Math.cos(a) * rr, d * (n % 3 == 0 ? 2.2f : 1.4f), p);
            }
        }

        Calendar now = Calendar.getInstance();
        float sec = now.get(Calendar.SECOND);
        float min = now.get(Calendar.MINUTE) + sec / 60f;
        float hr = now.get(Calendar.HOUR) + min / 60f;

        p.setColor(color);
        p.setStrokeWidth(Math.max(d * 2.5f, r * 0.045f));
        hand(cv, cx, cy, hr / 12f, r * 0.5f);
        p.setStrokeWidth(Math.max(d * 1.6f, r * 0.028f));
        hand(cv, cx, cy, min / 60f, r * 0.78f);
        if (seconds) {
            p.setColor(accent);
            p.setStrokeWidth(d * 1.2f);
            hand(cv, cx, cy, sec / 60f, r * 0.86f);
        }
        p.setColor(accent);
        cv.drawCircle(cx, cy, Math.max(d * 3f, r * 0.04f), p);
    }

    private void hand(Canvas cv, float cx, float cy, float turn, float len) {
        double a = Math.PI * 2 * turn;
        cv.drawLine(cx, cy, cx + (float) Math.sin(a) * len, cy - (float) Math.cos(a) * len, p);
    }
}
