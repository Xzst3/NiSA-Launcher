package cn.hoax.tv;

public final class PowerampChecks {
    private static int count;
    private static void check(boolean ok,String why) {
        if (!ok) throw new AssertionError(why);
        count++;
    }
    public static void main(String[] args) {
        check(TrackProgress.isPlaying(1,0,false),"700+ playing");
        check(!TrackProgress.isPlaying(2,1,false),"700+ paused");
        check(!TrackProgress.isPlaying(0,1,false),"700+ stopped");
        check(TrackProgress.isPlaying(-1,1,false),"legacy active");
        check(!TrackProgress.isPlaying(-1,1,true),"legacy paused");
        check(!TrackProgress.isPlaying(-1,0,false),"legacy stopped");
        check(TrackProgress.seconds(-1)==-1 && TrackProgress.seconds(72)==72000,"units");
        TrackProgress p=new TrackProgress();
        p.status(1000,6000,true,72000);
        p.newTrack(1001,5000,true);
        p.durationMs=240000;
        check(p.positionAt(3000)==74000 && p.trackRevision==1,"status before track");
        p.status(3000,8000,false,-1);
        check(p.positionAt(42000)==74000,"pause");
        p.status(42000,9000,true,0);
        check(p.positionAt(43000)==75000,"resume placeholder");
        p.status(43000,10000,false,75000);
        p.newTrack(43001,10500,false);
        check(p.trackRevision==2 && p.positionAt(44000)==0,"paused skip");
        check(p.stale(10499) && !p.stale(10500) && !p.stale(0),"event ordering");
        check(!p.sync(43002,0,75000) && !p.sync(90000,0,75000),"paused stale sync");
        p.status(90000,11000,true,75000);
        check(p.positionAt(91000)==1000,"resume after paused skip");
        check(p.sync(91000,0,1000),"new progress");
        check(!p.sync(91000,0,75000),"startup guard");
        check(p.sync(95000,0,32000),"external seek");
        p.status(95000,10501,false,0);
        check(p.playing && p.positionAt(96000)==33000,"older status ignored");
        p.newTrack(97000,12000,false);
        check(p.positionAt(98000)==1000 && !p.sync(98000,0,32000),"playing skip");
        p.durationMs=120000;
        p.seek(99000,60000);
        check(!p.sync(99010,0,1000) && p.positionAt(100000)==61000,"seek race");
        check(p.sync(100000,0,61000),"seek confirmed");
        check(p.positionAt(190000)==120000,"bounded elapsed");
        p.newTrack(190000,13000,true);
        p.status(190001,13700,false,46000);
        check(!p.playing && p.positionAt(200000)==46000,"new snapshot after leaving app");
        p.newTrack(200001,14300,true);
        check(p.sync(200002,14300,31000) && p.positionAt(200003)==31000,"paused track snapshot");
        p.status(200004,15000,false,48000);
        check(!p.sync(200005,14300,31000) && p.positionAt(200006)==48000,"prefer later paused status");
        System.out.println("Poweramp: "+count+" checks passed");
    }
}
