package io.github.ybshayu.ns.data;

import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.wifi.WifiManager;
import android.os.AsyncTask;

/** Read system state on startup, foreground entry and changes, without an always-on poll. */
public final class ConnectivityProvider extends BroadcastReceiver {
    private final Context context;
    private final DataHub hub;
    private WifiManager wifi;
    private BluetoothAdapter bt;
    private boolean started, reading, pending;

    ConnectivityProvider(Context context,DataHub hub){
        this.context=context;
        this.hub=hub;
    }
    void start(){
        started=true;
        try{wifi=(WifiManager)context.getSystemService(Context.WIFI_SERVICE);}
        catch(RuntimeException ignored){}
        try{bt=BluetoothAdapter.getDefaultAdapter();}
        catch(RuntimeException ignored){}
        IntentFilter f=new IntentFilter(WifiManager.WIFI_STATE_CHANGED_ACTION);
        f.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        f.addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED);
        f.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
        try{context.registerReceiver(this,f);}catch(RuntimeException ignored){}
        refresh();
    }
    @Override public void onReceive(Context c,Intent i){refresh();}
    void refresh(){
        if(!started)return;
        if(reading){pending=true;return;}
        reading=true;
        try{
            new AsyncTask<Void,Void,Void>(){
                boolean wireless,bluetooth,connected;
                protected Void doInBackground(Void... args){
                    try{wireless=wifi!=null&&wifi.isWifiEnabled();}catch(RuntimeException ignored){}
                    try{
                        bluetooth=bt!=null&&bt.isEnabled();
                        connected=bluetooth&&bt.getProfileConnectionState(BluetoothProfile.A2DP)
                                ==BluetoothProfile.STATE_CONNECTED;
                    }catch(RuntimeException ignored){}
                    return null;
                }
                protected void onPostExecute(Void ignored){
                    reading=false;
                    if(!started)return;
                    DataHub.Conn c=hub.conn;
                    if(wireless!=c.wifi||bluetooth!=c.bluetooth||connected!=c.phoneConnected){
                        c.wifi=wireless;c.bluetooth=bluetooth;c.phoneConnected=connected;
                        hub.notifyConn();
                    }
                    if(pending){pending=false;refresh();}
                }
            }.executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR);
        }catch(RuntimeException busy){reading=false;}
    }
    public boolean setWifi(boolean on){
        try{return wifi!=null&&wifi.setWifiEnabled(on);}
        catch(RuntimeException unavailable){return false;}
    }
    public boolean setBluetooth(boolean on){
        try{return bt!=null&&(on?bt.enable():bt.disable());}
        catch(RuntimeException unavailable){return false;}
    }
    void stop(){
        started=pending=false;
        try{context.unregisterReceiver(this);}catch(IllegalArgumentException ignored){}
    }
}
