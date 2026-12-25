package io.github.ybshayu.ns.data;

import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.SystemClock;

/** Public Poweramp intent API. Sticky events also supply the initial snapshot on Android 4.
 * https://github.com/maxmpz/powerampapi/tree/master/poweramp_api_lib */
final class PowerampClient extends BroadcastReceiver {
    static final String PACKAGE="com.maxmpz.audioplayer";
    private static final String PREFIX=PACKAGE+".";
    private static final String TRACK=PREFIX+"TRACK_CHANGED", STATUS=PREFIX+"STATUS_CHANGED",
            SYNC=PREFIX+"TPOS_SYNC", ART=PREFIX+"AA_CHANGED";
    static final int TOGGLE=1, PAUSE=2, PLAY=3, NEXT=4, PREVIOUS=5, SEEK=15, POS_SYNC=16;
    private final Context context;
    private final DataHub hub;
    final DataHub.Music slot=new DataHub.Music();
    private boolean registered;
    private volatile boolean loaded;
    private long lastProbe;
    private int missing;
    private long lastQuery,trackId=-1;
    // Poweramp 709 sends AA_CHANGED independently, often just once per album/folder.
    private long artworkStamp;
    PowerampClient(Context context,DataHub hub){
        this.context=context;this.hub=hub;slot.source=-2;
    }
    void start(){
        if(registered)return;
        IntentFilter filter=new IntentFilter();
        filter.addAction(TRACK);filter.addAction(STATUS);filter.addAction(SYNC);filter.addAction(ART);
        try{
            context.registerReceiver(this,filter);
            registered=true;
        }catch(RuntimeException e){android.util.Log.w("NiSA.Poweramp","Cannot register player events",e);}
    }
    void stop(){
        if(registered)context.unregisterReceiver(this);
        registered=false;
        clearSession();
    }
    private void clearSession(){
        loaded=false;missing=0;slot.playing=false;slot.artwork=null;
        slot.title=slot.artist=slot.album="";
        slot.playedMs=slot.durationMs=lastQuery=0;trackId=-1;
        artworkStamp=0;
        slot.progress.clear();slot.trackRevision++;
    }
    boolean available(){return loaded&&slot.hasData();}
    // A paused service can report STOPPED while the app process and queue still exist.
    // Do not expire the track on a timer. On older Android we can check app liveness.
    void checkProcess(long now){
        if(!loaded||now-lastProbe<4000||android.os.Build.VERSION.SDK_INT>=23)return;
        lastProbe=now;
        try{
            ActivityManager am=(ActivityManager)context.getSystemService(Context.ACTIVITY_SERVICE);
            java.util.List<ActivityManager.RunningAppProcessInfo> list=am.getRunningAppProcesses();
            if(list==null||list.isEmpty()){missing=0;return;}
            boolean othersVisible=false;
            for(ActivityManager.RunningAppProcessInfo p:list){
                if(p==null)continue;
                if(PACKAGE.equals(p.processName)||(p.processName!=null&&p.processName.startsWith(PACKAGE+":"))){
                    missing=0;return;
                }
                if(p.pkgList!=null)for(String pkg:p.pkgList){
                    if(PACKAGE.equals(pkg)){missing=0;return;}
                }
                if(p.uid>=10000&&p.uid!=android.os.Process.myUid())othersVisible=true;
            }
            // A restricted or transient process list is not evidence of exit.
            if(!othersVisible)missing=0;
            else if(++missing>=2)clearSession();
        }catch(RuntimeException unavailable){missing=0;}
    }
    private static long number(Bundle b,String key,long fallback){
        Object n=b.get(key);
        return n instanceof Number?((Number)n).longValue():fallback;
    }
    private static String text(Bundle b,String key){
        Object s=b.get(key);
        return s instanceof CharSequence?s.toString().trim():"";
    }
    @Override public void onReceive(Context c,Intent event){
        if(!registered||event==null)return;
        try{
            String action=event.getAction();
            Bundle data=event.getExtras();
            if(data==null)return;
            long now=SystemClock.elapsedRealtime();
            long stamp=number(data,"ts",0);
            if(ART.equals(action)){
                // A shared or sticky bitmap can legitimately predate the latest track.
                if(stamp>0&&stamp<artworkStamp)return;
                Object bitmap=data.get("aaBitmap");
                if(bitmap instanceof Bitmap)slot.artwork=(Bitmap)bitmap;
                else if(data.getBoolean("delayed",false))return;
                else slot.artwork=null;
                if(stamp>0)artworkStamp=stamp;
                hub.notifyMusic();
                return;
            }
            if(slot.progress.stale(stamp))return;
            if(!isInitialStickyBroadcast())missing=0;
            if(TRACK.equals(action)){
                Bundle b=data.getBundle("track");
                if(b==null)b=data;
                String title=text(b,"title"),artist=text(b,"artist");
                long id=number(b,"id",-1);
                if(title.length()==0)return;
                boolean changed=(id>=0&&trackId>=0&&id!=trackId)||!title.equals(slot.title)
                        ||(artist.length()>0&&slot.artist.length()>0&&!artist.equals(slot.artist));
                boolean first=!loaded;
                if(changed){
                    trackId=id;
                    if(!first)slot.beginTrack(now,stamp);
                }else if(id>=0)trackId=id;
                loaded=true;
                slot.title=title;
                if(changed||artist.length()>0)slot.artist=artist;
                if(changed||b.containsKey("album"))slot.album=text(b,"album");
                long duration=number(b,"durMs",0);
                if(duration<=0)duration=Math.max(0,number(b,"dur",0))*1000L;
                if(duration>0)slot.durationMs=duration;
                long pos=number(data,"pos",-1);
                // Only the initial snapshot can restore a saved position. A new track
                // must start empty even if TRACK_CHANGED repeats the old paused position.
                if(first&&pos>0){slot.playedMs=pos*1000L;slot.trackStartMs=now;}
            }else if(STATUS.equals(action)){
                // Poweramp 700+ uses state, earlier versions send status and paused.
                int state=(int)number(data,"state",-1);
                int legacy=(int)number(data,"status",1);
                boolean playing=(state>=0?state==1:legacy==1)&&!data.getBoolean("paused",false);
                if(slot.playing)slot.playedMs+=Math.max(0,now-slot.trackStartMs);
                long pos=number(data,"pos",-1);
                if(playing)slot.progress.playing(now);
                // Some resume notifications contain a placeholder zero before TPOS_SYNC.
                boolean resumeZero=playing&&!slot.playing&&pos==0&&slot.playedMs>0;
                boolean valid=!resumeZero&&(pos>0||playing&&pos==0)&&slot.progress.accepts(now,pos*1000L);
                if(valid)slot.playedMs=pos*1000L;
                if(slot.durationMs>0)slot.playedMs=Math.min(slot.durationMs,slot.playedMs);
                slot.playing=playing;slot.trackStartMs=now;
                if(isInitialStickyBroadcast()&&playing){
                    // A saved status may predate launch by minutes. Ask the active service once.
                    long age=System.currentTimeMillis()-stamp;
                    if(valid&&stamp>0&&age>0&&age<slot.durationMs)slot.playedMs+=age;
                    requestPosition();
                }
            }else if(SYNC.equals(action)){
                long pos=number(data,"pos",-1);
                if(!slot.progress.accepts(now,pos*1000L)||(!slot.playing&&pos==0&&slot.playedMs>0))return;
                slot.playedMs=pos*1000L;slot.trackStartMs=now;
            }else return;
            hub.notifyMusic();
        }catch(RuntimeException e){
            android.util.Log.w("NiSA.Poweramp","Unsupported player event");
        }
    }
    void requestPosition(){
        long now=SystemClock.elapsedRealtime();
        if(!slot.playing||now-lastQuery<1200)return;
        try{
            AudioManager audio=(AudioManager)context.getSystemService(Context.AUDIO_SERVICE);
            if(audio!=null&&audio.isMusicActive()){lastQuery=now;command(POS_SYNC,0);}
        }catch(RuntimeException ignored){}
    }
    void command(int cmd,long posMs){
        Intent i=new Intent(PREFIX+"API_COMMAND").setClassName(PACKAGE,PREFIX+"player.PlayerService");
        i.putExtra("cmd",cmd);
        if(cmd==SEEK)i.putExtra("pos",(int)Math.max(0,posMs/1000));
        try{
            if(context.startService(i)==null)return;
            if(cmd==SEEK){slot.progress.seek();slot.playedMs=posMs;slot.trackStartMs=SystemClock.elapsedRealtime();hub.notifyMusic();}
        }catch(RuntimeException e){android.util.Log.w("NiSA.Poweramp","Player unavailable");}
    }
}
