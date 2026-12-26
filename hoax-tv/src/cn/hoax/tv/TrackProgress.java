package cn.hoax.tv;

/** Poweramp reports seconds and wall-clock event timestamps. Advance only on elapsed time. */
class TrackProgress {
    long durationMs, trackRevision;
    boolean playing;
    private long position, anchor, trackStamp, statusStamp;
    private long startedAt=-1, seekAt=-1;
    private boolean waiting;

    static long seconds(long value) {
        return value<0 ? -1 : Math.min(value,Integer.MAX_VALUE)*1000L;
    }

    static boolean isPlaying(int state,int legacy,boolean paused) {
        return !paused && (state>=0 ? state==1 : legacy==1);
    }

    long positionAt(long now) {
        long pos=position+(playing ? Math.max(0,now-anchor) : 0);
        return durationMs>0 ? Math.min(durationMs,pos) : pos;
    }

    boolean stale(long stamp) { return stamp>0 && stamp<trackStamp; }

    void newTrack(long now,long stamp,boolean snapshot) {
        trackStamp=stamp;
        durationMs=0;
        if (++trackRevision==1 || snapshot) {
            // TRACK_CHANGED and STATUS_CHANGED are separate sticky broadcasts in either order.
            waiting=false;
            startedAt=seekAt=-1;
            if(statusStamp==0 || stale(statusStamp)) {
                position=0;
                anchor=now;
            }
            return;
        }
        position=0;
        anchor=now;
        waiting=!playing;
        startedAt=playing?now:-1;
        seekAt=-1;
    }

    boolean sync(long now,long stamp,long pos) {
        if (pos<0 || stale(stamp) || (stamp>0 && stamp<statusStamp)) return false;
        if (waiting && pos>0) return false;
        // A paused skip may repeat the old track's position, even on the first resume.
        long elapsed=now-startedAt;
        if (startedAt>=0 && elapsed<2500 && pos>elapsed+750) return false;
        if (seekAt>=0 && now-seekAt<1300 && Math.abs(pos-positionAt(now))>1500) return false;
        if (!playing && pos==0 && position>0) return false;
        position=durationMs>0?Math.min(durationMs,pos):pos;
        anchor=now;
        return true;
    }

    void status(long now,long stamp,boolean active,long pos) {
        if (stamp>0 && stamp<statusStamp) return;
        if (stamp>0) statusStamp=stamp;
        position=positionAt(now);
        anchor=now;
        boolean resumeZero=active && !playing && pos==0 && position>0;
        playing=active;
        if (playing && waiting) {waiting=false;startedAt=now;}
        if (!resumeZero) sync(now,stamp,pos);
    }

    void seek(long now,long pos) {
        waiting=false;
        startedAt=-1;
        seekAt=now;
        anchor=now;
        position=Math.max(0,durationMs>0?Math.min(durationMs,pos):pos);
    }
}
