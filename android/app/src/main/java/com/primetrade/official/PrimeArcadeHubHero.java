package com.primetrade.official;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** Animated premium front door for the PRIME TRADE arcade lobby. */
final class PrimeArcadeHubHero extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private android.animation.ValueAnimator ambient;
    private static final float[][] PRISM_VERTICES = {
            {-1f,-1f,-1f},{1f,-1f,-1f},{1f,1f,-1f},{-1f,1f,-1f},
            {-1f,-1f,1f},{1f,-1f,1f},{1f,1f,1f},{-1f,1f,1f}
    };
    private static final int[][] PRISM_FACES = {
            {0,1,2,3},{4,5,6,7},{0,4,7,3},
            {1,5,6,2},{0,1,5,4},{3,2,6,7}
    };
    private static final int[] PRISM_FACE_COLOURS = {
            0x5578D6C6,0x66E6C17B,0x554CAFC1,
            0x665D9DE0,0x5578C5A8,0x66D9A95E
    };
    private final float[][] projectedPrism = new float[8][3];
    private final float[] prismDepth = new float[6];
    private final int[] prismOrder = {0,1,2,3,4,5};

    PrimeArcadeHubHero(Context context) {
        super(context);
        setLayerType(PrimeGamePerformanceProfile.isLowRam(context)
                ? View.LAYER_TYPE_NONE : View.LAYER_TYPE_HARDWARE, null);
        setContentDescription("Interactive 3D PRIME ARCADE lobby. Drag across the prism to tilt the scene; touch feedback is enabled when your haptics preference allows it.");
        PrimeArcadeDepthMotion.attachTouchTilt(this);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (ambient == null) ambient = PrimeArcadeCanvas.startAmbient(this);
    }

    @Override protected void onDetachedFromWindow() {
        if (ambient != null) { ambient.cancel(); ambient = null; }
        super.onDetachedFromWindow();
    }

    /** Rotating six-face prism projected in perspective for a genuine arcade-depth accent. */
    /** Rotating six-face prism projected in perspective with reusable frame buffers. */
    private void drawRotatingPrism(Canvas canvas, float cx, float cy, float radius, float phase) {
        float yaw = phase * 6.28318f;
        float pitch = .42f + .19f * (float) Math.sin(phase * 6.28318f);
        float size = radius * .82f;
        float focal = 3.0f;
        for (int i = 0; i < PRISM_VERTICES.length; i++) {
            float x = PRISM_VERTICES[i][0], y = PRISM_VERTICES[i][1], z = PRISM_VERTICES[i][2];
            float rx = (float) (x * Math.cos(yaw) - z * Math.sin(yaw));
            float rz = (float) (x * Math.sin(yaw) + z * Math.cos(yaw));
            float ry = (float) (y * Math.cos(pitch) - rz * Math.sin(pitch));
            float depth = (float) (y * Math.sin(pitch) + rz * Math.cos(pitch));
            float perspective = focal / Math.max(1.2f, focal - depth * .42f);
            projectedPrism[i][0] = cx + rx * size * perspective;
            projectedPrism[i][1] = cy + ry * size * perspective;
            projectedPrism[i][2] = depth;
        }

        for (int i = 0; i < PRISM_FACES.length; i++) {
            prismOrder[i] = i;
            float depth = 0f;
            for (int index : PRISM_FACES[i]) depth += projectedPrism[index][2] * .25f;
            prismDepth[i] = depth;
        }
        for (int i = 0; i < prismOrder.length - 1; i++) {
            for (int j = i + 1; j < prismOrder.length; j++) {
                if (prismDepth[prismOrder[i]] > prismDepth[prismOrder[j]]) {
                    int swap = prismOrder[i]; prismOrder[i] = prismOrder[j]; prismOrder[j] = swap;
                }
            }
        }
        for (int faceIndex : prismOrder) {
            int[] face = PRISM_FACES[faceIndex];
            path.reset();
            path.moveTo(projectedPrism[face[0]][0], projectedPrism[face[0]][1]);
            for (int k = 1; k < face.length; k++) {
                path.lineTo(projectedPrism[face[k]][0], projectedPrism[face[k]][1]);
            }
            path.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(cx - size, cy - size, cx + size, cy + size,
                    new int[]{0x66FFFFFF, PRISM_FACE_COLOURS[faceIndex], 0x33101B2A},
                    null, Shader.TileMode.CLAMP));
            canvas.drawPath(path, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(PrimeGameUi.dp(getContext(), 1.15f));
            paint.setColor(0x99E8D4A8);
            canvas.drawPath(path, paint);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w=getWidth(), h=getHeight();
        if(w<=0||h<=0)return;
        float phase=PrimeArcadeCanvas.phase();
        rect.set(0,0,w,h);
        paint.setShader(new LinearGradient(0,0,w,h,
                new int[]{0xFF071722,0xFF123A46,0xFF0C2A3B},null,Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect,PrimeGameUi.dp(getContext(),20),PrimeGameUi.dp(getContext(),20),paint);
        paint.setShader(null);
        PrimeArcadeCanvas.glow(canvas,paint,w*.16f,h*.23f,h*.92f,0xFF397E91,32);
        PrimeArcadeCanvas.glow(canvas,paint,w*.83f,h*.77f,h*.88f,0xFFD6A85C,34);

        float cx=w*.77f, cy=h*.53f, radius=Math.min(h*.39f,w*.21f);
        for(int ring=0;ring<4;ring++){
            float r=radius*(.53f+ring*.20f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(PrimeGameUi.dp(getContext(),ring==0?2.2f:1f));
            paint.setColor(ring==0?0xD6FFE5B4:0x7097B8A2);
            rect.set(cx-r,cy-r*.54f,cx+r,cy+r*.54f);
            canvas.save();
            canvas.rotate((phase*360f*(ring%2==0?1f:-.65f))+ring*27f,cx,cy);
            canvas.drawOval(rect,paint);
            canvas.restore();
        }
        drawRotatingPrism(canvas, cx, cy, radius, phase);

        paint.setStyle(Paint.Style.FILL);
        float orbitAngle=phase*6.28318f;
        for(int i=0;i<6;i++){
            float a=orbitAngle+i*(float)Math.PI/3f;
            float x=cx+(float)Math.cos(a)*radius*.78f;
            float y=cy+(float)Math.sin(a)*radius*.38f;
            int color=i%2==0?0xFF66E7D0:0xFFFFD27A;
            PrimeArcadeCanvas.glow(canvas,paint,x,y,PrimeGameUi.dp(getContext(),9),color,72);
            paint.setColor(color);canvas.drawCircle(x,y,PrimeGameUi.dp(getContext(),2.7f),paint);
        }

        // A machined brass medallion with a dark enamel face and raised PRIME TRADE crest.
        float pulse=.985f+.015f*(float)Math.sin(phase*6.28318f);
        float core=radius*.51f*pulse;
        PrimeArcadeCanvas.glow(canvas,paint,cx,cy,core*1.95f,0xFFD8AC63,48);
        paint.setShader(new android.graphics.RadialGradient(cx-core*.34f,cy-core*.43f,core*1.8f,
                new int[]{0xFFFFF0C8,0xFFB78345,0xFF50331F,0xFF14232D},
                new float[]{0f,.44f,.82f,1f},Shader.TileMode.CLAMP));
        canvas.drawCircle(cx,cy,core*1.23f,paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(PrimeGameUi.dp(getContext(),3f));
        paint.setShader(new LinearGradient(cx-core,cy-core,cx+core,cy+core,
                new int[]{0xFFFFF1C5,0xFF835A32,0xFFE8C98C,0xFF5B4028},null,Shader.TileMode.CLAMP));
        canvas.drawCircle(cx,cy,core*1.12f,paint);
        paint.setShader(null);
        paint.setStrokeWidth(PrimeGameUi.dp(getContext(),1f));
        paint.setColor(0xD8FFF0C4);canvas.drawCircle(cx,cy,core*.99f,paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new android.graphics.RadialGradient(cx-core*.28f,cy-core*.42f,core*1.35f,
                new int[]{0xFF2F6B70,0xFF174451,0xFF071D2A},null,Shader.TileMode.CLAMP));
        canvas.drawCircle(cx,cy,core*.91f,paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(PrimeGameUi.dp(getContext(),1.2f));
        paint.setColor(0xA6EBD09B);canvas.drawCircle(cx,cy,core*.78f,paint);
        paint.setStyle(Paint.Style.FILL);
        path.reset();
        path.moveTo(cx,cy-core*.53f);
        path.lineTo(cx+core*.40f,cy-core*.13f);
        path.lineTo(cx+core*.33f,cy+core*.36f);
        path.lineTo(cx,cy+core*.51f);
        path.lineTo(cx-core*.33f,cy+core*.36f);
        path.lineTo(cx-core*.40f,cy-core*.13f);
        path.close();
        paint.setShader(new LinearGradient(cx-core*.45f,cy-core*.5f,cx+core*.45f,cy+core*.5f,
                new int[]{0xFFFFEDB8,0xFFD4A75B,0xFF684127},null,Shader.TileMode.CLAMP));
        canvas.drawPath(path,paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(PrimeGameUi.dp(getContext(),1f));
        paint.setColor(0xDDFFFFFF);canvas.drawPath(path,paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(android.graphics.Typeface.create("serif",android.graphics.Typeface.BOLD));
        paint.setTextSize(PrimeGameUi.dp(getContext(),18));
        paint.setColor(0xFF17323B);canvas.drawText("PT",cx,cy+PrimeGameUi.dp(getContext(),6),paint);
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(PrimeGameUi.dp(getContext(),1.2f));
        paint.setColor(0xAFFFF4D4);
        float glintX=cx-core*.72f+core*1.44f*phase;
        canvas.drawLine(glintX,cy-core*1.06f,glintX+PrimeGameUi.dp(getContext(),11),cy-core*1.06f,paint);
        paint.setStyle(Paint.Style.FILL);

        // Micro grid lines in the lower background imply an arcade floor.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(PrimeGameUi.dp(getContext(),.65f));
        paint.setColor(0x267FD9E5);
        for(int i=0;i<7;i++){
            float x=w*(.43f+i*.085f);
            canvas.drawLine(x,h*.78f,x+PrimeGameUi.dp(getContext(),12),h,paint);
        }
        canvas.drawLine(w*.42f,h*.78f,w,h*.78f,paint);
        paint.setStyle(Paint.Style.FILL);

        paint.setTextAlign(Paint.Align.LEFT);
        paint.setTypeface(android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.BOLD));
        paint.setColor(0xFF8FECDD);
        paint.setTextSize(PrimeGameUi.dp(getContext(),8));
        canvas.drawText("PRIME TRADE  /  GAME ZONE",PrimeGameUi.dp(getContext(),15),
                PrimeGameUi.dp(getContext(),22),paint);
        paint.setColor(Color.WHITE);
        paint.setTextSize(PrimeGameUi.dp(getContext(),22));
        canvas.drawText("ARCADE",PrimeGameUi.dp(getContext(),15),PrimeGameUi.dp(getContext(),51),paint);
        paint.setTextSize(PrimeGameUi.dp(getContext(),13));
        paint.setColor(0xFFE5C58A);
        canvas.drawText("COMMAND DECK",PrimeGameUi.dp(getContext(),15),PrimeGameUi.dp(getContext(),75),paint);
        paint.setColor(0xFFD1E4F0);
        paint.setTextSize(PrimeGameUi.dp(getContext(),8.5f));
        canvas.drawText("15 PREMIUM GAMES  ·  PLAYER CENTRE",PrimeGameUi.dp(getContext(),15),
                PrimeGameUi.dp(getContext(),h/PrimeGameUi.dp(getContext(),1)-13),paint);

        paint.setColor(0x9979E4E3);
        rect.set(PrimeGameUi.dp(getContext(),15),h-PrimeGameUi.dp(getContext(),7),
                w-PrimeGameUi.dp(getContext(),15),h-PrimeGameUi.dp(getContext(),5));
        canvas.drawRoundRect(rect,PrimeGameUi.dp(getContext(),2),PrimeGameUi.dp(getContext(),2),paint);
        PrimeArcadeCanvas.neonFrame(canvas,paint,new RectF(1,1,w-1,h-1),
                PrimeGameUi.dp(getContext(),20),0xFFDAB77D,0xFF74C8B0,phase);
    }
}
