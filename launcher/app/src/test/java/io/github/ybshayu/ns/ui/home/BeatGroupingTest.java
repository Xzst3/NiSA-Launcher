package io.github.ybshayu.ns.ui.home;

public final class BeatGroupingTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static void sequence(int cycle,int period,boolean accents,int jitter){
        BeatGrouping beats=new BeatGrouping();
        int expected=cycle%3==0?3:2;
        int hits=0;
        for(int n=0;n<cycle*10;n++){
            long ms=1000L+n*period+(n%3-1)*jitter;
            boolean fired=beats.pulse(ms,accents&&n%cycle==0?1:.4f);
            check(!beats.pulse(ms+46,.22f),"double trigger");
            if(n>=cycle*9&&fired)hits++;
        }
        check(beats.size()==cycle,"expected "+cycle+" got "+beats.size()+" at "+period+" ms");
        check(hits==expected,"expected "+expected+" pulses in "+cycle+", got "+hits);
    }
    public static void main(String[] args){
        for(int group:new int[]{2,3,4,6,8}){
            sequence(group,2000/group,false,12);
            sequence(group,240,true,13);
            sequence(group,330,true,0);
        }
        BeatGrouping beats=new BeatGrouping();
        int hits=0;
        for(int i=0;i<8;i++)if(beats.pulse(250*i,.7f))hits++;
        check(hits==2,"eight even subdivisions must yield two pulses");
        check(beats.pulse(6000,.8f),"fresh start after a gap");
        RhythmHold h=new RhythmHold();
        check(h.elapsed(50)==RhythmHold.TOTAL_MS,"never show a fake signal");
        h.live();check(h.elapsed(100)==0,"pause starts once");
        check(RhythmHold.scale(h.elapsed(300))==0,"settled line");
        check(RhythmHold.alpha(h.elapsed(5100))==1,"hold a full five seconds");
        check(RhythmHold.alpha(h.elapsed(5225))==.5f,"fade");
        check(h.elapsed(5350)==RhythmHold.TOTAL_MS&&!h.waiting(),"hide");
        h.live();h.elapsed(7000);h.live();check(h.elapsed(11700)==0,"resume cancels old deadline");
        h.reset();check(!h.waiting(),"leaving the screen cancels the hold");
        System.out.println("PASS: 2/4/8 -> 2 pulses, 3/6 -> 3 pulses, pause/resume and 5s hold");
    }
}
