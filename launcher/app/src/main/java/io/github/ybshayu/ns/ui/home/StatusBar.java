package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import io.github.ybshayu.ns.data.DataHub;
import io.github.ybshayu.ns.data.Heading;
import io.github.ybshayu.ns.ui.IconPaths;
import io.github.ybshayu.ns.ui.IconView;
import io.github.ybshayu.ns.ui.Ui;

/** The two bars share indicators and one deliberate hit target for the control panel. */
public final class StatusBar extends FrameLayout {
    public static final int HEIGHT=CockpitLayout.STATUS_HEIGHT;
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
    private static final float MID=HEIGHT/2;
    // Slight inset keeps the flat divider ends level with the antialiased stroke caps.
    private static final float DIVIDER_HALF=10.75f;
    private static void divider(Canvas c,float x,Paint paint){
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x77ffffff);
        c.drawRect(x-.75f,MID-DIVIDER_HALF,x+.75f,MID+DIVIDER_HALF,paint);
    }
    static final class Indicators extends LinearLayout {
        private final SharedPreferences prefs;
        private final DataHub hub;
        private final IconView gps,bt,wifi;
        private final View divider;
        Indicators(Context c){
            super(c);hub=DataHub.get(c);prefs=c.getSharedPreferences("cockpit",0);
            setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
            setPadding(8,0,12,0);setContentDescription("控制中心");
            setBackground(HomeMenu.feedback(0,0x33ffffff,18));
            // Original vector paths and square viewports. Only translate the off-center glyphs.
            gps=item(c,GPS,24);bt=item(c,IconPaths.BT,30);wifi=item(c,IconPaths.WIFI,34);
            gps.setTranslationY(.5f);
            wifi.setTranslationY(-2.65f);
            divider=new View(c);divider.setBackgroundColor(0x55ffffff);
            addView(divider,Ui.lpm(1,20,0,10,0,10,0));
            item(c,CONTROLS,30);refresh();
        }
        private IconView item(Context c,String path,int size){
            IconView v=Ui.icon(c,path,size,0xffffffff);
            addView(v,Ui.lpm(size,size,0,(44-size)/2,0,(44-size)/2,0));
            return v;
        }
        private void icon(IconView v,String key,boolean on){
            v.setVisibility(prefs.getBoolean(key,true)?VISIBLE:GONE);
            int color=on?0xffffffff:0x88ffffff;
            if(v.getTag()==null||((Integer)v.getTag())!=color){v.setColor(color);v.setTag(color);}
        }
        void refresh(){
            icon(gps,"gps",Heading.bearing()>=0||hub.carPos.valid());
            icon(bt,"bt",hub.conn.bluetooth||hub.conn.phoneConnected||hub.isBtMusicConnected());
            icon(wifi,"wifi",hub.conn.wifi);
            divider.setVisibility(bt.getVisibility()==GONE&&gps.getVisibility()==GONE&&wifi.getVisibility()==GONE?GONE:VISIBLE);
        }
    }
    /** Both screens use the same digits, spacing and measured glyph centers. */
    private static final class ClockLine extends View {
        private static final int TEXT_SIZE=23, TIME_WIDTH=68;
        private final Paint digits=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
        private final Paint chinese=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
        private final Paint rule=new Paint(Paint.ANTI_ALIAS_FLAG);
        private String time="",date="";
        private float numberY,hanY,dateWidth;
        ClockLine(Context c){super(c);}
        void configure(Typeface face){
            digits.setColor(0xffffffff);digits.setTypeface(face);digits.setTextSize(TEXT_SIZE);
            Rect b=new Rect();
            digits.getTextBounds("0123456789",0,10,b);
            numberY=MID-b.exactCenterY();
            // Keep one text size and align the visible glyphs across the two typefaces.
            chinese.setColor(0xffffffff);chinese.setTypeface(Typeface.DEFAULT_BOLD);
            chinese.setTextSize(TEXT_SIZE);
            chinese.getTextBounds("月日周五",0,4,b);
            hanY=MID-b.exactCenterY();
        }
        void update(String h,String d){
            if(time.equals(h)&&date.equals(d))return;
            time=h;date=d;
            dateWidth=dateRuns(null,0);
            setContentDescription(h+" "+d);invalidate();
        }
        private float dateRuns(Canvas c,float x){
            int end=0;
            while(end<date.length()){
                int start=end;
                boolean han=date.charAt(start)>127;
                while(end<date.length()&&(date.charAt(end)>127)==han)end++;
                Paint face=han?chinese:digits;
                if(c!=null)c.drawText(date,start,end,x,han?hanY:numberY,face);
                x+=face.measureText(date,start,end);
            }
            return x;
        }
        void drawAt(Canvas c,float start){
            c.drawText(time,start,numberY,digits);
            float split=start+TIME_WIDTH+16;
            divider(c,split,rule);
            dateRuns(c,split+16);
        }
        @Override protected void onDraw(Canvas c){
            drawAt(c,(getWidth()-TIME_WIDTH-32-dateWidth)*.5f);
        }
    }
    private final ClockLine clock;
    private final Indicators indicators;
    private final IconView[] nav=new IconView[4];
    private final IconView sun;
    private Listener listener;
    private boolean night;
    private int active=-2;

    public StatusBar(Context c){
        super(c);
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
        View sep=new View(c);sep.setBackgroundColor(0x50ffffff);
        left.addView(sep,Ui.lpm(1,20,0,8,0,8,0));
        sun=Ui.icon(c,SUN,29,0xffffd88b);
        sun.setContentDescription("切换昼夜壁纸");
        FrameLayout light=new FrameLayout(c);
        light.addView(sun,Ui.flGravity(29,29,Gravity.CENTER));
        light.setOnClickListener(new OnClickListener(){public void onClick(View v){if(listener!=null)listener.onToggleDayNight();}});
        left.addView(light,60,54);
        addView(left,Ui.flpm(-2,-1,Gravity.LEFT,14,0,0,0));
        clock=new ClockLine(c);
        addView(clock,Ui.flGravity(340,HEIGHT,Gravity.CENTER));
        indicators=new Indicators(c);
        indicators.setOnClickListener(new OnClickListener(){public void onClick(View v){if(listener!=null)listener.onControls();}});
        addView(indicators,Ui.flpm(-2,HEIGHT,Gravity.RIGHT|Gravity.CENTER_VERTICAL,0,0,12,0));
    }
    public void setListener(Listener l){listener=l;}
    void refresh(){indicators.refresh();}
    void clockFace(Typeface face){clock.configure(face);}
    void drawHomeClock(Canvas c){clock.drawAt(c,28);}
    public void setClock(String h,String d){clock.update(h,d);}
    public void setActive(int current){
        if(active==current)return;
        active=current;
        for(int i=0;i<4;i++)nav[i].setColor(current==i-1?0xff74baff:0xfff5f8ff);
    }
    public void setNight(boolean on){
        if(night==on)return;
        night=on;sun.setPath(on?IconPaths.MOON:SUN,24,24,2);
        sun.setColor(on?0xffb2d5ff:0xffffd88b);
    }
    public void pulseDayNight(){
        sun.animate().cancel();
        sun.setScaleX(.85f);sun.setScaleY(.85f);sun.animate().scaleX(1).scaleY(1).setDuration(180).start();
    }
}
