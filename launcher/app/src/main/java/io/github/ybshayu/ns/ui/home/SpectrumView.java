package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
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
    private boolean tailQueued;
    private final Runnable redraw=new Runnable(){
        public void run(){tailQueued=false;invalidate();}
    };
    private void cancelRedraw(){
        if(tailQueued){removeCallbacks(redraw);tailQueued=false;}
    }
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
        cancelRedraw();
        hold.reset();switchUntil=0;
    }
    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();attached=true;sync();
    }
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);sync();
    }
    @Override protected void onWindowVisibilityChanged(int visibility){
        super.onWindowVisibilityChanged(visibility);
        if(visibility!=VISIBLE)clearTail();
        sync();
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

    // Keep references to Visualizer in a lazily loaded class. Some TV firmware
    // has no matching native library. A failed load must leave the player usable.
    private static final class Capture {
        private Visualizer effect;
        private byte[] fft;
        private SpectrumBands bands;
        boolean start(){
            effect=new Visualizer(0);
            if(!effect.getEnabled()){
                int[] range=Visualizer.getCaptureSizeRange();
                if(range==null||range.length<2||range[0]>range[1])return false;
                int size=Math.min(range[1],Math.max(range[0],1024));
                if(size<128||size>4096||effect.setCaptureSize(size)!=Visualizer.SUCCESS)return false;
                if(effect.setEnabled(true)!=Visualizer.SUCCESS)return false;
            }
            int size=effect.getCaptureSize(),hz=effect.getSamplingRate()/1000;
            if(size<128||size>4096||hz<8000)return false;
            fft=new byte[size];bands=new SpectrumBands(size,hz);
            return true;
        }
        boolean read(){return effect.getFft(fft)==Visualizer.SUCCESS;}
        boolean update(){return bands.update(fft);}
        void release(){
            if(effect!=null)effect.release();
            effect=null;
        }
    }

    private final class Reader implements Runnable {
        private final Handler queue;
        private Capture capture;
        private int quiet,retries;
        Reader(Handler queue){this.queue=queue;}
        @Override public void run(){
            if(current!=this)return;
            try{
                if(capture==null){
                    capture=new Capture();
                    if(!capture.start()){unavailable();return;}
                }
                if(!capture.read()){
                    unavailable();
                    // Route changes may interrupt an existing audio effect briefly.
                    if(current==this&&retries++<2)queue.postDelayed(this,1000);
                    return;
                }
                retries=0;
                boolean valid=capture.update();
                publish(valid);
                quiet=valid?0:quiet+1;
                if(current==this)queue.postDelayed(this,quiet>12?250:66);
            }catch(RuntimeException error){unavailable();}
            catch(LinkageError error){unavailable();}
        }
        private void publish(boolean valid){
            synchronized(heights){
                if(current!=this||(!signal&&!valid))return;
                if(valid)System.arraycopy(capture.bands.levels,0,heights,0,heights.length);
                signal=valid;lastFrame=SystemClock.uptimeMillis();
            }
            postInvalidateOnAnimation();
        }
        private void unavailable(){
            publish(false);
            release();
        }
        void release(){
            if(capture==null)return;
            try{capture.release();}catch(RuntimeException ignored){}catch(LinkageError ignored){}
            capture=null;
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
            cancelRedraw();
            switchUntil=0;
            hold.live();
            if(mode==CoverRhythm.WAVE){
                if(effects==null)effects=new PlayerEffects();
                effects.prepareWave(frame,time);
            }
        }else{
            int elapsed=hold.elapsed(now);
            if(elapsed>=RhythmHold.TOTAL_MS){cancelRedraw();return;}
            scale=RhythmHold.scale(elapsed);
            alpha=RhythmHold.alpha(elapsed);
            if(!tailQueued)tailQueued=postDelayed(redraw,RhythmHold.nextDelay(elapsed));
        }
        if(listening!=null&&effects!=null){
            effects.draw(c,listening,playerStyle,frame,time,scale);
            c.save();
            c.translate(listening.x,listening.wave);
            if(mode==CoverRhythm.WAVE){
                effects.drawWave(c,listening.w,1.6f*listening.size,scale,alpha);
            }else{
                c.scale(listening.w/CoverRhythm.WIDTH,1.6f*listening.size);
                c.translate(0,-CoverRhythm.HEIGHT*.5f);
                drawBars(c,scale,alpha);
            }
            c.restore();
        }else if(mode==CoverRhythm.WAVE){
            c.save();c.translate(0,CoverRhythm.HEIGHT*.5f);
            effects.drawWave(c,CoverRhythm.WIDTH,1f,scale,alpha);
            c.restore();
        }else if(mode==CoverRhythm.BARS)drawBars(c,scale,alpha);
        else drawCard(c,scale,alpha);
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
