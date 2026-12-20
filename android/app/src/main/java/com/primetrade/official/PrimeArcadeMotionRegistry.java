package com.primetrade.official;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.view.View;
import android.view.animation.LinearInterpolator;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.WeakHashMap;

/**
 * One shared, device-aware ambient clock for decorative Game Zone surfaces.
 * A single animator invalidates attached views; it never creates one timer per card.
 */
final class PrimeArcadeMotionRegistry {
    private static final WeakHashMap<View, Boolean> ACTIVE = new WeakHashMap<>();
    private static final WeakHashMap<View, View.OnAttachStateChangeListener> LISTENERS = new WeakHashMap<>();
    private static ValueAnimator animator;
    private static long lastFrameAt;

    private PrimeArcadeMotionRegistry() { }

    static void attach(View view) {
        if (view == null || PrimeGameUi.reducedMotionEnabled(view.getContext())) return;
        if (LISTENERS.containsKey(view)) return;
        PrimeArcadeCanvas.configure(view.getContext());
        WeakReference<View> reference = new WeakReference<>(view);
        View.OnAttachStateChangeListener listener = new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View attached) {
                View target = reference.get();
                if (target != null) register(target);
            }
            @Override public void onViewDetachedFromWindow(View detached) {
                View target = reference.get();
                if (target != null) unregister(target);
            }
        };
        LISTENERS.put(view, listener);
        view.addOnAttachStateChangeListener(listener);
        if (view.isAttachedToWindow()) register(view);
    }

    private static void register(View view) {
        if (view == null || PrimeGameUi.reducedMotionEnabled(view.getContext())) return;
        ACTIVE.put(view, Boolean.TRUE);
        startIfNeeded(view);
    }

    private static void unregister(View view) {
        if (view == null) return;
        ACTIVE.remove(view);
        if (ACTIVE.isEmpty() && animator != null) {
            ValueAnimator old = animator;
            animator = null;
            old.cancel();
        }
    }

    private static void startIfNeeded(View view) {
        if (animator != null && animator.isStarted()) return;
        PrimeArcadeCanvas.configure(view.getContext());
        ValueAnimator clock = ValueAnimator.ofFloat(0f, 1f);
        animator = clock;
        clock.setDuration(4200L);
        clock.setRepeatCount(ValueAnimator.INFINITE);
        clock.setInterpolator(new LinearInterpolator());
        lastFrameAt = 0L;
        clock.addUpdateListener(value -> {
            if (ACTIVE.isEmpty()) {
                if (animator == clock) animator = null;
                clock.cancel();
                return;
            }
            long now = android.os.SystemClock.uptimeMillis();
            int interval = PrimeArcadeCanvas.ambientFrameIntervalMillis();
            if (now - lastFrameAt < interval) return;
            lastFrameAt = now;
            for (View target : new ArrayList<>(ACTIVE.keySet())) {
                if (target == null || !target.isAttachedToWindow()
                        || PrimeGameUi.reducedMotionEnabled(target.getContext())) {
                    if (target != null) ACTIVE.remove(target);
                    continue;
                }
                if (target.getVisibility() == View.VISIBLE && target.isShown()) target.invalidate();
            }
            if (ACTIVE.isEmpty()) {
                if (animator == clock) animator = null;
                clock.cancel();
            }
        });
        clock.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                if (animator == clock) animator = null;
            }
            @Override public void onAnimationCancel(Animator animation) {
                if (animator == clock) animator = null;
            }
        });
        clock.start();
    }
}
