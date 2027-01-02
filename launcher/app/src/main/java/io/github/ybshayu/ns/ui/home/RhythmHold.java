package io.github.ybshayu.ns.ui.home;

/** UI-only tail after a real frame. Repeated silent frames never restart it. */
final class RhythmHold {
    static final int HOLD_MS=5000, SETTLE_MS=200, FADE_MS=250;
    static final int TOTAL_MS=HOLD_MS+FADE_MS;
    private long since=-1;
    private boolean seen;
    void reset(){since=-1;seen=false;}
    void live(){seen=true;since=-1;}
    boolean waiting(){return since>=0;}
    int elapsed(long now){
        if(!seen)return TOTAL_MS;
        if(since<0)since=now;
        long ms=Math.max(0,now-since);
        if(ms>=TOTAL_MS){reset();return TOTAL_MS;}
        return (int)ms;
    }
    // One callback at a time. During the steady five-second hold, wake
    // only at the start of the fade, independent of other views repainting.
    static int nextDelay(int elapsed){
        if(elapsed<SETTLE_MS)return Math.min(33,SETTLE_MS-elapsed);
        if(elapsed<HOLD_MS)return HOLD_MS-elapsed;
        return Math.max(0,Math.min(33,TOTAL_MS-elapsed));
    }
    static float scale(int ms){
        float f=Math.max(0,1-ms/(float)SETTLE_MS);
        return f*f;
    }
    static float alpha(int ms){return Math.min(1f,(TOTAL_MS-ms)/(float)FADE_MS);}
}
