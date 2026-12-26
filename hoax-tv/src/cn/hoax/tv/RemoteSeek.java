package cn.hoax.tv;

/** One short press skips a track. A held arrow previews a seek and commits once, on release. */
final class RemoteSeek {
    private int direction;
    private long revision, down, origin, duration;
    boolean preview;
    long position;

    void start(int sign,long when,long track,long elapsed,long length){
        direction=sign;down=when;revision=track;
        origin=position=Math.max(0,elapsed);duration=length;preview=false;
    }
    boolean matches(int sign,long track){
        return direction==sign&&revision==track;
    }
    boolean repeat(int sign,long when,long track){
        if(!matches(sign,track)||duration<=0||when-down<400)return false;
        long steps=1+(when-down-400)/260;
        position=Math.max(0,Math.min(duration,origin+direction*steps*10000L));
        preview=true;
        return true;
    }
    float ratio(){return duration>0?position/(float)duration:0f;}
    int finish(int sign,long track,boolean cancelled){
        int key=ListeningLayout.NONE;
        if(!cancelled&&matches(sign,track))
            key=preview?ListeningLayout.SEEK:sign<0?ListeningLayout.PREV:ListeningLayout.NEXT;
        cancel();
        return key;
    }
    void cancel(){direction=0;preview=false;}
}
