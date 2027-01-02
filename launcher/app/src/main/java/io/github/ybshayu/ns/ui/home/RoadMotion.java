package io.github.ybshayu.ns.ui.home;

/** Unitless animation state shared by both dashboards. All times are elapsed ms. */
final class RoadMotion {
    private static final int HOLD_MS=150;
    private long last=-1, holdUntil=-1;
    private int previous=-1;
    private float held;
    float red, blue, phase=.22f;

    void reset(){
        previous=-1;
        last=holdUntil=-1;
        red=blue=held=0;
        phase=.22f;
    }

    private static float approach(float value,float target,float dt,float seconds){
        float next=value+(target-value)*(dt/(seconds+dt));
        return Math.abs(next-target)<.008f?target:next;
    }

    // -1 means the brake input is unconfirmed. Speed trend alone then drives the cues.
    void step(long now,int speed,float trend,int brake,long pressedAt){
        if(last>=0&&(now<last||previous>0&&now-last>500))reset();
        float dt=last<0?.04f:Math.min(.12f,(now-last)*.001f);
        last=now;
        float braking=brake<0?Math.max(0,-trend):brake;
        if(brake<0&&speed==0&&previous>=3)braking=Math.max(.62f,braking);
        previous=speed;
        if(speed<0&&brake<0){holdUntil=-1;held=0;}
        if(braking>0){
            holdUntil=now+HOLD_MS;
            held=braking;
        }else if(now<holdUntil)braking=held;
        // A press and release can arrive in one coalesced UI update. Give
        // the tap its original hold window without extending it every frame.
        if(brake==0&&pressedAt>=0&&now-pressedAt<HOLD_MS)braking=1;
        // Retain brightness and position across repeated taps. Gradual release
        // prevents a short gap from flashing the edges back to blue.
        red=approach(red,braking,dt,braking>red?.075f:.20f);
        float forward=speed>0?.40f+.60f*Math.max(0,trend):0;
        blue=approach(blue,braking>0?0:forward,dt,forward>blue?.14f:.10f);
        if(speed>0){
            float cycles=.62f+Math.min(1f,speed/95f)*.60f+.24f*blue;
            phase+=dt*cycles*(1-2*Math.min(1,red*1.8f));
            if(phase>=1)phase-=1;
            else if(phase<0)phase+=1;
        }
    }
    boolean animating(int speed,int brake){
        return speed>0||blue>0||red!=(brake==1?1f:0f);
    }
}
