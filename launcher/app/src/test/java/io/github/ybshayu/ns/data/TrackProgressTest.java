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
        p.seek(1804202,42000);
        check(!p.accepts(1804203,1000), "late sync after seek");
        check(p.accepts(1804202, 42000) && p.stale(6400), "manual scrub while paused");
        p.clear();
        check(!p.stale(100) && p.accepts(1805000, 84000), "new session");
        check(p.status(6000) && p.position(1000, 6000, 72000), "sticky position before title");
        check(!p.initialTrack(5000) && p.stale(4999), "first metadata keeps newer position");
        check(!p.position(1100, 5000, 88000), "older track snapshot cannot rewind");
        check(p.position(1200, 7500, 83000), "position advances");
        check(!p.position(1400, 7300, 75000), "out of order position ignored");
        check(!p.status(5100) && p.status(7700), "ordered status events");
        check(!p.position(1500, 7600, 71000), "old sync after pause");
        check(p.position(1500, 0, 10000), "legacy untagged position allowed");
        p.clear();
        check(p.initialTrack(12000) && !p.position(0, 11999, 33000), "first track timestamp guard");
        p.clear();
        p.initialTrack(1000);
        check(p.restore(0,1000,213000), "709 snapshot position is provisional");
        check(p.status(5979) && p.discardStoppedRestore(5979), "stop without position rejects old 3:33");
        p.clear();
        p.status(5979);
        p.discardStoppedRestore(5979);
        p.initialTrack(1000);
        check(!p.restore(0,1000,213000), "reverse order stopped snapshot");
        p.clear();
        p.status(5979);
        p.initialTrack(1000);
        check(p.restore(0,1000,213000), "a paused status without position may precede the title");
        check(!p.restore(0,1000,14000), "never overwrite the more recent position");
        p.clear();
        p.initialTrack(1000);
        p.restore(0,1000,213000);
        check(p.position(1,1500,41000) && !p.discardStoppedRestore(5979), "preserve confirmed pause");
        p.clear();
        p.initialTrack(1000);
        p.restore(0,1000,213000);
        p.seek(3,213000);
        check(!p.discardStoppedRestore(5979), "preserve user seek");
        check(TrackProgress.trackPosition(709,4284,192000)==4284,"709 TRACK milliseconds");
        check(TrackProgress.trackPosition(709000,213,192000)==213,"709 less than a second");
        check(TrackProgress.trackPosition(709,-1,192000)==-1,"no position");
        check(TrackProgress.trackPosition(709,192001,192000)==-1,"foreign position");
        check(TrackProgress.trackPosition(1004,71,192000)==71000,"other builds use seconds");
        check(TrackProgress.seconds(4)==4000,"TPOS seconds");
        check(TrackProgress.syncedPosition(4284,4000)==4284,"preserve fractional pause");
        check(TrackProgress.syncedPosition(4999,5000)==5000,"advance to new second");
        check(TrackProgress.syncedPosition(72341,15000)==15000,"honor backward seek");
        p.clear();
        p.initialTrack(1000);
        check(p.restore709(1,1000,4284)&&p.status(6000)&&!p.discardStoppedRestore(6000),"709 stop after track");
        p.clear();
        p.status(6000);p.discardStoppedRestore(6000);p.initialTrack(1000);
        check(p.restore709(5,1000,4284),"709 stop before track");
        p.changed(6,7000,false);
        check(!p.restore709(7,7000,4284)&&!p.position(8,0,4000),"709 paused skip rejects previous metadata");
        p.clear();
        long wall=100000000;
        p.initialTrack(wall);
        check(p.status(wall+1000)&&p.position(100,wall+1000,82000),"before clock correction");
        check(p.acceptsTime(wall-1000,wall+1500)&&p.stale(wall-1000),"ordinary late event still stale");
        wall-=3600000;
        check(p.acceptsTime(wall,wall)&&!p.stale(wall)&&p.status(wall)
                &&p.position(500,wall,83000),"GPS corrects an hour ahead while playing");
        check(!p.acceptsTime(wall+3600000,wall),"drop old clock replay");
        check(p.acceptsTime(0,wall)&&p.position(550,0,83000),"legacy events after clock correction");
        check(TrackProgress.seconds(Long.MAX_VALUE) == 2147483647000L, "bounded seconds");
        check(TrackProgress.seconds(-1) == -1 && TrackProgress.seconds(120) == 120000, "position units");
    }
}
