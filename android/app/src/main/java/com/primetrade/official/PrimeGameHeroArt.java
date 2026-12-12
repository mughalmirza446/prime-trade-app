package com.primetrade.official;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** Animated premium game emblem artwork for each arcade title. */
final class PrimeGameHeroArt extends View {
    private final String style;
    private final int accent;
    private final int secondary;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();
    private ValueAnimator ambient;

    PrimeGameHeroArt(Context context, String style, int accent, int secondary) {
        super(context);
        this.style = style;
        this.accent = accent;
        this.secondary = secondary;
        setContentDescription(style + " game emblem");
        setLayerType(View.LAYER_TYPE_HARDWARE, null);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (ambient == null) ambient = PrimeArcadeCanvas.startAmbient(this);
    }

    @Override protected void onDetachedFromWindow() {
        if (ambient != null) { ambient.cancel(); ambient = null; }
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        if (w <= 0f || h <= 0f) return;
        float pad = PrimeGameUi.dp(getContext(), 2);
        rect.set(pad, pad, w - pad, h - pad);
        paint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                new int[]{0xFF142F4B, 0xFF081A2D}, null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, PrimeGameUi.dp(getContext(), 17), PrimeGameUi.dp(getContext(), 17), paint);
        paint.setShader(null);
        PrimeArcadeCanvas.glow(canvas, paint, w * .5f, h * .48f,
                Math.min(w, h) * .54f, accent, 55);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(PrimeGameUi.dp(getContext(), 1));
        paint.setColor(0x5579C7E8);
        canvas.drawRoundRect(rect, PrimeGameUi.dp(getContext(), 17), PrimeGameUi.dp(getContext(), 17), paint);
        paint.setStyle(Paint.Style.FILL);

        if ("block".equals(style)) drawBlockEmblem(canvas, w, h);
        else if ("sort".equals(style)) drawSortEmblem(canvas, w, h);
        else if ("snake".equals(style)) drawSnakeEmblem(canvas, w, h);
        else if ("chess".equals(style)) drawChessEmblem(canvas, w, h);
        else drawWordEmblem(canvas, w, h);

        float phase = PrimeArcadeCanvas.phase();
        PrimeArcadeCanvas.neonFrame(canvas, paint, rect, PrimeGameUi.dp(getContext(), 17),
                accent, secondary, phase);

        // A soft holographic reflection travels across the emblem while it is on screen.
        canvas.save();
        canvas.clipRect(rect);
        float stripeWidth = Math.max(PrimeGameUi.dp(getContext(), 7), w * .12f);
        float stripeX = rect.left - h + (rect.width() + h + stripeWidth) * phase;
        paint.setShader(new LinearGradient(stripeX, rect.bottom,
                stripeX + h * .52f, rect.top,
                new int[]{0x00FFFFFF, 0x1AFFFFFF, 0x00FFFFFF},
                null, Shader.TileMode.CLAMP));
        canvas.drawRect(rect, paint);
        paint.setShader(null);
        canvas.restore();
    }

    private void drawBlockEmblem(Canvas canvas, float w, float h) {
        float unit = Math.min(w, h) * .31f;
        canvas.save();
        canvas.rotate(45f, w * .5f, h * .5f);
        rect.set(w * .5f - unit * .57f, h * .5f - unit * .57f,
                w * .5f + unit * .57f, h * .5f + unit * .57f);
        PrimeArcadeCanvas.crystal(canvas, paint, rect, accent, .18f);
        rect.set(w * .5f - unit * 1.47f, h * .5f - unit * .20f,
                w * .5f - unit * .72f, h * .5f + unit * .55f);
        PrimeArcadeCanvas.crystal(canvas, paint, rect, secondary, .7f);
        rect.set(w * .5f + unit * .72f, h * .5f - unit * .92f,
                w * .5f + unit * 1.37f, h * .5f - unit * .27f);
        PrimeArcadeCanvas.crystal(canvas, paint, rect, PrimeGameUi.GOLD, .4f);
        canvas.restore();
    }

    private void drawSortEmblem(Canvas canvas, float w, float h) {
        float cx = w * .5f, top = h * .19f, tubeW = w * .34f, bottom = h * .82f;
        rect.set(cx - tubeW * .5f, top, cx + tubeW * .5f, bottom);
        paint.setColor(0x334BD6F5);
        canvas.drawRoundRect(rect, PrimeGameUi.dp(getContext(), 10), PrimeGameUi.dp(getContext(), 10), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(PrimeGameUi.dp(getContext(), 2));
        paint.setColor(0xFFEAFBFF);
        canvas.drawRoundRect(rect, PrimeGameUi.dp(getContext(), 10), PrimeGameUi.dp(getContext(), 10), paint);
        paint.setStyle(Paint.Style.FILL);
        float innerL = cx - tubeW * .36f, innerR = cx + tubeW * .36f;
        float layerH = (bottom - top) * .19f;
        int[] water = {secondary, accent, PrimeGameUi.GOLD};
        for (int i = 0; i < 3; i++) {
            float y = bottom - PrimeGameUi.dp(getContext(), 3) - (i + 1) * layerH;
            rect.set(innerL, y, innerR, y + layerH + PrimeGameUi.dp(getContext(), 2));
            paint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                    new int[]{PrimeGameUi.blend(water[i], Color.WHITE, .36f), water[i],
                            PrimeGameUi.blend(water[i], Color.BLACK, .24f)},
                    null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect, PrimeGameUi.dp(getContext(), 4), PrimeGameUi.dp(getContext(), 4), paint);
            paint.setShader(null);
            paint.setColor(0x99FFFFFF);
            canvas.drawCircle(innerL + (innerR - innerL) * (.33f + .08f * i),
                    y + layerH * .45f, PrimeGameUi.dp(getContext(), 1.4f), paint);
        }
        paint.setColor(0xAAFFFFFF);
        canvas.drawOval(cx - tubeW * .42f, top - PrimeGameUi.dp(getContext(), 3),
                cx + tubeW * .42f, top + PrimeGameUi.dp(getContext(), 5), paint);
        paint.setColor(0xFFBCEFFF);
        canvas.drawCircle(w * .77f, h * .30f, PrimeGameUi.dp(getContext(), 2), paint);
        canvas.drawCircle(w * .23f, h * .58f, PrimeGameUi.dp(getContext(), 1.5f), paint);
    }

    private void drawWordEmblem(Canvas canvas, float w, float h) {
        float cx = w * .5f, cy = h * .5f, radius = Math.min(w, h) * .28f;
        PrimeArcadeCanvas.orbit(canvas, paint, cx, cy, radius * 1.18f, accent, secondary, .12f);
        float[][] nodes = {
                {cx, cy - radius}, {cx + radius * .88f, cy + radius * .5f},
                {cx - radius * .88f, cy + radius * .5f}
        };
        path.reset();
        path.moveTo(nodes[0][0], nodes[0][1]);
        path.lineTo(nodes[1][0], nodes[1][1]);
        path.lineTo(nodes[2][0], nodes[2][1]);
        path.close();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(PrimeGameUi.dp(getContext(), 5));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(0x553CE9C4);
        canvas.drawPath(path, paint);
        paint.setStrokeWidth(PrimeGameUi.dp(getContext(), 2));
        paint.setColor(0xFFD9FFF7);
        canvas.drawPath(path, paint);
        paint.setStyle(Paint.Style.FILL);
        String[] letters = {"A", "B", "C"};
        int[] colors = {accent, secondary, PrimeGameUi.GOLD};
        for (int i = 0; i < nodes.length; i++) {
            float x = nodes[i][0], y = nodes[i][1];
            PrimeArcadeCanvas.glow(canvas, paint, x, y, PrimeGameUi.dp(getContext(), 12), colors[i], 100);
            paint.setColor(0xFFEDFDF9);
            canvas.drawCircle(x, y, PrimeGameUi.dp(getContext(), 10), paint);
            paint.setColor(0xFF0B3043);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
            paint.setTextSize(PrimeGameUi.dp(getContext(), 11));
            canvas.drawText(letters[i], x, y + PrimeGameUi.dp(getContext(), 4), paint);
        }
    }
    private void drawSnakeEmblem(Canvas canvas, float w, float h) {
        float unit = Math.min(w, h);
        PrimeArcadeCanvas.orbit(canvas, paint, w * .5f, h * .5f, unit * .30f,
                accent, secondary, .14f);
        Path snake = new Path();
        snake.moveTo(w * .22f, h * .66f);
        snake.cubicTo(w * .28f, h * .22f, w * .64f, h * .19f, w * .70f, h * .48f);
        snake.cubicTo(w * .75f, h * .72f, w * .43f, h * .80f, w * .44f, h * .50f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(PrimeGameUi.dp(getContext(), 8));
        paint.setColor(0x554AE8B8);
        canvas.drawPath(snake, paint);
        paint.setStrokeWidth(PrimeGameUi.dp(getContext(), 4));
        paint.setColor(accent);
        canvas.drawPath(snake, paint);
        paint.setStyle(Paint.Style.FILL);
        PrimeArcadeCanvas.glow(canvas, paint, w * .70f, h * .48f,
                PrimeGameUi.dp(getContext(), 13), secondary, 80);
        paint.setColor(0xFFF4FFF8);
        canvas.drawCircle(w * .70f, h * .48f, PrimeGameUi.dp(getContext(), 8), paint);
        paint.setColor(0xFF123348);
        canvas.drawCircle(w * .73f, h * .46f, PrimeGameUi.dp(getContext(), 1.5f), paint);
    }

    private void drawChessEmblem(Canvas canvas, float w, float h) {
        float cx = w * .5f;
        float base = h * .78f;
        rect.set(cx - w * .27f, base - h * .10f, cx + w * .27f, base);
        paint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                new int[]{0xFFFFE6A0, accent, secondary}, null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, PrimeGameUi.dp(getContext(), 8),
                PrimeGameUi.dp(getContext(), 8), paint);
        paint.setShader(null);
        paint.setColor(0x99FFFFFF);
        rect.set(cx - w * .19f, base - h * .13f, cx + w * .19f, base - h * .08f);
        canvas.drawRoundRect(rect, PrimeGameUi.dp(getContext(), 3),
                PrimeGameUi.dp(getContext(), 3), paint);
        paint.setShader(new LinearGradient(cx - w * .19f, h * .27f,
                cx + w * .19f, h * .68f,
                new int[]{0xFFFFF4D1, accent, secondary}, null, Shader.TileMode.CLAMP));
        path.reset();
        path.moveTo(cx - w * .15f, base - h * .14f);
        path.cubicTo(cx - w * .17f, h * .57f, cx - w * .13f, h * .47f, cx - w * .10f, h * .42f);
        path.lineTo(cx - w * .13f, h * .34f);
        path.cubicTo(cx - w * .11f, h * .28f, cx - w * .04f, h * .28f, cx - w * .04f, h * .36f);
        path.lineTo(cx + w * .04f, h * .36f);
        path.cubicTo(cx + w * .04f, h * .28f, cx + w * .11f, h * .28f, cx + w * .13f, h * .34f);
        path.lineTo(cx + w * .10f, h * .42f);
        path.cubicTo(cx + w * .13f, h * .47f, cx + w * .17f, h * .57f, cx + w * .15f, base - h * .14f);
        path.close();
        canvas.drawPath(path, paint);
        paint.setShader(null);
        paint.setColor(0xFFFFF4D6);
        canvas.drawCircle(cx, h * .18f, PrimeGameUi.dp(getContext(), 4), paint);
        canvas.drawRoundRect(cx - PrimeGameUi.dp(getContext(), 2),
                h * .18f - PrimeGameUi.dp(getContext(), 1),
                cx + PrimeGameUi.dp(getContext(), 2),
                h * .34f, PrimeGameUi.dp(getContext(), 2),
                PrimeGameUi.dp(getContext(), 2), paint);
        canvas.drawRoundRect(cx - w * .12f, h * .29f,
                cx + w * .12f, h * .34f, PrimeGameUi.dp(getContext(), 3),
                PrimeGameUi.dp(getContext(), 3), paint);
    }

}
