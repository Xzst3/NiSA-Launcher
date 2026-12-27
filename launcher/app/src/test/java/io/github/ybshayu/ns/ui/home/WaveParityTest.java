package io.github.ybshayu.ns.ui.home;

import java.util.Random;

/** Compare with the original eight-trace formula, including a long-running head unit. */
public final class WaveParityTest {
    public static void main(String[] args){
        Random random=new Random(71);
        float[] levels=new float[SpectrumBands.COUNT];
        CoverRhythm wave=new CoverRhythm();
        float worst=0;
        for(int f=0;f<400;f++){
            long ms=f==0?0:f*301L*86400+(f*67L);
            float bass=0,mid=0,peak=0;
            for(int j=0;j<levels.length;j++){
                float v=levels[j]=f==0?0:f==1?1:random.nextFloat();
                if(j<7)bass+=v;else if(j<22)mid+=v;
                peak=Math.max(peak,v);
            }
            bass/=7;mid/=15;
            float strength=.1f*peak+1.2f*bass+.52f*mid;
            wave.prepare(levels,ms);
            for(int layer=0;layer<8;layer++)for(int i=0;i<=72;i++){
                float expected=0;
                if(i>0&&i<72){
                    float at=(levels.length-1)*(1-i/72f);
                    int j=(int)at;
                    float band=levels[j]+(levels[j+1]-levels[j])*(at-j);
                    float detail=15+17*(.6f*band+.4f*mid);
                    float taper=(float)Math.pow(Math.sin(Math.PI*i/72),1.35);
                    double q=2*Math.PI*i/72,a=layer/7.0,t=ms*.001;
                    double z=27*Math.sin(q*2.2+1.75*t+a*2.25)
                            +detail*Math.sin(q*4.3-1.12*t+a*.84)
                            +19*Math.sin(q*1.4+t*.9+a*2.7);
                    expected=17.64f*(float)Math.tanh(z*strength*taper/49);
                }
                float delta=Math.abs(wave.offset(layer,i)-expected);
                if(!(delta<.001f))throw new AssertionError("Wave drift "+delta);
                worst=Math.max(worst,delta);
            }
        }
        System.out.println("Eight traces: 233600 samples, max deviation "+worst);
    }
}
