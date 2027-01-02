package io.github.ybshayu.ns.data;

/** A binary, change-only MCU input. Its polarity depends on the installation. */
final class BrakeSignal {
    private int raw=-1, changes, pressedValue=-1;
    private String summary="暂无信号";

    void configure(int value){pressedValue=RkSignals.flag(value);}
    int mode(){return pressedValue;}
    String status(){return summary;}

    void observe(int value){
        value=RkSignals.flag(value);
        if(raw==value)return;
        if(raw<0||value<0)changes=0;
        else changes++;
        raw=value;
        summary=raw<0?"暂无信号":"原始值 "+raw+"  ·  变化 "+changes+" 次";
    }

    // Do not interpret the power-on default as an active brake. The service
    // sends changes only, so a confirmed held input must not expire on a timer.
    int level(){
        if(pressedValue<0||raw<0||changes==0)return -1;
        return raw==pressedValue?1:0;
    }
}
