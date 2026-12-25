package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.view.*;
import android.widget.FrameLayout;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.*;

import io.github.ybshayu.ns.data.*;
import io.github.ybshayu.ns.ui.IconPaths;

/** Three responsive compositions. Only one copy of each panel is alive. */
public final class HomeScreen extends FrameLayout {
    public interface Listener {
        void onToggleDayNight();
        void onHomeLockChanged(boolean locked);
        boolean onToggle(int which, boolean on);
        void onOpenHome();
        void onSwitchHomeLayout();
        void onOpenApps();
        void onOpenWallpaper();
        void onPickCover();
        void onOpenSettings();
        void onOpenApp(String pkg,String label);
        void onMusicToggle();
        void onMusicPrev();
        void onMusicNext();
        void onSeek(float ratio);
        void onWeatherRefresh();
        void onPageChanged(int index);
    }
    private final CockpitLayout layout=new CockpitLayout();
    private final CockpitArt art;
    private final GlassLayer glass;
    private final CoverPhoto photo;
    final HomeMenu menu;
    private final ControlSheet sheet;
    private final StatusBar.Indicators indicators;
    private final Runnable hideBar=new Runnable(){
        public void run(){
            if(page==2&&bar&&running&&!pinning&&!hasMenu()&&!music.tracking()){bar=false;sync();}
        }
    };
    private final DriveView drive;
    private final NowPlaying music;
    private final SpectrumView spectrum;
    private final CockpitLayout.Box rhythmBox=new CockpitLayout.Box();
    private int coverRhythm;
    private final ForecastView forecast;
    final AppStrip strip;
    private boolean pinning;
    private final Header header;
    private final StatusBar inner;
    private final Prefs prefs;
    private final SharedPreferences store;
    private final DataHub hub;
    private boolean bar=true,running;
    private int page=-1,revision;
    private Bitmap custom;
    private View wallpaper;
    Listener actions;

    public HomeScreen(Context c,AppRepo repo,Prefs prefs,StatusBar inner){
        super(c);this.prefs=prefs;this.inner=inner;
        store=c.getSharedPreferences("cockpit",Context.MODE_PRIVATE);
        coverRhythm=CoverRhythm.preference(store.getInt("coverRhythm",CoverRhythm.WAVE));
        hub=DataHub.get(c);art=new CockpitArt(c);
        photo=new CoverPhoto(c);addView(photo);
        glass=new GlassLayer(c,layout,photo);addView(glass);
        drive=new DriveView(c,art,hub);addView(drive);
        forecast=new ForecastView(c,art,hub,store);addView(forecast);
        music=new NowPlaying(c,art,hub,this);addView(music);
        spectrum=new SpectrumView(c,art,music);addView(spectrum);
        strip=new AppStrip(c,this,repo,prefs,store);addView(strip);
        header=new Header(c);addView(header);
        menu=new HomeMenu(c,this);addView(menu);
        sheet=new ControlSheet(c,this,prefs,store);
        indicators=new StatusBar.Indicators(c);addView(indicators);
        indicators.setOnClickListener(new OnClickListener(){public void onClick(View v){controls();}});
        menu.bringToFront();
        OnLongClickListener menu=new OnLongClickListener(){
            public boolean onLongClick(View v){if(page!=2&&isShown())options();return true;}
        };
        header.setOnLongClickListener(menu);drive.setOnLongClickListener(menu);
        header.setOnClickListener(new OnClickListener(){public void onClick(View v){
            if(page==2){bar=!bar;sync();}else options();
        }});
        drive.setOnClickListener(new OnClickListener(){public void onClick(View v){
            if(page==1)toggle("metrics",true);else setPage(1,true);
        }});
        forecast.setOnClickListener(new OnClickListener(){public void onClick(View v){
            if(forecast.weatherSelected()){
                if(!hub.weather.loading)actions.onWeatherRefresh();
            }else chooseCard();
        }});
        forecast.setOnLongClickListener(new OnLongClickListener(){public boolean onLongClick(View v){
            chooseCard();return true;
        }});
    }
    public void setListener(final Listener l){
        actions=l;
        inner.setListener(new StatusBar.Listener(){
            public void onHome(){l.onOpenHome();}
            public void onApps(){l.onOpenApps();}
            public void onWallpaper(){l.onOpenWallpaper();}
            public void onSettings(){l.onOpenSettings();}
            public void onSwitchHomeLayout(){l.onSwitchHomeLayout();}
            public void onToggleDayNight(){l.onToggleDayNight();}
            public void onControls(){controls();}
        });
    }
    public void wallpaper(Bitmap picture,View underlay){
        custom=picture;wallpaper=underlay;revision++;sync();
    }
    public void refreshApps(){strip.onAppsChanged();}
    public void openMusic(){strip.openMusic();}
    void choosePlayer(){if(!hasMenu())strip.choosePlayer();}
    public boolean hasMenu(){return sheet.open()||menu.getVisibility()==VISIBLE;}
    public boolean dismissMenu(){return sheet.close()||menu.close();}
    public void attachControls(FrameLayout stage, ViewGroup apps){
        stage.addView(sheet,new FrameLayout.LayoutParams(-1,-1));
        glass.attachDrawer(apps);
    }
    boolean light(){return art.light;}
    GlassSurface controlGlass(){return glass.controls;}
    public android.graphics.drawable.Drawable windowGlass(){return new GlassSurface(glass);}
    int dockSlots(){return strip.slots();}
    void dockSlots(int n){strip.slots(n);}
    public void controls(){
        if(page==2&&getVisibility()==VISIBLE)return;
        if(!hasMenu())sheet.show(ControlSheet.CONNECTIONS);
    }
    void applyAppearance(){sync();}
    // Migrate the current dashboard first, falling back to the other saved pages.
    private String legacyKey(String base){
        int active=page==2?0:page;
        if(store.contains(base+active))return base+active;
        if(store.contains(base+(1-active)))return base+(1-active);
        return base+2;
    }
    private void migrateAppearance(){
        if(store.contains("sharedLight")&&store.contains("sharedFrost"))return;
        SharedPreferences.Editor edit=store.edit();
        if(!store.contains("sharedLight"))edit.putBoolean("sharedLight",store.getBoolean(legacyKey("light."),page==0));
        if(!store.contains("sharedFrost"))edit.putInt("sharedFrost",store.getInt(legacyKey("frost."),50));
        edit.apply();
    }
    void setLight(boolean value){
        store.edit().putBoolean("sharedLight",value).apply();
        sync();
    }
    int frost(){return store.getInt("sharedFrost",50);}
    void frost(int value){
        store.edit().putInt("sharedFrost",value).apply();
        glass.strength(value);
    }
    void pinning(boolean active){
        pinning=active;
        if(active&&page==2&&!bar){bar=true;sync();}
        touchCover();
    }
    void touchCover(){
        removeCallbacks(hideBar);
        if(page==2&&bar&&running&&!pinning&&store.getBoolean("autoHide",true)&&!hasMenu())
            postDelayed(hideBar,18000);
    }
    @Override protected void onDetachedFromWindow(){
        removeCallbacks(hideBar);super.onDetachedFromWindow();
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        if(page==2){
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN)removeCallbacks(hideBar);
            else if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL)touchCover();
        }
        return super.dispatchTouchEvent(e);
    }
    public void running(boolean on){
        running=on;drive.running(on&&page!=2&&getVisibility()==VISIBLE);
        boolean motion=on&&page==2&&store.getBoolean("motion",true);
        photo.running(motion);
        updateSpectrum();
        touchCover();
    }
    public int pageIndex(){return page;}
    public boolean seeking(){return music.dragging();}
    public boolean draggingApps(){return strip.dragging();}
    public boolean touchingPlayer(){return music.tracking();}
    public void setPage(int index,boolean animate){
        if(index<0||index>2)index=0;
        if(page==index)return;
        if(animate&&prefs.getHomeLock()){
            android.widget.Toast.makeText(getContext(),"主页已锁定，长按空白处或车模可解锁",0).show();return;
        }
        dismissMenu();
        page=index;bar=true;
        sync();
        if(animate&&page!=2){drive.setTranslationY(9);drive.animate().translationY(0).setDuration(180).start();}
        if(actions!=null)actions.onPageChanged(page);
    }
    public void togglePage(){setPage((page+1)%3,true);}
    public void setCover(String path){
        store.edit().putString("cover",path).apply();bar=true;sync();
    }
    private void sync(){
        if(page<0)return;
        boolean cover=page==2;
        migrateAppearance();
        boolean day=store.getBoolean("sharedLight",true);
        art.theme(day);
        boolean shown=!cover||bar;
        String source="";
        if(cover){
            source=store.getString("cover", "");
            // Old asset names and unavailable imports fall back to the new cover.
            if(source.startsWith("/") ? !new File(source).isFile() : BuiltinWallpaper.find(source)==null)
                source=BuiltinWallpaper.LOL.file;
        }
        header.setContentDescription(cover?"显示或收起底栏":"桌面显示选项");
        indicators.setVisibility(cover?GONE:VISIBLE);
        glass.strength(frost());
        glass.set(page,day,bar,source,cover?null:custom,cover?null:wallpaper,cover?0:revision);
        drive.setVisibility(cover?GONE:VISIBLE);
        drive.configure(page==1,store.getBoolean("metrics",true));running(running);
        forecast.expanded=page==0;forecast.setVisibility(cover?GONE:VISIBLE);
        music.setVisibility(shown?VISIBLE:GONE);music.configure(page);
        strip.setVisibility(shown?VISIBLE:GONE);strip.configure(page,art.ink);
        header.refresh();refresh();requestLayout();
    }
    int coverRhythm(){return coverRhythm;}
    void setCoverRhythm(int value){
        coverRhythm=CoverRhythm.preference(value);
        store.edit().putInt("coverRhythm",coverRhythm).apply();
        updateSpectrum();
    }
    private void updateSpectrum(){
        spectrum.active(running&&page>=0&&getVisibility()==VISIBLE,
                page==2?coverRhythm:CoverRhythm.CARD,hub.now);
    }
    public void refresh(){
        updateSpectrum();
        drive.refresh();music.invalidate();forecast.refresh();header.invalidate();
        indicators.refresh();inner.refresh();sheet.refresh();
    }
    public void updateClock(String time,String date,String week){
        inner.setClock(time,date+" "+week);
        if(!time.equals(header.clock)||!(date+"   "+week).equals(header.date)){
            header.clock=time;header.date=date+"   "+week;header.refresh();
        }
    }
    private static int exact(int v){return MeasureSpec.makeMeasureSpec(Math.max(0,v),MeasureSpec.EXACTLY);}
    private static void measureBox(View view,CockpitLayout.Box box){
        if(view.getVisibility()!=GONE)view.measure(exact(box.w),exact(box.h));
    }
    private static void place(View view,CockpitLayout.Box b){
        if(view.getVisibility()!=GONE)view.layout(b.x,b.y,b.right(),b.bottom());
    }
    protected void onMeasure(int ws,int hs){
        int w=MeasureSpec.getSize(ws),h=MeasureSpec.getSize(hs);
        layout.fit(page,w,h);
        photo.measure(exact(w),exact(h));glass.measure(exact(w),exact(h));
        if(hasMenu())menu.measure(exact(w),exact(h));
        if(page!=2)indicators.measure(MeasureSpec.makeMeasureSpec(260,MeasureSpec.AT_MOST),exact(layout.status));
        header.measure(exact(page==2?w:340),exact(page==2?(bar?layout.dock.y:h):layout.status));
        measureBox(drive,layout.car);measureBox(music,layout.audio);measureBox(forecast,layout.weather);
        if(page==2)CoverRhythm.place(rhythmBox,w,h,header.right);
        measureBox(spectrum,page==2?rhythmBox:layout.audio);
        int start=page==2?layout.audio.right()+20:layout.dock.x;
        if(strip.getVisibility()!=GONE)strip.measure(exact(layout.dock.right()-start),exact(layout.dock.h));
        setMeasuredDimension(w,h);
    }
    protected void onLayout(boolean changed,int l,int t,int r,int b){
        photo.layout(0,0,r-l,b-t);glass.layout(0,0,r-l,b-t);
        if(hasMenu())menu.layout(0,0,r-l,b-t);
        place(drive,layout.car);place(forecast,layout.weather);place(music,layout.audio);
        place(spectrum,page==2?rhythmBox:layout.audio);
        int start=page==2?layout.audio.right()+20:layout.dock.x;
        if(strip.getVisibility()!=GONE)strip.layout(start,layout.dock.y,layout.dock.right(),layout.dock.bottom());
        header.layout(0,0,header.getMeasuredWidth(),header.getMeasuredHeight());
        if(page!=2)indicators.layout(r-l-12-indicators.getMeasuredWidth(),0,r-l-12,layout.status);
    }
    private void toggle(String key,boolean def){
        store.edit().putBoolean(key,!store.getBoolean(key,def)).apply();sync();
    }
    private void chooseCard(){
        final boolean selected=forecast.weatherSelected();
        menu.show("卡片内容",new String[]{"日历","天气","天气城市"},1,selected?1:0,new HomeMenu.Icons(){
            public android.graphics.drawable.Drawable get(int i){
                String calendar="M6 5H18C20 5 21 6 21 8V18C21 20 20 21 18 21H6C4 21 3 20 3 18V8C3 6 4 5 6 5Z M8 3V7 M16 3V7 M3 10H21 M8 15H9 M14 15H15";
                return new CockpitArt.Glyph(i==0?calendar:i==1?StatusBar.SUN:StatusBar.GPS,0xffeaf5ff,false);
            }
        },new HomeMenu.Pick(){
            public void select(int i){
                if(i==2){cities();return;}
                boolean weather=i==1;
                forecast.selectWeather(weather);
                if(!weather)return;
                if(!hub.weather.online){
                    android.widget.Toast.makeText(getContext(),"当前离线，天气可用时会在日历上提示",0).show();
                }else if(!hub.weather.usable()){
                    android.widget.Toast.makeText(getContext(),"正在获取天气…",0).show();
                    if(!hub.weather.loading)actions.onWeatherRefresh();
                }
            }
        });
    }
    private void cities(){
        final String[][] list=WeatherCities.LIST;
        String[] titles=new String[list.length+1];
        titles[0]="自动定位";
        int code=prefs.getWeatherManualAdcode(),selected=code==0?0:-1;
        for(int i=0;i<list.length;i++){
            titles[i+1]=list[i][0];
            if(Integer.parseInt(list[i][1])==code)selected=i+1;
        }
        menu.show("天气城市",titles,6,selected,new HomeMenu.Pick(){
            public void select(int i){
                if(hub.weather()==null)return;
                hub.weather().setManualCity(i==0?0:Integer.parseInt(list[i-1][1]),i==0?"":list[i-1][0]);
                forecast.invalidate();
            }
        });
    }
    public void modes(){sheet.show(ControlSheet.MODES);}
    void options(){
        if(page==2&&!bar){bar=true;sync();}
        sheet.show(ControlSheet.APPEARANCE);
    }
    void wallpaperMenu(){
        if(page!=2){actions.onOpenWallpaper();return;}
        coverWallpaperMenu();
    }
    public void coverWallpaperMenu(){
        final ArrayList<String> images=prefs.getWallpaperList();
        final BuiltinWallpaper[] choices=BuiltinWallpaper.values();
        ArrayList<String> labels=new ArrayList<String>();
        for(BuiltinWallpaper item:choices)labels.add(item.label);
        labels.add("从本机或 U 盘导入…");
        for(String path:images)labels.add(new File(path).getName());
        String current=store.getString("cover","");
        int chosen=current.startsWith("/")&&images.contains(current)?images.indexOf(current)+choices.length+1:0;
        menu.show("封面壁纸",labels.toArray(new String[0]),1,chosen,new HomeMenu.Pick(){
            public void select(int n){
                if(n==choices.length)actions.onPickCover();
                else if(n<choices.length)setCover(choices[n].file);
                else setCover(images.get(n-choices.length-1));
            }
        });
    }
    private final class Header extends View {
        String clock="",date="",fullDate="";
        private boolean right;
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        Header(Context c){
            super(c);setContentDescription("桌面显示选项");
        }
        void refresh(){
            right=store.getBoolean("right",false);
            String text=new SimpleDateFormat("EEEE  /  MM.dd",Locale.ENGLISH).format(new Date()).toUpperCase(Locale.ENGLISH);
            fullDate=text.replace("  /  ","   /   ");
            invalidate();
        }
        protected void onDraw(Canvas c){
            int width=getWidth(),h=HomeScreen.this.getHeight();
            if(page==2){
                float x=CoverRhythm.clockX(width,right),y=CoverRhythm.clockY(h);
                art.text.setShadowLayer(6,1,2,0x86000000);
                art.number(c,fullDate,x+7,y-114,20,0xfffffaf1,false);
                art.number(c,clock,x,y-8,145,0xfffff6ec,false);
                DataHub.Weather w=hub.weather;
                if(w.usable())art.type(c,w.city+"    ·    "+w.text+"    "+w.temp+"°",x+8,y+114,23,Color.WHITE,false,460);
                art.text.clearShadowLayer();
            }else{
                art.number(c,clock,28,28,23,Color.WHITE,false);
                p.setColor(0x77ffffff);p.setStrokeWidth(1);
                c.drawLine(112,11,112,45,p);
                art.type(c,date,128,28,20,Color.WHITE,false,375);
            }
        }
    }
}
