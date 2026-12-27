package cn.hoax.tv;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.AsyncTask;
import android.os.Bundle;
import android.os.Environment;
import android.os.SystemClock;
import java.io.File;
import java.io.IOException;

/** Public intent API for Poweramp 2.x and 700-series builds.
 * https://github.com/maxmpz/powerampapi/tree/master/poweramp_api_lib
 * All state and listener calls are on the activity thread. */
final class PowerampClient extends BroadcastReceiver {
    static final String PACKAGE="com.maxmpz.audioplayer";
    static final int PAUSE=2, PLAY=3, NEXT=4, PREVIOUS=5, SEEK=15;
    private static final int QUERY_POSITION=16;
    private static final String PREFIX=PACKAGE+".", SERVICE=PREFIX+"player.PlayerService";
    private static final String TRACK=PREFIX+"TRACK_CHANGED", STATUS=PREFIX+"STATUS_CHANGED",
            SYNC=PREFIX+"TPOS_SYNC", ART=PREFIX+"AA_CHANGED";

    final Music song=new Music();
    private final Context context;
    private final Runnable changed;
    private boolean registered, available;
    private long trackId=-1, artworkStamp;
    private final PlaybackWatch watch;
    private boolean liveStatus;
    private LoadArt pending;

    PowerampClient(Context context,Runnable onChanged) {
        this.context=context.getApplicationContext();
        changed=onChanged;
        watch=new PlaybackWatch(this.context,this);
        available=hasPackage();
    }

    private boolean hasPackage() {
        try { return context.getPackageManager().getApplicationInfo(PACKAGE,0).enabled; }
        catch (PackageManager.NameNotFoundException missing) { return false; }
        catch (RuntimeException unavailable) { return false; }
    }

    boolean installed() { return available; }

    void start() {
        if (registered) return;
        available=hasPackage();
        playerVersion=-1;
        liveStatus=false;
        IntentFilter filter=new IntentFilter();
        filter.addAction(TRACK);
        filter.addAction(STATUS);
        filter.addAction(SYNC);
        filter.addAction(ART);
        if(!available)song.modes.clear();
        filter.addAction(PlaybackModes.EVENT);
        try {
            registered=true;
            context.registerReceiver(this,filter);
            refreshModes();
        } catch (RuntimeException unavailable) {
            registered=false;
        }
    }

    void stop(){
        handler.removeCallbacks(readback);
        if (registered) {
            registered=false;
            try { context.unregisterReceiver(this); }
            catch (IllegalArgumentException alreadyGone) {}
        }
        long now=SystemClock.elapsedRealtime();
        watch.status(now,false,false);
        if(song.playing)song.status(now,0,false,-1);
        cancelArt();
    }

    boolean observing() { return watch.proof.observing(); }

    void tick() {
        if(registered)watch.tick(SystemClock.elapsedRealtime());
    }

    void queryPosition() {
        if(registered && available)send(QUERY_POSITION,0);
    }

    void freeze(long now) {
        // Keep the last reported position, title, art and queue for a later resume.
        song.playing=false;
        changed.run();
    }

    boolean command(int cmd,long positionMs) {
        if (cmd!=PLAY && cmd!=PAUSE && cmd!=NEXT && cmd!=PREVIOUS && cmd!=SEEK)
            return false;
        if (cmd==SEEK && song.durationMs<=0) return false;
        if (!available) available=hasPackage();
        if (!available) return false;
        int seconds=(int)Math.min(Integer.MAX_VALUE,Math.max(0,Math.min(positionMs,song.durationMs))/1000L);
        if (!send(cmd,seconds)) {
            available=hasPackage();
            return false;
        }
        if (cmd==SEEK) {
            watch.proof.resetSample();
            song.seek(SystemClock.elapsedRealtime(),seconds*1000L);
            changed.run();
        }
        return true;
    }

    private final android.os.Handler handler=new android.os.Handler();
    private final Runnable readback=new Runnable(){
        public void run(){ refreshModes(); }
    };

    // Only query the public mode snapshot. Never replay a transport command
    // or a second cycle if the player misses a broadcast.
    void refreshModes(){
        if(!registered||!available)return;
        try{
            Intent sticky=context.registerReceiver(null,new IntentFilter(PlaybackModes.EVENT));
            if(sticky!=null&&PlaybackModes.EVENT.equals(sticky.getAction())){
                Bundle data=sticky.getExtras();
                if(data!=null)readModes(data,true);
            }
        }catch(RuntimeException unavailable){ /* Keep the most recent valid values. */ }
    }
    private void readModes(Bundle data,boolean snapshot){
        if(song.modes.update(number(data,"ts",0),data.get(PlaybackModes.SHUFFLE_KEY),
                data.get(PlaybackModes.REPEAT_KEY),snapshot)){
            changed.run();
        }
    }

    // Omitting a mode value lets Poweramp cycle through its own enabled options.
    boolean cycleMode(boolean shuffle){
        if(!registered||!available||!song.modes.known())return false;
        if(!send(shuffle?PlaybackModes.SHUFFLE:PlaybackModes.REPEAT,0))return false;
        handler.removeCallbacks(readback);
        handler.postDelayed(readback,700);
        return true;
    }
    private boolean send(int cmd,int value) {
        Intent request=new Intent(PREFIX+"API_COMMAND").setClassName(PACKAGE,SERVICE);
        request.putExtra("cmd",cmd);
        if (cmd==SEEK) request.putExtra("pos",value);
        try { return context.startService(request)!=null; }
        catch (RuntimeException unavailable) { return false; }
    }

    private int playerVersion=-1;
    private int buildCode(){
        if(playerVersion<0){
            try{playerVersion=context.getPackageManager().getPackageInfo(PACKAGE,0).versionCode;}
            catch(Exception unavailable){playerVersion=0;}
        }
        return playerVersion;
    }

    private static long number(Bundle b,String key,long fallback) {
        Object value=b.get(key);
        return value instanceof Number?((Number)value).longValue():fallback;
    }

    private static String text(Bundle b,String key) {
        Object value=b.get(key);
        return value instanceof CharSequence?value.toString().trim():"";
    }

    @Override public void onReceive(Context c,Intent event) {
        if (!registered || event==null || !available) return;
        try {
            Bundle data=event.getExtras();
            if (data==null) return;
            String action=event.getAction();
            long now=SystemClock.elapsedRealtime(),stamp=number(data,"ts",0);
            if(PlaybackModes.EVENT.equals(action)){
                readModes(data,isInitialStickyBroadcast());
                return;
            }
            long rawPosition=number(data,"pos",-1);
            long pos=TrackProgress.seconds(rawPosition);
            boolean snapshot=isInitialStickyBroadcast();
            if (ART.equals(action)) {
                if (!art(data,stamp)) return;
            } else if (TRACK.equals(action)) {
                if (song.stale(stamp)) return;
                Bundle track=data.getBundle("track");
                if (track==null) track=data;
                String title=text(track,"title"),artist=text(track,"artist");
                if (title.length()==0) {
                    String path=text(track,"path");
                    title=path.substring(path.lastIndexOf('/')+1);
                }
                if (title.length()==0) return;
                long id=number(track,"id",-1);
                boolean first=song.trackRevision==0;
                boolean different=(id>0 && trackId>0 && id!=trackId) || !title.equals(song.title)
                        || (artist.length()>0 && song.artist.length()>0 && !artist.equals(song.artist));
                if (different) {
                    watch.proof.resetSample();
                    song.newTrack(now,stamp,snapshot);
                    trackId=id;
                } else if (id>0) trackId=id;
                song.title=title;
                if (different || artist.length()>0) song.artist=artist;
                if (different || track.containsKey("album")) song.album=text(track,"album");
                long duration=number(track,"durMs",0);
                if (duration<=0) duration=TrackProgress.seconds(number(track,"dur",0));
                if (duration>0) song.durationMs=duration;
                int version=buildCode();
                pos=TrackProgress.trackPosition(version,rawPosition,song.durationMs);
                if(pos>0){
                    if(TrackProgress.millisecondTrack(version)){
                        if(first||!different&&!song.playing)song.restore709(now,stamp,pos);
                    }else if(first)song.restore(now,stamp,pos);
                }
            } else if (STATUS.equals(action)) {
                // A sticky playing state may predate the current title. A *live* older
                // status is from the previous track and must not pause or resume this one.
                if ((snapshot && liveStatus) || (!snapshot && song.stale(stamp)) || !song.acceptsStatus(stamp)) return;
                int state=(int)number(data,"state",-1);
                int legacy=(int)number(data,"status",1);
                if (state<0 && !data.containsKey("paused") && !data.containsKey("status")) return;
                boolean playing=TrackProgress.isPlaying(state,legacy,data.getBoolean("paused",false));
                if (!snapshot) liveStatus=true;
                watch.status(now,playing,snapshot);
                song.status(now,stamp,playing&&!snapshot,pos);
                if (snapshot && state==0 && pos<=0) song.discardStoppedRestore(stamp);
            } else if (SYNC.equals(action)) {
                if(snapshot || song.stale(stamp) || !song.acceptsStatus(stamp) || pos<0
                        || song.durationMs>0 && pos>song.durationMs) return;
                if (watch.proof.position(now,pos)) song.status(now,stamp,true,pos);
                else if (!song.sync(now,stamp,pos)) return;
            } else return;
        } catch (RuntimeException invalidExtras) {
            return;
        }
        changed.run();
    }

    private void cancelArt() {
        if (pending!=null) pending.cancel(false);
        pending=null;
    }

    // Artwork may arrive before the track, and is often shared by an entire folder.
    private boolean art(Bundle data,long stamp) {
        if (stamp>0 && stamp<artworkStamp) return false;
        Object bitmap=data.get("aaBitmap");
        String path=text(data,"aaPath");
        if (!(bitmap instanceof Bitmap) && path.length()==0 && data.getBoolean("delayed",false))
            return false;
        if (stamp>0) artworkStamp=stamp;
        cancelArt();
        if (bitmap instanceof Bitmap && !((Bitmap)bitmap).isRecycled()) {
            song.artwork=(Bitmap)bitmap;
        } else if (path.length()>0) {
            pending=new LoadArt();
            pending.execute(path);
            return false;
        } else song.artwork=null;
        return true;
    }

    private final class LoadArt extends AsyncTask<String,Void,Bitmap> {
        @Override protected Bitmap doInBackground(String... paths) {
            try {
                if (isCancelled()) return null;
                File file=new File(paths[0]).getCanonicalFile();
                String root=Environment.getExternalStorageDirectory().getCanonicalPath()+File.separator;
                if (!file.getPath().startsWith(root) || !file.isFile() || file.length()>12L*1024*1024)
                    return null;
                BitmapFactory.Options opts=new BitmapFactory.Options();
                opts.inJustDecodeBounds=true;
                BitmapFactory.decodeFile(file.getPath(),opts);
                if (opts.outWidth<=0 || opts.outHeight<=0 ||
                        !("image/jpeg".equals(opts.outMimeType) || "image/png".equals(opts.outMimeType)
                          || "image/webp".equals(opts.outMimeType))) return null;
                int size=Math.max(opts.outHeight,opts.outWidth);
                if (size>16384 || isCancelled()) return null;
                opts.inJustDecodeBounds=false;
                opts.inSampleSize=1;
                while (size/opts.inSampleSize>768) opts.inSampleSize*=2;
                return BitmapFactory.decodeFile(file.getPath(),opts);
            } catch (IOException inaccessible) { return null; }
            catch (RuntimeException corrupt) { return null; }
            catch (OutOfMemoryError lowMemory) { return null; }
        }
        @Override protected void onPostExecute(Bitmap bitmap) {
            if (registered && pending==this) {
                pending=null;
                song.artwork=bitmap;
                changed.run();
            }
        }
    }
}
