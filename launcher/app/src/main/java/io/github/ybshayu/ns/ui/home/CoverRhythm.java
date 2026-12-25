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
    private final float[] previous=new float[SpectrumBands.COUNT];
    private final BeatGrouping beats=new BeatGrouping();
    private float floor;
    private long lastTime=-1;
    private float strength,reference,envelope,accent;
    private double phase;

    CoverRhythm(){
        reset();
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
    void reset(){
        beats.reset();floor=0;lastTime=-1;
        reference=envelope=accent=strength=0;
        phase=0;
        java.util.Arrays.fill(previous,0);
        java.util.Arrays.fill(detail,15);
    }

    // Use the actual spectral change to move the curves. A steady input settles
    // into a stationary shape. Time only controls how fast a transient decays.
    void prepare(float[] levels,long frameTime){
        if(frameTime==lastTime)return;
        if(lastTime>=0&&(frameTime<lastTime||frameTime-lastTime>520))reset();
        long dt=lastTime<0?66:frameTime-lastTime;
        lastTime=frameTime;
        float bass=0,body=0,high=0,rise=0;
        for(int i=0;i<levels.length;i++){
            float value=levels[i],delta=value-previous[i];
            previous[i]=value;
            float weight=i<7?1f:i<22?.58f:.32f;
            if(i<7)bass=Math.max(bass,value);
            else if(i<22)body=Math.max(body,value);
            else high=Math.max(high,value);
            rise=Math.max(rise,weight*delta);
        }
        if(bass+body+high==0){reset();return;}
        // Follow the recent peak slowly so quiet passages remain visibly smaller.
        float peak=Math.max(bass,Math.max(body*.8f,high*.55f));
        reference=Math.max(.22f,Math.max(peak,reference*(float)Math.exp(-dt/3200.0)));
        float level=(.52f*bass+.26f*body+.12f*high+.10f*peak)/reference;
        float attack=Math.min(1,rise/reference);
        // Keep the smaller subdivisions in the line texture, not the main pulse.
        boolean onset=attack>Math.max(.095f,floor*1.65f);
        floor+=.09f*(attack-floor);
        boolean pulse=onset&&beats.pulse(frameTime,.68f*attack+.32f*level);
        float follow=1f-(float)Math.exp(-dt/190.0);
        envelope+=follow*(level-envelope);
        accent*=(float)Math.exp(-dt/145.0);
        if(pulse)accent=Math.max(accent,.75f*attack+.25f*level);
        strength=.56f*envelope+1.68f*accent;
        phase+=.70f*accent*(1-Math.exp(-dt/125.0));
        for(int i=1;i<STEPS;i++){
            float local=.6f*band(levels,(float)i/STEPS)+.4f*body;
            float next=15+17*Math.min(1,local/reference);
            detail[i]+=follow*(next-detail[i]);
        }
    }
    float offset(int layer,int i){
        if(i==0||i==STEPS||strength==0)return 0;
        double a=(double)layer/(LAYERS-1),q=2*Math.PI*i/STEPS;
        double z=27*Math.sin(q*2.2+1.75*phase+a*2.25)
                +detail[i]*Math.sin(q*4.3-1.12*phase+a*.84)
                +19*Math.sin(q*1.4+phase*.9+a*2.7);
        return 17.64f*(float)Math.tanh(z*strength*taper[i]/49);
    }
}
