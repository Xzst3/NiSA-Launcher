package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.RectF;
import android.media.audiofx.Visualizer;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.view.View;

/** Read only FFT magnitudes from Android's output mix. No microphone or audio files. */
final class SpectrumView extends View {
    private final CockpitArt art;
    private final NowPlaying player;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bar=new RectF();
    private final float[] heights=new float[SpectrumBands.COUNT];
    private final float[] magnitudes=new float[SpectrumBands.COUNT];
    private final float[] frame=new float[SpectrumBands.COUNT];
    private final CoverRhythm rhythm=new CoverRhythm();
    private final Paint wave=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path curve=new Path();
    private final Paint column=new Paint(Paint.ANTI_ALIAS_FLAG);
    private int mode=CoverRhythm.CARD;
    private boolean requested,attached,signal;
    private long lastFrame;
    private Handler worker;
    private volatile Reader current;

    SpectrumView(Context c,CockpitArt art,NowPlaying player){
        super(c);this.art=art;this.player=player;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        wave.setStyle(Paint.Style.STROKE);wave.setStrokeJoin(Paint.Join.ROUND);
        wave.setShader(new LinearGradient(0,0,CoverRhythm.WIDTH,0,
                new int[]{0x0049e5fa,0xff3acbfa,0xff92f9ff,0xffe2deff,0xffa389ff,0x00e687ff},
                null,Shader.TileMode.CLAMP));
        column.setColor(0xfffffcf5);column.setStrokeWidth(4);column.setStrokeCap(Paint.Cap.ROUND);
    }
    void active(boolean enabled,int style){
        if(mode!=style){mode=style;rhythm.reset();invalidate();}
        requested=enabled&&style!=CoverRhythm.OFF;
        sync();
    }
    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();attached=true;sync();
    }
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);sync();
    }
    @Override protected void onWindowVisibilityChanged(int visibility){
        super.onWindowVisibilityChanged(visibility);sync();
    }
    @Override protected void onDetachedFromWindow(){
        attached=false;sync();
        if(worker!=null){
            final Handler old=worker;
            // Queue quit behind release on the same looper, including on API 16.
            old.post(new Runnable(){public void run(){old.getLooper().quit();}});
            worker=null;
        }
        super.onDetachedFromWindow();
    }
    private void sync(){
        boolean want=requested&&attached&&hasWindowFocus()&&getWindowVisibility()==VISIBLE&&isShown();
        if(want==(current!=null))return;
        if(want){
            if(worker==null){
                HandlerThread loop=new HandlerThread("NiSA-spectrum",android.os.Process.THREAD_PRIORITY_BACKGROUND);
                loop.start();
                worker=new Handler(loop.getLooper());
            }
            current=new Reader(worker);
            worker.post(current);
        }else{
            final Reader previous=current;
            current=null;
            worker.removeCallbacks(previous);
            worker.post(new Runnable(){public void run(){previous.release();}});
            synchronized(heights){signal=false;}
            rhythm.reset();
            invalidate();
        }
    }

    private final class Reader implements Runnable {
        private final Handler queue;
        private Visualizer effect;
        private byte[] fft;
        private SpectrumBands bands;
        private int quiet;
        Reader(Handler queue){this.queue=queue;}
        private boolean start(){
            effect=new Visualizer(0);
            if(!effect.getEnabled()){
                int[] range=Visualizer.getCaptureSizeRange();
                int size=Math.min(range[1],Math.max(range[0],1024));
                if(effect.setCaptureSize(size)!=Visualizer.SUCCESS)return false;
                if(effect.setEnabled(true)!=Visualizer.SUCCESS)return false;
            }
            int size=effect.getCaptureSize(),hz=effect.getSamplingRate()/1000;
            if(size<128||size>4096||hz<8000)return false;
            fft=new byte[size];bands=new SpectrumBands(size,hz);
            return true;
        }
        @Override public void run(){
            if(current!=this)return;
            try{
                if(effect==null&&!start()){unavailable();return;}
                if(effect.getFft(fft)!=Visualizer.SUCCESS){unavailable();return;}
                boolean valid=bands.update(fft);
                publish(valid);
                quiet=valid?0:quiet+1;
                // ~15 Hz while active. Probe a silent hardware path just four times per second.
                if(current==this)queue.postDelayed(this,quiet>12?250:66);
            }catch(RuntimeException error){unavailable();}
            catch(LinkageError error){unavailable();}
        }
        private void publish(boolean valid){
            synchronized(heights){
                if(current!=this||(!signal&&!valid))return;
                if(valid){
                    System.arraycopy(bands.levels,0,heights,0,heights.length);
                    System.arraycopy(bands.magnitudes,0,magnitudes,0,magnitudes.length);
                }
                signal=valid;lastFrame=SystemClock.uptimeMillis();
            }
            postInvalidateOnAnimation();
        }
        private void unavailable(){
            publish(false);
            release();
            // Unsupported effects and denied permissions stay hidden until playback restarts.
        }
        void release(){
            if(effect==null)return;
            try{effect.release();}catch(RuntimeException ignored){}catch(LinkageError ignored){}
            effect=null;
        }
    }

    @Override protected void onDraw(Canvas c){
        if(current==null||mode==CoverRhythm.OFF)return;
        long time;
        synchronized(heights){
            if(!signal||SystemClock.uptimeMillis()-lastFrame>520){rhythm.reset();return;}
            System.arraycopy(mode==CoverRhythm.WAVE?magnitudes:heights,0,frame,0,frame.length);
            time=lastFrame;
        }
        if(mode==CoverRhythm.WAVE)drawWave(c,time);
        else if(mode==CoverRhythm.BARS)drawBars(c);
        else drawCard(c);
    }

    private void drawWave(Canvas c,long time){
        rhythm.prepare(frame,time);
        float center=getHeight()*.5f;
        for(int n=0;n<CoverRhythm.LAYERS;n++){
            boolean outer=n==0||n==CoverRhythm.LAYERS-1;
            wave.setStrokeWidth(outer?2.2f:1f);
            wave.setAlpha(n==0?245:outer?204:26+3*Math.abs(7-2*n));
            curve.rewind();curve.moveTo(0,center);
            for(int i=1;i<=CoverRhythm.STEPS;i++){
                curve.lineTo((float)getWidth()*i/CoverRhythm.STEPS,center+rhythm.offset(n,i));
            }
            c.drawPath(curve,wave);
        }
    }

    private void drawBars(Canvas c){
        float center=getHeight()*.5f;
        for(int i=0;i<CoverRhythm.BARS_COUNT;i++){
            float u=(float)i/(CoverRhythm.BARS_COUNT-1);
            float x=4+(getWidth()-8)*u,h=CoverRhythm.barHeight(frame,u);
            column.setAlpha(156+Math.round(99*u));
            c.drawLine(x,center-h,x,center+h,column);
        }
    }

    private void drawCard(Canvas c){
        RectF track=player.progressTrack();
        if(track.isEmpty())return;
        float max=player.spectrumHeight();
        if(max<6)return;
        float step=track.width()/frame.length,half=step*.30f,bottom=track.top-6;
        paint.setColor(art.ink);paint.setAlpha(165);
        for(int i=0;i<frame.length;i++){
            float h=frame[i]*max;
            if(h<1)continue;
            // Keep FFT bins in ascending order and display the bass on the right.
            float x=track.right-(i+.5f)*step;
            bar.set(x-half,bottom-h,x+half,bottom);
            c.drawRoundRect(bar,half,half,paint);
        }
    }
}
