package io.github.ybshayu.ns.data;

import android.content.Context;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import io.github.ybshayu.ns.recv.ANaviReceiver;

/** Application-scoped sources. Only the active screen receives coalesced updates. */
public final class DataHub implements VehicleAdapter.Listener {
    private static DataHub sInstance;

    private final Context ctx;
    private final Handler main = new Handler(Looper.getMainLooper());

    // ---------------------------------------------------------------- data

    /** 60073 traffic light. status: 1 red / 4 green / -1 invalid. */
    public static final class TrafficLight {
        public int status = -99;
        public int redLeft, greenLast, dir, waitRound;
        public long updatedMs;
        // Time of the last clear signal or segment change.
        public long clearedAt;
    }

    /** v3.3.3: 13011 TMC segment - traffic conditions on the route ahead. */
    public static final class TmcSeg {
        public int number;
        public int distance;
        public int percent;
        public int status;
    }

    public static final class Tmc {
        public boolean enabled;
        public int finishDis = -1, residualDis = -1, totalDis = -1;
        public TmcSeg[] segs = new TmcSeg[0];
        public long updatedMs;
    }

    /** 10001 navigation guide (also delivered while cruising). */
    public static final class Guide {
        public String curRoad = "";
        public String nextRoad = "";
        public String nextNextRoad = "";
        public int icon = -1, newIcon = -1, nextNextIcon = -1;
        public int segRemainDis = -1, segRemainTime = -1;
        public int routeRemainDis = -1, routeRemainTime = -1;
        public int limitedSpeed, cameraDist = -1, cameraType = -1, cameraSpeed = -1;
        public int curSpeed = -1;
        public int direction = -1;      // CAR_DIRECTION (heading, for turn debugging)
        /* ---- v1.9.11: 接入 10001 的额外字段（原来没接的三个）---- */
        public int routeAllDis = -1, routeAllTime = -1;  // ROUTE_ALL_DIS/TIME 全程里程·时间
        public int roundaboutNum = 0;                    // ROUNG_ABOUT_NUM 环岛第几个出口（1~10）
        public long updatedMs;
        public boolean fresh() {
            return SystemClock.elapsedRealtime() - updatedMs < 30000;
        }
        // ---- v2.6.0: cruise-mode extras (60021 + 10019, real-car verified) ----
        public String cruiseRoad = "";  // 60021 curRoadName; cruises only
        public long cruiseRoadAt;
        public int amapState = -1;      // 10019 EXTRA_STATE: 40 cruising / 15 navigating
        public long amapStateAt;
    }

    /** 13012 lane row. trafficLaneType: -1 invalid / 0 straight / rest TBD on car. */
    public static final class Lane {
        public int number, type = -1;
        public int backIcon = -1;   // drive_way_lane_Back_icon (real turn icon, v2.4.0)
        public boolean advised;
        public long updatedMs;
    }

    /** Shared by Poweramp and the head unit. Timestamps are elapsed milliseconds. */
    public static final class Music {
        public String title = "", artist = "", album = "";
        public android.graphics.Bitmap artwork;
        public long durationMs;
        public boolean playing;
        public long trackStartMs;   // for progress estimation
        public long playedMs;       // accumulated while playing
        public volatile int trackRevision;
        final TrackProgress progress = new TrackProgress();

        void beginTrack(long now, long stamp) {
            progress.changed(now, stamp, playing);
            playedMs = durationMs = 0;
            trackStartMs = now;
            trackRevision++;
        }

        public boolean hasData(){return title!=null&&!title.isEmpty();}
        public long progressMs() {
            if(durationMs<=0)return 0;
            long elapsed=playing?Math.max(0L,SystemClock.elapsedRealtime()-trackStartMs):0L;
            return Math.min(durationMs,Math.max(0L,playedMs+elapsed));
        }
        public int progressSec(){return (int)(progressMs()/1000L);}
    }

    public static final class Weather {
        public String city = "";
        public String text = "";          // 晴 / 多云 / 阴 / 小雨…
        public int code = -1;             // WMO weather code
        public int temp = Integer.MIN_VALUE;
        public int tempMax = Integer.MIN_VALUE, tempMin = Integer.MIN_VALUE;
        public String windDir = "", windPower = "";
        public final String[] forecasts = {"", "", ""}, conditions = {"", "", ""};
        public String reportTime = "";    // 接口给的数据时间
        public long updatedMs;            // 本地取到的时刻（开机计时）
        public long fetchedAtMs;          // 本地取到的时刻（墙钟，跨重启判过期）
        public boolean online, networkKnown;
        public boolean loading;
        public String failMsg = "";

        /** 有可显示的天气内容。 */
        public boolean ok() {
            return text != null && text.length() > 0 && temp != Integer.MIN_VALUE;
        }
        public long ageMs() {
            if (!ok()) return Long.MAX_VALUE;
            long now=System.currentTimeMillis();
            if(now<1600000000000L){
                long age=SystemClock.elapsedRealtime()-updatedMs;
                return updatedMs>0&&age>=0?age:Long.MAX_VALUE;
            }
            return fetchedAtMs>0&&now>=fetchedAtMs?now-fetchedAtMs:Long.MAX_VALUE;
        }

        public boolean usable(){return ageMs()<WeatherProvider.STALE_MS;}

        public String ageLabel(){
            long age=ageMs();
            return age>=3*3600000L&&age<WeatherProvider.STALE_MS ? age/3600000L+" 小时前":"";
        }

        public void clear() {
            city = "";
            text = "";
            code = -1;
            temp = Integer.MIN_VALUE;
            tempMax = Integer.MIN_VALUE;
            tempMin = Integer.MIN_VALUE;
            windDir = "";
            windPower = "";
            for (int i=0;i<3;i++) { forecasts[i]=""; conditions[i]=""; }
            reportTime = "";
            updatedMs = 0;
            fetchedAtMs = 0;
        }
    }

    public static final class Conn {
        public volatile boolean wifi, bluetooth, phoneConnected;
    }

    public final TrafficLight tl = new TrafficLight();
    public final Tmc tmc = new Tmc();
    public final Guide guide = new Guide();
    public volatile Lane[] lanes = new Lane[0];

    /** Local navigation position only. The weather client never receives these coordinates. */
    public static final class CarPos {
        public double lat = Double.NaN, lon = Double.NaN;
        public long updatedMs;
        public boolean valid() {
            return updatedMs > 0 && !Double.isNaN(lat) && !Double.isNaN(lon)
                    && (lat != 0 || lon != 0);
        }
    }
    public final CarPos carPos = new CarPos();
    private final Music idle = new Music();
    private Music vehicleTrack;
    private int lastMusicSource=-1;
    private VendorAudio audio;
    private VehicleAdapter adapter;
    private VehicleAdapter.State vehicle;
    private String outside="";
    private final RkSignals.Presses presses=new RkSignals.Presses();
    private final BrakeSignal brake=new BrakeSignal();
    private String lastKey="";
    private long lastKeyAt;
    private CarListener carListener;
    public interface CarListener { void onCarAvailabilityChanged(); }
    public void observeCar(CarListener l){
        carListener=l;
        if(l!=null&&adapter!=null)adapter.refresh();
    }
    public void unobserveCar(CarListener l){if(carListener==l)carListener=null;}
    private RkSignals car(){return vehicle==null?null:vehicle.rk;}
    public boolean carBusy(){return car()!=null&&car().busy();}
    public String outsideTemperature(){return outside;}
    public boolean carBluetooth(){
        return car()!=null&&car().bt>=0?car().bt==2:conn.bluetooth||conn.phoneConnected;
    }
    public String bluetoothStatus(){
        RkSignals r=car();
        if(r==null||r.bt<0)return "打开原车蓝牙";
        return r.call?"通话中":r.streaming?"播放中":r.bt==2?"已连接":r.bt==1?"未连接":"未开启";
    }
    public String carSource(){return car()==null?"未连接":car().sourceLabel();}
    public boolean localSource(){return car()!=null&&car().source==RkSignals.LOCAL;}
    public boolean useLocalSource(){
        if(adapter==null||car()==null||!car().allowSourceChange())return false;
        if(!localSource())adapter.localSource();
        return true;
    }
    public String powerStatus(){
        RkSignals r=car();
        if(r==null)return "—";
        return "ACC "+switchName(r.acc)+"   电源 "+switchName(r.power);
    }
    private static String switchName(int state){return state==1?"开":state==0?"关":"—";}
    public String steeringStatus(){return car()==null?"—":car().steeringLabel();}
    public String soundStatus(){
        RkSignals r=car();
        if(r==null)return "—";
        return (r.mute==1?"已静音":r.volume<0?"—":r.volume+" / 40")+(r.gpsSound==1?" · 导航播报":"");
    }
    public String brakeStatus(){return brake.status();}
    public int brakeLevel(){return brake.level();}
    public int brakeMode(){return brake.mode();}
    public void setBrakeMode(int pressedValue){
        brake.configure(pressedValue);
        musicPrefs.edit().putInt("rk.brake.pressed",brake.mode()).apply();
        notifyCar();
    }
    public boolean carTrack(){return now==vehicleTrack&&vehicleTrack!=null;}
    public boolean radioSelected(){return carTrack()&&car()!=null&&car().source==RkSignals.RADIO;}
    public String activeCarPackage(){return carTrack()&&audio!=null?audio.packageName():"";}
    public boolean wheelEnabled(){return musicPrefs.getBoolean("rk.wheel",true);}
    public void setWheelEnabled(boolean on){musicPrefs.edit().putBoolean("rk.wheel",on).apply();}
    public String wheelStatus(){
        if(!wheelEnabled())return "已关闭";
        if(!lastKey.isEmpty()&&SystemClock.elapsedRealtime()-lastKeyAt<8000)return lastKey;
        if(car()==null)return "等待原车服务";
        if(!localSource())return "请切到本机音源";
        if(!car().allowKeys())return "原车优先";
        return powerampSelected()?"等待按键":"等待 Poweramp";
    }
    @Override public void onOutdoorTemperature(String value){
        if(!started||outside.equals(value))return;
        outside=value;notifyCar();
    }
    @Override public void onVehicleKey(int key){handleMediaKey(key);}
    public boolean androidMediaKey(int code){
        return handleMediaKey(RkSignals.androidKey(code));
    }
    private boolean handleMediaKey(int key){
        if(key==0||car()==null||!car().allowKeys()||!updates.active()||!wheelEnabled()
                ||!powerampSelected()||!poweramp.available())return false;
        long time=SystemClock.elapsedRealtime();
        if(!presses.take(key,time))return true;
        lastKey=key==RkSignals.NEXT?"下一首":key==RkSignals.PREV?"上一首":"播放 / 暂停";
        lastKeyAt=time;
        if(key==RkSignals.NEXT)musicNext(false);
        else if(key==RkSignals.PREV)musicPrev(false);
        else musicPlayPause(false);
        return true;
    }
    public Music now=idle;
    public final SpeedTrend motion = new SpeedTrend();
    private final GpsSpeed gps=new GpsSpeed(this);
    public boolean locationActive(){
        long now=SystemClock.elapsedRealtime();
        return gps.fixed(now)||(carPos.valid()&&now-carPos.updatedMs<10000L);
    }
    public final Conn conn = new Conn();
    public final Weather weather = new Weather();

    private final UiUpdates updates = new UiUpdates(new UiUpdates.Queue() {
        public void schedule(Runnable r, int delay) { main.postDelayed(r, delay); }
        public void cancel(Runnable r) { main.removeCallbacks(r); }
    });

    private ANaviReceiver naviReceiver;
    private ConnectivityProvider connectivity;
    private WeatherProvider weatherProvider;
    private final Prefs prefs;
    private boolean started;

    private final PowerampClient poweramp;
    private final android.content.SharedPreferences musicPrefs;
    private String lastPlayer;
    private void rememberPlayer(Music active){
        String source=active==poweramp.slot?MusicTarget.POWERAMP:
                active==vehicleTrack&&audio!=null?audio.packageName():"";
        String next=MusicTarget.remember(lastPlayer,source,active.playing,active.hasData()?active.playedMs:0);
        if(!lastPlayer.equals(next)){
            lastPlayer=next;
            musicPrefs.edit().putString(MusicTarget.LAST,next).apply();
        }
    }
    public boolean powerampSelected(){return now==poweramp.slot;}
    public String powerampStatus(){
        return poweramp.reception()+(powerampSelected()?" · 已显示":carTrack()?" · 显示原车":"");
    }
    public PlaybackModes playbackModes(){
        return powerampSelected()&&poweramp.modes.known()?poweramp.modes:null;
    }
    public boolean cyclePlaybackMode(boolean shuffle){
        return !carBusy()&&powerampSelected()&&poweramp.cycleMode(shuffle);
    }
    private void chooseMusic(){
        Music other=vehicleTrack==null?idle:vehicleTrack;
        int source=car()==null?-1:car().source;
        boolean local=RkSignals.preferPoweramp(poweramp.available(),poweramp.slot.playing,
                other.hasData(),other.playing,powerampSelected()&&lastMusicSource==source);
        lastMusicSource=source;
        now=local?poweramp.slot:other;
        rememberPlayer(now);
    }

    private DataHub(Context c) {
        ctx = c.getApplicationContext();
        musicPrefs=ctx.getSharedPreferences("cockpit",Context.MODE_PRIVATE);
        brake.configure(musicPrefs.getInt("rk.brake.pressed",-1));
        lastPlayer=musicPrefs.getString(MusicTarget.LAST,"");
        poweramp=new PowerampClient(ctx,this);
        prefs = new Prefs(ctx);
    }

    public static synchronized DataHub get(Context c) {
        if (sInstance == null) sInstance = new DataHub(c);
        return sInstance;
    }

    public void start() {
        if(started)return;
        started=true;
        poweramp.start();
        naviReceiver=new ANaviReceiver(this);
        try {ctx.registerReceiver(naviReceiver,new IntentFilter(ANaviReceiver.ACTION));}
        catch(RuntimeException unavailable){naviReceiver=null;}
        connectivity=new ConnectivityProvider(ctx,this);
        connectivity.start();
        weatherProvider=new WeatherProvider(ctx,this,main);
        weatherProvider.start();
        adapter=VehicleAdapter.create();
        if(adapter!=null)adapter.start(ctx,this);
    }

    public void stop(){
        if(!started)return;
        started=false;
        if(adapter!=null)adapter.stop();
        adapter=null;outside="";carListener=null;
        onVehicleState(null);
        gps.stop();
        poweramp.stop();
        now=idle;
        if(naviReceiver!=null)try{ctx.unregisterReceiver(naviReceiver);}
        catch(IllegalArgumentException ignored){}
        naviReceiver=null;
        connectivity.stop();
        weatherProvider.stop();
        main.removeCallbacks(keyTypeDump);
        keyTypeCounts.clear();
    }

    public boolean vehicleConnected(){return vehicle!=null;}
    public int fuelPercent(){return vehicle==null?-1:vehicle.fuelPercent;}
    public long totalMileage(){return vehicle==null?-1:vehicle.totalMileage;}
    public int lights(){return vehicle==null?-1:vehicle.lights;}

    @Override public void onVehicleState(VehicleAdapter.State state){
        if(state!=null&&(!started||adapter==null))return;
        boolean busy=carBusy();
        vehicle=state;
        RkSignals signals=car();
        brake.observe(signals==null||signals.asleep()?-1:signals.brake);
        if(state==null){
            motion.disconnected();
            onVehicleAudio(null,null);
        }
        if(busy!=carBusy()&&carListener!=null)carListener.onCarAvailabilityChanged();
        notifyCar();notifyConn();
    }
    @Override public void onVehicleSpeed(float kmh,long when){
        long now=SystemClock.elapsedRealtime();
        if(vehicleConnected()&&when<=now&&now-when<=SpeedTrend.TIMEOUT
                &&motion.sample(SpeedTrend.VEHICLE,kmh,when))notifyCar();
    }
    @Override public void onVehicleAudio(VendorAudio control,Music track){
        if(track!=null&&!vehicleConnected())return;
        audio=track==null?null:control;
        vehicleTrack=track;
        notifyMusic();
    }

    // No periodic task when navigation logging is disabled or there is no traffic.
    private final java.util.TreeMap<Integer,Integer> keyTypeCounts=new java.util.TreeMap<Integer,Integer>();
    private final Runnable keyTypeDump=new Runnable(){
        public void run(){
            if(fl().isLogEnabled())fl().log("ANAVI","60s KEY_TYPE "+keyTypeCounts);
            keyTypeCounts.clear();
        }
    };
    public void countKeyType(int keyType){
        if(!fl().isLogEnabled())return;
        if(keyTypeCounts.isEmpty())main.postDelayed(keyTypeDump,60000);
        Integer n=keyTypeCounts.get(keyType);
        if(n!=null||keyTypeCounts.size()<64)keyTypeCounts.put(keyType,n==null?1:n+1);
    }
    public boolean navigationDiagnostics() {
        return fl().isLogEnabled() || "io.github.ybshayu.ns.trafficpreview".equals(ctx.getPackageName());
    }

    public boolean canSeek(){
        return !carBusy()&&now.durationMs>0 && (powerampSelected()||audio!=null&&audio.canSeek());
    }
    public void seekTo(long posMs){
        if(!canSeek())return;
        long position=Math.max(0,Math.min(now.durationMs,posMs));
        if(powerampSelected())poweramp.command(PowerampClient.SEEK,position);
        else audio.command(VendorAudio.Action.SEEK,position);
    }
    public void musicPrev(boolean fallback){command(PowerampClient.PREVIOUS,VendorAudio.Action.PREVIOUS,fallback);}
    public void musicNext(boolean fallback){command(PowerampClient.NEXT,VendorAudio.Action.NEXT,fallback);}
    public void musicPlayPause(boolean fallback){
        if(radioSelected())return;
        if(now.playing)command(PowerampClient.PAUSE,VendorAudio.Action.PAUSE,fallback);
        else command(PowerampClient.PLAY,VendorAudio.Action.PLAY,fallback);
    }
    private void command(int local,VendorAudio.Action nativeAction,boolean fallback){
        if(carBusy())return;
        if(powerampSelected())poweramp.command(local,0);
        else if(audio!=null)audio.command(nativeAction,0);
        // Only a touch on an empty card whose shortcut resolves to installed Poweramp.
        // Without a reported state let Poweramp decide play vs pause. Never auto-retry.
        else if(now==idle&&fallback){
            if(!poweramp.command(local==PowerampClient.PLAY?PowerampClient.TOGGLE:local,0))
                android.widget.Toast.makeText(ctx,"暂时无法控制 Poweramp",android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    // Reuse the foreground UI tick. Poweramp rate-limits liveness checks itself.
    public void checkPlayer(){
        long now=SystemClock.elapsedRealtime();
        if(powerampSelected())poweramp.checkProcess(now);
        poweramp.tick(now);
    }

    public void resumeUi(UiUpdates.Listener listener){
        if(!updates.active())poweramp.resumeUi();
        updates.attach(listener);
        gps.start(ctx);
        connectivity.refresh();
        weatherProvider.setActive(true);
        chooseMusic();
        poweramp.refreshModes();
    }
    public void pauseUi(UiUpdates.Listener listener){
        updates.detach(listener);
        if(!updates.active()){
            poweramp.pauseUi();
            gps.stop();
            weatherProvider.setActive(false);
        }
    }

    void notifyNav() { updates.changed(UiUpdates.ROAD); }
    void notifyMusic() { chooseMusic(); updates.changed(UiUpdates.MUSIC); }
    void notifyCar() { updates.changed(UiUpdates.ROAD); }
    public void notifyConn() { updates.changed(UiUpdates.STATUS); }
    public void notifyWeatherPublic() { updates.changed(UiUpdates.WEATHER); }

    // ---------------------------------------------------------------- writers (called by receivers/providers)

    // v2.5.0: commit immediately (low latency), but swallow a flip-back to the
    // previous state within 1.2 s - those are the Amap glitch frames that made
    // the banner blink green->red->red on approach.
    private int tlPrevStatus = -99;
    private long tlChangedAt;

    public void updateTrafficLight(int status, int redLeft, int greenLast, int dir, int waitRound) {
        boolean changed;
        synchronized (tl) {
            long now = SystemClock.elapsedRealtime();
            // v3.4.2 real-car logs (log-20260916): status=-1 frames are the
            // explicit "light over" signal (they arrive right before the next
            // light or right after a green ends). The old v3.3.3 keep-alive
            // swallowed them, leaving a dead lamp counting down for up to 20 s.
            // v3.4.3: no more redLeft>100 frame dropping - real 100~200 s red
            // lights exist. Whether a far light should show is decided by the
            // guide distance in HomeActivity.updateTrafficLamp instead.
            if (status < 0) status = -99;
            changed = status != tl.status;
            if (changed) {
                if (status == tlPrevStatus && tlPrevStatus != -99 && tl.status != -99
                        && now - tlChangedAt < 1200) {
                    // v2.5.0 glitch flip-back: only the status was noise, so
                    // keep the settled state - but v3.3.3 still applies the
                    // countdown from this frame instead of dropping it whole
                    changed = false;
                    status = tl.status;
                } else {
                    tlPrevStatus = tl.status;
                    tl.status = status;
                    tlChangedAt = now;
                    // v3.5.7: stamp the "light over" moment for the UI cooldown
                    if (status == -99) tl.clearedAt = now;
                }
            }
            tl.redLeft = redLeft;
            tl.greenLast = greenLast;
            tl.dir = dir;
            tl.waitRound = waitRound;
            tl.updatedMs = now;
            if (changed) {
                fl().log("TL", "灯态变化 status=" + tl.status
                        + (tl.status == 1 ? "(红)" : tl.status == 4 ? "(绿)" : "(无)")
                        + " red=" + redLeft + " greenLast=" + greenLast
                        + " dir=" + dir + " waitRound=" + waitRound);
                fullTlAt = now;
            } else if (due(fullTlAt, 1000)) {
                fullTlAt = now;
                // v3.5.4: the heartbeat line now carries waitRound too - the
                // status-flip line always had it, the per-second one did not,
                // which made round-change logs patchy.
                fl().log("TL", "灯态 status=" + tl.status
                        + (tl.status == 1 ? "(红)" : tl.status == 4 ? "(绿)" : "(无)")
                        + " red=" + redLeft + " greenLast=" + greenLast
                        + " dir=" + dir + " waitRound=" + waitRound);
            }
        }
        /* v1.9.29：只有灯态真正变化才通知；倒计时由 1 秒 tick 刷新可见页。 */
        if (changed) notifyNav();
    }

    /** Force-clear the traffic light (called when the guide road changes). */
    public void clearTrafficLight() {
        synchronized (tl) {
            tl.status = -99;
            tl.redLeft = 0;
            tl.greenLast = 0;
            tl.dir = 0;
            tl.updatedMs = 0;
            tl.clearedAt = SystemClock.elapsedRealtime();
            tlPrevStatus = -99;
        }
    }

    // ---- v3.3.3: 13011 TMC (route-ahead traffic) --------------------------

    private int lastTmcHash = Integer.MIN_VALUE;
    private long lastTmcLogAt;

    /**
     * v3.3.3: traffic segments ahead. Previously this key type was not handled
     * at all, even though it arrives 25~60 times a minute while navigating.
     * Logged on change plus a 60 s heartbeat, so a real-car run shows whether
     * the field names parsed.
     */
    public void updateTmc(boolean enabled, int finishDis, int residualDis,
                          int totalDis, TmcSeg[] segs) {
        boolean changed, log;
        StringBuilder sb = new StringBuilder();
        /* v2.1.0：只保留“剩余路段”。13011 的段里包含已经走过的部分（实车
         * 17:24 第一段 s10 9840m/73%，其实已走过），原样画出来路况条会变成
         * 73% 灰 + 27% 绿。这里按 totalDis - residualDis 把已走过部分裁掉，
         * 再按剩余距离重算百分比。 */
        TmcSeg[] remain = trimTmc(segs, totalDis, residualDis);
        synchronized (tmc) {
            tmc.enabled = enabled;
            tmc.finishDis = finishDis;
            tmc.residualDis = residualDis;
            tmc.totalDis = totalDis;
            tmc.segs = remain == null ? new TmcSeg[0] : remain;
            tmc.updatedMs = SystemClock.elapsedRealtime();
            int h = enabled ? 1 : 0;
            for (TmcSeg s : tmc.segs) {
                h = h * 31 + s.status * 7 + s.distance + s.number + s.percent * 13;
            }
            changed = h != lastTmcHash;
            log = changed || tmc.updatedMs - lastTmcLogAt > 60000;
            if (log) {
                lastTmcHash = h;
                lastTmcLogAt = tmc.updatedMs;
                for (TmcSeg s : tmc.segs) {
                    sb.append("[#").append(s.number).append(' ')
                            .append(s.distance).append("m ")
                            .append(s.percent).append("% s").append(s.status).append(']');
                }
            }
        }
        if (log) {
            fl().log("TMC", "路况 enabled=" + enabled + " 剩余=" + residualDis
                    + "m 总=" + totalDis + "m 段=" + tmc.segs.length
                    + " " + sb);
        }
        /* v1.9.29：路况没变化就不触发 UI 刷新（导航中 13011 ~48 条/分钟）。 */
        if (changed) notifyNav();
    }

    /**
     * 把 13011 的整段路况裁成“从当前位置到终点”的剩余段。
     *
     * <p>实车（2026-10-20 17:24:28）：
     * {@code 剩余=3699m 总=13550m [#1 9840m 73% s10][#2 3677m 27% s1][#3 22m 0% s0]}。
     * 第一段 s10 是已经走过的 9840m；原样画出来就是 73% 灰。裁掉后只剩
     * 3677m 绿 + 22m 灰，百分比按 3699m 重算。
     */
    private static TmcSeg[] trimTmc(TmcSeg[] segs, int totalDis, int residualDis) {
        if (segs == null || segs.length == 0) return segs;
        if (totalDis <= 0 || residualDis < 0 || residualDis >= totalDis) return segs;
        int passed = totalDis - residualDis;
        java.util.ArrayList<TmcSeg> out = new java.util.ArrayList<TmcSeg>();
        int cumulative = 0;
        for (TmcSeg s : segs) {
            int d = Math.max(0, s.distance);
            int start = cumulative;
            int end = cumulative + d;
            cumulative = end;
            if (end <= passed) continue;           // 整段都走过了
            int kept = end - Math.max(start, passed);
            if (kept <= 0) continue;
            TmcSeg copy = new TmcSeg();
            copy.number = s.number;
            copy.status = s.status;
            copy.distance = kept;
            copy.percent = Math.max(1, Math.round(kept * 100f / residualDis));
            out.add(copy);
        }
        if (out.isEmpty()) return new TmcSeg[0];
        int sum = 0;
        for (TmcSeg s : out) sum += s.percent;
        if (sum > 0 && sum != 100) {
            TmcSeg last = out.get(out.size() - 1);
            last.percent = Math.max(1, last.percent + (100 - sum));
        }
        return out.toArray(new TmcSeg[0]);
    }

    public void updateGuide(String curRoad, String nextRoad, String nextNextRoad,
                            int icon, int newIcon, int nextNextIcon,
                            int segDis, int segTime, int routeDis, int routeTime,
                            int limited, int camDist, int camType, int camSpeed,
                            int curSpeed, int direction,
                            int routeAllDis, int routeAllTime, int roundaboutNum) {
        boolean roadChanged = false;
        int prevSeg = -1;
        synchronized (guide) {
            boolean iconChanged = icon != guide.icon || !n(nextRoad).equals(guide.nextRoad);
            roadChanged = curRoad != null && curRoad.length() > 0
                    && !n(curRoad).equals(guide.curRoad) && guide.curRoad.length() > 0;
            /* v1.9.29：必须在赋值前取旧值，否则下面的“距离跳增”判据永远不成立。 */
            prevSeg = guide.segRemainDis;
            guide.curRoad = n(curRoad);
            guide.nextRoad = n(nextRoad);
            guide.nextNextRoad = n(nextNextRoad);
            guide.icon = icon;
            guide.newIcon = newIcon;
            guide.nextNextIcon = nextNextIcon;
            guide.segRemainDis = segDis;
            guide.segRemainTime = segTime;
            guide.routeRemainDis = routeDis;
            guide.routeRemainTime = routeTime;
            guide.limitedSpeed = limited;
            guide.cameraDist = camDist;
            guide.cameraType = camType;
            guide.cameraSpeed = camSpeed;
            guide.curSpeed = curSpeed;
            motion.sample(SpeedTrend.GUIDE, curSpeed, SystemClock.elapsedRealtime());
            guide.direction = direction;
            guide.routeAllDis = routeAllDis;
            guide.routeAllTime = routeAllTime;
            guide.roundaboutNum = roundaboutNum;
            guide.updatedMs = SystemClock.elapsedRealtime();
            boolean full = due(fullGuideAt, 1000);
            if (full) fullGuideAt = SystemClock.elapsedRealtime();
            if ((iconChanged || full) && fl().isLogEnabled()) {
                fl().log("NAV", "引导" + (full ? "" : "变化") + " ICON=" + icon
                        + " NEW_ICON=" + newIcon + " 当前=" + n(curRoad)
                        + " 下一=" + n(nextRoad) + " 下下=" + n(nextNextRoad)
                        + " 距离=" + segDis + "m 时长=" + segTime + "s"
                        + " 剩余=" + routeDis + "m 限速=" + limited
                        + " 车速=" + curSpeed + " 航向=" + direction
                        + " 电子眼=" + camDist + "/" + camType
                        + " 全程=" + routeAllDis + "/" + routeAllTime
                        + " 环岛出口=" + roundaboutNum);
            }
        }
        // passing into a new road invalidates the old intersection's light
        if (roadChanged) {
            clearTrafficLight();
            fl().log("NAV", "进入新路段 " + n(curRoad) + " → 清除上一路口红绿灯");
        }
        // v3.4.2: crossing straight through lights on the SAME road never
        // changes the road name, so the old light used to linger. When the
        // segment distance jumps up sharply (Amap resets it at the crossing)
        // the previous light is behind us - clear it. Clearing on a false
        // positive is harmless: the next valid frame lights it up again.
        if (segDis > prevSeg + 50 && prevSeg >= 0) {
            clearTrafficLight();
            fl().log("NAV", "引导距离跳增 " + prevSeg + "m → " + segDis
                    + "m（已过路口）→ 清除红绿灯");
        }
        notifyNav();
    }

    // v2.6.0: cruise road name (60021) - Amap pushes it while cruising only;
    // 10001 CUR_ROAD_NAME also carries it but only as a secondary source here.
    /** v1.9.30：高德 10001 车辆位置（GCJ-02，和 regeo 同一坐标系）。 */
    public void updateCarPosition(double lat, double lon) {
        if (Double.isNaN(lat) || Double.isNaN(lon)) return;
        if (lat == 0 && lon == 0) return;
        if (lat < -90 || lat > 90 || lon < -180 || lon > 180) return;
        synchronized (carPos) {
            carPos.lat = lat;
            carPos.lon = lon;
            carPos.updatedMs = SystemClock.elapsedRealtime();
        }
    }

    public void updateCruiseRoad(String name) {
        boolean changed;
        synchronized (guide) {
            String n = n(name);
            changed = !n.equals(guide.cruiseRoad);
            guide.cruiseRoad = n;
            guide.cruiseRoadAt = SystemClock.elapsedRealtime();
            if (changed) fl().log("NAV", "巡航路名 → " + n);
        }
        /* v1.9.29：路名没变就不触发 UI 刷新（60021 巡航时 ~47 条/分钟）。 */
        if (changed) notifyNav();
    }

    // v2.6.0: Amap state machine (10019 EXTRA_STATE, 40 = cruising / 15 = navigating).
    // Transient codes (13/14 TTS etc.) are stored as-is; UI only keys on 40.
    public void updateAmapState(int state) {
        synchronized (guide) {
            if (state == guide.amapState
                    && SystemClock.elapsedRealtime() - guide.amapStateAt < 1000) {
                return;
            }
            guide.amapState = state;
            guide.amapStateAt = SystemClock.elapsedRealtime();
            fl().log("NAV", "高德状态 EXTRA_STATE=" + state
                    + (state == 40 ? "(巡航)" : state == 15 ? "(导航中)" : ""));
        }
        /* v1.9.29：10019 的 amapState 目前没有任何 UI 使用，原来每条都 notifyNav
         * （导航中 10019 ~100 条/分钟），是纯浪费。只存状态，不触发刷新。 */
    }

    /**
     * 用户主动结束导航（极简卡右侧 X）。
     *
     * <p>高德收到 10010 后不一定补发 10019 退出帧（模拟导航实测没有），
     * 而 10001 的最后一条帧还能"新鲜"30 秒——不清的话，X 按下去画面要愣半分钟。
     * 这里立刻把引导字段清空；如果高德其实没退成功，它每秒都在推 10001，
     * 下一帧会自动把状态恢复（误清无害）。
     */
    public void clearNavigation() {
        synchronized (guide) {
            guide.icon = -1;
            guide.newIcon = -1;
            guide.nextNextIcon = -1;
            guide.segRemainDis = -1;
            guide.segRemainTime = -1;
            guide.routeRemainDis = -1;
            guide.routeRemainTime = -1;
            guide.routeAllDis = -1;
            guide.routeAllTime = -1;
            guide.roundaboutNum = 0;
            guide.amapState = -1;
            guide.updatedMs = 0;      // fresh() 立即为假
        }
        clearTrafficLight();
        /* 退出导航时车道也一起清掉，避免把上一段路的车道带到巡航里。 */
        lanes = new Lane[0];
        notifyNav();
    }

    public void updateLanes(Lane[] newLanes) {
        int oldN = lanes != null ? lanes.length : 0;
        boolean changed = newLanes == null || lanes == null
                || newLanes.length != oldN || lanes.length == 0;
        if (!changed && newLanes.length > 0 && lanes.length > 0) {
            for (int i = 0; i < newLanes.length; i++) {
                if (newLanes[i].type != lanes[i].type
                        || newLanes[i].backIcon != lanes[i].backIcon
                        || newLanes[i].advised != lanes[i].advised) {
                    changed = true;
                    break;
                }
            }
        }
        lanes = newLanes;
        if (changed) {
            StringBuilder sb = new StringBuilder();
            if (newLanes != null) {
                for (int i = 0; i < newLanes.length; i++) {
                    if (i > 0) sb.append(',');
                    sb.append('#').append(newLanes[i].number)
                            .append(":t").append(newLanes[i].type)
                            .append(":b").append(newLanes[i].backIcon)
                            .append(newLanes[i].advised ? "*" : "");
                }
            }
            fl().log("LANE", "车道变化 [" + sb + "] (t=类型 b=背景图标 *=推荐)");
            notifyNav();
        }
    }

    /** The dashboard only needs active route guidance to apply navigation dimming. */
    public boolean navigating() {
        return guide.fresh() && (guide.icon > 0 || guide.routeRemainDis > 0);
    }

    public ConnectivityProvider connectivity() {
        return connectivity;
    }
    public WeatherProvider weather() {
        return weatherProvider;
    }

    public Prefs prefs() {
        return prefs;
    }

    io.github.ybshayu.ns.diag.FlightLog fl() {
        return io.github.ybshayu.ns.diag.FlightLog.get(ctx);
    }

    /** v3.2.1: public log access for pages (wallpaper picker etc.). */
    public void logPublic(String tag, String msg) {
        fl().log(tag, msg);
    }
    private long fullGuideAt, fullTlAt;

    private boolean due(long last, long minMs) {
        return SystemClock.elapsedRealtime() - last >= minMs;
    }

    private static String n(String s) {
        return s == null ? "" : s;
    }
}
