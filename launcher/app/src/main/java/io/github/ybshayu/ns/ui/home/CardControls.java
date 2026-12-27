package io.github.ybshayu.ns.ui.home;

/** Geometry shared by drawing and touch. Zero is play, +/-1 are skips, -2 cycles repeat, +2 shuffle. */
final class CardControls {
    static final int NONE=3;
    float center,y,step;
    boolean modes;

    void fit(int page,int width,int height,boolean showModes){
        modes=showModes;
        if(page==2){
            step=modes?54:52;
            center=width-(modes?140:82);
            y=height*.5f;
        }else{
            step=width*(modes?.19f:page==0?.23f:.26f);
            center=width*.5f;
            y=height*(page==0?.90f:.81f);
        }
    }
    float titleRight(){return center-step*(modes?2:1)-28;}
    int hit(float x,float py,int height,float trackY){
        if(step<=0||trackY>0&&py<=trackY+25||Math.abs(py-y)>Math.max(34,height*.105f))return NONE;
        float i=(x-center)/step;
        return Math.abs(i)<(modes?2.5f:1.5f)?Math.round(i):NONE;
    }
}
