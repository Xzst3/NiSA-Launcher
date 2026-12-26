package io.github.ybshayu.ns.ui.home;

/** Fixed particle pool. Heights integrate the music, so a kick never teleports a star. */
final class StarField {
    static final int COUNT=68;
    final float[] x=new float[COUNT],y=new float[COUNT],brightness=new float[COUNT];
    private final float[] speed=new float[COUNT],lane=new float[COUNT];
    private float time;
    private long last=-1;
    StarField(){
        for(int i=0;i<COUNT;i++){
            lane[i]=(i*.618034f+.019f)%1;
            y[i]=(i*.414214f+.45f)%1;
            speed[i]=.024f+(i*.732051f%1)*.047f;
        }
    }
    void step(float[] levels,long now){
        if(last==now)return;
        float dt=last<0?0:Math.max(0,Math.min(120,now-last))*.001f;
        last=now;time+=dt;
        for(int i=0;i<COUNT;i++){
            int bin=(i*13)%levels.length;
            float power=levels[bin];
            brightness[i]+=(power-brightness[i])*(power>brightness[i]?.45f:.20f);
            y[i]-=dt*speed[i]*(1+1.7f*brightness[i]);
            if(y[i]<0)y[i]+=1;
            x[i]=lane[i]+.019f*(float)Math.sin(time*(.44f+speed[i]*5)+i*2.47f);
        }
    }
}
