package io.github.ybshayu.ns.ui.home;

import android.graphics.*;

/** All player styles use the same FFT reader. No extra timers for steady-state playback. */
final class PlayerEffects {
    private final StarField stars=new StarField();
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);
    private final Path[] traces=new Path[CoverRhythm.LAYERS];
    private final Paint line=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);
    private CoverRhythm rhythm;
    private long preparedAt=-1;
    private float traceWidth,amplitude;
    void prepareWave(float[] frame,long time){
        if(time==preparedAt)return;
        if(rhythm==null)rhythm=new CoverRhythm();
        rhythm.prepare(frame,time);
        preparedAt=time;
        amplitude=-1;
    }
    private void dot(Canvas c,float x,float y,float radius,float outer,int i,int alpha){
        p.setColor(i%3==0?0xffffdfad:i%3==1?0xffb5e8ff:0xfffff9f4);
        if(outer>radius){
            p.setAlpha(alpha/12);c.drawCircle(x,y,outer,p);
            p.setAlpha(alpha/5);c.drawCircle(x,y,radius*1.9f,p);
        }
        p.setAlpha(alpha);c.drawCircle(x,y,radius,p);
    }
    void draw(Canvas c,ListeningLayout box,int style,float[] levels,long time,float scale){
        if(scale<=0)return;
        int w=box.screenWidth,h=box.screenBottom;
        if(w<1||h<1)return;
        if(style==ListeningLayout.STARS){
            stars.step(levels,time);
            for(int i=0;i<StarField.COUNT;i++){
                float x=stars.x[i]*w,y=stars.y[i]*h;
                float power=stars.brightness[i];
                float radius=1.05f+i%4*.4f+1.15f*power;
                float outer=radius>2.1f?radius*3.4f:radius;
                float edge=box.starOpacity(x,y,outer);
                if(edge==0)continue;
                edge*=Math.min(1,Math.min(y,h-y)/65);
                if(x>box.x-12&&x<box.x+box.w+12&&y>box.top&&y<box.top+box.side)edge*=.1f;
                if(y<82)edge*=.23f;
                int alpha=(int)((92+148*power)*edge*scale);
                if(alpha>=10)dot(c,x,y,radius,outer,i,alpha);
            }
        }else if(style==ListeningLayout.DESKTOP){
            // Mirror the frequency scale at the centre. The tallest peaks stay at the outside.
            p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(Math.min(9,w/168f));
            p.setColor(0xffffffff);
            for(int i=0;i<112;i++){
                float u=(i+.5f)/112,x=w*u;
                float f=1-Math.abs(u*2-1);
                float magnitude=sample(levels,f);
                float rise=(6+90*magnitude*magnitude)*(1-.63f*f)*scale;
                p.setAlpha((int)(scale*(24+51*magnitude)));
                c.drawLine(x,h,x,h-rise,p);
            }
        }
    }
    // KitKat can rasterize a path before applying canvas scale. Construct it at the
    // player's full width and amplitude so the GPU never enlarges the small cover trace.
    void drawWave(Canvas c,float width,float unit,float scale,float alpha){
        if(width<=0||rhythm==null)return;
        if(traceWidth!=width){
            traceWidth=width;
            amplitude=-1;
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeJoin(Paint.Join.ROUND);
            line.setShader(new LinearGradient(0,0,traceWidth,0,
                    new int[]{0x0049e5fa,0xff3acbfa,0xff92f9ff,0xffe2deff,0xffa389ff,0x00e687ff},
                    null,Shader.TileMode.CLAMP));
        }
        if(scale==0){
            line.setStrokeWidth(2.4f*unit);
            line.setAlpha(Math.round(232*alpha));
            c.drawLine(0,0,traceWidth,0,line);
            return;
        }
        // Parent views may draw several times per FFT sample. Keep the
        // eight paths intact until the sample, layout or settling scale changes.
        boolean rebuild=amplitude!=unit*scale;
        amplitude=unit*scale;
        for(int layer=0;layer<CoverRhythm.LAYERS;layer++){
            boolean outer=layer==0||layer==CoverRhythm.LAYERS-1;
            line.setStrokeWidth((outer?2.2f:1f)*unit);
            line.setAlpha(layer==0?245:outer?204:26+3*Math.abs(7-2*layer));
            if(rebuild){
                Path trace=traces[layer];
                if(trace==null)traces[layer]=trace=new Path();
                trace.rewind();trace.moveTo(0,0);
                for(int i=1;i<=CoverRhythm.STEPS;i++){
                    trace.lineTo(traceWidth*i/CoverRhythm.STEPS,amplitude*rhythm.offset(layer,i));
                }
            }
            c.drawPath(traces[layer],line);
        }
    }
    private static float sample(float[] levels,float u){
        float idx=(levels.length-1)*u;
        int a=Math.min(levels.length-2,(int)idx);
        return levels[a]+(idx-a)*(levels[a+1]-levels[a]);
    }
}
