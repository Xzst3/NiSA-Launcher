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
    private volatile WifiManager wifi;
    private volatile BluetoothAdapter bt;
    private boolean started, reading, pending;

    ConnectivityProvider(Context context,DataHub hub){
        this.context=context;
        this.hub=hub;
    }
    void start(){
        started=true;
        IntentFilter f=new IntentFilter(WifiManager.WIFI_STATE_CHANGED_ACTION);
        f.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        f.addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED);
        f.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
        try{context.registerReceiver(this,f);}catch(RuntimeException ignored){}
        // resumeUi() requests the initial snapshot.
    }
    private WifiManager wifi(){
        if(wifi==null)wifi=(WifiManager)context.getSystemService(Context.WIFI_SERVICE);
        return wifi;
    }
    private BluetoothAdapter bluetooth(){
        if(bt==null)bt=BluetoothAdapter.getDefaultAdapter();
        return bt;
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
                    try{WifiManager radio=wifi();wireless=radio!=null&&radio.isWifiEnabled();}catch(RuntimeException ignored){}
                    try{
                        BluetoothAdapter radio=bluetooth();
                        bluetooth=radio!=null&&radio.isEnabled();
                        connected=bluetooth&&radio.getProfileConnectionState(BluetoothProfile.A2DP)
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
    /** Legacy Wi-Fi and Bluetooth services may block their caller during a transition. */
    public boolean request(final boolean wireless,final boolean on,final Runnable rejected){
        if(!started)return false;
        try{
            new AsyncTask<Void,Void,Boolean>(){
                protected Boolean doInBackground(Void... ignored){
                    try{
                        if(wireless){
                            WifiManager radio=wifi();
                            return radio!=null&&radio.setWifiEnabled(on);
                        }
                        BluetoothAdapter radio=bluetooth();
                        return radio!=null&&(on?radio.enable():radio.disable());
                    }catch(RuntimeException denied){return false;}
                }
                protected void onPostExecute(Boolean accepted){
                    if(!started)return;
                    if(!accepted)rejected.run();
                    refresh();
                }
            }.executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR);
            return true;
        }catch(java.util.concurrent.RejectedExecutionException busy){return false;}
    }
    void stop(){
        started=pending=false;
        try{context.unregisterReceiver(this);}catch(IllegalArgumentException ignored){}
    }
}
