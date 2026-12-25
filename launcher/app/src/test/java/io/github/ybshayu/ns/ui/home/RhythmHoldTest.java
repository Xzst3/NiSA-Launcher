package io.github.ybshayu.ns.ui.home;

public final class RhythmHoldTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args){
        RhythmHold h=new RhythmHold();
        check(h.elapsed(50)==RhythmHold.TOTAL_MS,"never show a fake signal");
        h.live();check(h.elapsed(100)==0,"pause starts once");
        check(RhythmHold.scale(h.elapsed(300))==0,"settled line");
        check(RhythmHold.alpha(h.elapsed(5100))==1,"hold a full five seconds");
        check(RhythmHold.alpha(h.elapsed(5225))==.5f,"fade");
        check(h.elapsed(5350)==RhythmHold.TOTAL_MS&&!h.waiting(),"hide");
        h.live();h.elapsed(7000);h.live();check(h.elapsed(11700)==0,"resume cancels old deadline");
        h.reset();check(!h.waiting(),"leaving the screen cancels the hold");
    }
}
