package io.github.ybshayu.ns.data;

/** Read-only state.brake input for the road and rear lights. */
final class BrakeSignal {
    private int raw=-1;
    private long pressedAt=-1;

    void observe(int value,long now){
        value=RkSignals.flag(value);
        // Some units boot high. Require a fresh 0 -> 1 after each connection.
        if(value<0)pressedAt=-1;
        else if(raw==0&&value==1)pressedAt=now;
        raw=value;
    }

    // The MCU only reports changes. A held pedal must not time out.
    int level(){return pressedAt<0?-1:raw;}
    long pressedAt(){return pressedAt;}
}
