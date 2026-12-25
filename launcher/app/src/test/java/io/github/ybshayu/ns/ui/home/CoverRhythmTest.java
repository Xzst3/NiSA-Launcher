package io.github.ybshayu.ns.ui.home;

import java.util.Arrays;

/** Pure geometry and numerical tests. No player or device required. */
public final class CoverRhythmTest {
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    public static void main(String[] args){
        for(int i=0;i<=2;i++)check(CoverRhythm.preference(i)==i,"valid preference");
        check(CoverRhythm.preference(-1)==CoverRhythm.WAVE&&CoverRhythm.preference(3)==CoverRhythm.WAVE,"fallback");
        CockpitLayout l=new CockpitLayout();
        CockpitLayout.Box b=new CockpitLayout.Box();
        for(int[] size:new int[][]{{1280,720},{1280,768},{1280,960},{1920,720},{2560,720}}){
            int w=size[0],h=size[1];
            l.fit(2,w,h);
            for(boolean right:new boolean[]{false,true}){
                CoverRhythm.place(b,w,h,right);
                check(b.x==CoverRhythm.clockX(w,right)+4&&b.x>=0&&b.right()<=w,"clock alignment");
                check(b.y>=CoverRhythm.clockY(h)+50&&b.bottom()<=CoverRhythm.clockY(h)+92,"clock/weather spacing");
                check(b.bottom()<l.dock.y,"cover dock");
            }
        }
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
