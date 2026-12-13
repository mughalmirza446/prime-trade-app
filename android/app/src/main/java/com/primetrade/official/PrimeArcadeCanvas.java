package com.primetrade.official;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** Shared, lightweight premium arcade rendering effects. Hardware-Canvas friendly. */
final class PrimeArcadeCanvas {
    private static final long AMBIENT_FRAME_INTERVAL_MS = 33L;

    private PrimeArcadeCanvas() {}

    static int ambientFrameIntervalMillis() {
        return (int) AMBIENT_FRAME_INTERVAL_MS;
    }

    static ValueAnimator startAmbient(View view) {
        if (PrimeGameUi.reducedMotionEnabled(view.getContext())) return null;
        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(3600L);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        final long[] lastFrameAt = {0L};
        animator.addUpdateListener(value -> {
            long now = android.os.SystemClock.uptimeMillis();
            if (now - lastFrameAt[0] >= AMBIENT_FRAME_INTERVAL_MS) {
                lastFrameAt[0] = now;
                view.invalidate();
            }
        });
        animator.start();
        return animator;
    }

    static float phase() {
        return (android.os.SystemClock.uptimeMillis() % 3600L) / 3600f;
    }

    private static int alpha(int color, int amount) {
        return (Math.max(0, Math.min(255, amount)) << 24) | (color & 0x00FFFFFF);
    }

    static void glow(Canvas canvas, Paint paint, float x, float y, float radius,
            int color, int strength) {
        if (radius <= 0f) return;
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(x, y, radius,
                new int[]{alpha(color, strength), alpha(color, strength / 3), 0x00000000},
                new float[]{0f, .48f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(x, y, radius, paint);
        paint.setShader(null);
    }

    static void backdrop(Canvas canvas, Paint paint, float width, float height,
            int top, int bottom, int accent, int secondAccent, float phase) {
        if (width <= 0f || height <= 0f) return;
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0f, 0f, width, height,
                new int[]{top, bottom}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, width, height, paint);
        paint.setShader(null);
        glow(canvas, paint, width * .17f, height * .18f,
                Math.max(width, height) * .56f, accent, 34);
        glow(canvas, paint, width * .86f, height * .78f,
                Math.max(width, height) * .48f, secondAccent, 28);

        // A restrained moving star field adds depth without obscuring puzzle pieces.
        for (int i = 0; i < 38; i++) {
            float x = ((i * 47) % 101) / 100f * width;
            float drift = (phase * (i % 4 + 1) * 19f) % Math.max(1f, height);
            float y = (((i * 61) % 97) / 96f * height + drift) % height;
            float twinkle = .5f + .5f * (float) Math.sin((phase * 6.28318f) + i * 1.7f);
            int a = 9 + Math.round(twinkle * (i % 6 == 0 ? 34 : 15));
            paint.setColor(alpha(i % 3 == 0 ? secondAccent : accent, a));
            float r = i % 9 == 0 ? 1.9f : (i % 3 == 0 ? 1.15f : .7f);
            canvas.drawCircle(x, y, r, paint);
            if (i % 11 == 0) {
                paint.setStrokeWidth(.7f);
                paint.setColor(alpha(Color.WHITE, 18 + Math.round(twinkle * 18f)));
                canvas.drawLine(x - 3f, y, x + 3f, y, paint);
                canvas.drawLine(x, y - 3f, x, y + 3f, paint);
            }
        }

        // A restrained perspective floor adds depth without reducing puzzle contrast.
        drawPerspectiveGrid(canvas, paint, width, height, accent, secondAccent, phase);

        // Slow scanning band; intentionally very subtle.
        float scanY = (phase * 1.18f % 1f) * height;
        paint.setShader(new LinearGradient(0f, scanY - 18f, 0f, scanY + 18f,
                new int[]{0x00000000, alpha(accent, 16), 0x00000000},
                null, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, scanY - 18f, width, scanY + 18f, paint);
        paint.setShader(null);

        // Edge vignette keeps foreground pieces readable on bright phone displays.
        paint.setShader(new RadialGradient(width * .5f, height * .48f,
                Math.max(width, height) * .76f,
                new int[]{0x00000000, 0x16020B19}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, width, height, paint);
        paint.setShader(null);
    }

    private static void drawPerspectiveGrid(Canvas canvas, Paint paint, float width,
            float height, int accent, int secondary, float phase) {
        if (height < 100f || width < 100f) return;
        float horizon = height * .72f;
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i <= 10; i++) {
            float edgeX = width * i / 10f;
            paint.setStrokeWidth(i % 5 == 0 ? 1f : .65f);
            paint.setColor(alpha(i % 5 == 0 ? secondary : accent,
                    i % 5 == 0 ? 22 : 11));
            canvas.drawLine(width * .5f, horizon, edgeX, height, paint);
        }
        for (int i = 1; i <= 6; i++) {
            float t = i / 6f;
            float y = horizon + (height - horizon) * t * t;
            paint.setStrokeWidth(i == 6 ? 1f : .7f);
            paint.setColor(alpha(i % 2 == 0 ? secondary : accent, 9 + i * 2));
            canvas.drawLine(0f, y, width, y, paint);
        }
        float sweep = (phase % 1f) * width;
        paint.setStrokeWidth(1f);
        paint.setColor(alpha(secondary, 22));
        canvas.drawLine(Math.max(0f, sweep - width * .07f), horizon + 2f,
                Math.min(width, sweep + width * .07f), horizon + 2f, paint);
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setStyle(Paint.Style.FILL);
    }

    static void neonFrame(Canvas canvas, Paint paint, RectF bounds, float radius,
            int accent, int secondary, float phase) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(5f);
        paint.setColor(alpha(accent, 17 + Math.round(10f * (float) Math.sin(phase * 6.28318f))));
        canvas.drawRoundRect(bounds, radius, radius, paint);
        paint.setStrokeWidth(1.6f);
        paint.setColor(alpha(accent, 170));
        canvas.drawRoundRect(bounds, radius, radius, paint);
        RectF inset = new RectF(bounds);
        inset.inset(3f, 3f);
        paint.setStrokeWidth(.75f);
        paint.setColor(alpha(secondary, 92));
        canvas.drawRoundRect(inset, Math.max(1f, radius - 3f), Math.max(1f, radius - 3f), paint);
        paint.setStyle(Paint.Style.FILL);

        // Fine corner marks make the board feel like a premium arcade instrument.
        float mark = Math.min(bounds.width(), bounds.height()) * .055f;
        paint.setColor(alpha(secondary, 180));
        canvas.drawCircle(bounds.left + radius * .55f, bounds.top + radius * .55f, 1.5f, paint);
        canvas.drawCircle(bounds.right - radius * .55f, bounds.top + radius * .55f, 1.5f, paint);
        canvas.drawCircle(bounds.left + radius * .55f, bounds.bottom - radius * .55f, 1.5f, paint);
        canvas.drawCircle(bounds.right - radius * .55f, bounds.bottom - radius * .55f, 1.5f, paint);
        paint.setStrokeWidth(1.25f);
        paint.setColor(alpha(accent, 110));
        canvas.drawLine(bounds.left + radius, bounds.top + 1.5f,
                bounds.left + radius + mark, bounds.top + 1.5f, paint);
        canvas.drawLine(bounds.right - radius - mark, bounds.bottom - 1.5f,
                bounds.right - radius, bounds.bottom - 1.5f, paint);

        // A travelling specular highlight gives the cabinet frame a subtle metallic sheen.
        float glintWidth = Math.max(18f, bounds.width() * .13f);
        float glintLeft = bounds.left - glintWidth
                + (bounds.width() + glintWidth) * (phase % 1f);
        RectF glint = new RectF(glintLeft, bounds.top + 1f,
                glintLeft + glintWidth, bounds.top + 3.2f);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(glint.left, glint.top, glint.right, glint.bottom,
                new int[]{0x00FFFFFF, alpha(Color.WHITE, 135), 0x00FFFFFF},
                null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(glint, 2f, 2f, paint);
        paint.setShader(null);
    }

    /** Faceted, glossy block with a soft coloured aura and a crisp bevel. */
    static void crystal(Canvas canvas, Paint paint, RectF bounds, int color, float phase) {
        float size = Math.min(bounds.width(), bounds.height());
        float radius = size * .20f;
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(alpha(0xFF020A16, 145));
        canvas.drawRoundRect(bounds.left, bounds.top + size * .085f,
                bounds.right, bounds.bottom + size * .085f, radius, radius, paint);

        paint.setShader(new LinearGradient(bounds.left, bounds.top,
                bounds.right, bounds.bottom,
                new int[]{PrimeGameUi.blend(color, Color.WHITE, .54f),
                        PrimeGameUi.blend(color, Color.WHITE, .10f),
                        PrimeGameUi.blend(color, 0xFF06182A, .37f)},
                new float[]{0f, .46f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(bounds, radius, radius, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, size * .035f));
        paint.setColor(alpha(Color.WHITE, 190));
        canvas.drawRoundRect(bounds.left + size * .055f, bounds.top + size * .055f,
                bounds.right - size * .055f, bounds.bottom - size * .055f,
                radius * .72f, radius * .72f, paint);
        paint.setStyle(Paint.Style.FILL);

        // Upper glass reflection and lower-cut gemstone facet.
        paint.setColor(alpha(Color.WHITE, 118));
        canvas.drawRoundRect(bounds.left + size * .18f, bounds.top + size * .13f,
                bounds.right - size * .18f, bounds.top + size * .225f,
                size * .05f, size * .05f, paint);
        paint.setColor(alpha(PrimeGameUi.blend(color, Color.WHITE, .36f), 92));
        canvas.drawLine(bounds.left + size * .13f, bounds.top + size * .30f,
                bounds.centerX(), bounds.top + size * .48f, paint);
        canvas.drawLine(bounds.centerX(), bounds.top + size * .48f,
                bounds.right - size * .13f, bounds.top + size * .30f, paint);
        paint.setColor(alpha(0xFF071B31, 76));
        canvas.drawLine(bounds.left + size * .18f, bounds.bottom - size * .17f,
                bounds.right - size * .18f, bounds.bottom - size * .17f, paint);
        float glint = .5f + .5f * (float) Math.sin(phase * 6.28318f);
        paint.setColor(alpha(Color.WHITE, 35 + Math.round(glint * 55f)));
        canvas.drawCircle(bounds.left + size * .22f, bounds.top + size * .22f,
                Math.max(.8f, size * .035f), paint);

        // A diagonal moving reflection gives crystal blocks an extra glass-cut highlight.
        canvas.save();
        canvas.clipRect(bounds);
        float sweep = phase % 1f;
        float sweepX = bounds.left - size + (bounds.width() + size) * sweep;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(Math.max(1f, size * .045f));
        paint.setColor(alpha(Color.WHITE, 16 + Math.round(glint * 25f)));
        canvas.drawLine(sweepX, bounds.bottom, sweepX + size * .44f, bounds.top, paint);
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setStyle(Paint.Style.FILL);
        canvas.restore();
    }

    static void orbit(Canvas canvas, Paint paint, float cx, float cy, float radius,
            int accent, int secondary, float phase) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.1f);
        paint.setColor(alpha(accent, 64));
        canvas.drawCircle(cx, cy, radius, paint);
        paint.setStrokeWidth(.65f);
        paint.setColor(alpha(secondary, 45));
        canvas.drawCircle(cx, cy, radius * 1.12f, paint);
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 18; i++) {
            double a = (Math.PI * 2d * i / 18d) + phase * Math.PI * 2d;
            float x = cx + (float) Math.cos(a) * radius;
            float y = cy + (float) Math.sin(a) * radius;
            paint.setColor(alpha(i % 3 == 0 ? secondary : accent, i % 3 == 0 ? 150 : 72));
            canvas.drawCircle(x, y, i % 3 == 0 ? 1.7f : 1.0f, paint);
        }
    }
}
