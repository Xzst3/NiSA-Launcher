package io.github.ybshayu.ns.ui.home;

/** Bottom-edge pull in logical launcher coordinates. Never claim a horizontal swipe. */
final class CoverDock {
    static final int HIDE_MS=6000;
    private float startX,startY,startAmount,travel;
    private int slop;
    boolean armed,dragging;

    void start(float x,float y,int height,int dockTop,float amount,int touchSlop){
        reset();
        if(y<Math.min(dockTop,height-120))return;
        armed=true;startX=x;startY=y;startAmount=amount;
        travel=Math.max(1,height-dockTop);slop=touchSlop;
    }
    boolean move(float x,float y){
        if(!armed)return false;
        if(dragging)return true;
        float dx=Math.abs(x-startX),dy=y-startY;
        if(Math.max(dx,Math.abs(dy))<=slop)return false;
        if(Math.abs(dy)<=dx*1.5f||(startAmount>=1&&dy<0)||(startAmount<=0&&dy>0)){
            reset();return false;
        }
        dragging=true;
        return true;
    }
    float amount(float y){
        return Math.min(1,Math.max(0,startAmount+(startY-y)/travel));
    }
    boolean settle(float y){
        float dy=startY-y;
        return Math.abs(dy)>=45?dy>0:amount(y)>=.5f;
    }
    void reset(){armed=dragging=false;}
}
