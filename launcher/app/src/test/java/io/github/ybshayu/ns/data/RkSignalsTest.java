package io.github.ybshayu.ns.data;

/** Synthetic firmware snapshots only. No Android services or playback required. */
public final class RkSignalsTest {
    public static void main(String[] args) {
        RkSignals s=new RkSignals();
        assert !s.busy()&&!s.allowKeys()&&!s.allowSourceChange();
        s.source=65539;
        assert !s.allowKeys();
        for(int app=524298;app<=524301;app++)s.special(app,0);
        assert !s.allowSourceChange();
        s.value("state.power",1);
        assert !s.allowSourceChange();
        s.value("state.acc",1);
        assert s.allowKeys();
        for(int app=524298;app<=524301;app++){
            s.special(app,1);
            assert !s.allowSourceChange()&&s.busy()&&!s.allowKeys();
            s.special(app,0);
        }
        s.special(524298,1);s.special(524301,1);
        s.special(524298,0);assert s.busy();
        s.special(524301,0);assert !s.busy();
        s.special(524301,-1);assert !s.allowKeys();
        s.special(524301,0);assert s.allowKeys();
        s.value("state.power",0);
        assert s.asleep()&&!s.allowKeys();
        s.value("state.power",1);
        s.value("state.acc",0);
        assert s.asleep()&&!s.allowSourceChange();
        s.value("state.acc",1);
        s.value("state.vol",41);assert s.volume<0;
        s.value("state.vol",40);assert s.volume==40;
        s.value("state.vol",0);assert s.volume==0;
        s.value("state.vol",null);assert s.volume<0;
        s.value("state.brake",1);
        assert s.brake==1&&!s.busy();
        s.value("state.brake",2);assert s.brake<0;
        s.value("canbus.max_steering_value",511);
        s.value("canbus.steering_value",-123);
        assert s.steeringLabel().equals("暂无信号");
        s.value("canbus.has_steering_value",1);
        assert s.steeringLabel().equals("-123 / 511");
        RkSignals copy=new RkSignals(s);
        s.value("canbus.steering_value",null);assert s.steeringLabel().equals("暂无信号");
        assert copy.steering==-123;
        s.call=true;assert !s.allowKeys();
        s.call=false;s.streaming=true;assert !s.allowKeys();
        s.streaming=false;assert s.allowKeys();
        for(int source:new int[]{-1,0,65536,65537,65547,65555,65557,65559,262144}){
            s.source=source;assert !s.allowKeys();
        }
        assert !s.allowSourceChange();
        assert RkSignals.mcuKey(66)==RkSignals.androidKey(88);
        assert RkSignals.mcuKey(67)==RkSignals.androidKey(87);
        assert RkSignals.mcuKey(64)==85;
        assert RkSignals.mcuKey(65)==0;
        assert RkSignals.androidKey(136)==87&&RkSignals.androidKey(137)==88;
        for(int k:new int[]{3,4,24,25,26,59,60,61,62,63,86,188,189})
            assert RkSignals.androidKey(k)==0&&RkSignals.mcuKey(k)==0;
        RkSignals.Presses p=new RkSignals.Presses();
        assert p.take(87,1000)&&!p.take(87,1040)&&p.take(88,1100);
        assert !p.take(88,1250)&&p.take(88,1450);
        assert RkSignals.temperature(" 26℃ ").equals("26℃");
        assert RkSignals.temperature("-2.5°C").equals("-2.5°C");
        assert RkSignals.temperature("79℉").equals("79℉");
        assert RkSignals.temperature(null).isEmpty()&&RkSignals.temperature("???").isEmpty();
        for(int source:new int[]{65536,65537,65555,65559}){
            s.source=source;
            assert !s.allowKeys();
            assert s.allowSourceChange()==(source!=65559);
        }
        s.source=65542;assert !s.allowSourceChange();
        // The OEM can stay on Bluetooth with no A2DP or an old station frequency.
        assert RkSignals.preferPoweramp(true,true,false,false,false);
        assert RkSignals.preferPoweramp(true,true,true,true,false);
        assert RkSignals.preferPoweramp(true,true,true,false,false);
        assert RkSignals.preferPoweramp(true,false,false,false,false);
        assert RkSignals.preferPoweramp(true,false,true,false,true);
        assert !RkSignals.preferPoweramp(true,false,true,true,true);
        assert !RkSignals.preferPoweramp(true,false,true,false,false);
        assert !RkSignals.preferPoweramp(false,false,false,false,true);
        assert !RkSignals.preferPoweramp(false,false,true,true,true);
        System.out.println("rkpx3 service availability, source, key, power and temperature checks passed");
    }
}
