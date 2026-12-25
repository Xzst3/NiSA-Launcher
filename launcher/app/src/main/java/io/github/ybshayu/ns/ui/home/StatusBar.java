package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.github.ybshayu.ns.data.DataHub;
import io.github.ybshayu.ns.data.Heading;
import io.github.ybshayu.ns.ui.IconPaths;
import io.github.ybshayu.ns.ui.IconView;
import io.github.ybshayu.ns.ui.Ui;

/** The two bars share indicators and one deliberate hit target for the control panel. */
public final class StatusBar extends FrameLayout {
    public interface Listener {
        void onHome();
        void onApps();
        void onWallpaper();
        void onSettings();
        void onSwitchHomeLayout();
        void onToggleDayNight();
        void onControls();
    }
    public static final int TOGGLE_WIFI=0, TOGGLE_BLUETOOTH=1;
    static final String SUN="M12 7a5 5 0 1 0 0 10a5 5 0 1 0 0-10Z M12 2v1.8 M12 20.2V22 M2 12h1.8 M20.2 12H22 M5 5l1.3 1.3 M17.7 17.7L19 19 M5 19l1.3-1.3 M17.7 6.3L19 5";
    static final String GPS="M12 22C10 19 4 13 4 9A8 8 0 1 1 20 9C20 13 14 19 12 22Z M12 7A2 2 0 1 1 12 11A2 2 0 1 1 12 7Z";
    static final String CONTROLS="M4 7H7M13 7H20M4 17H11M17 17H20 M10 4a3 3 0 1 0 0 6a3 3 0 1 0 0-6 M14 14a3 3 0 1 0 0 6a3 3 0 1 0 0-6";
    static final class Indicators extends LinearLayout {
        private final SharedPreferences prefs;
        private final DataHub hub;
        private final IconView gps,bt,wifi,controls;
        private boolean light;
        private final View divider;
        Indicators(Context c){
            super(c);hub=DataHub.get(c);prefs=c.getSharedPreferences("cockpit",0);
            setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
            setPadding(8,0,12,0);setContentDescription("控制中心");
            setBackground(HomeMenu.feedback(0,0x33ffffff,18));
            gps=item(c,GPS,23);bt=item(c,IconPaths.BT,27);wifi=item(c,IconPaths.WIFI,31);
            // The drawn arcs and dot span y=8..19.3 in a 24-unit viewport.
            wifi.setTranslationY(-2f);
            divider=new View(c);divider.setBackgroundColor(0x55ffffff);
            addView(divider,Ui.lpm(1,21,0,11,0,11,0));
            controls=item(c,CONTROLS,28);refresh();
        }
        private IconView item(Context c,String path,int size){
            IconView v=Ui.icon(c,path,size,0xffffffff);
            addView(v,Ui.lpm(size,size,0,(40-size)/2,0,(40-size)/2,0));
            return v;
        }
        private void icon(IconView v,String key,boolean on){
            v.setVisibility(prefs.getBoolean(key,true)?VISIBLE:GONE);
            int color=light?(on?0xff132440:0x99132440):(on?0xfff8fbff:0x99f8fbff);
            if(v.getTag()==null||((Integer)v.getTag())!=color){v.setColor(color);v.setTag(color);}
        }
        void theme(boolean day){
            if(light==day)return;
            light=day;
            divider.setBackgroundColor(day?0x48132440:0x55ffffff);
            controls.setColor(day?0xff132440:0xfff8fbff);
            refresh();
        }
        void refresh(){
            icon(gps,"gps",Heading.bearing()>=0||hub.carPos.valid());
            icon(bt,"bt",hub.conn.bluetooth||hub.conn.phoneConnected||hub.isBtMusicConnected());
            icon(wifi,"wifi",hub.conn.wifi);
            divider.setVisibility(bt.getVisibility()==GONE&&gps.getVisibility()==GONE&&wifi.getVisibility()==GONE?GONE:VISIBLE);
        }
    }
    private final TextView time,date;
    private final Indicators indicators;
    private final IconView[] nav=new IconView[4];
    private final IconView sun;
    private Listener listener;
    private final View sep;
    private boolean night,light;
    private final Paint glass=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF strip=new RectF();
    private Shader frost;
    private static final int[] PAGES={-1,0,1,3};
    private int active=-2;

    public StatusBar(Context c){
        super(c);setWillNotDraw(false);
        LinearLayout left=Ui.row(c);left.setGravity(Gravity.CENTER_VERTICAL);
        String[] paths={IconPaths.HOUSE_FILL,IconPaths.GRID_FILL,IconPaths.IMG,IconPaths.GEAR_FILL};
        String[] labels={"首页","应用","壁纸","设置"};
        for(int i=0;i<4;i++){
            final int id=i;
            FrameLayout b=new FrameLayout(c);
            nav[i]=i==2?Ui.icon(c,paths[i],29,-1):Ui.iconFill(c,paths[i],29,-1);
            b.addView(nav[i],Ui.flGravity(29,29,Gravity.CENTER));
            b.setContentDescription(labels[i]);
            b.setBackground(HomeMenu.feedback(0,0x24ffffff,15));
            b.setOnClickListener(new OnClickListener(){public void onClick(View v){
                if(listener==null)return;
                switch(id){
                    case 0:listener.onHome();break;
                    case 1:listener.onApps();break;
                    case 2:listener.onWallpaper();break;
                    default:listener.onSettings();
                }
            }});
            if(i==0)b.setOnLongClickListener(new OnLongClickListener(){public boolean onLongClick(View v){
                if(listener!=null)listener.onSwitchHomeLayout();return true;
            }});
            left.addView(b,62,52);
        }
        sep=new View(c);sep.setBackgroundColor(0x50ffffff);
        left.addView(sep,Ui.lpm(1,20,0,8,0,8,0));
        sun=Ui.icon(c,SUN,29,0xffffd88b);
        sun.setContentDescription("切换昼夜壁纸");
        FrameLayout light=new FrameLayout(c);
        light.addView(sun,Ui.flGravity(29,29,Gravity.CENTER));
        light.setOnClickListener(new OnClickListener(){public void onClick(View v){if(listener!=null)listener.onToggleDayNight();}});
        left.addView(light,60,54);
        addView(left,Ui.flpm(-2,-1,Gravity.LEFT,14,0,0,0));
        LinearLayout mid=Ui.row(c);mid.setGravity(Gravity.CENTER);
        time=Ui.text(c,"",23,-1,true);date=Ui.text(c,"",19,0xe6ffffff,true);
        mid.addView(time);mid.addView(date,Ui.lpm(-2,-2,0,16,0,0,0));
        addView(mid,Ui.flGravity(-2,-1,Gravity.CENTER));
        indicators=new Indicators(c);
        indicators.setOnClickListener(new OnClickListener(){public void onClick(View v){if(listener!=null)listener.onControls();}});
        addView(indicators,Ui.flpm(-2,56,Gravity.RIGHT|Gravity.CENTER_VERTICAL,0,0,12,0));
    }
    public void setListener(Listener l){listener=l;}
    void refresh(){indicators.refresh();}
    public void setClock(String h,String d){Ui.setText(time,h);Ui.setText(date,d);}
    public void setActive(int current){
        if(active==current)return;
        active=current;
        tintNav();
    }
    private void tintNav(){
        for(int i=0;i<nav.length;i++){
            nav[i].setColor(active==PAGES[i]?(light?0xff065cbd:0xff83c6ff):(light?0xff132440:0xfff5f8ff));
        }
    }
    void theme(boolean day){
        if(light==day)return;
        light=day;
        time.setTextColor(day?0xff132440:0xfff8fbff);
        date.setTextColor(day?0xff334865:0xffe6efff);
        sep.setBackgroundColor(day?0x48132440:0x50ffffff);
        indicators.theme(day);
        tintNav();tintSun();invalidate();
    }
    void setFrost(Shader texture){frost=texture;invalidate();}
    // Home and the inner pages share a single top strip in screen coordinates.
    void drawStrip(Canvas canvas,int width,int height){
        strip.set(14,5,width-14,height-5);
        if(frost!=null){
            glass.setColor(Color.WHITE);glass.setShader(frost);
            canvas.drawRoundRect(strip,17,17,glass);
            glass.setShader(null);
        }
        int tint=light?0xcceaf2ff:0xaf0c1c32;
        glass.setColor(frost==null?tint|0xff000000:tint);
        canvas.drawRoundRect(strip,17,17,glass);
    }
    @Override protected void onDraw(Canvas canvas){
        drawStrip(canvas,getWidth(),getHeight());
    }
    private void tintSun(){
        sun.setColor(light?(night?0xff235da6:0xff995001):(night?0xffb2d5ff:0xffffd88b));
    }
    public void setNight(boolean on){
        if(night==on)return;
        night=on;sun.setPath(on?IconPaths.MOON:SUN,24,24,2);
        tintSun();
    }
    public void pulseDayNight(){
        sun.setScaleX(.85f);sun.setScaleY(.85f);sun.animate().scaleX(1).scaleY(1).setDuration(180).start();
    }
}
