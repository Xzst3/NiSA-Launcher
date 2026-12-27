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
    private double filtered, rate;
    private int trend;
    private float speed = -1f;

    synchronized void disconnected() {
        if(source==VEHICLE){source=0;last=-1;speed=-1;trend=0;rate=filtered=0;}
    }

    public synchronized boolean sample(int input, float kmh, long now) {
        if (input < VEHICLE || input > GUIDE || !(kmh >= 0 && kmh <= 350)
                || now < 0 || now < last) return false;
        boolean fresh = last >= 0 && now - last <= TIMEOUT;
        if(fresh&&(input>source||(input==source&&now==last)))return false;
        // GPS drifts at rest. Never differentiate readings across sources or gaps.
        speed = kmh <= (input == GPS ? 3f : 1f) ? 0f : kmh;
        if (!fresh || input != source || speed == 0f) {
            filtered = speed;
            rate = 0;
            trend = 0;
        } else {
            double dt = (now - last) * .001;
            double alpha = 1 - Math.exp(-dt / .34);
            double change = (speed - filtered) * alpha;
            filtered += change;
            rate += (change / dt - rate) * alpha; // km/h per second
            if (rate > 2.95) trend = 1;
            else if (rate < -2.95) trend = -1;
            else if (trend * rate < 1.0) trend = 0;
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
        double x = Math.min(1, Math.abs(rate) / 9);
        return (float) (trend * x * x * (3 - 2 * x));
    }
}
