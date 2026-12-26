package cn.hoax.tv;

import android.graphics.Bitmap;
import android.os.SystemClock;

final class Music extends TrackProgress {
    String title="", artist="", album="";
    Bitmap artwork;

    int progressSec() {
        return (int)Math.min(Integer.MAX_VALUE,positionAt(SystemClock.elapsedRealtime())/1000L);
    }
}
