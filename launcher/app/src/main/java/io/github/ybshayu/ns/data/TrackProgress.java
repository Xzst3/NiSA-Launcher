package io.github.ybshayu.ns.data;

/** One per music source. Never use time spent paused as evidence of playback. */
final class TrackProgress {
    private static final long STARTUP_MS = 2500L;
    private long trackStamp, statusStamp, positionStamp, startedAt = -1;
    private boolean waiting;
    private long seekAt=-1,seekTarget;
    private boolean metadataOnly, stoppedSnapshot;

    void changed(long now, long stamp, boolean playing) {
        metadataOnly = stoppedSnapshot = false;
        trackStamp = Math.max(trackStamp, stamp);
        seekAt=-1;
        waiting = !playing;
        startedAt = playing ? now : -1;
    }

    void playing(long now) {
        metadataOnly = stoppedSnapshot = false;
        if (waiting) {
            waiting = false;
            startedAt = now;
        }
    }

    void seek(long now,long pos){
        seekAt=now;
        seekTarget=pos;
        metadataOnly = stoppedSnapshot = false;
        waiting = false;
        startedAt = -1;
    }

    void clear() {
        trackStamp = statusStamp = positionStamp = 0;
        seek(-1,0);
    }

    // Event times use the wall clock. After an offline head unit corrects its
    // clock backwards, a previously valid future timestamp must not lock the
    // queue for hours. Keep elapsed playback and seek anchors unchanged.
    boolean acceptsTime(long stamp,long wall) {
        if (stamp<=0) return true;
        long latest=wall+5000;
        if (stamp>latest) return false;
        if (trackStamp>latest) trackStamp=0;
        if (statusStamp>latest) statusStamp=0;
        if (positionStamp>latest) positionStamp=0;
        return true;
    }

    boolean stale(long stamp) {
        return stamp > 0 && stamp < trackStamp;
    }

    // Poweramp may deliver sticky STATUS, TPOS_SYNC and TRACK in any order.
    // A later position wins even when the play/pause flag comes from another event.
    boolean initialTrack(long stamp) {
        trackStamp = Math.max(trackStamp, stamp);
        return positionStamp == 0 || stale(positionStamp);
    }

    boolean status(long stamp) {
        if (stamp > 0 && stamp < statusStamp) return false;
        stoppedSnapshot = false;
        statusStamp = Math.max(statusStamp, stamp);
        return true;
    }

    boolean current(long stamp) {
        return !stale(stamp) && (stamp<=0 || stamp>=Math.max(positionStamp,statusStamp));
    }

    boolean position(long now, long stamp, long positionMs) {
        if (!current(stamp)) return false;
        if (!accepts(now, positionMs)) return false;
        metadataOnly = false;
        positionStamp = Math.max(positionStamp, stamp);
        return true;
    }

    // Poweramp 709 may save the *previous* progress in TRACK_CHANGED after a
    // paused skip. STATUS or a real position sync takes priority in either order.
    boolean restore709(long now,long stamp,long positionMs){
        // A STOPPED snapshot often has no position. The millisecond position
        // for this title is usable in either order, never across a live skip.
        if(waiting||positionMs<0||stale(stamp)||positionStamp>0&&stamp<=positionStamp)return false;
        return position(now,Math.max(stamp,statusStamp),positionMs);
    }

    boolean restore(long now, long stamp, long positionMs) {
        if (stoppedSnapshot || (positionStamp > 0 && positionStamp >= stamp)) return false;
        // A paused status can arrive first with no position of its own.
        if (!position(now, Math.max(stamp, statusStamp), positionMs)) return false;
        metadataOnly = true;
        return true;
    }

    boolean discardStoppedRestore(long stamp) {
        if (stale(stamp) || (stamp > 0 && stamp < statusStamp)) return false;
        stoppedSnapshot = true;
        boolean discard = metadataOnly;
        metadataOnly = false;
        return discard;
    }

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

    // STATUS and TPOS_SYNC round down to whole seconds. Preserve the fraction
    // when they agree with the last confirmed pause or elapsed playing time.
    static long syncedPosition(long current,long reported){
        return reported>=0&&current/1000==reported/1000?current:reported;
    }

    static long seconds(long value) {
        return value < 0 ? -1 : Math.min(value, Integer.MAX_VALUE) * 1000L;
    }

    boolean accepts(long now, long positionMs) {
        if (positionMs < 0) return false;
        if (waiting) return positionMs == 0;
        if(seekAt>=0&&now-seekAt<1300&&Math.abs(positionMs-seekTarget)>1500)return false;
        // Some players send the previous position again in untagged status/sync events.
        long elapsed = now - startedAt;
        return startedAt < 0 || elapsed >= STARTUP_MS || positionMs <= elapsed + 750;
    }
}
