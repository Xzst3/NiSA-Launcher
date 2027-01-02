package io.github.ybshayu.ns.data;

/**
 * Motion cues for the launcher only. Negative intensity means falling speed,
 * not brake pedal activation or actual regeneration. All times are elapsed ms.
 */
public final class SpeedTrend {
    // The stock desktop receives GPS and Amap guidance only. Vehicle speed is reserved.
    public static final int VEHICLE=1, GPS=2, GUIDE=3;
    static final long TIMEOUT=2600L;
    private int source;
    private long last = -1;
    private double filtered, rate, low, high;
    private long creepSince=-1;
    private int creepSamples, pendingDigit=-1;
    private int trend;
    private float speed = -1f;

    synchronized void disconnected() { disconnect(VEHICLE); }

    synchronized boolean disconnect(int input) {
        if(source!=input)return false;
        source=0;last=-1;speed=-1;trend=0;rate=filtered=0;
        return true;
    }

    // Some 4.x GPS providers omit elapsedRealtimeNanos. Convert a *recent*
    // GPS wall timestamp to elapsed time rather than accepting a stale fix as new.
    static long gpsTime(long now,long elapsedNs,long wall,long gpsWall) {
        if(elapsedNs>0){
            long at=elapsedNs/1000000L;
            return at<=now && now-at<=TIMEOUT ? at : -1;
        }
        if(gpsWall<=0||wall<gpsWall)return -1;
        long age=wall-gpsWall;
        return age<=TIMEOUT && age<=now ? now-age : -1;
    }

    public synchronized boolean sample(int input, float kmh, long now) {
        if (input < VEHICLE || input > GUIDE || !(kmh >= 0 && kmh <= 350)
                || now < 0 || now < last) return false;
        boolean fresh = last >= 0 && now - last <= TIMEOUT;
        if(fresh&&(input>source||(input==source&&now==last)))return false;
        boolean continuous=fresh&&input==source;
        // A brief 0 -> 5 -> 4 -> 0 drift at a traffic light must not create two
        // pulses. Once moving, use a lower stop threshold to keep a slow crawl.
        if(!continuous){creepSince=-1;pendingDigit=-1;}
        if(input==GPS&&(!continuous||speed==0f)&&kmh>3f&&kmh<6f){
            if(creepSince<0){creepSince=now;creepSamples=0;}
            if(++creepSamples<3||now-creepSince<1400)kmh=0;
        }else{
            creepSince=-1;
            if(kmh<=(input==GPS?(continuous&&speed>0?2f:3f):1f))kmh=0;
        }
        if (!continuous || kmh == 0f) {
            filtered = low = high = speed = kmh;
            pendingDigit=-1;
            rate = 0;
            trend = 0;
        } else {
            double dt = (now - last) * .001;
            double alpha = 1 - Math.exp(-dt / .40);
            double change = (kmh - filtered) * alpha;
            filtered += change;
            rate += (change / dt - rate) * alpha; // km/h per second
            // Keep the number responsive. Confirm a one-digit wobble before
            // changing it. Derive motion from the continuous signal, never the digits.
            int next=Math.round(kmh);
            if(input==VEHICLE||speed==0||Math.abs(next-Math.round(speed))!=1||next==pendingDigit){
                speed=kmh;
                pendingDigit=-1;
            }else pendingDigit=next;
            low=Math.min(low,filtered);
            high=Math.max(high,filtered);
            if(rate>1.12&&(trend==1||filtered-low>2.05)){trend=1;low=high=filtered;}
            else if(rate< -1.12&&(trend==-1||high-filtered>2.05)){trend=-1;low=high=filtered;}
            else if(trend*rate<.42)trend=0;
        }
        source = input;
        last = now;
        return true;
    }

    /** Only a live source is reported in Settings. This does not probe the vehicle. */
    public synchronized int sourceAt(long now) {
        return speedKmh(now)<0 ? 0 : source;
    }

    /** -1 indicates no recent data. Never present a stale reading as measured zero. */
    public synchronized float speedKmh(long now) {
        return last >= 0 && now >= last && now - last <= TIMEOUT ? speed : -1f;
    }

    /** Signed target in [-1,1]. Ease the rendered trail towards this value. */
    public synchronized float intensity(long now) {
        if (speedKmh(now) <= 0 || trend == 0) return 0f;
        double x = Math.min(1, Math.abs(rate) / 7);
        return (float) (trend * (.48 + .52*x*x*(3-2*x)));
    }
}
