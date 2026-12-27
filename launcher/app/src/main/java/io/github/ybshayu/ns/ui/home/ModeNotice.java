package io.github.ybshayu.ns.ui.home;

import io.github.ybshayu.ns.data.PlaybackModes;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/** Non-interactive in-app feedback. The latest tap replaces the previous notice. */
final class ModeNotice extends View implements Runnable {
    static final int WIDTH=336,HEIGHT=60;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect=new RectF();
    private String text;
    private boolean random,watching;
    private int revision;
    private PlaybackModes watched;
    private long previousStamp;

    ModeNotice(Context c){
        super(c);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(24);
        setVisibility(INVISIBLE);
    }

    void watch(PlaybackModes mode,boolean shuffle){
        clear();
        random=shuffle;
        revision=mode.revision(random);
        watched=mode;
        previousStamp=mode.timestamp(random);
        watching=true;
        postDelayed(this,2000);
    }
    void failed(){
        watching=false;
        show("未能连接 Poweramp");
    }
    void sync(PlaybackModes mode){
        if(mode==null||!mode.known()){
            if(watching)clear();
        }else if(watching&&revision!=mode.revision(random)){
            revision=mode.revision(random);
            show(mode.label(random));
        }
    }
    private void show(String message){
        removeCallbacks(this);
        text=message;
        setContentDescription(message);
        setVisibility(VISIBLE);
        invalidate();
        postDelayed(this,1350);
    }
    public void run(){
        if(text==null&&watching){
            watching=false;
            // Allow for the last frame still waiting in the UI coalescer.
            // A fresh confirmation may also contain the same mode.
            if(watched!=null&&watched.known()&&(watched.revision(random)!=revision
                    ||watched.timestamp(random)!=previousStamp))show(watched.label(random));
            else show("Poweramp 未返回模式");
        }else clear();
    }
    void clear(){
        removeCallbacks(this);
        watching=false;text=null;watched=null;
        setVisibility(INVISIBLE);
    }
    @Override protected void onDetachedFromWindow(){clear();super.onDetachedFromWindow();}

    @Override protected void onDraw(Canvas c){
        if(text==null)return;
        float x=(getWidth()-paint.measureText(text))*.5f;
        rect.set(x-26,3,getWidth()-x+26,HEIGHT-3);
        paint.setColor(0xee152032);
        c.drawRoundRect(rect,27,27,paint);
        paint.setColor(0xfff9fbff);
        c.drawText(text,x,(HEIGHT-paint.ascent()-paint.descent())*.5f,paint);
    }
}
