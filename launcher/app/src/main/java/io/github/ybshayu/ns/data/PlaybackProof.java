package io.github.ybshayu.ns.data;

/** A cached PLAYING flag is only a hint. Only the player's live status or
 * advancing position samples can start the UI clock. Positions are in ms. */
final class PlaybackProof {
    private boolean checking, active;
    private long deadline, nextPoll, sampleAt, unchangedFrom, sample=-1, movingAt=-1;

    void status(long now,boolean playing,boolean snapshot) {
        active=playing&&!snapshot;
        checking=playing&&snapshot;
        deadline=checking?now+5500:0;
        nextPoll=active?now+3000:now;
        resetSample();
    }

    void resetSample() {
        sample=movingAt=-1;
    }

    boolean observing() { return checking||active; }
    boolean checking() { return checking; }

    boolean due(long now) {
        if (!observing() || now<nextPoll) return false;
        nextPoll=now+950;
        return true;
    }

    boolean expired(long now) {
        return deadline>0 && now>=deadline;
    }

    // Neither another player's audio nor an idle Poweramp service proves playback.
    // Ask for a position only if the player service is already running.
    boolean inspect(long now,boolean running,boolean inactive) {
        if (!observing()) return false;
        if (!checking && inactive && deadline==0 && (movingAt<0||now-movingAt>3500)) {
            deadline=now+3800;
        }
        nextPoll=now+(deadline!=0?950:3900);
        return running;
    }

    // Do not infer playback from metadata, the first sample, a manual seek, or
    // a burst of duplicates. Repeated stationary replies also catch a lost PAUSE.
    boolean position(long now,long ms) {
        if (!observing()||ms<0||expired(now)) return false;
        if (sample>=0 && now-sampleAt<500) return false;
        long elapsed=now-sampleAt;
        if (sample==ms) {
            sampleAt=now;
            if (active && deadline==0 && now-unchangedFrom>=1200) {
                deadline=now+3800;
                nextPoll=now+950;
            }
            // Measure a stall from the first stationary sample, even with frequent replies.
            return false;
        }
        boolean moving=sample>=0 && ms>sample && ms-sample<=elapsed*2+1000;
        if (moving) {
            movingAt=now;
            deadline=0;
            nextPoll=now+4000;
        }
        sampleAt=unchangedFrom=now;
        sample=ms;
        if (!checking||!moving) return false;
        active=true;
        checking=false;
        return true;
    }
}
