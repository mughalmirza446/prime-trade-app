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

    PrimeArcadeHubHero(Context context) {
        super(context);
        setLayerType(View.LAYER_TYPE_HARDWARE, null);
        setContentDescription("PRIME ARCADE ultra gaming lobby with four puzzle games and 3D Chess arena.");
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
        float w=getWidth(), h=getHeight();
        if(w<=0||h<=0)return;
        float phase=PrimeArcadeCanvas.phase();
        rect.set(0,0,w,h);
        paint.setShader(new LinearGradient(0,0,w,h,
                new int[]{0xFF081426,0xFF102D49,0xFF124D59},null,Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect,PrimeGameUi.dp(getContext(),20),PrimeGameUi.dp(getContext(),20),paint);
        paint.setShader(null);
        PrimeArcadeCanvas.glow(canvas,paint,w*.16f,h*.23f,h*.92f,0xFF3D9DFF,52);
        PrimeArcadeCanvas.glow(canvas,paint,w*.83f,h*.77f,h*.88f,0xFF27E0BD,48);

        float cx=w*.77f, cy=h*.53f, radius=Math.min(h*.39f,w*.21f);
        for(int ring=0;ring<4;ring++){
            float r=radius*(.53f+ring*.20f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(PrimeGameUi.dp(getContext(),ring==0?2.2f:1f));
            paint.setColor(ring==0?0xB9F7E9BD:0x457DD2EB);
            rect.set(cx-r,cy-r*.54f,cx+r,cy+r*.54f);
            canvas.save();
            canvas.rotate((phase*360f*(ring%2==0?1f:-.65f))+ring*27f,cx,cy);
            canvas.drawOval(rect,paint);
            canvas.restore();
        }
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

        // A luminous floating crystal/arcade core.
        float pulse=.95f+.05f*(float)Math.sin(phase*6.28318f);
        float core=radius*.42f*pulse;
        path.reset();
        path.moveTo(cx,cy-core*1.17f);
        path.lineTo(cx+core*.82f,cy-core*.45f);
        path.lineTo(cx+core*.76f,cy+core*.62f);
        path.lineTo(cx,cy+core*1.08f);
        path.lineTo(cx-core*.76f,cy+core*.62f);
        path.lineTo(cx-core*.82f,cy-core*.45f);
        path.close();
        paint.setShader(new LinearGradient(cx-core,cy-core,cx+core,cy+core,
                new int[]{0xFFFFE7A7,0xFF4DDCCB,0xFF3D8EF4},null,Shader.TileMode.CLAMP));
        canvas.drawPath(path,paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(PrimeGameUi.dp(getContext(),1.5f));
        paint.setColor(0xDDFFFFFF);canvas.drawPath(path,paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xCCFFFFFF);
        path.reset();path.moveTo(cx,cy-core*1.14f);path.lineTo(cx,cy+core*1.04f);path.lineTo(cx-core*.76f,cy+core*.62f);path.close();
        canvas.drawPath(path,paint);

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
        canvas.drawText("PRO",PrimeGameUi.dp(getContext(),15),PrimeGameUi.dp(getContext(),75),paint);
        paint.setColor(0xFFD1E4F0);
        paint.setTextSize(PrimeGameUi.dp(getContext(),8.5f));
        canvas.drawText("PUZZLE LABS  ·  3D CHESS ARENA",PrimeGameUi.dp(getContext(),15),
                PrimeGameUi.dp(getContext(),h/PrimeGameUi.dp(getContext(),1)-13),paint);

        paint.setColor(0x9979E4E3);
        rect.set(PrimeGameUi.dp(getContext(),15),h-PrimeGameUi.dp(getContext(),7),
                w-PrimeGameUi.dp(getContext(),15),h-PrimeGameUi.dp(getContext(),5));
        canvas.drawRoundRect(rect,PrimeGameUi.dp(getContext(),2),PrimeGameUi.dp(getContext(),2),paint);
        PrimeArcadeCanvas.neonFrame(canvas,paint,new RectF(1,1,w-1,h-1),
                PrimeGameUi.dp(getContext(),20),0xFF58E4DF,0xFFE6C47D,phase);
    }
}
