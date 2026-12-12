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
    private PrimeArcadeCanvas() {}

    static ValueAnimator startAmbient(View view) {
        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(3600L);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(value -> view.invalidate());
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
        for (int i = 0; i < 30; i++) {
            float x = ((i * 47) % 101) / 100f * width;
            float drift = (phase * (i % 4 + 1) * 17f) % Math.max(1f, height);
            float y = (((i * 61) % 97) / 96f * height + drift) % height;
            float twinkle = .5f + .5f * (float) Math.sin((phase * 6.28318f) + i * 1.7f);
            int a = 10 + Math.round(twinkle * (i % 6 == 0 ? 32 : 13));
            paint.setColor(alpha(i % 3 == 0 ? secondAccent : accent, a));
            float r = i % 7 == 0 ? 1.7f : (i % 3 == 0 ? 1.15f : .7f);
            canvas.drawCircle(x, y, r, paint);
        }

        // Slow scanning band; intentionally very subtle.
        float scanY = (phase * 1.18f % 1f) * height;
        paint.setShader(new LinearGradient(0f, scanY - 18f, 0f, scanY + 18f,
                new int[]{0x00000000, alpha(accent, 16), 0x00000000},
                null, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, scanY - 18f, width, scanY + 18f, paint);
        paint.setShader(null);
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
    }

    /** Faceted, glossy block with a soft coloured aura and a crisp bevel. */
    static void crystal(Canvas canvas, Paint paint, RectF bounds, int color, float phase) {
        float size = Math.min(bounds.width(), bounds.height());
        float radius = size * .20f;
        glow(canvas, paint, bounds.centerX(), bounds.centerY(), size * .72f, color, 32);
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
        RectF edge = new RectF(bounds);
        edge.inset(size * .055f, size * .055f);
        canvas.drawRoundRect(edge, radius * .72f, radius * .72f, paint);
        paint.setStyle(Paint.Style.FILL);

        // Upper glass reflection and lower-cut gemstone facet.
        paint.setColor(alpha(Color.WHITE, 118));
        RectF shine = new RectF(bounds.left + size * .18f, bounds.top + size * .13f,
                bounds.right - size * .18f, bounds.top + size * .225f);
        canvas.drawRoundRect(shine, size * .05f, size * .05f, paint);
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
