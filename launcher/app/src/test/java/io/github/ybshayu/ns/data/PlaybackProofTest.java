package io.github.ybshayu.ns.data;

public final class PlaybackProofTest {
    private static int count;
    private static void check(boolean ok) {
        if(!ok) throw new AssertionError("Poweramp playback check "+(count+1));
        count++;
    }
    public static void main(String[] args) {
        PlaybackProof p=new PlaybackProof();
        check(!p.due(1000));
        p.status(1000,true,true);
        check(p.checking()&&p.due(1000));
        check(!p.inspect(1001,false,false)); // another app's audio
        check(!p.position(1200,42000));
        check(!p.position(2400,42000)); // paused service still responds
        check(!p.position(2450,44000)); // duplicate burst
        check(!p.position(3600,94000)); // seek
        check(p.expired(6500));
        check(!p.position(6600,95000));
        p.status(7000,true,true);
        check(p.inspect(7001,true,false));
        check(!p.position(7010,12000));
        check(p.position(8150,13000));
        check(!p.checking()&&!p.expired(15000));
        check(!p.due(9000));
        p.status(9200,false,false);
        check(!p.observing()&&!p.due(16000));
        check(!p.position(9700,14000)&&!p.position(10700,15000));
        p.status(11000,true,true);
        check(!p.position(11050,10000));
        p.resetSample(); // different song or manual seek
        check(!p.position(12300,11000));
        p.status(12400,false,false);
        check(!p.position(13700,12000));
        p.status(14000,true,false);
        check(p.observing()&&!p.checking()); // a live playing event
        check(!p.due(15500));
        check(p.due(17000)&&p.inspect(17001,true,true));
        check(!p.position(17100,0)&&!p.position(18200,1000));
        check(!p.expired(22000)); // advancing position beats an unreliable mixer
        check(p.inspect(24000,true,false));
        check(!p.position(24100,1000));
        check(p.expired(28000)); // stale audio, same position, missing pause
        p.status(30000,true,false);
        check(!p.inspect(33500,false,true)&&p.expired(37500));
        p.status(38000,true,false);
        p.position(38000,73000);
        for(int i=1;i<=10;i++)p.position(38000+600*i,73000);
        check(p.expired(44000)); // repeated sub-second duplicates
        p.status(45000,true,true);
        check(!p.position(45100,0)&&!p.position(46100,4000)); // stale restore, not a tick
        p.status(47000,false,true);
        check(!p.observing()&&!p.expired(50000));
        System.out.println(count+" Poweramp playback checks passed");
    }
}
