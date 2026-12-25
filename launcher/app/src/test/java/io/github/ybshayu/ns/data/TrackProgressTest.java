package io.github.ybshayu.ns.data;

public final class TrackProgressTest {
    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
    }

    public static void main(String[] args) {
        TrackProgress p = new TrackProgress();
        check(p.accepts(0, 72000), "restore initial snapshot");
        p.changed(100, 5000, false);
        check(p.stale(4999) && !p.stale(0) && !p.stale(5000), "timestamp ordering");
        check(p.accepts(100, 0) && !p.accepts(100, 72000), "paused switch");
        check(!p.accepts(1800100, 72000), "pause duration cannot advance a new track");
        p.playing(1800100);
        check(!p.accepts(1800100, 72000), "late status on resume");
        check(p.accepts(1801100, 1000), "new playback");
        p.playing(1802000);
        check(p.accepts(1804000, 80000), "normal updates after start");
        p.changed(1804100, 6000, true);
        check(!p.accepts(1804100, 80000), "switch while playing");
        p.changed(1804200, 6500, false);
        check(!p.accepts(1804201, 1000), "rapid return");
        p.seek();
        check(p.accepts(1804202, 42000) && p.stale(6400), "manual scrub while paused");
        p.clear();
        check(!p.stale(100) && p.accepts(1805000, 84000), "new session");
        check(TrackProgress.millis("3000ms") == 3000 && TrackProgress.millis(" 4200 ") == 4200,
                "Bluetooth position units");
    }
}
