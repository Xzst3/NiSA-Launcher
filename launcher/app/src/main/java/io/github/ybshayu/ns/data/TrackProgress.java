package io.github.ybshayu.ns.data;

/** One per music source. Never use time spent paused as evidence of playback. */
final class TrackProgress {
    private static final long STARTUP_MS = 2500L;
    private long trackStamp, startedAt = -1;
    private boolean waiting;

    void changed(long now, long stamp, boolean playing) {
        trackStamp = stamp;
        waiting = !playing;
        startedAt = playing ? now : -1;
    }

    void playing(long now) {
        if (waiting) {
            waiting = false;
            startedAt = now;
        }
    }

    void seek() {
        waiting = false;
        startedAt = -1;
    }

    void clear() {
        trackStamp = 0;
        seek();
    }

    boolean stale(long stamp) {
        return stamp > 0 && stamp < trackStamp;
    }

    boolean accepts(long now, long positionMs) {
        if (positionMs < 0) return false;
        if (waiting) return positionMs == 0;
        // Some players send the previous position again in untagged status/sync events.
        long elapsed = now - startedAt;
        return startedAt < 0 || elapsed >= STARTUP_MS || positionMs <= elapsed + 750;
    }

    static long millis(String field) {
        String value = field.trim();
        if (value.endsWith("ms")) value = value.substring(0, value.length() - 2).trim();
        return Long.parseLong(value);
    }
}
