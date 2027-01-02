package io.github.ybshayu.ns.data;

public final class BrakeSignalTest {
    public static void main(String[] args){
        for(int boot=0;boot<=1;boot++){
            BrakeSignal s=new BrakeSignal();
            RkSignals signals=new RkSignals();
            assert s.level()==-1&&s.pressedAt()==-1;
            signals.value("state.brake",Integer.valueOf(boot));
            s.observe(signals.brake,0);
            s.observe(signals.brake,5000);
            assert s.level()==-1 : "a boot snapshot is not a pedal event";
            s.observe(0,5100);
            assert s.level()==-1 : "retain speed fallback until the first rising edge";
            signals.value("state.brake",Integer.valueOf(1));
            s.observe(signals.brake,5200);
            for(int i=1;i<500;i++)s.observe(1,5200+100*i);
            assert s.level()==1&&s.pressedAt()==5200 : "held values cannot retrigger";
            s.observe(0,56000);
            assert s.level()==0&&s.pressedAt()==5200;
            s.observe(1,56010);
            s.observe(0,56040);
            assert s.level()==0&&s.pressedAt()==56010 : "short tap survives UI batching";
            for(int missing:new int[]{2,-1}){
                s.observe(1,57000);
                s.observe(missing,57100);
                assert s.level()==-1&&s.pressedAt()==-1;
                s.observe(1,57200);
                assert s.level()==-1 : "ignore high on reconnect";
                s.observe(0,57300);
                s.observe(1,57400);
                assert s.level()==1&&s.pressedAt()==57400;
            }
        }
        System.out.println("PASS automatic brake: boot, short taps, held, release, lost and reconnect");
    }
}
