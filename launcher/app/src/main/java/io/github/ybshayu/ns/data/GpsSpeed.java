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
    }
    boolean fixed(long now){return lastFix>=0&&now>=lastFix&&now-lastFix<10000;}
    public void onLocationChanged(Location location){
        if(manager==null||location==null)return;
        long now=SystemClock.elapsedRealtime();
        long fix=android.os.Build.VERSION.SDK_INT>=17?location.getElapsedRealtimeNanos()/1000000L:now;
        if(fix>now||fix<lastFix||now-fix>SpeedTrend.TIMEOUT)return;
        lastFix=fix;
        if(location.hasSpeed()&&hub.motion.sample(SpeedTrend.GPS,location.getSpeed()*3.6f,fix))hub.notifyCar();
    }
    public void onProviderDisabled(String provider){lastFix=-1;}
    public void onProviderEnabled(String provider){}
    public void onStatusChanged(String provider,int status,Bundle extras){}
}
