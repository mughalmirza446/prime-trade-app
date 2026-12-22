package com.primetrade.official;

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
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

/**
 * PRIME TRADE native visual finish.
 * Draws a lightweight ambient surface and adds a fine material rim to existing cards.
 * It never replaces view backgrounds, click listeners, Canvas game boards or business data.
 */
final class PrimeTradeVisuals {
    private PrimeTradeVisuals() { }

    static Drawable createWorkspaceBackdrop(Context context) {
        return new WorkspaceBackdrop(context);
    }

    /** Adds depth only to the section's existing top-level card surfaces. */
    static void applyWorkspaceFinish(ViewGroup sectionBody, boolean gameMode) {
        if (sectionBody == null) return;
        Context context = sectionBody.getContext();
        float density = context.getResources().getDisplayMetrics().density;
        for (int i = 0; i < sectionBody.getChildCount(); i++) {
            View child = sectionBody.getChildAt(i);
            if (!(child instanceof LinearLayout) && !(child instanceof FrameLayout)) continue;
            ViewGroup group = (ViewGroup) child;
            if (group.getChildCount() < 2 || child.getBackground() == null
                    || child.isClickable() || child.isFocusable()) continue;

            float targetElevation = (gameMode ? 3.5f : 3.0f) * density;
            child.setElevation(Math.max(child.getElevation(), targetElevation));
            if (Build.VERSION.SDK_INT >= 23 && child.getForeground() == null) {
                GradientDrawable rim = new GradientDrawable();
                rim.setColor(Color.TRANSPARENT);
                rim.setCornerRadius((gameMode ? 17f : 15f) * density);
                rim.setStroke(Math.max(1, Math.round(.8f * density)),
                        gameMode ? 0x5578C7D5 : 0x4483A79F);
                child.setForeground(rim);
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
