package cn.hoax.tv;

/** Up/down commit exactly once on release, even on remotes that repeat key down. */
final class RemoteModes {
    private int pending;
    private long start;
    private boolean enabled;
    static final int HOLD_MS=550;
    void start(int key,long when,boolean available){
        pending=key;start=when;enabled=available;
    }
    int finish(int key,long when,boolean canceled){
        int down=pending;
        cancel();
        if(canceled||key!=down||when<start)return ListeningLayout.NONE;
        if(enabled&&when-start>=HOLD_MS)
            return key==ListeningLayout.STYLE?ListeningLayout.SHUFFLE:ListeningLayout.REPEAT;
        return key;
    }
    void cancel(){pending=ListeningLayout.NONE;}
}
