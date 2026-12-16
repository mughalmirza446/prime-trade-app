package com.primetrade.official;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Rect;
import android.graphics.Shader;
import android.view.View;
import android.view.ViewTreeObserver;

/** Animated premium game emblem artwork for each arcade title. */
final class PrimeGameHeroArt extends View {
    private final String style;
    private final int accent;
    private final int secondary;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();
    private final Rect visibleBounds = new Rect();
    private ValueAnimator ambient;
    private ViewTreeObserver.OnScrollChangedListener scrollListener;
    private final Runnable visibilityRefresh = this::updateAmbientVisibility;

    PrimeGameHeroArt(Context context, String style, int accent, int secondary) {
        super(context);
        this.style = style;
        this.accent = accent;
        this.secondary = secondary;
        setContentDescription(style + " game emblem");
        setLayerType(PrimeGamePerformanceProfile.isLowRam(context)
                ? View.LAYER_TYPE_NONE : View.LAYER_TYPE_HARDWARE, null);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        scrollListener = this::updateAmbientVisibility;
        getViewTreeObserver().addOnScrollChangedListener(scrollListener);
        post(visibilityRefresh);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(visibilityRefresh);
        if (scrollListener != null) {
            ViewTreeObserver observer = getViewTreeObserver();
            if (observer.isAlive()) observer.removeOnScrollChangedListener(scrollListener);
            scrollListener = null;
        }
        stopAmbient();
        super.onDetachedFromWindow();
    }

    @Override protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (isAttachedToWindow()) post(visibilityRefresh);
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (isAttachedToWindow()) post(visibilityRefresh);
    }

    /** Only animate emblems that have a meaningful visible area inside the scrolling deck. */
    private void updateAmbientVisibility() {
        boolean visible = isShown()
                && getGlobalVisibleRect(visibleBounds)
                && visibleBounds.width() >= PrimeGameUi.dp(getContext(), 18)
                && visibleBounds.height() >= PrimeGameUi.dp(getContext(), 18);
        if (visible) {
            if (ambient == null) ambient = PrimeArcadeCanvas.startAmbient(this);
        } else {
            stopAmbient();
        }
    }

    private void stopAmbient() {
        if (ambient != null) {
            ambient.cancel();
            ambient = null;
        }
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

        float phase = PrimeArcadeCanvas.phase();
        boolean reduced = PrimeGameUi.reducedMotionEnabled(getContext());
        float pulse = reduced ? 1f : 1f + .024f * (float) Math.sin(phase * 6.28318f);
        float tilt = reduced ? 0f : 1.7f * (float) Math.sin(phase * 6.28318f);
        float lift = reduced ? 0f : PrimeGameUi.dp(getContext(), 1.7f)
                * (float) Math.sin(phase * 6.28318f);
        canvas.save();
        canvas.translate(0f, lift);
        canvas.rotate(tilt, w * .5f, h * .5f);
        canvas.scale(pulse, pulse, w * .5f, h * .5f);
        if ("block".equals(style)) drawBlockEmblem(canvas, w, h);
        else if ("sort".equals(style)) drawSortEmblem(canvas, w, h);
        else if ("snake".equals(style)) drawSnakeEmblem(canvas, w, h);
        else if ("chess".equals(style)) drawChessEmblem(canvas, w, h);
        else if ("merge".equals(style)) drawMergeEmblem(canvas, w, h);
        else if ("memory".equals(style)) drawMemoryEmblem(canvas, w, h);
        else if ("sudoku".equals(style)) drawSudokuEmblem(canvas, w, h);
        else if ("tetris".equals(style)) drawTetrisEmblem(canvas, w, h);
        else if ("connect".equals(style)) drawConnectEmblem(canvas, w, h);
        else if ("checkers".equals(style)) drawCheckersEmblem(canvas, w, h);
        else if ("tictactoe".equals(style)) drawTicTacToeEmblem(canvas, w, h);
        else if ("mines".equals(style)) drawMinesEmblem(canvas, w, h);
        else if ("lights".equals(style)) drawLightsEmblem(canvas, w, h);
        else drawWordEmblem(canvas, w, h);
        canvas.restore();
        PrimeArcadeCanvas.orbit(canvas, paint, w * .5f, h * .5f,
                Math.min(w, h) * .37f, accent, secondary, phase * .62f);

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

    private void drawGlossTile(Canvas canvas, float cx, float cy, float size, int colour, String label) {
        rect.set(cx-size*.5f,cy-size*.5f,cx+size*.5f,cy+size*.5f);
        paint.setShader(new LinearGradient(rect.left,rect.top,rect.right,rect.bottom,
                new int[]{PrimeGameUi.blend(colour,Color.WHITE,.43f),colour,
                        PrimeGameUi.blend(colour,0xFF07192A,.42f)},null,Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect,PrimeGameUi.dp(getContext(),7),PrimeGameUi.dp(getContext(),7),paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(PrimeGameUi.dp(getContext(),1));
        paint.setColor(0xBBFFFFFF);
        canvas.drawRoundRect(rect,PrimeGameUi.dp(getContext(),7),PrimeGameUi.dp(getContext(),7),paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(android.graphics.Typeface.create("sans-serif-black",android.graphics.Typeface.BOLD));
        paint.setTextSize(size*.37f);
        canvas.drawText(label,cx,cy+size*.13f,paint);
        paint.setColor(0x77FFFFFF);
        canvas.drawRoundRect(rect.left+size*.12f,rect.top+size*.09f,
                rect.right-size*.12f,rect.top+size*.17f,size*.04f,size*.04f,paint);
    }

    private void drawMergeEmblem(Canvas canvas,float w,float h) {
        float unit=Math.min(w,h);
        PrimeArcadeCanvas.orbit(canvas,paint,w*.5f,h*.5f,unit*.36f,accent,secondary,.18f);
        drawGlossTile(canvas,w*.36f,h*.43f,unit*.33f,0xFF3BB8E8,"2");
        drawGlossTile(canvas,w*.62f,h*.34f,unit*.36f,0xFFFFC85D,"4");
        drawGlossTile(canvas,w*.55f,h*.69f,unit*.39f,0xFF9C82F5,"8");
    }

    private void drawMemoryEmblem(Canvas canvas,float w,float h) {
        float cardW=w*.40f,cardH=h*.56f,cx=w*.5f,cy=h*.5f;
        for(int i=0;i<3;i++){
            canvas.save();canvas.rotate((i-1)*13f,cx,cy);
            rect.set(cx-cardW*.5f+(i-1)*w*.055f,cy-cardH*.5f,
                    cx+cardW*.5f+(i-1)*w*.055f,cy+cardH*.5f);
            paint.setShader(new LinearGradient(rect.left,rect.top,rect.right,rect.bottom,
                    new int[]{i==2?0xFFFFE6A0:0xFF8DD7ED,i==2?accent:0xFF1E6385,0xFF0B2841},
                    null,Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect,PrimeGameUi.dp(getContext(),8),PrimeGameUi.dp(getContext(),8),paint);
            paint.setShader(null);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(PrimeGameUi.dp(getContext(),1.3f));
            paint.setColor(0xCCFFFFFF);canvas.drawRoundRect(rect,PrimeGameUi.dp(getContext(),8),PrimeGameUi.dp(getContext(),8),paint);
            paint.setStyle(Paint.Style.FILL);canvas.restore();
        }
        PrimeArcadeCanvas.glow(canvas,paint,cx,cy,unitSafe(w,h)*.28f,PrimeGameUi.GOLD,90);
        paint.setColor(0xFFFFF4D2);paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(android.graphics.Typeface.create("serif",android.graphics.Typeface.BOLD));
        paint.setTextSize(h*.43f);canvas.drawText("✦",cx,cy+h*.14f,paint);
    }

    private float unitSafe(float w,float h){return Math.min(w,h);}

    private void drawSudokuEmblem(Canvas canvas,float w,float h) {
        float side=Math.min(w,h)*.69f,left=(w-side)*.5f,top=(h-side)*.5f,cell=side/3f;
        rect.set(left-PrimeGameUi.dp(getContext(),2),top-PrimeGameUi.dp(getContext(),2),
                left+side+PrimeGameUi.dp(getContext(),2),top+side+PrimeGameUi.dp(getContext(),2));
        paint.setShader(new LinearGradient(rect.left,rect.top,rect.right,rect.bottom,
                new int[]{0xFFFFF2CF,accent,secondary},null,Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect,PrimeGameUi.dp(getContext(),8),PrimeGameUi.dp(getContext(),8),paint);
        paint.setShader(null);
        paint.setColor(0xFF12344D);canvas.drawRect(left,top,left+side,top+side,paint);
        paint.setStrokeWidth(PrimeGameUi.dp(getContext(),1.5f));paint.setColor(0xFFD6F0FB);
        paint.setStyle(Paint.Style.STROKE);
        for(int i=0;i<=3;i++){
            float pos=i*cell;
            canvas.drawLine(left+pos,top,left+pos,top+side,paint);
            canvas.drawLine(left,top+pos,left+side,top+pos,paint);
        }
        paint.setStyle(Paint.Style.FILL);paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(android.graphics.Typeface.create("sans-serif-black",android.graphics.Typeface.BOLD));
        paint.setTextSize(cell*.55f);paint.setColor(0xFFFFD477);
        canvas.drawText("1",left+cell*.5f,top+cell*.69f,paint);
        canvas.drawText("5",left+cell*1.5f,top+cell*1.69f,paint);
        canvas.drawText("9",left+cell*2.5f,top+cell*2.69f,paint);
    }

    private void drawTetrisEmblem(Canvas canvas,float w,float h) {
        float unit=Math.min(w,h)*.21f;
        canvas.save();canvas.rotate(-12,w*.5f,h*.5f);
        rect.set(w*.18f,h*.28f,w*.18f+unit,w*.28f+unit);
        PrimeArcadeCanvas.crystal(canvas,paint,rect,accent,.16f);
        rect.set(w*.40f,h*.28f,w*.40f+unit,w*.28f+unit);
        PrimeArcadeCanvas.crystal(canvas,paint,rect,secondary,.34f);
        rect.set(w*.62f,h*.28f,w*.62f+unit,w*.28f+unit);
        PrimeArcadeCanvas.crystal(canvas,paint,rect,PrimeGameUi.GOLD,.2f);
        rect.set(w*.40f,h*.52f,w*.40f+unit,w*.52f+unit);
        PrimeArcadeCanvas.crystal(canvas,paint,rect,PrimeGameUi.GREEN,.12f);
        rect.set(w*.62f,h*.52f,w*.62f+unit,w*.52f+unit);
        PrimeArcadeCanvas.crystal(canvas,paint,rect,0xFFFF8E9A,.2f);
        canvas.restore();
    }

    private void drawConnectEmblem(Canvas canvas,float w,float h) {
        float side=Math.min(w,h)*.64f,left=(w-side)*.5f,top=(h-side)*.5f;
        rect.set(left,top,left+side,top+side*.86f);
        paint.setShader(new LinearGradient(rect.left,rect.top,rect.right,rect.bottom,
                new int[]{0xFF3A80B9,0xFF123E75,0xFF092A52},null,Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect,PrimeGameUi.dp(getContext(),9),PrimeGameUi.dp(getContext(),9),paint);
        paint.setShader(null);
        float cell=side/4f;
        int[][] counters={{1,0,0,2},{2,1,0,0},{1,2,0,0}};
        for(int r=0;r<3;r++)for(int c=0;c<4;c++){
            float x=left+(c+.5f)*cell,y=top+(r+.5f)*cell;
            paint.setColor(0xFF0A2540);canvas.drawCircle(x,y,cell*.34f,paint);
            if(counters[r][c]!=0){
                int a=counters[r][c]==1?0xFFFF9BA8:0xFFFFDE82;
                int b=counters[r][c]==1?0xFFB52B50:0xFFC48A26;
                paint.setShader(new android.graphics.RadialGradient(x-cell*.12f,y-cell*.15f,cell*.42f,
                        new int[]{0xFFFFFFFF,a,b},null,Shader.TileMode.CLAMP));
                canvas.drawCircle(x,y,cell*.32f,paint);paint.setShader(null);
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(PrimeGameUi.dp(getContext(),1));
                paint.setColor(0xAAFFFFFF);canvas.drawCircle(x,y,cell*.32f,paint);paint.setStyle(Paint.Style.FILL);
            }
        }
    }

    private void drawCheckersEmblem(Canvas canvas,float w,float h) {
        float side=Math.min(w,h)*.68f,left=(w-side)*.5f,top=(h-side)*.5f,cell=side/4f;
        canvas.save();canvas.rotate(-10,w*.5f,h*.5f);
        for(int r=0;r<4;r++)for(int c=0;c<4;c++){
            paint.setColor((r+c)%2==0?0xFFEAD9B6:0xFF285C60);
            canvas.drawRect(left+c*cell,top+r*cell,left+(c+1)*cell,top+(r+1)*cell,paint);
        }
        float[][] pieces={{.5f,.5f},{2.5f,1.5f},{1.5f,2.5f}};
        for(int i=0;i<pieces.length;i++){
            float x=left+pieces[i][0]*cell,y=top+pieces[i][1]*cell,radius=cell*.35f;
            int hi=i==1?0xFFFFE6A0:0xFFFF9FA9;
            int lo=i==1?0xFF9A621B:0xFF9E1F43;
            paint.setShader(new android.graphics.RadialGradient(x-radius*.24f,y-radius*.3f,radius*1.7f,
                    new int[]{0xFFFFFFFF,hi,lo},null,Shader.TileMode.CLAMP));
            canvas.drawCircle(x,y,radius,paint);paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(PrimeGameUi.dp(getContext(),1));
            paint.setColor(0xBBFFFFFF);canvas.drawCircle(x,y,radius,paint);paint.setStyle(Paint.Style.FILL);
        }
        canvas.restore();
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


    private void drawTicTacToeEmblem(Canvas canvas,float w,float h) {
        float side=Math.min(w,h)*.66f,left=(w-side)*.5f,top=(h-side)*.5f,cell=side/3f;
        rect.set(left,top,left+side,top+side);
        paint.setShader(new LinearGradient(rect.left,rect.top,rect.right,rect.bottom,
                new int[]{0xFF2B6682,0xFF0A2A48},null,Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect,PrimeGameUi.dp(getContext(),9),PrimeGameUi.dp(getContext(),9),paint);
        paint.setShader(null);
        paint.setStrokeWidth(PrimeGameUi.dp(getContext(),2.1f));
        paint.setStrokeCap(Paint.Cap.ROUND);paint.setColor(0xFFB8E9F2);
        for(int i=1;i<3;i++){
            canvas.drawLine(left+i*cell,top+cell*.13f,left+i*cell,top+side-cell*.13f,paint);
            canvas.drawLine(left+cell*.13f,top+i*cell,left+side-cell*.13f,top+i*cell,paint);
        }
        paint.setStrokeWidth(PrimeGameUi.dp(getContext(),3.3f));
        paint.setColor(accent);
        canvas.drawLine(left+cell*.23f,top+cell*.23f,left+cell*.77f,top+cell*.77f,paint);
        canvas.drawLine(left+cell*.77f,top+cell*.23f,left+cell*.23f,top+cell*.77f,paint);
        paint.setColor(secondary);paint.setStyle(Paint.Style.STROKE);
        canvas.drawCircle(left+cell*2.5f,top+cell*.5f,cell*.27f,paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawMinesEmblem(Canvas canvas,float w,float h) {
        float cx=w*.5f,cy=h*.52f,r=Math.min(w,h)*.22f;
        PrimeArcadeCanvas.glow(canvas,paint,cx,cy,r*1.75f,accent,85);
        paint.setColor(0xFFFFD477);paint.setStrokeWidth(PrimeGameUi.dp(getContext(),3));
        paint.setStrokeCap(Paint.Cap.ROUND);
        for(int i=0;i<8;i++){
            double a=Math.PI*i/4d;
            canvas.drawLine(cx+(float)Math.cos(a)*r*.82f,cy+(float)Math.sin(a)*r*.82f,
                    cx+(float)Math.cos(a)*r*1.28f,cy+(float)Math.sin(a)*r*1.28f,paint);
        }
        paint.setShader(new android.graphics.RadialGradient(cx-r*.25f,cy-r*.30f,r*1.4f,
                new int[]{0xFFFFFFFF,accent,0xFF6F2934},null,Shader.TileMode.CLAMP));
        canvas.drawCircle(cx,cy,r,paint);paint.setShader(null);
        paint.setColor(0xFF172B42);
        canvas.drawCircle(cx-r*.30f,cy-r*.15f,r*.10f,paint);
        canvas.drawCircle(cx+r*.30f,cy-r*.15f,r*.10f,paint);
        paint.setStrokeWidth(PrimeGameUi.dp(getContext(),2));
        canvas.drawLine(cx-r*.25f,cy+r*.30f,cx+r*.25f,cy+r*.30f,paint);
    }

    private void drawLightsEmblem(Canvas canvas,float w,float h) {
        float side=Math.min(w,h)*.68f,gap=PrimeGameUi.dp(getContext(),3);
        float cell=(side-gap*4)/5f,left=(w-side)*.5f,top=(h-side)*.5f;
        for(int r=0;r<5;r++)for(int col=0;col<5;col++){
            float x=left+col*(cell+gap),y=top+r*(cell+gap);
            rect.set(x,y,x+cell,y+cell);
            boolean on=((r*7+col*3)%5==0)||((r+col)%4==0);
            paint.setShader(on?new android.graphics.RadialGradient(x+cell*.3f,y+cell*.25f,cell,
                    new int[]{0xFFFFFFFF,accent,0xFF6B4E2B},null,Shader.TileMode.CLAMP)
                    :new LinearGradient(x,y,x+cell,y+cell,new int[]{0xFF315C78,0xFF0A223A},null,Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect,PrimeGameUi.dp(getContext(),3),PrimeGameUi.dp(getContext(),3),paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(PrimeGameUi.dp(getContext(),.8f));
            paint.setColor(0x88FFFFFF);canvas.drawRoundRect(rect,PrimeGameUi.dp(getContext(),3),PrimeGameUi.dp(getContext(),3),paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

}
