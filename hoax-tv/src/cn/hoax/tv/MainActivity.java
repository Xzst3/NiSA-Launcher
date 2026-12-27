package cn.hoax.tv;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** An optional, local display and controller for Poweramp. No media session of its own. */
public final class MainActivity extends Activity {
    private PowerampClient client;
    private ListeningView page;
    private SpectrumView spectrum;
    private ModeNotice modeNotice;
    private SharedPreferences prefs;
    private boolean resumed;
    private final CoverPress finger=new CoverPress();
    private final RemoteSeek remote=new RemoteSeek();
    private final RemoteModes remoteModes=new RemoteModes();
    private long touchRevision;
    private final SimpleDateFormat format=new SimpleDateFormat("HH:mm",Locale.US);
    private String clock="";
    private long minute=-1;
    private Toast notice;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        prefs=getSharedPreferences("display",MODE_PRIVATE);
        client=new PowerampClient(this,new Runnable(){
            public void run(){refresh();}
        });
        page=new ListeningView(this,client.song);
        page.style=prefs.getInt("style",ListeningLayout.STARS);
        if(page.style<ListeningLayout.SIMPLE||page.style>ListeningLayout.STARS)page.style=ListeningLayout.STARS;
        spectrum=new SpectrumView(this);
        setContentView(new Screen(this));
        page.setOnTouchListener(new View.OnTouchListener(){
            public boolean onTouch(View v,MotionEvent event){return touch(event);}
        });
    }

    // All layers share one coordinate system, including hit tests on scaled TV panels.
    private final class Screen extends FrameLayout {
        private final FrameLayout scene;
        Screen(Context c){
            super(c);
            scene=new FrameLayout(c);
            scene.addView(page,-1,-1);
            scene.addView(spectrum,-1,-1);
            modeNotice=new ModeNotice(c);
            FrameLayout.LayoutParams note=new FrameLayout.LayoutParams(ModeNotice.WIDTH,ModeNotice.HEIGHT,
                    android.view.Gravity.CENTER_HORIZONTAL|android.view.Gravity.TOP);
            note.topMargin=36;
            scene.addView(modeNotice,note);
            scene.setPivotX(0);scene.setPivotY(0);
            addView(scene);
        }
        @Override protected void onMeasure(int width,int height){
            int w=MeasureSpec.getSize(width),h=MeasureSpec.getSize(height);
            float scale=ListeningLayout.scale(w,h);
            int ww=(int)Math.ceil(w/scale),hh=(int)Math.ceil(h/scale);
            scene.measure(MeasureSpec.makeMeasureSpec(ww,MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(hh,MeasureSpec.EXACTLY));
            scene.setScaleX(scale);scene.setScaleY(scale);
            setMeasuredDimension(w,h);
        }
        @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
            scene.layout(0,0,scene.getMeasuredWidth(),scene.getMeasuredHeight());
        }
    }

    private boolean pulseQueued, pulsePlaying;
    private final Runnable pulse=new Runnable(){
        public void run(){
            if(!resumed)return;
            pulseQueued=false;
            client.tick();
            refresh();
        }
    };
    private void refresh(){
        if(!resumed)return;
        long now=System.currentTimeMillis();
        if(minute!=now/60000L){minute=now/60000L;clock=format.format(new Date(now));}
        Music song=client.song;
        if((finger.active&&touchRevision!=song.trackRevision)||
                (remote.preview&&!remote.matches(1,song.trackRevision)&&!remote.matches(-1,song.trackRevision)))
            resetInput();
        page.setKeepScreenOn(song.playing);
        PlaybackModes state=client.installed()&&song.modes.known()?song.modes:null;
        if(state!=null)PowerampGlyphs.prepare(page,null);
        modeNotice.sync(state);
        page.refresh(clock,client.installed());
        spectrum.active(true,page.style,song,page.box);
        // Initial sticky playback must be verified even while the play button stays idle.
        boolean polling=client.observing();
        if(!pulseQueued||pulsePlaying!=polling){
            if(pulseQueued)page.removeCallbacks(pulse);
            pulsePlaying=polling;
            pulseQueued=page.postDelayed(pulse,pulsePlaying?1000L:60000L-now%60000L);
        }
    }
    @Override protected void onResume(){
        super.onResume();
        resumed=true;
        page.running(true);
        client.start();
        refresh();
    }
    @Override protected void onPause(){
        resumed=false;
        modeNotice.clear();
        resetInput();
        page.removeCallbacks(pulse);
        pulseQueued=false;
        page.setKeepScreenOn(false);
        spectrum.active(false,page.style,client.song,page.box);
        page.running(false);
        client.stop();
        if(notice!=null)notice.cancel();
        super.onPause();
    }
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(!focused&&page!=null)resetInput();
    }
    private void resetInput(){
        remote.cancel();remoteModes.cancel();finger.reset();page.touch(0,-1);
        page.removeCallbacks(hold);
    }
    private void message(String s){
        if(notice!=null)notice.cancel();
        notice=Toast.makeText(this,s,Toast.LENGTH_SHORT);
        notice.show();
    }
    private void openPlayer(){
        try{
            Intent launch=getPackageManager().getLaunchIntentForPackage(PowerampClient.PACKAGE);
            if(launch!=null){
                // Start from this activity, without a launcher-style task reset or task-on-home.
                launch.setFlags(0);
                startActivity(launch);
                return;
            }
        }catch(RuntimeException unavailable){}
        message(client.installed()?"无法打开 Poweramp，请在电视上手动打开":"请先在这台电视上安装 Poweramp");
    }
    private void command(int id,long pos){
        if(!client.command(id,pos)){
            message(client.installed()?"控制未送达，请按下键打开 Poweramp":"请先在这台电视上安装 Poweramp");
            refresh();
        }
    }
    private void act(int key,long pos){
        if(!resumed)return;
        switch(key){
            case ListeningLayout.ALBUM:openPlayer();return;
            case ListeningLayout.REPEAT:case ListeningLayout.SHUFFLE:
                if(!client.song.modes.known())return;
                boolean random=key==ListeningLayout.SHUFFLE;
                modeNotice.watch(client.song.modes,random);
                if(!client.cycleMode(random))modeNotice.failed();
                return;
            case ListeningLayout.PREV:command(PowerampClient.PREVIOUS,0);return;
            case ListeningLayout.NEXT:command(PowerampClient.NEXT,0);return;
            case ListeningLayout.PLAY:
                command(client.song.playing?PowerampClient.PAUSE:PowerampClient.PLAY,0);
                return;
            case ListeningLayout.SEEK:
                if(client.song.durationMs>0)command(PowerampClient.SEEK,pos);
                return;
            case ListeningLayout.WAVE:
            case ListeningLayout.STYLE:
                page.style=ListeningLayout.nextStyle(page.style);
                prefs.edit().putInt("style",page.style).apply();
                refresh();return;
        }
    }

    private static int arrow(int code){
        return code==KeyEvent.KEYCODE_DPAD_LEFT?-1:code==KeyEvent.KEYCODE_DPAD_RIGHT?1:0;
    }
    private static int action(int code){
        switch(code){
            case KeyEvent.KEYCODE_DPAD_CENTER:case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:case KeyEvent.KEYCODE_SPACE:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:return ListeningLayout.PLAY;
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:return ListeningLayout.PREV;
            case KeyEvent.KEYCODE_MEDIA_NEXT:return ListeningLayout.NEXT;
            case KeyEvent.KEYCODE_DPAD_UP:return ListeningLayout.STYLE;
            case KeyEvent.KEYCODE_DPAD_DOWN:return ListeningLayout.ALBUM;
            default:return ListeningLayout.NONE;
        }
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        if(!resumed)return super.dispatchKeyEvent(e);
        int code=e.getKeyCode(),sign=arrow(code),key=action(code);
        boolean vertical=code==KeyEvent.KEYCODE_DPAD_UP||code==KeyEvent.KEYCODE_DPAD_DOWN;
        boolean explicit=code==KeyEvent.KEYCODE_MEDIA_PLAY||code==KeyEvent.KEYCODE_MEDIA_PAUSE;
        if(sign==0&&key==ListeningLayout.NONE&&!explicit)return super.dispatchKeyEvent(e);
        if(e.getAction()==KeyEvent.ACTION_DOWN){
            if(e.getRepeatCount()==0){
                resetInput();
                if(vertical){
                    remoteModes.start(key,e.getEventTime(),client.song.modes.known());
                }else if(sign!=0){
                    Music song=client.song;
                    remote.start(sign,e.getEventTime(),song.trackRevision,
                            song.positionAt(SystemClock.elapsedRealtime()),song.durationMs);
                    page.touch(ListeningLayout.PLAY+sign,-1);
                }else if(explicit){
                    command(code==KeyEvent.KEYCODE_MEDIA_PLAY?PowerampClient.PLAY:PowerampClient.PAUSE,0);
                }else{
                    page.touch(key,-1);
                    act(key,0);
                }
            }else if(sign!=0&&remote.repeat(sign,e.getEventTime(),client.song.trackRevision)){
                page.touch(0,remote.ratio());
            }
        }else if(e.getAction()==KeyEvent.ACTION_UP){
            page.touch(0,-1);
            if(vertical){
                act(remoteModes.finish(key,e.getEventTime(),e.isCanceled()),0);
            }
            else if(sign!=0)act(remote.finish(sign,client.song.trackRevision,e.isCanceled()),remote.position);
        }
        return true;
    }

    private final Runnable hold=new Runnable(){
        public void run(){
            if(!resumed||!finger.hold())return;
            page.touch(0,-1);act(ListeningLayout.STYLE,0);
        }
    };
    private int target(float x,float y){
        int key=page.box.target(x,y);
        if(key==ListeningLayout.WAVE&&!spectrum.hasWave())return ListeningLayout.NONE;
        if(key==ListeningLayout.SEEK&&client.song.durationMs<=0)return CoverPress.IGNORE;
        return key;
    }
    private boolean touch(MotionEvent e){
        int event=e.getActionMasked();
        float x=e.getX(),y=e.getY();
        if(event==MotionEvent.ACTION_DOWN){
            resetInput();
            int key=target(x,y);
            float scale=ListeningLayout.scale(page.getRootView().getWidth(),page.getRootView().getHeight());
            int slop=Math.max(6,Math.round(ViewConfiguration.get(this).getScaledTouchSlop()/scale));
            finger.start(true,x,y,key,slop);touchRevision=client.song.trackRevision;
            page.touch(key,-1);
            if(key==ListeningLayout.NONE)page.postDelayed(hold,ViewConfiguration.getLongPressTimeout());
        }else if(event==MotionEvent.ACTION_CANCEL||event==MotionEvent.ACTION_POINTER_DOWN){
            resetInput();
        }else if(finger.active&&event==MotionEvent.ACTION_MOVE){
            finger.move(x,y);
            if(finger.moved){page.removeCallbacks(hold);page.touch(0,finger.seeking()?page.box.ratio(x):-1);}
        }else if(finger.active&&event==MotionEvent.ACTION_UP){
            page.removeCallbacks(hold);
            int key=finger.finish(x,y,target(x,y));
            page.touch(0,-1);
            if(touchRevision==client.song.trackRevision)act(key,(long)(page.box.ratio(x)*client.song.durationMs));
        }
        return true;
    }
}
