package cn.hoax.tv;

import java.util.Arrays;

/** Pure geometry and numerical tests. No player or device required. */
public final class CoverRhythmTest {
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    public static void main(String[] args){
        check(CoverRhythm.LAYERS==8,"original player trace count");
        float[] levels=new float[SpectrumBands.COUNT];
        CoverRhythm wave=new CoverRhythm();
        wave.prepare(levels,5000);
        for(int i=0;i<=CoverRhythm.STEPS;i++)check(wave.offset(1,i)==0,"silent waveform");
        levels[0]=1;
        check(CoverRhythm.barHeight(levels,1)>CoverRhythm.barHeight(levels,0),"bass right");
        wave.prepare(levels,5000);
        float first=wave.offset(0,18);
        wave.prepare(levels,5800);
        check(Math.abs(wave.offset(0,18)-first)>.01f,"wave motion");
        Arrays.fill(levels,1f);
        for(int i=0;i<CoverRhythm.BARS_COUNT;i++){
            float u=(float)i/(CoverRhythm.BARS_COUNT-1);
            check(CoverRhythm.barHeight(levels,u)+2<CoverRhythm.HEIGHT/2,"bar cap bounds");
        }
        for(int t=0;t<20;t++){
            wave.prepare(levels,t*381L);
            for(int layer=0;layer<CoverRhythm.LAYERS;layer++){
                check(wave.offset(layer,0)==0&&wave.offset(layer,CoverRhythm.STEPS)==0,"fixed endpoints");
                for(int i=0;i<=CoverRhythm.STEPS;i++){
                    check(Math.abs(wave.offset(layer,i))+1.1f<CoverRhythm.HEIGHT/2,"wave bounds");
                }
            }
        }
    }
}
