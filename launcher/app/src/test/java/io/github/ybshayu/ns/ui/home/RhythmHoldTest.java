package io.github.ybshayu.ns.ui.home;

public final class RhythmHoldTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args){
        RhythmHold h=new RhythmHold();
        check(h.elapsed(50)==RhythmHold.TOTAL_MS,"never show a fake signal");
        int t=0,count=0;
        while(t<RhythmHold.TOTAL_MS){
            int delay=RhythmHold.nextDelay(t);
            check(delay>0,"no spin");
            if(t>=RhythmHold.SETTLE_MS&&t<RhythmHold.HOLD_MS)check(t+delay==RhythmHold.HOLD_MS,"skip static frames");
            t+=delay;count++;
        }
        check(t==5250&&count==16&&RhythmHold.nextDelay(t)==0,"bounded tail and exact fade deadline");
        h.live();check(h.elapsed(100)==0,"pause starts once");
        check(RhythmHold.scale(h.elapsed(300))==0,"settled line");
        check(RhythmHold.alpha(h.elapsed(5100))==1,"hold a full five seconds");
        check(RhythmHold.alpha(h.elapsed(5225))==.5f,"fade");
        check(h.elapsed(5350)==RhythmHold.TOTAL_MS&&!h.waiting(),"hide");
        h.live();h.elapsed(7000);h.live();check(h.elapsed(11700)==0,"resume cancels old deadline");
        h.reset();check(!h.waiting(),"leaving the screen cancels the hold");
    }
}
