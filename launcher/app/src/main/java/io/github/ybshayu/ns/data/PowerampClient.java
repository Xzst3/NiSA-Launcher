package io.github.ybshayu.ns.data;

import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.os.AsyncTask;
import android.os.Bundle;
import android.os.SystemClock;

/** Public Poweramp intent API. Sticky events also supply the initial snapshot on Android 4.
 * https://github.com/maxmpz/powerampapi/tree/master/poweramp_api_lib */
final class PowerampClient extends BroadcastReceiver {
    static final String PACKAGE="com.maxmpz.audioplayer";
    private static final String PREFIX=PACKAGE+".";
    private static final String TRACK=PREFIX+"TRACK_CHANGED", STATUS=PREFIX+"STATUS_CHANGED",
            SYNC=PREFIX+"TPOS_SYNC", ART=PREFIX+"AA_CHANGED";
    static final int PAUSE=2, PLAY=3, NEXT=4, PREVIOUS=5, SEEK=15, POS_SYNC=16;
    private final Context context;
    private final DataHub hub;
    final DataHub.Music slot=new DataHub.Music();
    final PlaybackModes modes=new PlaybackModes();
    private boolean registered;
    private volatile boolean loaded;
    private long lastProbe;
    private int missing;
    private long trackId=-1;
    private final PlaybackWatch watch;
    private boolean liveStatus;
    // Poweramp 709 sends AA_CHANGED independently, often just once per album/folder.
    private long artworkStamp;
    PowerampClient(Context context,DataHub hub){
        this.context=context;this.hub=hub;
        watch=new PlaybackWatch(context,this);
    }
    void start(){
        if(registered)return;
        IntentFilter filter=new IntentFilter();
        filter.addAction(TRACK);filter.addAction(STATUS);filter.addAction(SYNC);filter.addAction(ART);
        filter.addAction(PlaybackModes.EVENT);
        try{
            registered=true;
            context.registerReceiver(this,filter);
        }catch(RuntimeException e){registered=false;android.util.Log.w("NiSA.Poweramp","Cannot register player events",e);}
    }
    void stop(){
        if(probe!=null){probe.cancel(false);probe=null;}
        if(registered)try{context.unregisterReceiver(this);}
        catch(IllegalArgumentException alreadyGone){}
        registered=false;
        clearSession();
    }
    private void clearSession(){
        handler.removeCallbacks(readback);
        modes.clear();
        watch.status(0,false,false);
        liveStatus=false;
        loaded=false;missing=0;playerVersion=-1;slot.playing=false;slot.artwork=null;
        slot.title=slot.artist=slot.album="";
        slot.playedMs=slot.durationMs=slot.trackStartMs=0;trackId=-1;
        artworkStamp=0;
        slot.progress.clear();slot.trackRevision++;
    }
    boolean available(){return loaded&&slot.hasData();}
    // A paused service can report STOPPED while the app process and queue still exist.
    // Do not expire the track on a timer. On older Android we can check app liveness.
    // One process query at a time. Only the main thread may clear a track,
    // and a response older than a live player broadcast is no longer evidence.
    private int evidence;
    private ProcessProbe probe;
    void checkProcess(long now) {
        if (!registered || !loaded || probe != null || now-lastProbe < 4000
                || android.os.Build.VERSION.SDK_INT >= 23) return;
        lastProbe = now;
        probe = new ProcessProbe();
        try { probe.executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR); }
        catch (java.util.concurrent.RejectedExecutionException busy) { probe = null; }
    }

    private final class ProcessProbe extends AsyncTask<Void,Void,Boolean> {
        final int previous = evidence;
        @Override protected Boolean doInBackground(Void... ignored) {
            try {
                ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
                java.util.List<ActivityManager.RunningAppProcessInfo> processes = am.getRunningAppProcesses();
                if (processes == null) return false;
                boolean othersVisible = false;
                for (ActivityManager.RunningAppProcessInfo p : processes) {
                    if (p == null) continue;
                    String name = p.processName;
                    if (PACKAGE.equals(name) || name != null && name.startsWith(PACKAGE + ":")) return false;
                    if (p.pkgList != null) for (String pkg : p.pkgList) if (PACKAGE.equals(pkg)) return false;
                    if (p.uid >= 10000 && p.uid != android.os.Process.myUid()) othersVisible = true;
                }
                return othersVisible;
            } catch (RuntimeException unavailable) { return false; }
        }
        @Override protected void onPostExecute(Boolean absent) {
            if (probe != this) return;
            probe = null;
            if (!registered || previous != evidence || !loaded) return;
            if (!absent) missing = 0;
            else if (++missing >= 2) {
                clearSession();
                hub.notifyMusic();
            }
        }
    }
    private int playerVersion=-1;
    private int buildCode(){
        if(playerVersion<0){
            try{playerVersion=context.getPackageManager().getPackageInfo(PACKAGE,0).versionCode;}
            catch(Exception unavailable){playerVersion=0;}
        }
        return playerVersion;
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
            if(PlaybackModes.EVENT.equals(action)){
                readModes(data,isInitialStickyBroadcast());
                return;
            }
            if(ART.equals(action)){
                // A shared or sticky bitmap can legitimately predate the latest track.
                if(stamp>0&&stamp<artworkStamp)return;
                Object bitmap=data.get("aaBitmap");
                if(bitmap instanceof Bitmap&&!((Bitmap)bitmap).isRecycled())slot.artwork=(Bitmap)bitmap;
                else if(data.getBoolean("delayed",false))return;
                else slot.artwork=null;
                if(stamp>0)artworkStamp=stamp;
                hub.notifyMusic();
                return;
            }
            boolean snapshot=isInitialStickyBroadcast();
            if(slot.progress.stale(stamp)&&!(snapshot&&STATUS.equals(action)))return;
            if(!snapshot){missing=0;lastProbe=now;evidence++;}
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
                    watch.proof.resetSample();
                    trackId=id;
                    if(!first)slot.beginTrack(now,stamp);
                    else{
                        slot.trackRevision++;
                        if(slot.progress.initialTrack(stamp)){
                            slot.playedMs=0;
                            slot.trackStartMs=now;
                        }
                    }
                }else if(id>=0)trackId=id;
                loaded=true;
                slot.title=title;
                if(changed||artist.length()>0)slot.artist=artist;
                if(changed||b.containsKey("album"))slot.album=text(b,"album");
                long duration=number(b,"durMs",0);
                if(duration<=0)duration=TrackProgress.seconds(number(b,"dur",0));
                if(duration>0)slot.durationMs=duration;
                int version=buildCode();
                long pos=TrackProgress.trackPosition(version,number(data,"pos",-1),slot.durationMs);
                // No metadata restore on a real skip. 709 also sends a fresh snapshot
                // of the same song when a stopped service is re-opened.
                boolean restored=false;
                if(pos>0){
                    if(TrackProgress.millisecondTrack(version)){
                        if(first||!changed&&!slot.playing)restored=slot.progress.restore709(now,stamp,pos);
                    }else if(first)restored=slot.progress.restore(now,stamp,pos);
                }
                if(restored){
                    slot.playedMs=pos;
                    slot.trackStartMs=now;
                }
            }else if(STATUS.equals(action)){
                // Poweramp 700+ uses state, earlier versions send status and paused.
                int state=(int)number(data,"state",-1);
                if(state<0&&!data.containsKey("paused")&&!data.containsKey("status"))return;
                if(snapshot&&liveStatus || !slot.progress.status(stamp))return;
                if(!snapshot)liveStatus=true;
                int legacy=(int)number(data,"status",1);
                boolean playing=(state>=0?state==1:legacy==1)&&!data.getBoolean("paused",false);
                watch.status(now,playing,snapshot);
                // An initial PLAYING broadcast may still belong to the previous session.
                playing=playing&&!snapshot;
                if(slot.playing)slot.playedMs+=Math.max(0,now-slot.trackStartMs);
                long pos=TrackProgress.seconds(number(data,"pos",-1));
                if(playing)slot.progress.playing(now);
                // Some resume notifications contain a placeholder zero before TPOS_SYNC.
                boolean resumeZero=playing&&!slot.playing&&pos==0&&slot.playedMs>0;
                boolean valid=!resumeZero&&(pos>0||playing&&pos==0)&&slot.progress.position(now,stamp,pos);
                if(valid)slot.playedMs=playing?pos:TrackProgress.pausedPosition(slot.playedMs,pos);
                else if(snapshot&&state==0&&pos<=0&&slot.progress.discardStoppedRestore(stamp))
                    slot.playedMs=0;
                if(slot.durationMs>0)slot.playedMs=Math.min(slot.durationMs,slot.playedMs);
                slot.playing=playing;slot.trackStartMs=now;
            }else if(SYNC.equals(action)){
                long pos=TrackProgress.seconds(number(data,"pos",-1));
                if(snapshot||pos<0||slot.durationMs>0&&pos>slot.durationMs||!slot.progress.current(stamp))return;
                if(watch.proof.position(now,pos)){
                    slot.progress.playing(now);
                    slot.playing=true;
                    slot.trackStartMs=now;
                }
                if(!slot.playing&&pos==0&&slot.playedMs>0)return;
                if(!slot.progress.position(now,stamp,pos))return;
                slot.playedMs=slot.playing?pos:TrackProgress.pausedPosition(slot.playedMs,pos);
                slot.trackStartMs=now;
            }else return;
            hub.notifyMusic();
        }catch(RuntimeException e){
            android.util.Log.w("NiSA.Poweramp","Unsupported player event");
        }
    }
    void pauseUi(){
        long now=SystemClock.elapsedRealtime();
        if(slot.playing){
            slot.playedMs=slot.progressMs();
            slot.trackStartMs=now;
            slot.playing=false;
        }
        watch.cancel();
    }

    void resumeUi(){
        if(watch.proof.observing()){
            slot.playing=false;
            watch.status(SystemClock.elapsedRealtime(),true,true);
        }
    }

    void tick(long now){
        if(registered && watch.proof.observing())watch.tick(now);
    }

    void queryPosition(){
        if(registered)command(POS_SYNC,0);
    }

    void freeze(long now){
        slot.playing=false;
        slot.trackStartMs=now;
        hub.notifyMusic();
    }

    private final android.os.Handler handler=new android.os.Handler();
    private final Runnable readback=new Runnable(){
        public void run(){ refreshModes(); }
    };

    // Only query the public mode snapshot. Never replay a transport command
    // or a second cycle if the player misses a broadcast.
    void refreshModes(){
        if(!registered)return;
        try{
            Intent sticky=context.registerReceiver(null,new IntentFilter(PlaybackModes.EVENT));
            if(sticky!=null&&PlaybackModes.EVENT.equals(sticky.getAction())){
                Bundle data=sticky.getExtras();
                if(data!=null)readModes(data,true);
            }
        }catch(RuntimeException unavailable){ /* Keep the most recent valid values. */ }
    }
    private void readModes(Bundle data,boolean snapshot){
        if(modes.update(number(data,"ts",0),data.get(PlaybackModes.SHUFFLE_KEY),
                data.get(PlaybackModes.REPEAT_KEY),snapshot)){
            if(!snapshot){missing=0;evidence++;}
            if(hub.powerampSelected())hub.notifyMusic();
        }
    }

    // Omitting a mode value lets Poweramp cycle through its own enabled options.
    boolean cycleMode(boolean shuffle){
        if(!registered||!available()||!modes.known())return false;
        if(!command(shuffle?PlaybackModes.SHUFFLE:PlaybackModes.REPEAT,0))return false;
        handler.removeCallbacks(readback);
        handler.postDelayed(readback,700);
        return true;
    }
    boolean command(int cmd,long value){
        Intent i=new Intent(PREFIX+"API_COMMAND").setClassName(PACKAGE,PREFIX+"player.PlayerService");
        i.putExtra("cmd",cmd);
        if(cmd==SEEK){
            int seconds=(int)Math.max(0,Math.min(Integer.MAX_VALUE,value/1000));
            i.putExtra("pos",seconds);
            value=seconds*1000L;
        }
        try{
            if(context.startService(i)==null)return false;
            if(cmd==SEEK){
                slot.trackStartMs=SystemClock.elapsedRealtime();
                watch.proof.resetSample();
                slot.progress.seek(slot.trackStartMs,value);
                slot.playedMs=value;
                hub.notifyMusic();
            }
            return true;
        }catch(RuntimeException e){android.util.Log.w("NiSA.Poweramp","Player unavailable");return false;}
    }
}
