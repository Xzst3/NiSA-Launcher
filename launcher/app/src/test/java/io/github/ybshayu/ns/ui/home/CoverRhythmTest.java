package io.github.ybshayu.ns.ui.home;

import java.util.Arrays;

/** Pure geometry and numerical tests. No player or device required. */
public final class CoverRhythmTest {
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    private static float range(CoverRhythm wave){
        float max=0;
        for(int layer=0;layer<CoverRhythm.LAYERS;layer++)
            for(int i=1;i<CoverRhythm.STEPS;i++)max=Math.max(max,Math.abs(wave.offset(layer,i)));
        return max;
    }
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
        levels[0]=.04f;
        for(int i=0;i<25;i++)wave.prepare(levels,5066+66*i);
        float quiet=range(wave);
        float first=wave.offset(0,18);
        wave.prepare(levels,6716);
        check(Math.abs(wave.offset(0,18)-first)<.001f,"steady audio should not drift");
        levels[0]=.95f;
        wave.prepare(levels,6782);
        float beat=range(wave);
        check(beat>quiet*3,"stronger bass must expand the wave on the first frame");
        wave.prepare(levels,6782);
        check(range(wave)==beat,"repeated draws do not advance a frame");
        levels[0]=.04f;
        for(int i=1;i<=5;i++)wave.prepare(levels,6782+i*66);
        float tail=range(wave);
        check(tail<beat*.35f,"release between beats");
        System.out.println("Wave peak in logical pixels: quiet="+quiet+" attack="+beat+" after 330 ms="+tail);
        Arrays.fill(levels,0);
        wave.prepare(levels,7178);
        check(range(wave)==0,"silence clears the previous frame");
        // Feed identical small beats into the drawing path, including the quieter frames in between.
        for(int group:new int[]{2,3,4,6,8}){
            wave.reset();
            int pulses=0,interval=2000/group;
            for(int n=0;n<group;n++){
                for(int ms=0;ms<interval;ms+=40){
                    levels[0]=ms==0?.83f:.04f;
                    wave.prepare(levels,n*interval+ms);
                    if(ms==0&&range(wave)>7)pulses++;
                }
            }
            check(pulses==(group%3==0?3:2),"visible peaks in a cycle of "+group+" were "+pulses);
        }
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
