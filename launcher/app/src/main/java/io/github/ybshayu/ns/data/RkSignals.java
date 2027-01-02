package io.github.ybshayu.ns.data;

import java.util.regex.Pattern;

/** Only published rkpx3 states. No extrapolation from the CAN configuration. */
final class RkSignals {
    static final int RADIO=65536, BT=65537, LOCAL=65539, MEDIA=65555;
    static final int CAMERA=524298, CALL=524301;
    static final int NO_KEY=0, PREV=88, NEXT=87, TOGGLE=85;
    static final String[] KEYS={"state.power","state.acc","state.vol","state.mute","state.brake",
            "state.gps_sound","canbus.has_steering_value","canbus.steering_value",
            "canbus.max_steering_value","media.index","media.id3","media.is_playing"};
    private static final Pattern TEMP=Pattern.compile("[+\\-−]?[0-9]{1,3}(?:\\.[0-9])?\\s*(?:℃|℉|°[CF])");
    int power=-1, acc=-1, brake=-1, volume=-1, mute=-1, gpsSound=-1;
    int source=-1, special, known, hasSteering=-1, steering=Integer.MIN_VALUE, limit=-1;
    int bt=-1;
    boolean call, streaming;

    RkSignals(){}
    RkSignals(RkSignals from){
        power=from.power;acc=from.acc;brake=from.brake;volume=from.volume;
        mute=from.mute;gpsSound=from.gpsSound;source=from.source;
        special=from.special;known=from.known;hasSteering=from.hasSteering;
        steering=from.steering;limit=from.limit;bt=from.bt;
        call=from.call;streaming=from.streaming;
    }

    static String temperature(String raw){
        if(raw==null||raw.length()>16)return "";
        String text=raw.trim();
        return TEMP.matcher(text).matches()?text:"";
    }
    static int integer(Object value,int fallback){
        if(!(value instanceof Number))return fallback;
        double n=((Number)value).doubleValue();
        return n==(int)n?(int)n:fallback;
    }
    static int flag(int v){return v==0||v==1?v:-1;}
    void value(String key,Object value){
        int n=integer(value,Integer.MIN_VALUE);
        if("state.power".equals(key))power=flag(n);
        else if("state.acc".equals(key))acc=flag(n);
        else if("state.brake".equals(key))brake=flag(n);
        else if("state.vol".equals(key))volume=n>=0&&n<=40?n:-1;
        else if("state.mute".equals(key))mute=flag(n);
        else if("state.gps_sound".equals(key))gpsSound=flag(n);
        else if("canbus.steering_value".equals(key))steering=n;
        else if("canbus.has_steering_value".equals(key))hasSteering=flag(n);
        else if("canbus.max_steering_value".equals(key))limit=n>0?n:-1;
    }
    // A valid reading is a raw fraction, never degrees or a predicted vehicle path.
    String steeringLabel(){
        if(hasSteering!=1||steering==Integer.MIN_VALUE)return "暂无信号";
        return limit>0?steering+" / "+limit:String.valueOf(steering);
    }
    void special(int app,int state){
        if(app<CAMERA||app>CALL)return;
        int bit=1<<(app-CAMERA);
        if(flag(state)<0){known&=~bit;return;}
        known|=bit;
        if(state==1)special|=bit;else special&=~bit;
    }
    boolean asleep(){return power==0||acc==0;}
    boolean busy(){return asleep()||special!=0||call;}
    boolean allowSourceChange(){
        // Source 0 is a valid no-source snapshot on cold boot.
        if(power!=1||acc!=1||busy()||known!=15)return false;
        return source==0||source==RADIO||source==BT||source==LOCAL
                ||source>=65546&&source<=65558;
    }
    boolean allowKeys(){
        return allowSourceChange()&&source==LOCAL&&!streaming;
    }
    static boolean preferPoweramp(boolean available,boolean playing,boolean carTrack,
                                   boolean carPlaying,boolean keepPaused){
        // The OEM source ID can remain on Bluetooth or radio during Android playback.
        // It gates steering-wheel keys, but is not evidence that a track is playing.
        return available&&(playing||!carTrack||keepPaused&&!carPlaying);
    }
    String sourceLabel(){
        switch(source){
            case BT:return "蓝牙";
            case RADIO:return "收音机";
            case LOCAL:return "本机";
            case MEDIA:return "内置媒体";
            case 65547:return "USB";
            case 65548:return "SD 卡";
            case 65549:return "AUX";
            case 65558:return "原车";
            case 65559:return "安吉星";
            default:return source<=0?"待识别":"原车 · "+source;
        }
    }
    static int androidKey(int code){
        switch(code){
            case 85:case 135:return TOGGLE;
            case 87:case 136:return NEXT;
            case 88:case 137:return PREV;
            default:return NO_KEY;
        }
    }
    static int mcuKey(int code){
        return code==64?TOGGLE:code==66?PREV:code==67?NEXT:NO_KEY;
    }
    /** Some units deliver the same short press on both input routes. */
    static final class Presses {
        int last;
        long at;
        boolean take(int key,long now){
            if(key==NO_KEY||key==last&&now>=at&&now-at<240)return false;
            last=key;at=now;
            return true;
        }
    }
}
