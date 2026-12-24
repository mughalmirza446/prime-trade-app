package com.primetrade.official;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** Premium animated enamel surface for game cards, stat tiles and arcade panels. */
final class PrimeArcadeSurfaceDrawable extends Drawable {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF face = new RectF();
    private final RectF upperSheen = new RectF();
    private final Path clip = new Path();
    private final float density;
    private final int start, end, stroke, accent;
    private final float radius;
    private int alpha = 255;
    private android.graphics.ColorFilter colorFilter;

    PrimeArcadeSurfaceDrawable(Context context, int start, int end, int stroke,
            int radiusDp, int accent) {
        density = context.getResources().getDisplayMetrics().density;
        this.start = start;
        this.end = end;
        this.stroke = stroke;
        this.accent = accent;
        radius = Math.max(1, radiusDp) * density;
        paint.setDither(true);
    }

    @Override public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        if (bounds.isEmpty()) return;
        face.set(bounds);
        float phase = PrimeArcadeCanvas.phase();
        float pulse = .5f + .5f * (float) Math.sin(phase * 6.28318f);

        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(alpha);
        paint.setColorFilter(colorFilter);
        paint.setShader(new LinearGradient(face.left, face.top, face.right, face.bottom,
                new int[]{start, PrimeGameUi.blend(start, end, .48f), end},
                new float[]{0f, .54f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(face, radius, radius, paint);
        paint.setShader(null);

        float halo = Math.max(face.width(), face.height()) * .78f;
        paint.setShader(new RadialGradient(face.left + face.width() * .18f,
                face.top + face.height() * .10f, Math.max(1f, halo),
                new int[]{withAlpha(accent, 34 + Math.round(pulse * 30f)),
                        withAlpha(accent, 14), 0x00000000},
                new float[]{0f, .48f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(face, radius, radius, paint);
        paint.setShader(null);

        upperSheen.set(face.left + density * 2f, face.top + density * 2f,
                face.right - density * 2f, face.top + Math.max(density * 8f, face.height() * .30f));
        paint.setShader(new LinearGradient(upperSheen.left, upperSheen.top,
                upperSheen.left, upperSheen.bottom,
                new int[]{withAlpha(Color.WHITE, 28), withAlpha(accent, 10), 0x00FFFFFF},
                new float[]{0f, .45f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(upperSheen, Math.max(1f, radius - density * 3f),
                Math.max(1f, radius - density * 3f), paint);
        paint.setShader(null);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, density * 1.1f));
        paint.setColor(withAlpha(stroke, 142 + Math.round(pulse * 62f)));
        canvas.drawRoundRect(face, radius, radius, paint);
        RectF inset = new RectF(face);
        inset.inset(Math.max(1f, density * 2.2f), Math.max(1f, density * 2.2f));
        paint.setStrokeWidth(Math.max(.6f, density * .65f));
        paint.setColor(0x5AFFFFFF);
        canvas.drawRoundRect(inset, Math.max(1f, radius - density * 2f),
                Math.max(1f, radius - density * 2f), paint);

        int save = canvas.save();
        clip.reset();
        clip.addRoundRect(face, radius, radius, Path.Direction.CW);
        canvas.clipPath(clip);
        paint.setStyle(Paint.Style.FILL);
        float glintWidth = Math.max(density * 18f, face.width() * .16f);
        float glintX = face.left - glintWidth
                + (face.width() + glintWidth) * phase;
        RectF glint = new RectF(glintX, face.top + density * 1.5f,
                glintX + glintWidth, face.top + Math.max(density * 3f, face.height() * .055f));
        paint.setShader(new LinearGradient(glint.left, glint.top, glint.right, glint.bottom,
                new int[]{0x00FFFFFF, withAlpha(Color.WHITE, 62 + Math.round(pulse * 74f)),
                        0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(glint, density * 3f, density * 3f, paint);
        paint.setShader(null);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(.7f, density * .8f));
        paint.setColor(withAlpha(accent, 118));
        float mark = Math.min(face.width(), face.height()) * .055f;
        canvas.drawLine(face.left + radius * .65f, face.top + density * 2f,
                face.left + radius * .65f + mark, face.top + density * 2f, paint);
        canvas.drawLine(face.right - radius * .65f - mark, face.bottom - density * 2f,
                face.right - radius * .65f, face.bottom - density * 2f, paint);
        canvas.restoreToCount(save);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColorFilter(null);
        paint.setAlpha(255);
    }

    private int withAlpha(int color, int amount) {
        return (Math.max(0, Math.min(255, amount)) << 24) | (color & 0x00FFFFFF);
    }

    @Override public void setAlpha(int value) {
        alpha = Math.max(0, Math.min(255, value));
        invalidateSelf();
    }

    @Override public void setColorFilter(android.graphics.ColorFilter filter) {
        colorFilter = filter;
        invalidateSelf();
    }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
