package com.primetrade.official;

import android.content.res.Configuration;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewParent;
import android.widget.ScrollView;

/** Measures the real game viewport rather than assuming one phone resolution. */
final class PrimeGameViewport {
    private PrimeGameViewport() { }

    static int widthDp(View child) {
        ScrollView scroll = findScrollView(child);
        float density = child.getResources().getDisplayMetrics().density;
        if (scroll != null && scroll.getWidth() > 0) return Math.round(scroll.getWidth() / density);
        Configuration config = child.getResources().getConfiguration();
        return config.screenWidthDp > 0 ? config.screenWidthDp
                : Math.round(child.getResources().getDisplayMetrics().widthPixels / density);
    }

    static int heightDp(View child) {
        ScrollView scroll = findScrollView(child);
        float density = child.getResources().getDisplayMetrics().density;
        if (scroll != null && scroll.getHeight() > 0) return Math.round(scroll.getHeight() / density);
        Configuration config = child.getResources().getConfiguration();
        if (config.screenHeightDp > 0) return config.screenHeightDp;
        DisplayMetrics metrics = child.getResources().getDisplayMetrics();
        return Math.round(metrics.heightPixels / density);
    }

    static int adaptiveSquareDp(int widthDp, int heightDp, int minimumDp,
                                int maximumDp, int verticalReserveDp) {
        int min = Math.max(1, minimumDp);
        int max = Math.max(min, maximumDp);
        int widthLimit = Math.max(min, widthDp - 34);
        int heightLimit = Math.max(min, heightDp - Math.max(0, verticalReserveDp));
        return Math.max(min, Math.min(max, Math.min(widthLimit, heightLimit)));
    }

    static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static ScrollView findScrollView(View child) {
        ViewParent parent = child.getParent();
        while (parent instanceof View) {
            if (parent instanceof ScrollView) return (ScrollView) parent;
            parent = ((View) parent).getParent();
        }
        return null;
    }

    /** Re-runs a layout calculation whenever the real game viewport changes size. */
    static final class Tracker implements View.OnAttachStateChangeListener, View.OnLayoutChangeListener {
        private final View target;
        private final Runnable onViewportChanged;
        private View viewport;
        private int lastWidth = -1;
        private int lastHeight = -1;

        Tracker(View target, Runnable onViewportChanged) {
            this.target = target;
            this.onViewportChanged = onViewportChanged;
            target.addOnAttachStateChangeListener(this);
            if (target.isAttachedToWindow()) onViewAttachedToWindow(target);
        }

        @Override public void onViewAttachedToWindow(View view) {
            viewport = findScrollView(target);
            if (viewport == null) viewport = target.getRootView();
            viewport.addOnLayoutChangeListener(this);
            postIfChanged();
        }

        @Override public void onViewDetachedFromWindow(View view) {
            if (viewport != null) viewport.removeOnLayoutChangeListener(this);
            viewport = null;
            lastWidth = -1;
            lastHeight = -1;
        }

        @Override public void onLayoutChange(View view, int left, int top, int right, int bottom,
                                             int oldLeft, int oldTop, int oldRight, int oldBottom) {
            postIfChanged();
        }

        private void postIfChanged() {
            if (viewport == null) return;
            int width = viewport.getWidth();
            int height = viewport.getHeight();
            if (width <= 0 || height <= 0 || (width == lastWidth && height == lastHeight)) return;
            lastWidth = width;
            lastHeight = height;
            target.post(onViewportChanged);
        }
    }
}
