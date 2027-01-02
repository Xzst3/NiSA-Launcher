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
    private final Wave low=new Wave(2.2,2.25), midWave=new Wave(4.3,.84), high=new Wave(1.4,2.7);

    // sin(position + phase) = sin(position) cos(phase) + cos(position) sin(phase).
    // Only the 8 layer phases change. The 72 horizontal samples never move.
    private static final class Wave {
        final float[] sinX=new float[STEPS],cosX=new float[STEPS];
        final float[] sinT=new float[LAYERS],cosT=new float[LAYERS];
        final double sinStep,cosStep;
        Wave(double cycles,double spread){
            sinStep=Math.sin(spread/(LAYERS-1));
            cosStep=Math.cos(spread/(LAYERS-1));
            for(int i=1;i<STEPS;i++){
                double x=2*Math.PI*i*cycles/STEPS;
                sinX[i]=(float)Math.sin(x);
                cosX[i]=(float)Math.cos(x);
            }
        }
        void phase(double t){
            // Each trace is one constant rotation away from its neighbour.
            double s=Math.sin(t),c=Math.cos(t);
            for(int layer=0;layer<LAYERS;layer++){
                sinT[layer]=(float)s;
                cosT[layer]=(float)c;
                double next=s*cosStep+c*sinStep;
                c=c*cosStep-s*sinStep;
                s=next;
            }
        }
        float at(int layer,int i){
            return sinX[i]*cosT[layer]+cosX[i]*sinT[layer];
        }
    }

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
        if(strength==0)return;
        double seconds=frameTime*.001;
        low.phase(1.75*seconds);
        midWave.phase(-1.12*seconds);
        high.phase(.9*seconds);
        for(int i=1;i<STEPS;i++){
            float local=.6f*band(levels,(float)i/STEPS)+.4f*mid;
            detail[i]=15+17*local;
        }
    }
    float offset(int layer,int i){
        if(i==0||i==STEPS||strength==0)return 0;
        float z=27*low.at(layer,i)+detail[i]*midWave.at(layer,i)+19*high.at(layer,i);
        // |x| <= (27 + 32 + 19) * 1.82 / 49 < 2.90 for normalized FFT levels.
        // Padé [7/6] approximation of tanh on that interval, checked against the
        // original curve. No per-point native math calls on Dalvik.
        float x=z*strength*taper[i]/49f;
        float x2=x*x;
        return 17.64f*x*(135135f+x2*(17325f+x2*(378f+x2)))/
                (135135f+x2*(62370f+x2*(3150f+x2*28f)));
    }
}
