package io.github.ybshayu.ns.data;

import android.app.ActivityManager;
import android.content.Context;
import android.media.AudioManager;
import android.os.AsyncTask;
import android.os.SystemClock;
import java.util.List;

/** Called by the existing visible-screen tick. No observer or timer runs while paused. */
final class PlaybackWatch {
    final PlaybackProof proof=new PlaybackProof();
    private final Context context;
    private final PowerampClient owner;
    private Probe current;

    PlaybackWatch(Context context,PowerampClient owner) {
        this.context=context.getApplicationContext();
        this.owner=owner;
    }

    void cancel() {
        if(current!=null) { current.cancel(false); current=null; }
    }

    void status(long now,boolean playing,boolean snapshot) {
        cancel();
        proof.status(now,playing,snapshot);
    }

    void tick(long now) {
        if (proof.expired(now)) {
            status(now,false,false);
            owner.freeze(now);
            return;
        }
        if (current!=null||!proof.due(now))return;
        current=new Probe();
        try { current.executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR); }
        catch(java.util.concurrent.RejectedExecutionException busy) {current=null;}
    }

    private final class Probe extends AsyncTask<Void,Void,Void> {
        private boolean running,silent,missing;

        @Override protected Void doInBackground(Void... unused) {
            try {
                AudioManager audio=(AudioManager)context.getSystemService(Context.AUDIO_SERVICE);
                silent=audio!=null&&!audio.isMusicActive();
            } catch(RuntimeException restricted) {}
            try {
                ActivityManager am=(ActivityManager)context.getSystemService(Context.ACTIVITY_SERVICE);
                List<ActivityManager.RunningServiceInfo> services=am.getRunningServices(256);
                if(services!=null) {
                    boolean others=false;
                    int self=android.os.Process.myUid();
                    for(ActivityManager.RunningServiceInfo info:services) {
                        if(info==null || info.service==null || info.pid<=0 || info.restarting!=0)continue;
                        if(PowerampClient.PACKAGE.equals(info.service.getPackageName()) &&
                                (PowerampClient.PACKAGE+".player.PlayerService").equals(info.service.getClassName())) {
                            running=true;
                            break;
                        }
                        if(info.uid>=10000 && info.uid!=self)others=true;
                    }
                    // A restricted or truncated list cannot establish absence.
                    missing=!running && others && services.size()<256;
                }
            } catch(RuntimeException restricted) {}
            return null;
        }

        @Override protected void onPostExecute(Void ignored) {
            if(current!=this)return;
            current=null;
            long now=SystemClock.elapsedRealtime();
            if(proof.expired(now)) { tick(now); return; }
            if(proof.inspect(now,running,silent||missing))owner.queryPosition();
        }
    }
}
