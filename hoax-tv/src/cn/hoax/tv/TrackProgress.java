package cn.hoax.tv;

/** Poweramp reports seconds and wall-clock event timestamps. Advance only on elapsed time. */
class TrackProgress {
    long durationMs, trackRevision;
    boolean playing;
    private long position, anchor, trackStamp, statusStamp, positionStamp;
    private long startedAt=-1, seekAt=-1;
    private boolean waiting;
    private boolean metadataOnly, stoppedSnapshot;

    // Verified on Poweramp build 709: TRACK_CHANGED.pos=4284 for a
    // 192 second track while TPOS_SYNC.pos=4. STATUS and TPOS use seconds.
    static long trackPosition(int version,long raw,long duration){
        if(raw<0)return -1;
        long pos=millisecondTrack(version)?raw:seconds(raw);
        return duration>0&&pos>duration?-1:pos;
    }

    static boolean millisecondTrack(int version){
        return version==709||version/1000==709;
    }

    // A newly loaded service re-sends the same position rounded to whole
    // seconds. Preserve the fractional part of an already confirmed pause.
    static long pausedPosition(long current,long reported){
        return reported>=0&&current/1000==reported/1000?current:reported;
    }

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
        if(trackRevision>0)metadataOnly=stoppedSnapshot=false;
        trackStamp=Math.max(trackStamp,stamp);
        durationMs=0;
        if (++trackRevision==1 || snapshot) {
            // TRACK_CHANGED and STATUS_CHANGED are separate sticky broadcasts in either order.
            waiting=false;
            startedAt=seekAt=-1;
            if(positionStamp==0 || stale(positionStamp)) {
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
        if (pos<0 || stale(stamp) || (stamp>0 && stamp<Math.max(statusStamp,positionStamp))) return false;
        if (waiting && pos>0) return false;
        // A paused skip may repeat the old track's position, even on the first resume.
        long elapsed=now-startedAt;
        if (startedAt>=0 && elapsed<2500 && pos>elapsed+750) return false;
        if (seekAt>=0 && now-seekAt<1300 && Math.abs(pos-positionAt(now))>1500) return false;
        if (!playing && pos==0 && position>0) return false;
        metadataOnly=false;
        if (stamp>0) positionStamp=stamp;
        if(!playing&&pos%1000==0)pos=pausedPosition(position,pos);
        position=durationMs>0?Math.min(durationMs,pos):pos;
        anchor=now;
        return true;
    }

    boolean acceptsStatus(long stamp) { return stamp<=0 || stamp>=statusStamp; }

    void status(long now,long stamp,boolean active,long pos) {
        if (!acceptsStatus(stamp)) return;
        stoppedSnapshot=false;
        if(active)metadataOnly=false;
        if (stamp>0) statusStamp=stamp;
        position=positionAt(now);
        anchor=now;
        boolean resumeZero=active && !playing && pos==0 && position>0;
        playing=active;
        if (playing && waiting) {waiting=false;startedAt=now;}
        if (!resumeZero) sync(now,stamp,pos);
    }

    void seek(long now,long pos) {
        metadataOnly=stoppedSnapshot=false;
        waiting=false;
        startedAt=-1;
        seekAt=now;
        anchor=now;
        position=Math.max(0,durationMs>0?Math.min(durationMs,pos):pos);
    }

    // Only the unconfirmed position from TRACK_CHANGED can be invalidated by a
    // stopped snapshot without a position. Never discard a sync or a manual seek.
    boolean restore709(long now,long stamp,long pos){
        if(waiting||pos<0||stale(stamp)||positionStamp>0&&stamp<=positionStamp)return false;
        return sync(now,Math.max(stamp,statusStamp),pos);
    }

    void restore(long now,long stamp,long pos) {
        if(stoppedSnapshot || (positionStamp>0 && positionStamp>=stamp))return;
        if(sync(now,Math.max(stamp,statusStamp),pos))metadataOnly=true;
    }

    void discardStoppedRestore(long stamp) {
        if(stale(stamp) || (stamp>0 && stamp<statusStamp))return;
        stoppedSnapshot=true;
        if(metadataOnly)position=0;
        metadataOnly=false;
    }
}
