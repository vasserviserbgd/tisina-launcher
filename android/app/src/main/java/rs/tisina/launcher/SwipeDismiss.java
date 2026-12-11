package rs.tisina.launcher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.PathInterpolator;

/**
 * Povlačenje kartice levo ili desno je uklanja (kao u traci obaveštenja).
 * Kratak dodir i dugi dodir rade kao i ranije; uspravno povlačenje skroluje panel.
 */
final class SwipeDismiss implements View.OnTouchListener {
    private final View v;
    private final Runnable onDismiss;
    private final int slop, minFling;
    private float downX, downY;
    private boolean swiping, decided;
    private VelocityTracker vt;

    private SwipeDismiss(View v, Runnable onDismiss) {
        this.v = v;
        this.onDismiss = onDismiss;
        ViewConfiguration vc = ViewConfiguration.get(v.getContext());
        slop = vc.getScaledTouchSlop();
        minFling = vc.getScaledMinimumFlingVelocity() * 6;
    }

    @SuppressLint("ClickableViewAccessibility")
    static void attach(View v, Runnable onDismiss) {
        v.setOnTouchListener(new SwipeDismiss(v, onDismiss));
    }

    private void disallow(boolean d) {
        ViewParent p = v.getParent();
        if (p != null) p.requestDisallowInterceptTouchEvent(d);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouch(View view, MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getRawX();
                downY = e.getRawY();
                swiping = decided = false;
                v.animate().cancel();
                if (vt != null) vt.recycle();
                vt = VelocityTracker.obtain();
                vt.addMovement(e);
                // dok se ne vidi smer, ni panel ni skrol ne preuzimaju pokret
                disallow(true);
                return false;
            case MotionEvent.ACTION_MOVE: {
                if (vt != null) vt.addMovement(e);
                float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                if (!decided) {
                    if (Math.abs(dx) < slop && Math.abs(dy) < slop) return false;
                    decided = true;
                    if (Math.abs(dx) > Math.abs(dy) * 1.2f) {
                        swiping = true;
                        v.cancelLongPress();
                        v.setPressed(false);
                        Ui.haptic(v);
                    } else {
                        disallow(false); // uspravno — neka skroluje
                        return false;
                    }
                }
                if (!swiping) return false;
                float w = Math.max(1, v.getWidth());
                v.setTranslationX(dx);
                v.setAlpha(Math.max(0.15f, 1f - Math.abs(dx) / w));
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                disallow(false);
                if (!swiping) {
                    recycle();
                    return false;
                }
                float dx = e.getRawX() - downX, vx = 0;
                if (vt != null) {
                    vt.addMovement(e);
                    vt.computeCurrentVelocity(1000);
                    vx = vt.getXVelocity();
                }
                recycle();
                swiping = false;
                float w = Math.max(1, v.getWidth());
                boolean cancel = e.getActionMasked() == MotionEvent.ACTION_CANCEL;
                boolean out = !cancel && (Math.abs(dx) > w * 0.35f || (Math.abs(vx) > minFling && Math.signum(vx) == Math.signum(dx)));
                if (out) dismiss(dx >= 0 ? 1 : -1);
                else v.animate().translationX(0).alpha(1f).setDuration(220).setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f)).start();
                return true;
            }
            default:
                return swiping;
        }
    }

    private void recycle() {
        if (vt != null) {
            vt.recycle();
            vt = null;
        }
    }

    private void dismiss(int dir) {
        v.animate().translationX(dir * (v.getWidth() + Ui.dp(v.getContext(), 24))).alpha(0f).setDuration(180)
                .setInterpolator(new PathInterpolator(0.3f, 0f, 0.8f, 0.15f))
                .withEndAction(this::collapse).start();
    }

    /** Kartica se skupi da ostale glatko klizne na njeno mesto, pa se obaveštenje ukloni. */
    private void collapse() {
        final ViewGroup.LayoutParams lp = v.getLayoutParams();
        final int h = v.getHeight();
        final int mb = lp instanceof ViewGroup.MarginLayoutParams ? ((ViewGroup.MarginLayoutParams) lp).bottomMargin : 0;
        ValueAnimator va = ValueAnimator.ofFloat(1f, 0f);
        va.setDuration(200);
        va.setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f));
        va.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            lp.height = Math.max(1, Math.round(h * f));
            if (lp instanceof ViewGroup.MarginLayoutParams) ((ViewGroup.MarginLayoutParams) lp).bottomMargin = Math.round(mb * f);
            v.setLayoutParams(lp);
        });
        va.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator a) {
                v.setVisibility(View.GONE);
                onDismiss.run();
            }
        });
        va.start();
    }
}
