package com.primetrade.official;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** Shared, lightweight premium arcade rendering effects. Hardware-Canvas friendly. */
final class PrimeArcadeCanvas {
    private static volatile int currentTier = PrimeGamePerformanceProfile.HIGH;

    private PrimeArcadeCanvas() {}

    static int ambientFrameIntervalMillis() {
        return currentTier == PrimeGamePerformanceProfile.HIGH ? 33 : 50;
    }

    static void configure(Context context) {
        if (context != null) currentTier = PrimeGamePerformanceProfile.tier(context);
    }

    static ValueAnimator startAmbient(View view) {
        configure(view.getContext());
        if (!PrimeGamePerformanceProfile.allowsAmbient(view.getContext())
                || PrimeGameUi.reducedMotionEnabled(view.getContext())) return null;
        final long frameIntervalMs = PrimeGamePerformanceProfile.ambientFrameIntervalMs(view.getContext());
        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(3600L);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        final long[] lastFrameAt = {0L};
        animator.addUpdateListener(value -> {
            long now = android.os.SystemClock.uptimeMillis();
            if (now - lastFrameAt[0] >= frameIntervalMs) {
                lastFrameAt[0] = now;
                view.invalidate();
            }
        });
        animator.start();
        return animator;
    }

    static float phase() {
        if (currentTier == PrimeGamePerformanceProfile.LOW) return 0f;
        return (android.os.SystemClock.uptimeMillis() % 3600L) / 3600f;
    }

    private static int alpha(int color, int amount) {
        return (Math.max(0, Math.min(255, amount)) << 24) | (color & 0x00FFFFFF);
    }

    static void glow(Canvas canvas, Paint paint, float x, float y, float radius,
            int color, int strength) {
        if (currentTier == PrimeGamePerformanceProfile.LOW || radius <= 0f) return;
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
        if (currentTier == PrimeGamePerformanceProfile.LOW) {
            // A static gradient and a few fixed highlights preserve the arcade mood
            // without continuously allocating shaders or redrawing a particle field.
            for (int i = 0; i < 8; i++) {
                float x = ((i * 37) % 97) / 96f * width;
                float y = ((i * 53) % 89) / 88f * height;
                paint.setColor(alpha(i % 2 == 0 ? accent : secondAccent, 22));
                canvas.drawCircle(x, y, i % 3 == 0 ? 1.35f : .8f, paint);
            }
            return;
        }
        glow(canvas, paint, width * .17f, height * .18f,
                Math.max(width, height) * .56f, accent, 34);
        if (currentTier == PrimeGamePerformanceProfile.HIGH) {
            glow(canvas, paint, width * .86f, height * .78f,
                    Math.max(width, height) * .48f, secondAccent, 28);
        }

        // Keep the moving particle field smaller on mid-range hardware.
        int starCount = currentTier == PrimeGamePerformanceProfile.BALANCED ? 14 : 38;
        for (int i = 0; i < starCount; i++) {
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

        if (currentTier == PrimeGamePerformanceProfile.HIGH) {
            // Perspective floor, scan band and vignette are reserved for high-tier phones.
            drawPerspectiveGrid(canvas, paint, width, height, accent, secondAccent, phase);
            float scanY = (phase * 1.18f % 1f) * height;
            paint.setShader(new LinearGradient(0f, scanY - 18f, 0f, scanY + 18f,
                    new int[]{0x00000000, alpha(accent, 16), 0x00000000},
                    null, Shader.TileMode.CLAMP));
            canvas.drawRect(0f, scanY - 18f, width, scanY + 18f, paint);
            paint.setShader(null);
            paint.setShader(new RadialGradient(width * .5f, height * .48f,
                    Math.max(width, height) * .76f,
                    new int[]{0x00000000, 0x16020B19}, null, Shader.TileMode.CLAMP));
            canvas.drawRect(0f, 0f, width, height, paint);
            paint.setShader(null);
        }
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

    /** Real wood / ivory inlay texture clipped to the exact tile silhouette. */
    static void inlaySurface(Canvas canvas, Paint paint, Path clip, RectF bounds,
            boolean walnut, float detailScale, float phase) {
        if (bounds == null || bounds.width() <= 0f || bounds.height() <= 0f) return;
        if (currentTier == PrimeGamePerformanceProfile.LOW) {
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            paint.setColor(walnut ? 0xFF69452F : 0xFFE8D7B8);
            canvas.drawRect(bounds, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.BUTT);
            paint.setStrokeWidth(Math.max(.55f, detailScale));
            paint.setColor(walnut ? 0x557A4E30 : 0x558E7958);
            float y1 = bounds.top + bounds.height() * .34f;
            float y2 = bounds.top + bounds.height() * .69f;
            canvas.drawLine(bounds.left + 1f, y1, bounds.right - 1f, y1, paint);
            canvas.drawLine(bounds.left + 1f, y2, bounds.right - 1f, y2, paint);
            paint.setStrokeWidth(Math.max(.5f, detailScale * .7f));
            paint.setColor(walnut ? 0x668F694A : 0x66FFF7E8);
            canvas.drawRect(bounds, paint);
            paint.setStyle(Paint.Style.FILL);
            return;
        }
        int save = canvas.save();
        if (clip != null) canvas.clipPath(clip);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                walnut
                        ? new int[]{0xFF936443, 0xFF69442D, 0xFF3B261B}
                        : new int[]{0xFFFFF8E8, 0xFFEAD9B9, 0xFFC8AD82},
                new float[]{0f, .57f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(bounds, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        float width = Math.max(.55f, detailScale);
        if (walnut) {
            // Fine, irregular grain lines follow the long axis of real walnut boards.
            for (int i = 0; i < 6; i++) {
                float y = bounds.top + bounds.height() * (i + 1f) / 7f;
                float wave = (float) Math.sin(phase * 6.28318f + i * 1.41f)
                        * bounds.height() * .018f;
                paint.setStrokeWidth(width * (i % 3 == 0 ? 1.3f : .65f));
                paint.setColor(i % 2 == 0 ? 0x247B4B2B : 0x1DFFE0B0);
                canvas.drawLine(bounds.left - 1f, y + wave,
                        bounds.right + 1f, y - wave * .45f, paint);
            }
            paint.setStrokeWidth(width * .55f);
            paint.setColor(0x1B1A0E08);
            float knotX = bounds.left + bounds.width() * (.28f + .42f * ((phase + .35f) % 1f));
            float knotY = bounds.top + bounds.height() * .52f;
            canvas.drawOval(knotX - bounds.width() * .10f, knotY - bounds.height() * .045f,
                    knotX + bounds.width() * .10f, knotY + bounds.height() * .045f, paint);
        } else {
            // Ivory stone receives quiet mineral veins rather than a synthetic glow.
            paint.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 0; i < 3; i++) {
                float y = bounds.top + bounds.height() * (.22f + i * .27f);
                float bend = bounds.width() * (.08f + .02f * i);
                paint.setStrokeWidth(width * .7f);
                paint.setColor(0x1D8D7758);
                canvas.drawLine(bounds.left - 1f, y, bounds.left + bounds.width() * .42f,
                        y - bend, paint);
                canvas.drawLine(bounds.left + bounds.width() * .42f, y - bend,
                        bounds.right + 1f, y + bend * .35f, paint);
            }
        }
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setStyle(Paint.Style.FILL);
        canvas.restoreToCount(save);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
    }

    /** Carved walnut cabinet face with layered bevels and softly lit grain. */
    static void woodFrame(Canvas canvas, Paint paint, RectF bounds,
            float radius, float density, float phase) {
        if (bounds == null || bounds.width() <= 0f || bounds.height() <= 0f) return;
        if (currentTier == PrimeGamePerformanceProfile.LOW) {
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF68452F);
            canvas.drawRoundRect(bounds, radius, radius, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, density));
            paint.setColor(0xFFD6B17D);
            canvas.drawRoundRect(bounds, radius, radius, paint);
            float inset = Math.max(2f, density * 2f);
            paint.setStrokeWidth(Math.max(.7f, density * .65f));
            paint.setColor(0x887E5738);
            canvas.drawRoundRect(bounds.left + inset, bounds.top + inset,
                    bounds.right - inset, bounds.bottom - inset,
                    Math.max(1f, radius - inset), Math.max(1f, radius - inset), paint);
            paint.setStyle(Paint.Style.FILL);
            return;
        }
        int save = canvas.save();
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[]{0xFFDAB27D, 0xFF855832, 0xFF3E271A, 0xFF9B6A3F},
                new float[]{0f, .20f, .72f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(bounds, radius, radius, paint);
        paint.setShader(null);
        Path clip = new Path();
        clip.addRoundRect(bounds, radius, radius, Path.Direction.CW);
        canvas.clipPath(clip);
        paint.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 9; i++) {
            float y = bounds.top + bounds.height() * (i + 1f) / 10f;
            float w = Math.max(.6f, density * (i % 3 == 0 ? 1.1f : .55f));
            paint.setStrokeWidth(w);
            paint.setColor(i % 2 == 0 ? 0x2BFFE2B0 : 0x2830180D);
            float drift = (float) Math.sin(phase * 6.28318f + i) * radius * .13f;
            canvas.drawLine(bounds.left - 2f, y + drift,
                    bounds.right + 2f, y - drift * .5f, paint);
        }
        paint.setColor(0x9DF8E4B8);
        paint.setStrokeWidth(Math.max(1f, density * 1.2f));
        RectF inner = new RectF(bounds);
        inner.inset(Math.max(2f, density * 2f), Math.max(2f, density * 2f));
        canvas.drawRoundRect(inner, Math.max(1f, radius - density * 2f),
                Math.max(1f, radius - density * 2f), paint);
        paint.setColor(0x880A0806);
        paint.setStrokeWidth(Math.max(1f, density * 1.4f));
        inner.inset(Math.max(2f, density * 2f), Math.max(2f, density * 2f));
        canvas.drawRoundRect(inner, Math.max(1f, radius - density * 4f),
                Math.max(1f, radius - density * 4f), paint);
        paint.setStyle(Paint.Style.FILL);
        canvas.restoreToCount(save);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
    }

    /** Weighty enamel / stone disc with contact shadow, polished rim and specular reflection. */
    static void polishedDisc(Canvas canvas, Paint paint, float cx, float cy, float radius,
            int highlight, int mid, int dark, int rim, float density, float phase) {
        if (radius <= 0f) return;
        if (currentTier == PrimeGamePerformanceProfile.LOW) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(alpha(dark, 145));
            canvas.drawCircle(cx, cy + Math.max(1f, radius * .10f), radius, paint);
            paint.setColor(mid);
            canvas.drawCircle(cx, cy, radius, paint);
            paint.setColor(alpha(highlight, 105));
            canvas.drawCircle(cx - radius * .22f, cy - radius * .28f, radius * .42f, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(.9f, density));
            paint.setColor(rim);
            canvas.drawCircle(cx, cy, radius * .965f, paint);
            paint.setStyle(Paint.Style.FILL);
            return;
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(cx, cy + radius * .42f, radius * 1.42f,
                new int[]{0x99000000, 0x4D000000, 0x00000000},
                new float[]{0f, .62f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawOval(cx - radius * 1.08f, cy - radius * .38f,
                cx + radius * 1.08f, cy + radius * 1.12f, paint);
        paint.setShader(new RadialGradient(cx - radius * .34f, cy - radius * .43f,
                radius * 1.75f, new int[]{highlight, mid, dark},
                new float[]{0f, .46f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(.9f, density));
        paint.setColor(rim);
        canvas.drawCircle(cx, cy, radius * .965f, paint);
        paint.setStrokeWidth(Math.max(.6f, density * .55f));
        paint.setColor(0x66FFFFFF);
        canvas.drawCircle(cx, cy, radius * .79f, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(cx - radius * .62f, cy - radius * .62f,
                cx + radius * .15f, cy - radius * .08f,
                new int[]{0x77FFFFFF, 0x20FFFFFF, 0x00FFFFFF},
                null, Shader.TileMode.CLAMP));
        canvas.drawOval(cx - radius * .66f, cy - radius * .72f,
                cx + radius * .10f, cy - radius * .30f, paint);
        paint.setShader(null);
        float sparkle = .5f + .5f * (float) Math.sin(phase * 6.28318f);
        paint.setColor(alpha(Color.WHITE, 28 + Math.round(sparkle * 50f)));
        canvas.drawCircle(cx - radius * .36f, cy - radius * .47f,
                Math.max(.7f, density * .7f), paint);
    }

    /** Tactile extruded game tile: contact shadow, bevel, enamel face and moving glint. */
    static void raisedTile(Canvas canvas, Paint paint, RectF bounds, float radius,
            int top, int middle, int lower, int rim, float depth, float phase) {
        if (bounds == null || bounds.width() <= 0f || bounds.height() <= 0f) return;
        float safeDepth = Math.max(1f, depth);
        if (currentTier == PrimeGamePerformanceProfile.LOW) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(alpha(lower, 205));
            canvas.drawRoundRect(bounds.left, bounds.top + safeDepth, bounds.right,
                    bounds.bottom + safeDepth, radius, radius, paint);
            paint.setShader(null);
            paint.setColor(middle);
            canvas.drawRoundRect(bounds, radius, radius, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, safeDepth * .22f));
            paint.setColor(rim);
            canvas.drawRoundRect(bounds, radius, radius, paint);
            paint.setStyle(Paint.Style.FILL);
            return;
        }
        int save = canvas.save();
        RectF base = new RectF(bounds);
        base.offset(0f, safeDepth);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(base.left, base.top, base.right, base.bottom,
                new int[]{lower, alpha(lower, 235), alpha(0xFF030A12, 220)},
                null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(base, radius, radius, paint);
        paint.setShader(null);
        paint.setColor(0x66000000);
        canvas.drawRoundRect(base.left, base.top + safeDepth * .55f,
                base.right, base.bottom + safeDepth * .7f, radius, radius, paint);
        paint.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[]{top, middle, lower}, new float[]{0f, .56f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(bounds, radius, radius, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, safeDepth * .28f));
        paint.setColor(rim);
        canvas.drawRoundRect(bounds, radius, radius, paint);
        RectF inner = new RectF(bounds);
        inner.inset(Math.max(1f, safeDepth * .5f), Math.max(1f, safeDepth * .5f));
        paint.setStrokeWidth(Math.max(.7f, safeDepth * .14f));
        paint.setColor(0x66FFFFFF);
        canvas.drawRoundRect(inner, Math.max(1f, radius-safeDepth), Math.max(1f, radius-safeDepth), paint);
        paint.setStyle(Paint.Style.FILL);
        Path clip = new Path();
        clip.addRoundRect(bounds, radius, radius, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);
        float glintWidth = Math.max(8f, bounds.width() * .19f);
        float glintLeft = bounds.left - glintWidth + (bounds.width() + glintWidth) * (phase % 1f);
        RectF glint = new RectF(glintLeft, bounds.top + safeDepth,
                glintLeft + glintWidth, bounds.top + Math.max(2f, safeDepth * 1.9f));
        paint.setShader(new LinearGradient(glint.left, glint.top, glint.right, glint.bottom,
                new int[]{0x00FFFFFF, 0x55FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(glint, safeDepth, safeDepth, paint);
        paint.setShader(null);
        canvas.restore();
        canvas.restoreToCount(save);
        paint.setStyle(Paint.Style.FILL);
    }

    static void neonFrame(Canvas canvas, Paint paint, RectF bounds, float radius,
            int accent, int secondary, float phase) {
        if (currentTier == PrimeGamePerformanceProfile.LOW) {
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(alpha(0xFF020A12, 95));
            canvas.drawRoundRect(bounds.left, bounds.top + 2f, bounds.right, bounds.bottom + 2f,
                    radius, radius, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.25f);
            paint.setColor(alpha(accent, 180));
            canvas.drawRoundRect(bounds, radius, radius, paint);
            paint.setStyle(Paint.Style.FILL);
            return;
        }
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(alpha(0xFF020A12, 105));
        RectF shadow = new RectF(bounds);
        shadow.offset(0f, 3.2f);
        canvas.drawRoundRect(shadow, radius, radius, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(5f);
        paint.setColor(alpha(accent, 18 + Math.round(9f * (float) Math.sin(phase * 6.28318f))));
        canvas.drawRoundRect(bounds, radius, radius, paint);
        paint.setStrokeWidth(3.1f);
        paint.setColor(alpha(0xFF050B12, 205));
        canvas.drawRoundRect(bounds, radius, radius, paint);
        paint.setStrokeWidth(1.8f);
        paint.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[]{alpha(Color.WHITE, 190), alpha(accent, 205), alpha(secondary, 150)},
                null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(bounds, radius, radius, paint);
        paint.setShader(null);
        RectF inset = new RectF(bounds);
        inset.inset(3f, 3f);
        paint.setStrokeWidth(.85f);
        paint.setColor(alpha(secondary, 125));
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
    /** Faceted 3D glass block with an extruded side wall, bevels and animated specular light. */
    static void crystal(Canvas canvas, Paint paint, RectF bounds, int color, float phase) {
        if (bounds == null || bounds.width() <= 0f || bounds.height() <= 0f) return;
        if (currentTier == PrimeGamePerformanceProfile.LOW) {
            float size = Math.min(bounds.width(), bounds.height());
            float depth = Math.max(1f, size * .075f);
            float radius = size * .20f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(alpha(PrimeGameUi.blend(color, 0xFF061426, .62f), 255));
            canvas.drawRoundRect(bounds.left, bounds.top + depth, bounds.right,
                    bounds.bottom + depth, radius, radius, paint);
            paint.setColor(color);
            canvas.drawRoundRect(bounds, radius, radius, paint);
            paint.setColor(alpha(PrimeGameUi.blend(color, Color.WHITE, .42f), 190));
            canvas.drawRoundRect(bounds.left + size * .12f, bounds.top + size * .10f,
                    bounds.right - size * .12f, bounds.top + size * .19f,
                    size * .06f, size * .06f, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, size * .025f));
            paint.setColor(alpha(Color.WHITE, 180));
            canvas.drawRoundRect(bounds, radius, radius, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(alpha(Color.WHITE, 76));
            canvas.drawRoundRect(bounds.left + size * .18f, bounds.top + size * .13f,
                    bounds.right - size * .18f, bounds.top + size * .21f,
                    size * .05f, size * .05f, paint);
            return;
        }
        int save = canvas.save();
        float size = Math.min(bounds.width(), bounds.height());
        float radius = size * .20f;
        float depth = size * .095f;

        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(bounds.centerX(), bounds.bottom + depth * .55f,
                size * .82f, new int[]{0x99000000, 0x44000000, 0x00000000},
                new float[]{0f, .58f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawOval(bounds.left - depth * .12f, bounds.bottom - depth * .12f,
                bounds.right + depth * .12f, bounds.bottom + depth * 1.55f, paint);
        paint.setShader(null);

        RectF side = new RectF(bounds);
        side.offset(depth * .06f, depth);
        paint.setShader(new LinearGradient(side.left, side.top, side.right, side.bottom,
                new int[]{PrimeGameUi.blend(color, 0xFF10253B, .20f),
                        PrimeGameUi.blend(color, 0xFF071629, .52f),
                        PrimeGameUi.blend(color, 0xFF020914, .72f)},
                new float[]{0f, .46f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(side, radius, radius, paint);
        paint.setShader(null);

        Path lowerFacet = new Path();
        lowerFacet.moveTo(bounds.left + radius * .45f, bounds.bottom - radius * .12f);
        lowerFacet.lineTo(bounds.right - radius * .45f, bounds.bottom - radius * .12f);
        lowerFacet.lineTo(bounds.right - radius * .35f + depth * .06f, bounds.bottom + depth);
        lowerFacet.lineTo(bounds.left + radius * .35f + depth * .06f, bounds.bottom + depth);
        lowerFacet.close();
        paint.setShader(new LinearGradient(bounds.left, bounds.bottom, bounds.right,
                bounds.bottom + depth,
                new int[]{PrimeGameUi.blend(color, Color.WHITE, .12f),
                        PrimeGameUi.blend(color, 0xFF061426, .70f)},
                null, Shader.TileMode.CLAMP));
        canvas.drawPath(lowerFacet, paint);
        paint.setShader(null);

        paint.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[]{PrimeGameUi.blend(color, Color.WHITE, .54f),
                        PrimeGameUi.blend(color, Color.WHITE, .10f),
                        PrimeGameUi.blend(color, 0xFF06182A, .37f)},
                new float[]{0f, .46f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(bounds, radius, radius, paint);
        paint.setShader(null);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, size * .035f));
        paint.setColor(alpha(Color.WHITE, 198));
        canvas.drawRoundRect(bounds, radius, radius, paint);
        RectF inset = new RectF(bounds);
        inset.inset(size * .055f, size * .055f);
        paint.setStrokeWidth(Math.max(.65f, size * .012f));
        paint.setColor(alpha(PrimeGameUi.blend(color, Color.WHITE, .58f), 126));
        canvas.drawRoundRect(inset, radius * .72f, radius * .72f, paint);
        paint.setStyle(Paint.Style.FILL);

        paint.setColor(alpha(Color.WHITE, 118));
        canvas.drawRoundRect(bounds.left + size * .18f, bounds.top + size * .13f,
                bounds.right - size * .18f, bounds.top + size * .225f,
                size * .05f, size * .05f, paint);
        Path facet = new Path();
        facet.moveTo(bounds.left + size * .13f, bounds.top + size * .30f);
        facet.lineTo(bounds.centerX(), bounds.top + size * .48f);
        facet.lineTo(bounds.right - size * .13f, bounds.top + size * .30f);
        facet.close();
        paint.setColor(alpha(PrimeGameUi.blend(color, Color.WHITE, .52f), 72));
        canvas.drawPath(facet, paint);
        paint.setColor(alpha(0xFF071B31, 76));
        canvas.drawLine(bounds.left + size * .18f, bounds.bottom - size * .17f,
                bounds.right - size * .18f, bounds.bottom - size * .17f, paint);

        float glint = .5f + .5f * (float) Math.sin(phase * 6.28318f);
        paint.setColor(alpha(Color.WHITE, 35 + Math.round(glint * 55f)));
        canvas.drawCircle(bounds.left + size * .22f, bounds.top + size * .22f,
                Math.max(.8f, size * .035f), paint);
        canvas.save();
        canvas.clipRect(bounds);
        float sweep = phase % 1f;
        float sweepX = bounds.left - size + (bounds.width() + size) * sweep;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(Math.max(1f, size * .045f));
        paint.setColor(alpha(Color.WHITE, 18 + Math.round(glint * 28f)));
        canvas.drawLine(sweepX, bounds.bottom, sweepX + size * .44f, bounds.top, paint);
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setStyle(Paint.Style.FILL);
        canvas.restore();
        canvas.restoreToCount(save);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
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
