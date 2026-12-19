package com.primetrade.official;

import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewParent;
import android.view.animation.OvershootInterpolator;

/**
 * Adds a light-touch, hardware accelerated perspective tilt to non-interactive hero artwork.
 * It deliberately avoids sensors and runtime permissions: the scene follows direct finger input.
 */
final class PrimeArcadeDepthMotion {
    private PrimeArcadeDepthMotion() { }

    static void attachTouchTilt(View view) {
        if (view == null || PrimeGameUi.reducedMotionEnabled(view.getContext())) return;

        final float density = view.getResources().getDisplayMetrics().density;
        final float maximumTilt = PrimeGamePerformanceProfile.isLowRam(view.getContext())
                ? 3.5f : PrimeGamePerformanceProfile.tier(view.getContext())
                == PrimeGamePerformanceProfile.HIGH ? 8f : 5.5f;
        final float maximumParallax = PrimeGamePerformanceProfile.isLowRam(view.getContext())
                ? 2.5f : 5f;
        final int touchSlop = ViewConfiguration.get(view.getContext()).getScaledTouchSlop();
        view.setCameraDistance(density * 2400f);
        view.setFocusable(true);
        view.setContentDescription(String.valueOf(view.getContentDescription())
                + ". Move your finger horizontally to tilt the 3D scene.");

        view.setOnTouchListener(new View.OnTouchListener() {
            private float downX;
            private float downY;
            private boolean moved;

            @Override public boolean onTouch(View target, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = event.getX();
                        downY = event.getY();
                        moved = false;
                        target.animate().cancel();
                        target.setPivotX(downX);
                        target.setPivotY(downY);
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        float dx = event.getX() - downX;
                        float dy = event.getY() - downY;
                        if (Math.abs(dy) > touchSlop && Math.abs(dy) > Math.abs(dx) * 1.15f) {
                            ViewParent parent = target.getParent();
                            if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
                            settle(target);
                            return false;
                        }
                        moved = moved || Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop;
                        target.setRotationX(rotationXForY(event.getY(), target.getHeight(), maximumTilt));
                        target.setRotationY(rotationYForX(event.getX(), target.getWidth(), maximumTilt));
                        target.setTranslationX(parallaxForPosition(event.getX(), target.getWidth(), maximumParallax * density));
                        target.setTranslationY(-parallaxForPosition(event.getY(), target.getHeight(), maximumParallax * density));
                        target.setTranslationZ(density * (moved ? 11f : 5f));
                        ViewParent parent = target.getParent();
                        if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
                        return true;

                    case MotionEvent.ACTION_UP:
                        if (!moved) target.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                        else PrimeGameUi.haptic(target, HapticFeedbackConstants.VIRTUAL_KEY);
                        settle(target);
                        ViewParent upParent = target.getParent();
                        if (upParent != null) upParent.requestDisallowInterceptTouchEvent(false);
                        return true;

                    case MotionEvent.ACTION_CANCEL:
                        settle(target);
                        ViewParent cancelParent = target.getParent();
                        if (cancelParent != null) cancelParent.requestDisallowInterceptTouchEvent(false);
                        return true;

                    default:
                        return true;
                }
            }
        });
    }

    static float rotationXForY(float y, float height, float maximumDegrees) {
        if (!isFinite(y) || !isFinite(height) || height <= 0f || !isFinite(maximumDegrees)) return 0f;
        float normalized = (height * .5f - y) / (height * .5f);
        return clamp(normalized * maximumDegrees, -Math.abs(maximumDegrees), Math.abs(maximumDegrees));
    }

    static float rotationYForX(float x, float width, float maximumDegrees) {
        if (!isFinite(x) || !isFinite(width) || width <= 0f || !isFinite(maximumDegrees)) return 0f;
        float normalized = (x - width * .5f) / (width * .5f);
        return clamp(normalized * maximumDegrees, -Math.abs(maximumDegrees), Math.abs(maximumDegrees));
    }

    static float parallaxForPosition(float position, float extent, float maximumOffset) {
        if (!isFinite(position) || !isFinite(extent) || extent <= 0f || !isFinite(maximumOffset)) return 0f;
        float normalized = (position - extent * .5f) / (extent * .5f);
        return clamp(normalized * maximumOffset, -Math.abs(maximumOffset), Math.abs(maximumOffset));
    }

    private static void settle(View view) {
        view.animate().cancel();
        view.animate()
                .rotationX(0f)
                .rotationY(0f)
                .translationX(0f)
                .translationY(0f)
                .translationZ(0f)
                .setDuration(360L)
                .setInterpolator(new OvershootInterpolator(.65f))
                .start();
    }

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static boolean isFinite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }
}
