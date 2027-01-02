package io.github.ybshayu.ns.data;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;

/** Isolate OEM-only entry points. Android's Bluetooth adapter may be unrelated to the HFP module. */
public final class RkPlatform {
    private RkPlatform(){}
    private static final boolean MATCH=detect();
    public static boolean supported(){return MATCH;}
    public static boolean factoryBoot(){
        return Build.VERSION.SDK_INT==19&&"rkpx3".equalsIgnoreCase(Build.DEVICE);
    }
    private static boolean detect(){
        if(!factoryBoot())return false;
        try {
            Class.forName("android.car.server.ICarService$Stub",false,RkPlatform.class.getClassLoader());
            return true;
        }catch(Exception missing){return false;}
        catch(LinkageError incompatible){return false;}
    }

    public static boolean openBluetooth(Context c){
        if(MATCH){
            Intent i=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            i.setClassName("android.car.app.bt","android.car.app.bt.BtMain");
            if(open(c,i))return true;
        }
        return open(c,new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
    }

    public static boolean open(Context c,Intent i){
        try{
            c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        }catch(RuntimeException unavailable){return false;}
    }
}
