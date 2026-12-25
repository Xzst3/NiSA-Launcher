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

/** Read only FFT magnitudes from Android's output mix. No microphone or audio files. */
final class SpectrumView extends View {
    private final CockpitArt art;
    private final NowPlaying player;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bar=new RectF();
    private final float[] heights=new float[SpectrumBands.COUNT];
    private boolean requested,attached,signal;
    private long lastFrame;
    private Handler worker;
    private volatile Reader current;

    SpectrumView(Context c,CockpitArt art,NowPlaying player){
        super(c);this.art=art;this.player=player;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    void active(boolean enabled){
        requested=enabled;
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
        RectF track=player.progressTrack();
        if(track.isEmpty()||current==null)return;
        float max=player.spectrumHeight();
        if(max<6)return;
        float step=track.width()/heights.length,half=step*.30f,bottom=track.top-6;
        paint.setColor(art.ink);paint.setAlpha(165);
        synchronized(heights){
            if(!signal||SystemClock.uptimeMillis()-lastFrame>520)return;
            for(int i=0;i<heights.length;i++){
                float h=heights[i]*max;
                if(h<1)continue;
                // Keep FFT bins in ascending order and display the bass on the right.
                float x=track.right-(i+.5f)*step;
                bar.set(x-half,bottom-h,x+half,bottom);
                c.drawRoundRect(bar,half,half,paint);
            }
        }
    }
}
