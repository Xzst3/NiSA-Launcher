package io.github.ybshayu.ns.data;

public final class BrakeSignalTest {
    public static void main(String[] args){
        for(int pressed=0;pressed<=1;pressed++){
            BrakeSignal s=new BrakeSignal();
            assert s.level()==-1;
            s.observe(pressed);s.observe(1-pressed);s.observe(pressed);
            assert s.level()==-1;
            s.observe(-1);
            s.configure(pressed);
            s.observe(pressed);
            assert s.level()==-1 : "do not use an initial level";
            s.observe(1-pressed);
            assert s.level()==0;
            s.observe(pressed);
            for(int i=0;i<500;i++)s.observe(pressed);
            assert s.level()==1&&s.status().contains("变化 2 次");
            s.observe(1-pressed);
            assert s.level()==0;
            s.observe(2);
            assert s.level()==-1;
            s.observe(pressed);
            assert s.level()==-1;
            s.configure(99);
            assert s.mode()==-1;
        }
        System.out.println("PASS brake: both polarities, boot, held, lost, fallback and reconnect");
    }
}
