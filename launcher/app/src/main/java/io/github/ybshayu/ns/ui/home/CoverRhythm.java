package io.github.ybshayu.ns.ui.home;

/** Clock-relative placement and drawing samples from the shared low-to-high FFT bands. */
final class CoverRhythm {
    static final int CARD=-1, OFF=0, WAVE=1, BARS=2;
    static final int WIDTH=350, HEIGHT=40, BARS_COUNT=36, LAYERS=8, STEPS=72;
    static int preference(int value){return value>=OFF&&value<=BARS?value:WAVE;}
    static int clockX(int width,boolean right){return right?width-505:72;}
    static float clockY(int height){return height*.51f;}
    static void place(CockpitLayout.Box box,int width,int height,boolean right){
        box.set(clockX(width,right)+4,Math.round(clockY(height))+71-HEIGHT/2,WIDTH,HEIGHT);
    }

    // The edges are fixed. Compute their taper once, even on devices without hardware rendering.
    private final float[] taper=new float[STEPS+1], detail=new float[STEPS+1];
    private float strength;
    private double seconds;

    CoverRhythm(){
        for(int i=1;i<STEPS;i++)taper[i]=(float)Math.pow(Math.sin(Math.PI*i/STEPS),1.35);
    }
    private static float band(float[] levels,float u){
        float at=(levels.length-1)*(1-u);
        int i=Math.min(levels.length-2,(int)at);
        return levels[i]+(levels[i+1]-levels[i])*(at-i);
    }
    static float barHeight(float[] levels,float u){
        return 1.1f+(float)Math.pow(band(levels,u),1.6)*(5+9*u);
    }
    void prepare(float[] levels,long frameTime){
        float bass=0,mid=0,peak=0;
        for(int i=0;i<levels.length;i++){
            if(i<7)bass+=levels[i];else if(i<22)mid+=levels[i];
            peak=Math.max(peak,levels[i]);
        }
        bass/=7;mid/=15;
        strength=.1f*peak+1.2f*bass+.52f*mid;
        seconds=frameTime*.001;
        for(int i=1;i<STEPS;i++){
            float local=.6f*band(levels,(float)i/STEPS)+.4f*mid;
            detail[i]=15+17*local;
        }
    }
    float offset(int layer,int i){
        if(i==0||i==STEPS||strength==0)return 0;
        double a=(double)layer/(LAYERS-1),q=2*Math.PI*i/STEPS;
        double z=27*Math.sin(q*2.2+1.75*seconds+a*2.25)
                +detail[i]*Math.sin(q*4.3-1.12*seconds+a*.84)
                +19*Math.sin(q*1.4+seconds*.9+a*2.7);
        return 17.64f*(float)Math.tanh(z*strength*taper[i]/49);
    }
}
