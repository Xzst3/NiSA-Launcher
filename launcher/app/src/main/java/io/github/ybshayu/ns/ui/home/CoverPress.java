package io.github.ybshayu.ns.ui.home;

/** Decide one action per pointer sequence. A stationary press always beats a pending tap/seek. */
final class CoverPress {
    static final int IGNORE=-1;
    boolean active,held,moved;
    private boolean player,vertical;
    private float x,y;
    private int key,slop;

    void start(boolean player,float x,float y,int key,int slop){
        this.player=player;this.x=x;this.y=y;this.key=key;this.slop=slop;
        active=true;held=moved=vertical=false;
    }
    boolean hold(){
        if(!active||held||moved)return false;
        held=true;return true;
    }
    void move(float px,float py){
        if(!moved&&(Math.abs(px-x)>slop||Math.abs(py-y)>slop)){
            moved=true;
            vertical=Math.abs(py-y)>Math.abs(px-x);
        }
    }
    boolean seeking(){return active&&!held&&moved&&!vertical&&player&&key==ListeningLayout.SEEK;}
    void reset(){active=held=moved=false;}
    int finish(float px,float py,int endKey){
        move(px,py);
        boolean accept=active&&!held;
        boolean swipe=moved;
        reset();
        if(!accept||key==IGNORE||vertical)return IGNORE;
        if(!player)return IGNORE;
        float dx=px-x,dy=py-y;
        if(key==ListeningLayout.SEEK)return ListeningLayout.SEEK;
        if(ListeningLayout.modeKey(key))
            return !swipe&&key==endKey?key:IGNORE;
        if(Math.abs(dx)>84&&Math.abs(dx)>1.5f*Math.abs(dy))
            return dx<0?ListeningLayout.NEXT:ListeningLayout.PREV;
        if(swipe||endKey!=key)return IGNORE;
        return key==ListeningLayout.NONE?ListeningLayout.TOGGLE_TOOLS:key;
    }
}
