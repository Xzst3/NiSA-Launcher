package io.github.ybshayu.ns.data;

/** Two independent fields in Poweramp's public PLAYING_MODE_CHANGED event. */
public final class PlaybackModes {
    public static final String EVENT="com.maxmpz.audioplayer.PLAYING_MODE_CHANGED";
    static final int REPEAT=8, SHUFFLE=9;
    static final String REPEAT_KEY="repeat", SHUFFLE_KEY="shuffle";
    private static final String[] RANDOM={"关闭随机","全部歌曲随机","列表内歌曲随机","仅随机列表顺序","列表和歌曲都随机"};
    private static final String[] LOOP={"播完当前列表停止","当前列表循环","全部列表循环","单曲循环","播完单曲暂停","播完全部列表停止"};
    private int shuffle=-1,repeat=-1;
    private int shuffleRevision,repeatRevision;
    private long shuffleStamp,repeatStamp;

    void clear(){shuffle=repeat=-1;shuffleStamp=repeatStamp=0;}
    public long timestamp(boolean random){return random?shuffleStamp:repeatStamp;}
    public boolean known(){return shuffle>=0&&repeat>=0;}
    public int selected(boolean random){return random?shuffle:repeat;}
    public int revision(boolean random){return random?shuffleRevision:repeatRevision;}
    public String label(boolean random){
        return known()?(random?RANDOM[shuffle]:LOOP[repeat]):"";
    }

    private static int value(Object raw,int max){
        if(!(raw instanceof Integer||raw instanceof Long||raw instanceof Short||raw instanceof Byte))
            return -1;
        long n=((Number)raw).longValue();
        return n>=0&&n<=max?(int)n:-1;
    }

    boolean update(long ts,Object shuffleValue,Object repeatValue){
        return update(ts,shuffleValue,repeatValue,false);
    }

    // Sticky events may be replayed after a newer live broadcast. Keep field
    // ordering independent so a partial repeat cannot block a shuffle update.
    boolean update(long ts,Object shuffleValue,Object repeatValue,boolean snapshot){
        int s=value(shuffleValue,RANDOM.length-1),r=value(repeatValue,LOOP.length-1);
        boolean changed=false;
        if(s>=0&&accept(ts,shuffleStamp,snapshot,shuffle)){
            if(ts>0)shuffleStamp=ts;
            if(shuffle!=s){shuffle=s;shuffleRevision++;changed=true;}
        }
        if(r>=0&&accept(ts,repeatStamp,snapshot,repeat)){
            if(ts>0)repeatStamp=ts;
            if(repeat!=r){repeat=r;repeatRevision++;changed=true;}
        }
        return changed;
    }
    private static boolean accept(long ts,long previous,boolean snapshot,int current){
        if(current<0)return true;
        if(ts<=0)return !snapshot;
        if(ts>=previous)return ts>previous||!snapshot;
        // Poweramp timestamps use the wall clock. A head unit can correct a
        // badly set clock after connecting. Don't freeze until the old date.
        long now=System.currentTimeMillis();
        return previous>now+5000 && ts<=now+5000 && ts>=now-60000;
    }
}
