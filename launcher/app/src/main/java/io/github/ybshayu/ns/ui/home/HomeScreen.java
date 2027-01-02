package io.github.ybshayu.ns.ui.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.view.*;
import android.widget.FrameLayout;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.*;

import io.github.ybshayu.ns.data.*;

/** Three responsive compositions. Only one copy of each panel is alive. */
public final class HomeScreen extends FrameLayout {
    public interface Listener {
        void onToggleDayNight();
        void onHomeLockChanged(boolean locked);
        void onBlankScreen();
        boolean onToggle(int which, boolean on, Runnable rejected);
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
    private final CoverDock dockPull=new CoverDock();
    private final ValueAnimator slide=ValueAnimator.ofFloat(0f,1f);
    private float dockAmount=1;
    private final Runnable hideBar=new Runnable(){
        public void run(){
            if(page==2&&bar&&!listening&&running&&!pinning&&!hasMenu()&&!music.tracking()
                    &&!press.active&&!dockPull.armed&&!strip.dragging())slideDock(false);
        }
    };
    private final DriveView drive;
    private final NowPlaying music;
    private final ListeningView player;
    private final ModeNotice modeNotice;
    private final CoverPress press=new CoverPress();
    private final int slop;
    private boolean listening;
    private DataHub.Music seekSource;
    private int seekRevision;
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
    private String wallpaperName="", coverName="";
    Listener actions;

    public HomeScreen(Context c,AppRepo repo,Prefs prefs,StatusBar inner){
        super(c);this.prefs=prefs;this.inner=inner;
        store=c.getSharedPreferences("cockpit",Context.MODE_PRIVATE);
        coverRhythm=CoverRhythm.preference(store.getInt("coverRhythm",CoverRhythm.WAVE));
        hub=DataHub.get(c);art=new CockpitArt(c);
        inner.clockFace(art.bold);
        photo=new CoverPhoto(c);addView(photo);
        glass=new GlassLayer(c,layout,photo);
        player=new ListeningView(c,art,hub,glass);addView(player);addView(glass);
        slop=Math.max(12,ViewConfiguration.get(c).getScaledTouchSlop());
        player.style=store.getInt("playerStyle",ListeningLayout.STARS);
        if(player.style<0||player.style>=ListeningLayout.STYLES.length)player.style=ListeningLayout.STARS;
        drive=new DriveView(c,art,hub);addView(drive);
        forecast=new ForecastView(c,art,hub,store);addView(forecast);
        music=new NowPlaying(c,art,hub,this);addView(music);
        spectrum=new SpectrumView(c,art,music);addView(spectrum);
        strip=new AppStrip(c,this,repo,prefs,store);addView(strip);
        slide.addUpdateListener(new ValueAnimator.AnimatorUpdateListener(){
            public void onAnimationUpdate(ValueAnimator a){positionDock((Float)a.getAnimatedValue());}
        });
        header=new Header(c);addView(header);
        menu=new HomeMenu(c,this);addView(menu);
        sheet=new ControlSheet(c,this,prefs,store);
        indicators=new StatusBar.Indicators(c);addView(indicators);
        indicators.setOnClickListener(new OnClickListener(){public void onClick(View v){controls();}});
        modeNotice=new ModeNotice(c);addView(modeNotice);
        menu.bringToFront();
        OnLongClickListener menu=new OnLongClickListener(){
            public boolean onLongClick(View v){if(page!=2&&isShown())options();return true;}
        };
        header.setOnLongClickListener(menu);drive.setOnLongClickListener(menu);
        header.setOnClickListener(new OnClickListener(){public void onClick(View v){
            if(page!=2)options();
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
    public void loadingWallpaper(String file){glass.loadingWallpaper(file);}
    public void wallpaper(Bitmap picture,View underlay,String decodedName){
        photo.underlay(underlay);
        if(custom==picture&&wallpaperName.equals(decodedName))return;
        custom=picture;wallpaperName=decodedName;revision++;
        if(page>=0)syncGlass();
    }
    private void syncGlass(){
        // When both layouts use the same file the cover can use the exact same pixels.
        boolean shared=page!=2||wallpaperName.equals(coverName);
        glass.set(page,art.light,coverName,shared?custom:null,shared?revision:0);
    }
    public void refreshApps(){strip.onAppsChanged();}
    public void openMusic(){strip.openMusic();}
    public boolean idlePowerampTarget(){
        return !hub.powerampSelected()&&!hub.carTrack()&&MusicTarget.POWERAMP.equals(strip.musicTarget());
    }
    void choosePlayer(){if(!hasMenu())strip.choosePlayer();}
    public boolean hasMenu(){return sheet.open()||menu.getVisibility()==VISIBLE;}
    public boolean dismissMenu(){return sheet.close()||menu.close();}
    public void attachControls(FrameLayout stage){
        stage.addView(sheet,new FrameLayout.LayoutParams(-1,-1));
    }
    public void attachDrawer(ViewGroup apps){glass.attachDrawer(apps);}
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
        if(active&&page==2){
            closePlayer();
            snapDock(true);
        }
        touchCover();
    }
    // The wallpaper stays put. Only the cached glass, pinned apps and music controls move.
    private void positionDock(float amount){
        dockAmount=amount;
        glass.dockAmount(amount);
        int visibility=listening?GONE:amount>0?VISIBLE:INVISIBLE;
        strip.setVisibility(visibility);
        music.setVisibility(visibility);
        float dy=(1-amount)*Math.max(0,getHeight()-layout.dock.y);
        strip.setTranslationY(dy);music.setTranslationY(dy);
    }
    private void snapDock(boolean show){
        slide.cancel();dockPull.reset();
        bar=page!=2||(!listening&&show);
        positionDock(bar?1:0);
    }
    private void slideDock(boolean show){
        if(page!=2||listening)return;
        slide.cancel();
        bar=show;
        float end=show?1:0;
        if(dockAmount==end){touchCover();return;}
        slide.setFloatValues(dockAmount,end);
        slide.setDuration(120+Math.round((show?180:125)*Math.abs(end-dockAmount)));
        slide.setInterpolator(show?new android.view.animation.DecelerateInterpolator(1.8f):
                new android.view.animation.AccelerateDecelerateInterpolator());
        slide.start();
        touchCover();
    }
    private void enterCover(){
        if(page!=2||listening||!running||pinning)return;
        snapDock(false);
        slideDock(true);
    }
    void touchCover(){
        removeCallbacks(hideBar);
        if(page==2&&bar&&!listening&&running&&!pinning&&store.getBoolean("autoHide",true)&&!hasMenu())
            postDelayed(hideBar,CoverDock.HIDE_MS);
    }
    @Override protected void onDetachedFromWindow(){
        slide.cancel();dockPull.reset();cancelCover();removeCallbacks(hideBar);super.onDetachedFromWindow();
    }
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(!focused){cancelCover();snapDock(bar);removeCallbacks(hideBar);}
        else touchCover();
    }
    private final Runnable holdCover=new Runnable(){
        public void run(){
            if(!running||page!=2||!isShown()||!hasWindowFocus()||hasMenu()||pinning||!press.hold())return;
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            player.touch(0,-1);
            listening=!listening;bar=!listening;sync();enterCover();
        }
    };
    private void cancelCover(){
        removeCallbacks(holdCover);press.reset();seekSource=null;player.touch(0,-1);
    }
    public boolean ownsPlayerGesture(){return listening||press.held||dockPull.dragging;}
    public boolean closePlayer(){
        if(!listening)return false;
        dismissMenu();
        cancelCover();listening=false;bar=true;sync();enterCover();return true;
    }
    private void chooseStyle(){
        menu.show("播放页样式",ListeningLayout.STYLES,3,player.style,new HomeMenu.Icons(){
            final String[] glyph={
                    "M4 5H20V19H4Z M8 10H16 M8 14H13",
                    "M3 10V14 M8 5V19 M13 8V16 M18 3V21 M22 10V14",
                    "M10 3L12 10L19 12L12 14L10 21L8 14L2 12L8 10Z M19 2V8 M16 5H22"};
            public android.graphics.drawable.Drawable get(int i){
                return new CockpitArt.Glyph(glyph[i],0xffecf5ff,false);
            }
        },new HomeMenu.Pick(){
            public void select(int i){
                player.style=i;store.edit().putInt("playerStyle",i).apply();
                player.invalidate();updateSpectrum();
            }
        });
    }
    private boolean validSeek(){
        return seekSource!=null&&seekSource==hub.now&&seekSource.trackRevision==seekRevision&&hub.canSeek();
    }
    private int coverTarget(float x,float y){
        if(!listening)return ListeningLayout.NONE;
        int key=player.box.target(x,y);
        if(key==ListeningLayout.SEEK&&hub.carTrack()
                ||key==ListeningLayout.PLAY&&hub.radioSelected())return ListeningLayout.NONE;
        if(key==ListeningLayout.WAVE&&!spectrum.hasWave())return ListeningLayout.NONE;
        return key;
    }
    void cycleMode(boolean shuffle){
        PlaybackModes state=hub.playbackModes();
        if(state==null||hasMenu())return;
        modeNotice.watch(state,shuffle);
        if(!hub.cyclePlaybackMode(shuffle))modeNotice.failed();
    }
    private void coverAction(int action,float x){
        switch(action){
            case ListeningLayout.TOGGLE_TOOLS:player.toggleTools();break;
            case ListeningLayout.STYLE:chooseStyle();break;
            case ListeningLayout.WAVE:
                if(spectrum.hasWave())chooseStyle();
                break;
            case ListeningLayout.BACK:closePlayer();break;
            case ListeningLayout.ALBUM:openMusic();break;
            case ListeningLayout.REPEAT:case ListeningLayout.SHUFFLE:
                cycleMode(action==ListeningLayout.SHUFFLE);break;
            case ListeningLayout.PLAY:actions.onMusicToggle();break;
            case ListeningLayout.PREV:actions.onMusicPrev();break;
            case ListeningLayout.NEXT:actions.onMusicNext();break;
            case ListeningLayout.SEEK:if(validSeek())actions.onSeek(player.box.ratio(x));break;
        }
    }
    private boolean pullDock(MotionEvent e){
        if(!dockPull.armed)return false;
        int event=e.getActionMasked();
        if(event==MotionEvent.ACTION_POINTER_DOWN||event==MotionEvent.ACTION_CANCEL){
            boolean grabbed=dockPull.dragging;
            dockPull.reset();
            if(grabbed)slideDock(bar);
            return grabbed;
        }
        if(event!=MotionEvent.ACTION_MOVE&&event!=MotionEvent.ACTION_UP)return false;
        if(strip.dragging()||hasMenu()||pinning||music.choosingPlayer()||press.held){
            dockPull.reset();return false;
        }
        boolean grabbed=dockPull.dragging;
        if(!dockPull.move(e.getX(),e.getY())){
            if(event==MotionEvent.ACTION_UP)dockPull.reset();
            return false;
        }
        if(!grabbed){
            // Cancel any pending app launch or transport tap before moving the dock.
            slide.cancel();
            if(!press.active){
                MotionEvent cancel=MotionEvent.obtain(e);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                try{super.dispatchTouchEvent(cancel);}finally{cancel.recycle();}
            }
            cancelCover();
        }
        if(event==MotionEvent.ACTION_UP){
            boolean show=dockPull.settle(e.getY());
            dockPull.reset();slideDock(show);
        }else positionDock(dockPull.amount(e.getY()));
        return true;
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        if(page==2){
            int event=e.getActionMasked();
            float x=e.getX(),y=e.getY();
            // The full glass rectangle, including dividers, belongs to the dock.
            if(event==MotionEvent.ACTION_DOWN){
                removeCallbacks(hideBar);cancelCover();
                dockPull.reset();
                if(!pinning&&!hasMenu()&&!listening){
                    if(slide.isRunning()&&y>=layout.dock.y) snapDock(bar);
                    dockPull.start(x,y,getHeight(),layout.dock.y,dockAmount,slop);
                }
                if(!pinning&&!hasMenu()&&!ListeningLayout.inDock(layout.dock,!listening&&dockAmount>0,x,y)){
                    int key=coverTarget(x,y);
                    if(key==ListeningLayout.SEEK&&hub.canSeek()){
                        seekSource=hub.now;seekRevision=seekSource.trackRevision;
                    }else if(key==ListeningLayout.SEEK)key=CoverPress.IGNORE;
                    press.start(listening,x,y,key,slop);
                    player.touch(key,-1);
                    postDelayed(holdCover,ViewConfiguration.getLongPressTimeout());
                    return true;
                }
            }else if(pullDock(e))return true;
            else if(press.active){
                if(event==MotionEvent.ACTION_CANCEL||event==MotionEvent.ACTION_POINTER_DOWN){
                    cancelCover();touchCover();
                }else if(event==MotionEvent.ACTION_MOVE&&!press.held){
                    press.move(x,y);
                    if(press.moved){
                        removeCallbacks(holdCover);
                        player.touch(0,press.seeking()&&validSeek()?player.box.ratio(x):-1);
                    }
                }else if(event==MotionEvent.ACTION_UP){
                    removeCallbacks(holdCover);
                    int command=press.finish(x,y,coverTarget(x,y));
                    player.touch(0,-1);
                    coverAction(command,x);seekSource=null;touchCover();
                }
                return true;
            }else if(event==MotionEvent.ACTION_UP||event==MotionEvent.ACTION_CANCEL)touchCover();
        }
        return super.dispatchTouchEvent(e)||dockPull.armed;
    }
    public void releaseIdleImages(){
        drive.releaseIfIdle();
        glass.releaseIdleTiles(!running||listening);
    }
    public void running(boolean on){
        if(!on){modeNotice.clear();cancelCover();snapDock(bar);}
        else if(!running&&page==2&&!listening)snapDock(true);
        running=on;drive.running(on&&page!=2&&getVisibility()==VISIBLE);
        player.running(on&&listening);
        boolean motion=on&&page==2&&!listening&&store.getBoolean("motion",true);
        photo.running(motion,on&&page==2&&!listening);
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
        cancelCover();listening=false;page=index;bar=true;
        sync();
        if(animate)enterCover();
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
        String source="";
        if(cover){
            source=store.getString("cover", "");
            // Old asset names and unavailable imports fall back to the new cover.
            if(!source.startsWith("/")&&BuiltinWallpaper.find(source)==null)
                source=BuiltinWallpaper.LOL.file;
        }
        header.setContentDescription(cover?"从底部上滑显示底栏，下滑收起，长按进入播放页":"桌面显示选项");
        header.setVisibility(listening?GONE:VISIBLE);
        header.setClickable(!cover);header.setLongClickable(!cover);
        player.setVisibility(listening?VISIBLE:GONE);
        photo.setVisibility(listening?INVISIBLE:VISIBLE);
        indicators.setVisibility(cover?GONE:VISIBLE);
        glass.strength(frost());
        coverName=source;
        syncGlass();
        snapDock(bar);
        drive.setVisibility(cover?GONE:VISIBLE);
        drive.configure(page==1,store.getBoolean("metrics",true));running(running);
        forecast.expanded=page==0;forecast.setVisibility(cover?GONE:VISIBLE);
        music.configure(page);
        strip.configure(page,art.ink);
        header.refresh();refresh();requestLayout();
    }
    int coverRhythm(){return coverRhythm;}
    void setCoverRhythm(int value){
        coverRhythm=CoverRhythm.preference(value);
        store.edit().putInt("coverRhythm",coverRhythm).apply();
        updateSpectrum();
    }
    private void updateSpectrum(){
        spectrum.listening(listening?player.box:null,player.style);
        int style=page==2?coverRhythm:CoverRhythm.CARD;
        if(listening)style=player.style==ListeningLayout.SIMPLE?CoverRhythm.OFF:
                player.style==ListeningLayout.DESKTOP?CoverRhythm.BARS:CoverRhythm.WAVE;
        spectrum.active(running&&page>=0&&getVisibility()==VISIBLE,style,hub.now);
    }
    // Recover a missed repaint after a pause, without redrawing unchanged controls.
    private int lastShuffle=-1,lastRepeat=-1;
    private DataHub.Music lastSong;
    private long lastDuration;
    private int lastRevision,lastProgress;
    private boolean lastPlaying;
    private String lastTitle,lastArtist;
    public boolean playbackChanged(){
        DataHub.Music m=hub.now;
        PlaybackModes state=hub.playbackModes();
        return lastShuffle!=(state==null?-1:state.revision(true))
                ||lastRepeat!=(state==null?-1:state.revision(false))
                ||m!=lastSong||m.trackRevision!=lastRevision||m.playing!=lastPlaying
                ||m.durationMs!=lastDuration||!android.text.TextUtils.equals(m.title,lastTitle)
                ||!android.text.TextUtils.equals(m.artist,lastArtist)
                ||((page!=2||listening)&&m.progressSec()!=lastProgress);
    }
    public void refresh(){refresh(UiUpdates.ALL);}
    public void refresh(int fields){
        boolean visible=getVisibility()==VISIBLE;
        if((fields&UiUpdates.STATUS)!=0){
            if(!visible)inner.refresh();
            else if(page!=2)indicators.refresh();
            sheet.refresh();
        }
        if(!visible)return;
        if((fields&UiUpdates.ROAD)!=0&&page!=2)drive.refresh();
        if((fields&UiUpdates.WEATHER)!=0){
            if(page!=2)forecast.refresh();
            else if(!listening)header.invalidate();
        }
        if((fields&UiUpdates.MUSIC)==0)return;
        DataHub.Music m=hub.now;
        PlaybackModes state=hub.playbackModes();
        if(state!=null)PowerampGlyphs.prepare(music,player);
        lastShuffle=state==null?-1:state.revision(true);
        lastRepeat=state==null?-1:state.revision(false);
        modeNotice.sync(state);
        if(page==2&&layout.coverModes!=(state!=null))requestLayout();
        lastSong=m;lastDuration=m.durationMs;lastRevision=m.trackRevision;
        lastPlaying=m.playing;lastProgress=m.progressSec();lastTitle=m.title;lastArtist=m.artist;
        if(press.seeking()&&!validSeek())player.touch(0,-1);
        if(listening)player.refresh(header.clock);
        else if(music.getVisibility()==VISIBLE)music.invalidate();
        updateSpectrum();
    }
    public void updateClock(String time,String date,String week){
        if(!time.equals(header.clock)||!(date+"   "+week).equals(header.date)){
            header.clock=time;header.date=date+"   "+week;
            inner.setClock(time,header.date);header.refresh();
            player.refresh(time);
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
        layout.fit(page,w,h,hub.playbackModes()!=null);
        photo.measure(exact(w),exact(h));glass.measure(exact(w),exact(h));
        modeNotice.measure(exact(ModeNotice.WIDTH),exact(ModeNotice.HEIGHT));
        if(hasMenu())menu.measure(exact(w),exact(h));
        if(page!=2)indicators.measure(MeasureSpec.makeMeasureSpec(260,MeasureSpec.AT_MOST),exact(layout.status));
        header.measure(exact(page==2?w:340),exact(page==2?h:layout.status));
        measureBox(drive,layout.car);measureBox(music,layout.audio);measureBox(forecast,layout.weather);
        if(listening){
            player.measure(exact(w),exact(h));
            player.arrange(w,h);
            rhythmBox.set(0,0,w,player.box.screenBottom);
        }else if(page==2)CoverRhythm.place(rhythmBox,w,h,header.right);
        measureBox(spectrum,page==2?rhythmBox:layout.audio);
        int start=page==2&&!listening?layout.audio.right()+20:layout.dock.x;
        if(strip.getVisibility()!=GONE)strip.measure(exact(layout.dock.right()-start),exact(layout.dock.h));
        setMeasuredDimension(w,h);
    }
    protected void onLayout(boolean changed,int l,int t,int r,int b){
        photo.layout(0,0,r-l,b-t);glass.layout(0,0,r-l,b-t);
        if(listening)player.layout(0,0,r-l,b-t);
        int nx=(r-l-ModeNotice.WIDTH)/2;
        modeNotice.layout(nx,8,nx+ModeNotice.WIDTH,8+ModeNotice.HEIGHT);
        if(hasMenu())menu.layout(0,0,r-l,b-t);
        place(drive,layout.car);place(forecast,layout.weather);place(music,layout.audio);
        place(spectrum,page==2?rhythmBox:layout.audio);
        int start=page==2&&!listening?layout.audio.right()+20:layout.dock.x;
        if(strip.getVisibility()!=GONE)strip.layout(start,layout.dock.y,layout.dock.right(),layout.dock.bottom());
        if(page==2&&!listening)positionDock(dockAmount);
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
                if(hub.weather.networkKnown&&!hub.weather.online){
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
        titles[0]="IP 估算";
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
        if(page==2)return;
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
        private String formattedDate;
        Header(Context c){
            super(c);setContentDescription("桌面显示选项");
        }
        void refresh(){
            right=store.getBoolean("right",false);
            if(page==2&&!date.equals(formattedDate)){
                formattedDate=date;
                fullDate=new SimpleDateFormat("EEEE   /   MM.dd",Locale.ENGLISH)
                        .format(new Date()).toUpperCase(Locale.ENGLISH);
            }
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
                if(w.usable())art.type(c,w.city+"    ·    "+w.text+"    "+w.temp+"°    "+w.ageLabel(),x+8,y+114,23,Color.WHITE,false,460);
                art.text.clearShadowLayer();
            }else{
                inner.drawHomeClock(c);
            }
        }
    }
}
