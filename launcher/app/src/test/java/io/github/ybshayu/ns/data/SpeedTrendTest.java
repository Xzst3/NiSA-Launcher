package io.github.ybshayu.ns.data;

/** Run with a host JDK, no Android runtime or vehicle needed. */
public final class SpeedTrendTest {
    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    public static void main(String[] args) {
        int[] jitter = {1,-1,0,0,1,0,-1,-1,1,0};
        for (int dt : new int[]{50,100,250,500,1000,2000}) {
            SpeedTrend m = new SpeedTrend();
            long t = 0;
            for (int i = 0; i < 160; i++, t+=dt) {
                m.sample(SpeedTrend.VEHICLE,48+jitter[i%10],t);
                check(m.intensity(t)==0,"jitter "+dt);
            }
            for (int i=0; i<4; i++,t+=dt) m.sample(SpeedTrend.VEHICLE,50+8*i,t);
            check(m.intensity(t)>0,"increasing "+dt);
            for (int i=0; i<5; i++,t+=dt) m.sample(SpeedTrend.VEHICLE,72-12*i,t);
            check(m.intensity(t)<0,"decreasing "+dt);
            m.sample(SpeedTrend.VEHICLE,0,t);
            check(m.intensity(t)==0 && m.speedKmh(t)==0,"parked");
        }
        SpeedTrend m = new SpeedTrend();
        check(m.speedKmh(0)==-1,"missing input");
        m.sample(SpeedTrend.GPS,2.5f,10);
        check(m.speedKmh(10)==0,"stationary GPS");
        m.sample(SpeedTrend.VEHICLE,50,100);
        m.sample(SpeedTrend.GPS,2,200);
        m.sample(SpeedTrend.POLL,0,300);
        m.sample(SpeedTrend.VEHICLE,Float.NaN,340);
        m.sample(SpeedTrend.VEHICLE,-1,400);
        m.sample(SpeedTrend.VEHICLE,21,50);
        check(m.speedKmh(500)==50 && m.intensity(500)==0,"priority, invalid and stale samples");
        m.sample(SpeedTrend.VEHICLE,61,700);
        check(m.intensity(700)>0,"moving");
        check(m.speedKmh(3400)==-1 && m.intensity(3400)==0,"timeout");
        m.sample(SpeedTrend.GUIDE,22,3600);
        check(m.speedKmh(3600)==22 && m.intensity(3600)==0,"reconnect");
        m.sample(SpeedTrend.GPS,52,4000);
        check(m.speedKmh(4000)==52 && m.intensity(4000)==0,"switched input");
        System.out.println("PASS speed trends, jitter (6 rates), standstill, priorities, invalid data, timeout, reconnect");
    }
}
