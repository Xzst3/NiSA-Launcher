package io.github.ybshayu.ns.data;

import android.content.Context;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.SystemClock;

/** Foreground-only GPS speed. Never forward coordinates to a network service. */
final class GpsSpeed implements LocationListener {
    private final DataHub hub;
    private LocationManager manager;
    private long lastFix=-1;

    GpsSpeed(DataHub hub){this.hub=hub;}

    void start(Context context){
        if(manager!=null)return;
        try{
            manager=(LocationManager)context.getSystemService(Context.LOCATION_SERVICE);
            if(manager!=null)manager.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000L,0f,this);
        }catch(RuntimeException unavailable){manager=null;}
    }
    void stop(){
        if(manager==null)return;
        try{manager.removeUpdates(this);}catch(RuntimeException ignored){}
        manager=null;
        lastFix=-1;
        hub.motion.disconnect(SpeedTrend.GPS);
    }
    boolean fixed(long now){return lastFix>=0&&now>=lastFix&&now-lastFix<10000;}
    public void onLocationChanged(Location location){
        if(manager==null||location==null)return;
        long now=SystemClock.elapsedRealtime();
        long elapsed=android.os.Build.VERSION.SDK_INT>=17?location.getElapsedRealtimeNanos():0L;
        long fix=SpeedTrend.gpsTime(now,elapsed,System.currentTimeMillis(),location.getTime());
        if(fix<0||fix<lastFix)return;
        lastFix=fix;
        if(location.hasSpeed()&&hub.motion.sample(SpeedTrend.GPS,location.getSpeed()*3.6f,fix))hub.notifyCar();
    }
    public void onProviderDisabled(String provider){
        if(manager==null)return;
        lastFix=-1;
        if(hub.motion.disconnect(SpeedTrend.GPS))hub.notifyCar();
        hub.notifyConn();
    }
    public void onProviderEnabled(String provider){}
    public void onStatusChanged(String provider,int status,Bundle extras){}
}
