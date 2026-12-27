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
import io.github.ybshayu.ns.data.DataHub;

/** Read only FFT magnitudes from Android's output mix. No microphone or audio files. */
final class SpectrumView extends View {
    private final CockpitArt art;
    private final NowPlaying player;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bar=new RectF();
    private final float[] heights=new float[SpectrumBands.COUNT];
    private final float[] frame=new float[SpectrumBands.COUNT];
    private final CoverRhythm rhythm=new CoverRhythm();
    private final Paint wave=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path curve=new Path();
    private final Paint column=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RhythmHold hold=new RhythmHold();
    private ListeningLayout listening;
    private int playerStyle;
    private PlayerEffects effects;
    boolean hasWave(){
        synchronized(heights){
            return mode!=CoverRhythm.OFF&&current!=null&&signal&&SystemClock.uptimeMillis()-lastFrame<=520;
        }
    }
    void listening(ListeningLayout box,int style){
        if(listening==box&&playerStyle==style)return;
        listening=box;playerStyle=style;
        if(box!=null&&style!=ListeningLayout.SIMPLE&&effects==null)effects=new PlayerEffects();
        invalidate();
    }
    private final Runnable fade=new Runnable(){public void run(){invalidate();}};
    private String lastTitle="";
    private DataHub.Music lastSource;
    private long switchUntil;
    private int mode=CoverRhythm.CARD;
    private boolean requested,attached,signal,showing;
    private int lastRevision;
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
    void active(boolean visible,int style,DataHub.Music source){
        if(mode!=style||showing!=visible){
            showing=visible;mode=style;clearTail();invalidate();
        }else if(visible&&lastSource!=null&&(lastSource!=source||lastRevision!=source.trackRevision||
                !lastTitle.equals(source.title==null?"":source.title))){
            // Even a gapless track change briefly settles before resuming.
            switchUntil=SystemClock.uptimeMillis()+260;
            invalidate();
        }
        lastRevision=source.trackRevision;lastSource=source;lastTitle=source.title==null?"":source.title;
        requested=visible&&source.playing&&style!=CoverRhythm.OFF;
        sync();
    }
    private void clearTail(){
        removeCallbacks(fade);
        hold.reset();switchUntil=0;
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
        attached=false;sync();clearTail();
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
            invalidate();
        }
    }

    private final class Reader implements Runnable {
        private final Handler queue;
        private Visualizer effect;
        private byte[] fft;
        private SpectrumBands bands;
        private int quiet,retries;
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
                if(effect.getFft(fft)!=Visualizer.SUCCESS){
                    unavailable();
                    // A route switch can invalidate a previously working output mix.
                    if(current==this&&retries++<2)queue.postDelayed(this,1000);
                    return;
                }
                retries=0;
                boolean valid=bands.update(fft);
                publish(valid);
                quiet=valid?0:quiet+1;
                // Original 15 Hz cadence, with fewer probes on a silent path.
                if(current==this)queue.postDelayed(this,quiet>12?250:66);
            }catch(RuntimeException error){unavailable();}
            catch(LinkageError error){unavailable();}
        }
        private void publish(boolean valid){
            synchronized(heights){
                if(current!=this||(!signal&&!valid))return;
                if(valid)System.arraycopy(bands.levels,0,heights,0,heights.length);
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
        if(mode==CoverRhythm.OFF)return;
        long now=SystemClock.uptimeMillis(),time;
        boolean live;
        synchronized(heights){
            time=lastFrame;
            live=current!=null&&signal&&now-time<=520&&now>=switchUntil;
            if(live)System.arraycopy(heights,0,frame,0,frame.length);
        }
        float scale=1,alpha=1;
        if(live){
            if(hold.waiting())removeCallbacks(fade);
            switchUntil=0;
            hold.live();
            if(mode==CoverRhythm.WAVE)rhythm.prepare(frame,time);
        }else{
            boolean first=!hold.waiting();
            int elapsed=hold.elapsed(now);
            if(elapsed>=RhythmHold.TOTAL_MS)return;
            scale=RhythmHold.scale(elapsed);
            alpha=RhythmHold.alpha(elapsed);
            int delay=RhythmHold.HOLD_MS-elapsed;
            if(scale>0||delay<=0)postInvalidateDelayed(33);
            // No redraw loop during the static part of the five-second pause.
            if(first)postDelayed(fade,delay);
        }
        if(listening!=null&&effects!=null){
            effects.draw(c,listening,playerStyle,frame,time,scale);
            c.save();
            c.translate(listening.x,listening.wave);
            if(mode==CoverRhythm.WAVE){
                effects.drawWave(c,listening,rhythm,scale,alpha);
            }else{
                c.scale(listening.w/CoverRhythm.WIDTH,1.6f*listening.size);
                c.translate(0,-CoverRhythm.HEIGHT*.5f);
                drawBars(c,scale,alpha);
            }
            c.restore();
        }else if(mode==CoverRhythm.WAVE)drawWave(c,scale,alpha);
        else if(mode==CoverRhythm.BARS)drawBars(c,scale,alpha);
        else drawCard(c,scale,alpha);
    }

    private void drawWave(Canvas c,float scale,float alpha){
        if(scale==0){
            wave.setStrokeWidth(2.4f);wave.setAlpha(Math.round(232*alpha));
            c.drawLine(0,CoverRhythm.HEIGHT*.5f,CoverRhythm.WIDTH,CoverRhythm.HEIGHT*.5f,wave);
            return;
        }
        float center=CoverRhythm.HEIGHT*.5f;
        for(int n=0;n<CoverRhythm.LAYERS;n++){
            boolean outer=n==0||n==CoverRhythm.LAYERS-1;
            wave.setStrokeWidth(outer?2.2f:1f);
            wave.setAlpha(n==0?245:outer?204:26+3*Math.abs(7-2*n));
            curve.rewind();curve.moveTo(0,center);
            for(int i=1;i<=CoverRhythm.STEPS;i++){
                curve.lineTo((float)CoverRhythm.WIDTH*i/CoverRhythm.STEPS,center+scale*rhythm.offset(n,i));
            }
            c.drawPath(curve,wave);
        }
    }

    private void drawBars(Canvas c,float scale,float alpha){
        float center=CoverRhythm.HEIGHT*.5f;
        column.setStrokeWidth(2.6f+1.4f*scale);
        for(int i=0;i<CoverRhythm.BARS_COUNT;i++){
            float u=(float)i/(CoverRhythm.BARS_COUNT-1);
            float x=4+(CoverRhythm.WIDTH-8)*u;
            column.setAlpha(Math.round((156+99*u)*alpha));
            if(scale>0){
                float h=CoverRhythm.barHeight(frame,u)*scale;
                c.drawLine(x,center-h,x,center+h,column);
            }else c.drawLine(x-1.75f,center,x+1.75f,center,column);
        }
    }

    private void drawCard(Canvas c,float scale,float alpha){
        RectF track=player.progressTrack();
        if(track.isEmpty())return;
        float max=player.spectrumHeight();
        if(max<6)return;
        float step=track.width()/frame.length,half=step*.30f,bottom=track.top-6;
        if(scale==0){
            column.setStrokeWidth(2.6f);column.setAlpha(Math.round(190*alpha));
            for(int i=0;i<frame.length;i++){
                float x=track.left+(i+.5f)*step;
                c.drawLine(x-step*.17f,bottom,x+step*.17f,bottom,column);
            }
            return;
        }
        paint.setColor(art.ink);paint.setAlpha(165);
        for(int i=0;i<frame.length;i++){
            float h=frame[i]*max*scale;
            if(h<1)continue;
            // Keep FFT bins in ascending order and display the bass on the right.
            float x=track.right-(i+.5f)*step;
            bar.set(x-half,bottom-h,x+half,bottom);
            c.drawRoundRect(bar,half,half,paint);
        }
    }
}
