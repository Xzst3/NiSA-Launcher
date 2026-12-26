package cn.hoax.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.media.audiofx.Visualizer;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.view.View;

/** Transparent overlay. Read the Android output mix only during foreground playback. */
final class SpectrumView extends View {
    private static final int FRESH_MS=520;
    private final float[] heights=new float[SpectrumBands.COUNT];
    private final float[] frame=new float[SpectrumBands.COUNT];
    private final CoverRhythm rhythm=new CoverRhythm();
    private final Paint column=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RhythmHold hold=new RhythmHold();
    private final PlayerEffects effects=new PlayerEffects();
    private final Runnable redraw=new Runnable(){public void run(){invalidate();}};
    private ListeningLayout listening;
    private int playerStyle=ListeningLayout.SIMPLE;
    private String lastTitle="";
    private long lastRevision=-1,switchUntil;
    private boolean requested,attached,signal;
    private long lastFrame;
    private Handler worker;
    private volatile Reader current;

    SpectrumView(Context c){
        super(c);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        column.setColor(0xfffffcf5);
        column.setStrokeCap(Paint.Cap.ROUND);
    }
    boolean hasWave(){
        synchronized(heights){
            return current!=null&&signal&&SystemClock.uptimeMillis()-lastFrame<=FRESH_MS;
        }
    }
    void active(boolean visible,int style,Music song,ListeningLayout box){
        boolean enabled=visible&&box!=null&&song!=null&&
                (style==ListeningLayout.DESKTOP||style==ListeningLayout.STARS);
        String title=song==null||song.title==null?"":song.title;
        long revision=song==null?-1:song.trackRevision;
        if(!enabled||listening!=box||style!=playerStyle){
            if(listening!=null){clearTail();invalidate();}
        }else if(lastRevision!=revision||!lastTitle.equals(title)){
            // Even a gapless track change lets the trace settle briefly.
            switchUntil=SystemClock.uptimeMillis()+260;
            invalidate();
        }
        lastTitle=title;
        lastRevision=revision;
        listening=enabled?box:null;
        playerStyle=style;
        requested=enabled&&song.playing;
        sync();
    }
    private void clearTail(){
        removeCallbacks(redraw);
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
            // Release the native effect on its own thread before quitting.
            final Handler old=worker;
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
                HandlerThread loop=new HandlerThread("HoaxTV-FFT",android.os.Process.THREAD_PRIORITY_BACKGROUND);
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
        if(listening==null||listening.w<=0)return;
        long now=SystemClock.uptimeMillis(),time;
        boolean live;
        synchronized(heights){
            time=lastFrame;
            live=current!=null&&signal&&now-time<=FRESH_MS&&now>=switchUntil;
            if(live)System.arraycopy(heights,0,frame,0,frame.length);
        }
        float scale=1,alpha=1;
        if(live){
            if(hold.waiting())removeCallbacks(redraw);
            switchUntil=0;
            hold.live();
            if(playerStyle==ListeningLayout.STARS)rhythm.prepare(frame,time);
        }else{
            boolean first=!hold.waiting();
            int elapsed=hold.elapsed(now);
            if(elapsed>=RhythmHold.TOTAL_MS)return;
            scale=RhythmHold.scale(elapsed);
            alpha=RhythmHold.alpha(elapsed);
            int delay=RhythmHold.HOLD_MS-elapsed;
            if(scale>0||delay<=0)postInvalidateDelayed(33);
            // No redraw loop during the static part of the five-second pause.
            if(first)postDelayed(redraw,delay);
        }
        effects.draw(c,listening,playerStyle,frame,time,scale);
        c.save();
        c.translate(listening.x,listening.wave);
        if(playerStyle==ListeningLayout.STARS){
            effects.drawWave(c,listening,rhythm,scale,alpha);
        }else{
            c.scale(listening.w/CoverRhythm.WIDTH,1.6f*listening.size);
            c.translate(0,-CoverRhythm.HEIGHT*.5f);
            drawBars(c,scale,alpha);
        }
        c.restore();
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
}
