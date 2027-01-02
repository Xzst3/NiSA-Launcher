package io.github.ybshayu.ns.data;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;

/** App-scoped adapter for the GM rkpx3 firmware. Only the link worker touches service state. */
final class RkCarAdapter extends VehicleAdapter implements RkCarLink.Sink {
    private static final String ACTION="android.car.action.";
    private final Handler main=new Handler(Looper.getMainLooper());
    private final RkCarLink link=new RkCarLink(this);
    private Context context;
    private Listener listener;
    private RkAudio audio;
    private RkSignals state;
    private boolean registered;
    private volatile boolean active;
    private long lastRefresh, lastSteering;
    private long lastSwitch=-1;
    private final BroadcastReceiver receiver=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            if(!active||i==null)return;
            try{
                String action=i.getAction();
                if((ACTION+"OUT_TEMP").equals(action)){
                    listener.onOutdoorTemperature(RkSignals.temperature(i.getStringExtra("out_temp")));
                }else if((ACTION+"CAR_SERVICE_STARTED").equals(action)
                        ||(ACTION+"ACC_STATE").equals(action)&&i.getIntExtra("arg_int",-1)==1){
                    // Broadcasts are hints. Never route a key or change sources based on them.
                    refresh();
                }
            }catch(RuntimeException ignored){}
        }
    };

    @Override void start(Context c,Listener target){
        context=c.getApplicationContext();listener=target;active=true;
        audio=new RkAudio(context,link);
        IntentFilter f=new IntentFilter(ACTION+"OUT_TEMP");
        f.addAction(ACTION+"ACC_STATE");f.addAction(ACTION+"CAR_SERVICE_STARTED");
        try{context.registerReceiver(receiver,f);registered=true;}
        catch(RuntimeException ignored){}
        lastRefresh=SystemClock.elapsedRealtime();
        link.start(RkSignals.KEYS);
    }
    @Override void stop(){
        active=false;
        if(registered)try{context.unregisterReceiver(receiver);}catch(RuntimeException ignored){}
        registered=false;link.stop();main.removeCallbacksAndMessages(null);
    }
    @Override void refresh(){
        long now=SystemClock.elapsedRealtime();
        if(!active||now-lastRefresh<1000)return;
        lastRefresh=now;link.refresh();
    }

    @Override public boolean compatible(){
        // Command numbers and the binary audio format are specific to this service build.
        try{
            android.content.pm.PackageInfo service=context.getPackageManager()
                    .getPackageInfo("android.car.server",0);
            return service.versionCode==16194447&&"gm_2016-07-12_1455".equals(service.versionName);
        }catch(Exception unavailable){return false;}
    }
    @Override public void connected(){
        if(!active)return;
        state=new RkSignals();
        audio.reset();
        try{
            Bundle values=new Bundle();
            values.putStringArray("key_filter",RkSignals.KEYS);
            link.request(1,102,values);
            for(String key:RkSignals.KEYS){
                Object v=values.get(key);
                if(key.startsWith("media.")){
                    if(v!=null){
                        Bundle event=new Bundle();event.putString("key",key);
                        if(v instanceof Bundle)event.putBundle("value",(Bundle)v);
                        else event.putInt("value",RkSignals.integer(v,-1));
                        audio.event(1,1,event);
                    }
                }else state.value(key,v);
            }
            // Some builds omit unset keys from a filtered snapshot. One direct
            // read at attach/resume is sufficient, then use the existing callback.
            if(state.brake<0){
                Bundle brake=new Bundle();
                brake.putString("key","state.brake");
                if(link.request(1,100,brake)==1)state.value("state.brake",brake.get("value"));
            }
            state.source=link.request(1,4,new Bundle());
            for(int app=RkSignals.CAMERA;app<=RkSignals.CALL;app++){
                Bundle q=new Bundle();q.putInt("arg_int",app);
                state.special(app,link.request(1,9,q));
            }
            audio.snapshot();
            publish(true);
        }catch(Exception failed){
            throw new IllegalStateException("Car snapshot unavailable",failed);
        }
    }
    @Override public void disconnected(){
        state=null;audio.reset();
        main.post(new Runnable(){public void run(){
            if(active)listener.onVehicleState(null);
        }});
    }

    @Override public void event(int type,int what,Bundle data){
        if(!active||state==null)return;
        boolean music=false;
        if(type==1){
            if(what==8){link.refresh();return;}
            if(data==null)return;
            int arg=data.getInt("arg_int",-1);
            switch(what){
                case 0:
                    int to=data.getInt("app_to",-1);
                    if(to>=RkSignals.CAMERA&&to<=RkSignals.CALL){link.refresh();return;}
                    state.source=to;music=true;
                    audio.snapshot();
                    break;
                case 1:
                    String key=data.getString("key");
                    if(key==null)return;
                    if(key.startsWith("media.")){
                        audio.event(type,what,data);
                        if(state.source!=RkSignals.MEDIA)return;
                        music=true;
                    }
                    else {
                        state.value(key,data.get("value"));
                        if("canbus.steering_value".equals(key)){
                            // Raw angle is only needed on the diagnostics page, not every frame.
                            long now=SystemClock.uptimeMillis();
                            if(now-lastSteering<180){
                                main.removeCallbacks(flushSteering);
                                main.postDelayed(flushSteering,200);
                                return;
                            }
                            lastSteering=now;
                        }
                    }
                    break;
                case 3:case 4:
                    int app=arg>=0?arg:data.getInt("app_id",-1);
                    if(app<RkSignals.CAMERA||app>RkSignals.CALL)return;
                    state.special(app,what==3?1:0);
                    if(what==4)link.refresh();
                    break;
                case 5:
                    final int keyCode=RkSignals.mcuKey(arg);
                    if(keyCode!=0&&state.allowKeys())main.post(new Runnable(){
                        public void run(){if(active)listener.onVehicleKey(keyCode);}
                    });
                    return;
                case 6:
                    state.power=RkSignals.flag(arg);
                    state.acc=RkSignals.flag(data.getInt("arg_int1",-1));
                    if(!state.asleep())link.refresh();
                    break;
                default:return;
            }
        }else if(type==2||type==4){
            if(data==null||type==2&&state.source!=RkSignals.RADIO)return;
            audio.event(type,what,data);
            music=type==2||state.source==RkSignals.BT||state.call!=audio.inCall();
        }else return;
        publish(music);
    }

    private final Runnable flushSteering=new Runnable(){
        public void run(){if(active)link.execute(new Runnable(){
            public void run(){if(state!=null)publish(false);}
        });}
    };

    private void publish(final boolean music){
        if(!active||state==null)return;
        state.bt=!audio.bluetoothKnown()?-1:audio.bluetoothConnected()?2:audio.bluetoothOn()?1:0;
        state.call=audio.inCall();state.streaming=audio.bluetoothPlaying();
        final State snapshot=new State();
        snapshot.rk=new RkSignals(state);
        snapshot.accessory=state.acc;
        final DataHub.Music track=music?audio.music(state.source):null;
        final VendorAudio controls=track==null?null:audio.controls(state.source);
        main.post(new Runnable(){
            public void run(){
                if(!active)return;
                listener.onVehicleState(snapshot);
                if(music)listener.onVehicleAudio(controls,track);
            }
        });
    }

    // Explicit tap only. EmptySource tells this firmware to use Android media keys.
    @Override void localSource(){
        final long tapped=SystemClock.elapsedRealtime();
        if(lastSwitch>=0&&tapped-lastSwitch<1250)return;
        lastSwitch=tapped;
        main.removeCallbacks(checkSource);
        link.execute(new Runnable(){
            public void run(){
                if(!active||state==null||!state.allowSourceChange())return;
                try{
                    for(int app=RkSignals.CAMERA;app<=RkSignals.CALL;app++){
                        Bundle q=new Bundle();q.putInt("arg_int",app);
                        if(link.request(1,9,q)!=0)return;
                    }
                    if(link.request(1,4,new Bundle())!=state.source||!active
                            ||SystemClock.elapsedRealtime()-tapped>1000)return;
                    Bundle source=new Bundle();
                    source.putInt("app_id",RkSignals.LOCAL);
                    source.putString("reason","NiSA");
                    link.request(1,1,source);
                    main.postDelayed(checkSource,1200);
                }catch(Exception ignored){}
            }
        });
    }
    private final Runnable checkSource=new Runnable(){
        public void run(){
            if(active)link.execute(new Runnable(){public void run(){
                if(state!=null&&state.source!=RkSignals.LOCAL){
                    try{
                        int observed=link.request(1,4,new Bundle());
                        if(observed!=state.source){
                            state.source=observed;
                            audio.snapshot();
                            publish(true);
                        }
                        if(observed==RkSignals.LOCAL)return;
                    }catch(Exception unavailable){return;}
                    main.post(new Runnable(){public void run(){
                        if(active)Toast.makeText(context,"未切换到本机音源，请检查原车设置",Toast.LENGTH_SHORT).show();
                    }});
                }
            }});
        }
    };
}
