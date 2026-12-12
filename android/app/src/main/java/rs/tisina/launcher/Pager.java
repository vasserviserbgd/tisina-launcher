package rs.tisina.launcher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;

/**
 * Tri ekrana: levi panel | početni | desni panel.
 * Na početnom ekranu prevlačenje gore/dole i dupli/dugi dodir pokreću radnje.
 */
final class Pager extends FrameLayout {
    interface Listener {
        void onVertical(boolean up);

        void onSideAction(boolean leftSide);

        void onDoubleTap();

        void onLongPress();

        void onPage(int page);

        void onPos(float pos);
    }

    private final Listener l;
    private final View[] pages = new View[3];
    private boolean leftAction, rightAction;
    private int page = 1;
    private float pos = 1f, startPos = 1f;
    private float downX, downY;
    private boolean decided, dragH, dragV, longPressed;
    private final int slop, fling;
    private VelocityTracker vt;
    private ValueAnimator anim;
    private final GestureDetector gd;
    private static final PathInterpolator EASE = new PathInterpolator(0.25f, 0.8f, 0.25f, 1f);

    Pager(Context c, Listener listener) {
        super(c);
        l = listener;
        ViewConfiguration vc = ViewConfiguration.get(c);
        slop = vc.getScaledTouchSlop();
        fling = Math.max(vc.getScaledMinimumFlingVelocity() * 4, Ui.dp(c, 450));
        gd = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (page == 1 && !dragH && !dragV) l.onDoubleTap();
                return true;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                if (page == 1 && !dragH && !dragV && !decided) {
                    longPressed = true;
                    l.onLongPress();
                }
            }
        });
    }

    void setPages(View left, View home, View right, boolean leftAct, boolean rightAct) {
        if (anim != null) anim.cancel();
        removeAllViews();
        pages[0] = left;
        pages[1] = home;
        pages[2] = right;
        // početni ekran je ispod panela
        addView(home, new LayoutParams(-1, -1));
        if (left != null) addView(left, new LayoutParams(-1, -1));
        if (right != null) addView(right, new LayoutParams(-1, -1));
        leftAction = leftAct;
        rightAction = rightAct;
        if (pages[page] == null) page = 1;
        pos = page;
        apply();
    }

    int page() {
        return page;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (vt == null) vt = VelocityTracker.obtain();
        vt.addMovement(ev);
        int a = ev.getActionMasked();
        if (page == 1 && anim == null) gd.onTouchEvent(ev);
        if (longPressed && (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL)) {
            longPressed = false;
            MotionEvent c = MotionEvent.obtain(ev);
            c.setAction(MotionEvent.ACTION_CANCEL);
            super.dispatchTouchEvent(c);
            c.recycle();
            decided = dragH = dragV = false;
            recycleVt();
            return true;
        }
        if (longPressed && a == MotionEvent.ACTION_MOVE) return true;
        boolean r = super.dispatchTouchEvent(ev);
        if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) recycleVt();
        return r;
    }

    private void recycleVt() {
        if (vt != null) {
            vt.recycle();
            vt = null;
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                down(ev);
                return false;
            case MotionEvent.ACTION_MOVE:
                return decide(ev);
            default:
                return false;
        }
    }

    /** Gde je prst spušten (0 = levi kraj, 1 = desni) — za „levo obaveštenja, desno brza podešavanja“. */
    float startFrac = 0.5f;

    private void down(MotionEvent ev) {
        downX = ev.getX();
        startFrac = getWidth() > 0 ? ev.getX() / getWidth() : 0.5f;
        downY = ev.getY();
        decided = dragH = dragV = false;
        longPressed = false;
        if (anim != null) {
            anim.cancel();
            page = Math.round(pos);
        }
        startPos = pos;
    }

    private View scrollChild;

    /** Deo početnog ekrana koji može da se skroluje (prečice). */
    void setScrollChild(View v) {
        scrollChild = v;
    }

    private boolean canScrollAt(MotionEvent ev, float dy) {
        View v = scrollChild;
        if (v == null || !v.isShown()) return false;
        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        float x = ev.getRawX(), y = ev.getRawY();
        if (x < loc[0] || x > loc[0] + v.getWidth() || y < loc[1] || y > loc[1] + v.getHeight()) return false;
        return v.canScrollVertically(dy < 0 ? 1 : -1);
    }

    private boolean decide(MotionEvent ev) {
        if (decided) return dragH || dragV;
        float dx = ev.getX() - downX, dy = ev.getY() - downY;
        if (Math.abs(dx) < slop && Math.abs(dy) < slop) return false;
        decided = true;
        if (Math.abs(dx) > Math.abs(dy) * 1.2f) {
            boolean towardLeft = dx > 0; // prst ide udesno → otkriva levi ekran
            boolean ok = towardLeft
                    ? (page == 2 || (page == 1 && (pages[0] != null || leftAction)))
                    : (page == 0 || (page == 1 && (pages[2] != null || rightAction)));
            if (ok) {
                dragH = true;
                downX = ev.getX();
                startPos = pos;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            }
        } else if (page == 1 && Math.abs(pos - 1f) < 0.01f) {
            // prečice koje ne staju na ekran: prvo se skroluju, pa tek onda pokret otvara listu/obaveštenja
            if (canScrollAt(ev, dy)) return false;
            dragV = true;
        }
        return dragH || dragV;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                down(ev);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!decided) decide(ev);
                if (dragH) {
                    int w = Math.max(1, getWidth());
                    float p = startPos - (ev.getX() - downX) / w;
                    // bez panela na toj strani — samo blago povlačenje, pa radnja
                    if (p < 1f && pages[0] == null) p = 1f - (1f - p) * 0.35f;
                    if (p > 1f && pages[2] == null) p = 1f + (p - 1f) * 0.35f;
                    float lower = pages[0] != null ? 0f : (leftAction ? 0.75f : 1f);
                    float upper = pages[2] != null ? 2f : (rightAction ? 1.25f : 1f);
                    float min = Math.max(lower, page - 1), max = Math.min(upper, page + 1);
                    pos = Math.max(min, Math.min(max, p));
                    apply();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                boolean cancel = ev.getActionMasked() == MotionEvent.ACTION_CANCEL;
                float vx = 0, vy = 0;
                if (vt != null) {
                    vt.addMovement(ev);
                    vt.computeCurrentVelocity(1000);
                    vx = vt.getXVelocity();
                    vy = vt.getYVelocity();
                }
                if (dragH) {
                    finishH(vx, cancel);
                } else if (dragV && !cancel) {
                    float dy = ev.getY() - downY;
                    int th = Ui.dp(getContext(), 70);
                    if (dy < -th || (vy < -fling && dy < -slop * 2)) l.onVertical(true);
                    else if (dy > th || (vy > fling && dy > slop * 2)) l.onVertical(false);
                }
                decided = dragH = dragV = false;
                return true;
            }
            default:
                return true;
        }
    }

    private void finishH(float vx, boolean cancel) {
        if (page == 1 && pos < 1f && pages[0] == null) {
            boolean fire = !cancel && (1f - pos) > 0.04f;
            animateTo(1);
            if (fire) l.onSideAction(true);
            return;
        }
        if (page == 1 && pos > 1f && pages[2] == null) {
            boolean fire = !cancel && (pos - 1f) > 0.04f;
            animateTo(1);
            if (fire) l.onSideAction(false);
            return;
        }
        int target;
        if (!cancel && vx > fling && pos < page) target = page - 1;
        else if (!cancel && vx < -fling && pos > page) target = page + 1;
        else target = Math.round(pos);
        target = Math.max(0, Math.min(2, target));
        if (pages[target] == null) target = 1;
        animateTo(target);
    }

    void animateTo(int target) {
        if (anim != null) anim.cancel();
        final int t = target;
        if (!Prefs.b(getContext(), "anim")) {
            int old = page;
            page = t;
            pos = t;
            apply();
            if (old != t) l.onPage(t);
            return;
        }
        final ValueAnimator va = ValueAnimator.ofFloat(pos, t);
        // trajanje prati preostali put, a kriva nastavlja brzinu prsta (bez trzaja na kraju)
        va.setDuration((long) (200 + 160 * Math.min(1f, Math.abs(pos - t))));
        va.setInterpolator(EASE);
        va.addUpdateListener(a -> {
            pos = (float) a.getAnimatedValue();
            apply();
        });
        va.addListener(new AnimatorListenerAdapter() {
            boolean canceled;

            @Override
            public void onAnimationCancel(Animator a) {
                canceled = true;
            }

            @Override
            public void onAnimationEnd(Animator a) {
                if (anim == va) anim = null;
                if (!canceled) {
                    int old = page;
                    page = t;
                    pos = t;
                    apply();
                    if (old != t) l.onPage(t);
                }
            }
        });
        anim = va;
        va.start();
    }

    void jumpHome() {
        if (anim != null) anim.cancel();
        int old = page;
        page = 1;
        pos = 1f;
        apply();
        if (old != 1) l.onPage(1);
    }

    private void apply() {
        int w = getWidth();
        for (int i = 0; i < 3; i++) {
            View v = pages[i];
            if (v == null) continue;
            float off = i - pos;
            float a = Math.min(1f, Math.abs(off));
            if (i == 1) {
                v.setTranslationX(off * w * 0.25f);
                v.setAlpha(1f - a);
                float s = 1f - 0.06f * a;
                v.setScaleX(s);
                v.setScaleY(s);
            } else {
                v.setTranslationX(off * w);
                v.setAlpha(1f - a * 0.5f);
                float s = 1f - 0.03f * a;
                v.setScaleX(s);
                v.setScaleY(s);
            }
            v.setVisibility(a < 0.999f ? VISIBLE : INVISIBLE);
        }
        l.onPos(pos);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        apply();
    }
}
