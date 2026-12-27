package cn.hoax.tv;

import android.graphics.Bitmap;
import android.os.SystemClock;

final class Music extends TrackProgress {
    String title="", artist="", album="";
    Bitmap artwork;
    final PlaybackModes modes=new PlaybackModes();

    long progressMs(){
        return durationMs>0?positionAt(SystemClock.elapsedRealtime()):0;
    }
}
