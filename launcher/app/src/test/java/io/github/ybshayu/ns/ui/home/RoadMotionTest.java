package io.github.ybshayu.ns.ui.home;

import io.github.ybshayu.ns.data.SpeedTrend;

public final class RoadMotionTest {
    public static void main(String[] args){
        for(int frame:new int[]{16,40,66,100}){
            RoadMotion m=new RoadMotion();
            long t=0;
            m.step(t,0,0,-1,-1);
            assert !m.animating(0,-1);
            for(int j=0;j<1000;j+=frame)m.step(t+=frame,5,0,-1,-1);
            assert m.blue>.36&&m.red==0 : "visible at walking speed";
            float minRed=1;
            for(int j=0;j<3000;j+=frame){
                int brake=j%320<160?1:0;
                float phase=m.phase,red=m.red;
                m.step(t+=frame,23,0,brake,-1);
                float change=Math.abs(m.phase-phase);
                assert Math.min(change,1-change)<.15 : "phase continuity";
                assert m.blue>=0&&m.blue<=1&&m.red>=0&&m.red<=1;
                assert Math.abs(red-m.red)<.6 : "no full-frame strobe";
                if(j>500)minRed=Math.min(minRed,m.red);
            }
            assert minRed>.58 : "red cannot blink between taps "+minRed;
            for(int j=0;j<1900;j+=frame)m.step(t+=frame,24,.82f,0,-1);
            assert m.red==0&&m.blue>.8 : "relaunch";
            m.step(t+=frame,0,0,-1,-1);
            assert m.red>0&&m.animating(0,-1);
            for(int j=0;j<2000;j+=frame)m.step(t+=frame,0,0,-1,-1);
            assert !m.animating(0,-1);
            for(int j=0;j<1500;j+=frame)m.step(t+=frame,0,0,1,-1);
            assert !m.animating(0,1)&&m.red==1 : "held brake settles";
            m.step(t+=9000,0,0,0,-1);
            assert m.red>0&&m.red<1 : "smooth release after a long stop";
            m.reset();m.step(t,-1,0,-1,-1);
            assert m.blue==0&&m.red==0&&!m.animating(-1,-1);
            long press=t;
            m.step(t+=80,-1,0,0,press);
            assert m.red>0&&m.animating(-1,0) : "tap inside one update, no GPS fix";
            for(int j=0;j<1800;j+=frame)m.step(t+=frame,-1,0,0,press);
            assert !m.animating(-1,0)&&m.red==0 : "do not replay an old press";
            press=t;
            for(int j=0;j<1500;j+=frame)m.step(t+=frame,30,.9f,1,press);
            assert m.red==1&&m.blue==0 : "pedal overrides GPS acceleration";
            for(int j=0;j<2000;j+=frame)m.step(t+=frame,18,-1,0,press);
            assert m.red==0 : "late GPS deceleration must not relight lamps";
            m.step(t+=frame,15,-1,-1,-1);
            assert m.red>0 : "lost input restores speed fallback";
        }
        SpeedTrend gps=new SpeedTrend();
        RoadMotion m=new RoadMotion();
        int[] fixes={0,5,4,0,8,11,13,15,17,17,14,11,8,5,2,0,0,0};
        for(int t=0;t<18000;t+=40){
            if(t%1000==0)gps.sample(SpeedTrend.GPS,fixes[t/1000],t);
            m.step(t,Math.round(gps.speedKmh(t)),gps.intensity(t),-1,-1);
            if(t<4000)assert m.red==0&&m.blue==0;
            if(t==5800)assert m.blue>.65;
            if(t==11800)assert m.red>.5;
            if(t==17600)assert !m.animating(0,-1);
        }
        System.out.println("PASS GPS replay, both edges, rapid braking, fade and idle at 4 frame intervals");
    }
}
