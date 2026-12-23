package com.primetrade.official;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;

import java.util.WeakHashMap;

/**
 * PRIME TRADE native visual finish.
 * Draws a lightweight ambient surface and adds a fine material rim to existing cards.
 * It never replaces view backgrounds, click listeners, Canvas game boards or business data.
 */
final class PrimeTradeVisuals {
    private static final WeakHashMap<View, Boolean> POINTER_TILT_ATTACHED = new WeakHashMap<>();
    private static final WeakHashMap<View, Boolean> ENTRANCE_ANIMATED = new WeakHashMap<>();

    private PrimeTradeVisuals() { }

    private static boolean motionEnabled(Context context) {
        return !PrimeGameUi.reducedMotionEnabled(context)
                && (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled());
    }

    /** Subtle 3D hover response for mouse / stylus; touch input is never intercepted. */
    private static void attachPointerTilt(View view, float density, boolean animate) {
        if (!animate || POINTER_TILT_ATTACHED.containsKey(view)) return;
        POINTER_TILT_ATTACHED.put(view, Boolean.TRUE);
        if (Build.VERSION.SDK_INT >= 21) view.setCameraDistance(5600f * density);
        view.setOnHoverListener((target, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_HOVER_ENTER || action == MotionEvent.ACTION_HOVER_MOVE) {
                float width = Math.max(1f, target.getWidth());
                float height = Math.max(1f, target.getHeight());
                float x = Math.max(-1f, Math.min(1f, (event.getX() / width - .5f) * 2f));
                float y = Math.max(-1f, Math.min(1f, (event.getY() / height - .5f) * 2f));
                target.animate().cancel();
                target.animate()
                        .rotationX(-y * 1.05f)
                        .rotationY(x * 1.25f)
                        .setDuration(95L)
                        .setInterpolator(new DecelerateInterpolator(1.5f))
                        .start();
            } else if (action == MotionEvent.ACTION_HOVER_EXIT) {
                target.animate().cancel();
                target.animate()
                        .rotationX(0f)
                        .rotationY(0f)
                        .setDuration(220L)
                        .setInterpolator(new DecelerateInterpolator(1.5f))
                        .start();
            }
            return false;
        });
    }

    static Drawable createWorkspaceBackdrop(Context context) {
        return new WorkspaceBackdrop(context);
    }

    /** Adds premium material depth to existing section cards without replacing their content or actions. */
    static void applyWorkspaceFinish(ViewGroup sectionBody, boolean gameMode) {
        if (sectionBody == null) return;
        Context context = sectionBody.getContext();
        float density = context.getResources().getDisplayMetrics().density;
        boolean animate = motionEnabled(context);
        for (int i = 0; i < sectionBody.getChildCount(); i++) {
            View child = sectionBody.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE
                    || (!(child instanceof LinearLayout) && !(child instanceof FrameLayout))) continue;
            ViewGroup group = (ViewGroup) child;
            if (group.getChildCount() < 2 || child.getBackground() == null
                    || child.isClickable() || child.isFocusable()) continue;

            float targetElevation = (gameMode ? 4.8f : 3.8f) * density;
            child.setElevation(Math.max(child.getElevation(), targetElevation));
            if (Build.VERSION.SDK_INT >= 21) {
                child.setCameraDistance(5600f * density);
                child.setTranslationZ(Math.max(child.getTranslationZ(), .45f * density));
            }
            if (Build.VERSION.SDK_INT >= 28) {
                child.setOutlineAmbientShadowColor(0x33405C69);
                child.setOutlineSpotShadowColor(gameMode ? 0x5540A5AD : 0x443C7B83);
            }
            if (Build.VERSION.SDK_INT >= 23 && child.getForeground() == null) {
                GradientDrawable rim = new GradientDrawable();
                rim.setColor(Color.TRANSPARENT);
                rim.setCornerRadius((gameMode ? 18f : 16f) * density);
                rim.setStroke(Math.max(1, Math.round(.9f * density)),
                        gameMode ? 0x6678C7D5 : 0x5583A79F);
                child.setForeground(rim);
            }
            attachPointerTilt(child, density, animate);
            if (animate && !ENTRANCE_ANIMATED.containsKey(child)) {
                ENTRANCE_ANIMATED.put(child, Boolean.TRUE);
                child.animate().cancel();
                child.setAlpha(.975f);
                child.setTranslationY(7f * density);
                child.animate()
                        .alpha(1f)
                        .translationY(0f)
                        .setStartDelay(Math.min(i * 17L, 102L))
                        .setDuration(gameMode ? 315L : 285L)
                        .setInterpolator(new DecelerateInterpolator(1.45f))
                        .start();
            }
        }
    }

    private static final class WorkspaceBackdrop extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final float density;

        WorkspaceBackdrop(Context context) {
            density = context.getResources().getDisplayMetrics().density;
        }

        @Override public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            if (bounds.isEmpty()) return;
            float left = bounds.left, top = bounds.top;
            float width = bounds.width(), height = bounds.height();
            paint.setStyle(Paint.Style.FILL);
            paint.setAlpha(255);
            paint.setShader(new LinearGradient(left, top, left + width * .72f, top + height,
                    new int[]{0xFFF5F8FA, 0xFFEAF0F2, 0xFFE6EFED},
                    new float[]{0f, .56f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(bounds, paint);
            paint.setShader(new RadialGradient(left + width * .91f, top + height * .07f,
                    Math.max(width, height) * .53f,
                    new int[]{0x34D8B879, 0x12D8B879, 0x00D8B879},
                    new float[]{0f, .48f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(bounds, paint);
            paint.setShader(new RadialGradient(left + width * .06f, top + height * .58f,
                    Math.max(width, height) * .48f,
                    new int[]{0x252C9F9A, 0x102C9F9A, 0x002C9F9A},
                    new float[]{0f, .48f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(bounds, paint);
            paint.setShader(null);

            // Fine etched drafting lines: low contrast and drawn once per invalidation.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(.5f, density * .45f));
            paint.setColor(0x0D476A70);
            float step = 54f * density;
            for (float x = left + step; x < left + width; x += step) {
                canvas.drawLine(x, top, x, top + height, paint);
            }
            for (float y = top + step; y < top + height; y += step) {
                canvas.drawLine(left, y, left + width, y, paint);
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
        }

        @Override public void setAlpha(int alpha) {
            paint.setAlpha(Math.max(0, Math.min(255, alpha)));
            invalidateSelf();
        }

        @Override public void setColorFilter(android.graphics.ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }
    }
}
