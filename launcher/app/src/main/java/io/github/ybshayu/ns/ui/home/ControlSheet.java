package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.*;
import io.github.ybshayu.ns.data.DataHub;
import io.github.ybshayu.ns.data.Prefs;
import io.github.ybshayu.ns.data.RkPlatform;
import io.github.ybshayu.ns.ui.IconPaths;
import io.github.ybshayu.ns.ui.Ui;

/** Settings drawn in the same logical units and hit targets as the launcher. */
final class ControlSheet extends FrameLayout {
    static final int CONNECTIONS=1, APPEARANCE=2, MODES=3;
    private static final int WHITE=0xfff5f9ff;
    private boolean light;
    private int ink,soft,accent,rowTint,pressed;
    private static final String SCREEN="M5 3H19A3 3 0 0 1 22 6V14A3 3 0 0 1 19 17H5A3 3 0 0 1 2 14V6A3 3 0 0 1 5 3Z M8 21H16 M10 3V17 M10 10H22";
    private static final String LOCK="M5 10H19V21H5Z M8 10V7A4 4 0 1 1 16 7V10 M12 14V17";
    private static final String POWER="M12 2V12 M6.5 5.5A9 9 0 1 0 17.5 5.5";
    private static final String ARROW="M9 6L15 12L9 18";
    private final HomeScreen home;
    private final DataHub hub;
    private final SharedPreferences store;
    private final Prefs prefs;
    private final LinearLayout content;
    private final Toggle[] switches=new Toggle[2];
    private final TextView[] states=new TextView[2];
    private TextView source;
    private final long[] pending=new long[2];
    private final boolean[] targets=new boolean[2];
    private final Context ctx;
    private int mode;
    private final Runnable timeout=new Runnable(){public void run(){refresh();}};

    ControlSheet(Context c, HomeScreen home, Prefs prefs,SharedPreferences store){
        super(c);this.home=home;this.prefs=prefs;this.store=store;ctx=c;hub=DataHub.get(c);
        setBackgroundColor(0x82030b19);
        setVisibility(GONE);
        setOnClickListener(new OnClickListener(){public void onClick(View v){close();}});
        content=Ui.col(c);content.setClickable(true);
        addView(content);
        content.setBackground(home.controlGlass());content.setPadding(22,12,22,20);
    }
    private void render(){
        light=home.light();
        ink=light?0xff132440:WHITE;
        soft=light?0xff425c7b:0xffc2d5ea;
        accent=light?0xff075ebc:0xff8ac7ff;
        rowTint=light?0x65ffffff:0x10ffffff;
        pressed=light?0x30437fca:0x2affffff;
        content.removeAllViews();
        source=null;
        home.controlGlass().invalidateSelf();
        Context c=ctx;
        LinearLayout title=row();
        String name=mode==MODES?"屏幕模式":mode==APPEARANCE?"桌面外观":"控制中心";
        TextView heading=label(name,25,ink);heading.setPadding(6,0,0,0);
        title.addView(heading,Ui.lp(0,-2,1));
        if(mode==CONNECTIONS){
            LinearLayout blank=row();blank.setGravity(Gravity.CENTER);
            blank.setBackground(HomeMenu.feedback(light?0x1e1269ce:0x23a2caff,pressed,24));
            blank.addView(Ui.icon(c,POWER,23,accent),Ui.lpm(23,23,0,0,0,8,0));
            blank.addView(label("关闭屏幕",18,ink));
            blank.setContentDescription("关闭屏幕，轻触任意位置恢复");
            blank.setOnClickListener(new OnClickListener(){public void onClick(View v){
                if(close())home.actions.onBlankScreen();
            }});
            title.addView(blank,Ui.lpm(150,48,0,0,0,14,0));
        }
        FrameLayout close=new FrameLayout(c);
        close.setBackground(HomeMenu.feedback(light?0x18132440:0x18ffffff,pressed,24));
        close.setContentDescription("关闭");
        close.addView(Ui.icon(c,IconPaths.CLOSE,25,ink),Ui.flGravity(25,25,Gravity.CENTER));
        close.setOnClickListener(new OnClickListener(){public void onClick(View v){close();}});
        title.addView(close,48,48);
        content.addView(title,-1,66);
        if(mode==MODES)buildModes();else if(mode==APPEARANCE)buildAppearance();else buildConnections();
    }
    private TextView label(String s,int size,int color){
        TextView t=Ui.text(ctx,s,size,color,true);
        t.setSingleLine(true);t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);return t;
    }
    private LinearLayout row(){
        LinearLayout line=Ui.row(ctx);line.setGravity(Gravity.CENTER_VERTICAL);return line;
    }
    private void add(View v,int height){
        content.addView(v,Ui.lpm(-1,height,0,0,mode==APPEARANCE?7:9,0,0));
    }
    boolean open(){return getVisibility()==VISIBLE;}
    boolean close(){
        if(!open())return false;
        mode=0;setVisibility(GONE);removeCallbacks(timeout);home.touchCover();
        return true;
    }
    void show(int type){
        boolean entering=!open();
        mode=type;
        boolean modes=type==MODES;
        int gravity=modes?Gravity.CENTER:Gravity.RIGHT|Gravity.TOP;
        int width=modes?932:490;
        content.setLayoutParams(Ui.flpm(width,-2,gravity,0,modes?0:54,modes?0:22,0));
        render();
        setVisibility(VISIBLE);bringToFront();
        if(entering){
            content.setTranslationY(-10);content.animate().translationY(0).setDuration(160).start();
        }
        refresh();
    }
    private LinearLayout line(String icon,String text){
        LinearLayout r=row();r.setPadding(16,0,16,0);
        r.setBackground(HomeMenu.feedback(rowTint,pressed,16));
        r.addView(Ui.icon(ctx,icon,25,soft),Ui.lpm(25,25,0,0,0,14,0));
        r.addView(label(text,19,ink),Ui.lp(0,-2,1));return r;
    }
    private void toggleRow(String icon,String text,final String key,boolean on){
        LinearLayout line=line(icon,text);
        final Toggle t=new Toggle(ctx);t.check(on);
        line.addView(t,54,31);
        line.setContentDescription(text);
        line.setOnClickListener(new OnClickListener(){public void onClick(View v){
            boolean next=!t.on;t.check(next);
            if(key.equals("lock")){
                prefs.setHomeLock(next);home.actions.onHomeLockChanged(next);
            }else{
                String k=key.startsWith("show.")?key.substring(5):key;
                store.edit().putBoolean(k,next).apply();
                if(key.startsWith("show."))home.refresh();else home.applyAppearance();
            }
        }});
        add(line,mode==APPEARANCE?52:56);
    }
    private void buildConnections(){
        LinearLayout pair=row();
        for(int i=0;i<2;i++){
            final int id=i;
            final String name=i==0?"Wi-Fi":"蓝牙";
            LinearLayout card=Ui.col(ctx);card.setPadding(14,10,12,10);
            card.setBackground(HomeMenu.round(light?0x8cffffff:0x19ffffff,20));
            LinearLayout head=row();
            head.addView(Ui.icon(ctx,i==0?IconPaths.WIFI:IconPaths.BT,32,accent),32,32);
            head.addView(Ui.spacer(ctx));
            final Toggle toggle=new Toggle(ctx);switches[i]=toggle;
            FrameLayout hit=new FrameLayout(ctx);
            hit.setContentDescription(name+"开关");
            hit.addView(toggle,Ui.flGravity(54,31,Gravity.CENTER));
            hit.setOnClickListener(new OnClickListener(){public void onClick(View v){
                if(pending[id]>SystemClock.elapsedRealtime())return;
                targets[id]=!toggle.on;
                pending[id]=SystemClock.elapsedRealtime()+5000;
                final long deadline=pending[id];
                if(!home.actions.onToggle(id,targets[id],new Runnable(){
                    public void run(){
                        if(pending[id]!=deadline)return;
                        pending[id]=0;
                        refresh();
                    }
                }))pending[id]=0;
                refresh();postDelayed(timeout,5100);
            }});
            final boolean original=id==1&&RkPlatform.supported();
            if(!original)head.addView(hit,72,52);
            card.addView(head,-1,52);
            LinearLayout details=row();details.setBackground(HomeMenu.feedback(0,pressed,10));
            LinearLayout words=Ui.col(ctx);words.setGravity(Gravity.CENTER_VERTICAL);
            words.addView(label(name,22,ink),-1,30);
            states[id]=label("",16,soft);words.addView(states[id],-1,25);
            details.addView(words,Ui.lp(0,-1,1));
            details.addView(Ui.icon(ctx,ARROW,20,soft),20,20);
            details.setContentDescription("打开"+name+"设置");
            (original?card:details).setOnClickListener(new OnClickListener(){public void onClick(View v){
                boolean ok=id==1?RkPlatform.openBluetooth(ctx):
                        RkPlatform.open(ctx,new Intent(Settings.ACTION_WIFI_SETTINGS));
                if(ok)close();
                else Toast.makeText(ctx,"此设备未提供"+name+"设置",Toast.LENGTH_SHORT).show();
            }});
            card.addView(details,-1,64);
            pair.addView(card,Ui.lpm(0,136,1,i==0?0:12,0,0,0));
        }
        add(pair,136);
        if(RkPlatform.supported()){
            LinearLayout local=line(IconPaths.PULSE,"本机音源");
            source=label("",17,soft);
            local.addView(source,Ui.lpm(-2,-2,0,10,0,8,0));
            local.addView(Ui.icon(ctx,ARROW,18,soft),18,18);
            local.setOnClickListener(new OnClickListener(){public void onClick(View v){
                if(hub.localSource())return;
                if(!hub.useLocalSource())Toast.makeText(ctx,"原车服务暂不可切换",Toast.LENGTH_SHORT).show();
            }});
            add(local,56);
        }
        TextView group=label("状态栏图标",17,soft);group.setPadding(6,0,0,0);add(group,36);
        toggleRow(StatusBar.GPS,"定位","show.gps",store.getBoolean("gps",true));
        toggleRow(IconPaths.BT,"蓝牙","show.bt",store.getBoolean("bt",true));
        toggleRow(IconPaths.WIFI,"Wi-Fi","show.wifi",store.getBoolean("wifi",true));
        LinearLayout links=row();
        action(links,StatusBar.CONTROLS,"桌面外观",0,new OnClickListener(){public void onClick(View v){
            home.actions.onOpenHome();home.options();
        }});
        action(links,SCREEN,"屏幕模式",1,new OnClickListener(){public void onClick(View v){
            home.actions.onOpenHome();home.modes();
        }});
        add(links,64);
    }
    void refresh(){
        if(!open())return;
        if(light!=home.light())render();
        if(mode!=CONNECTIONS)return;
        if(source!=null)Ui.setText(source,hub.localSource()?"已选用":hub.carSource()+" · 点击切换");
        for(int i=0;i<2;i++){
            if(i==1&&RkPlatform.supported()){
                Ui.setText(states[i],hub.bluetoothStatus());
                continue;
            }
            boolean connected=i==1&&hub.conn.phoneConnected;
            boolean on=i==0?hub.conn.wifi:(hub.conn.bluetooth||connected);
            if(on==targets[i]||SystemClock.elapsedRealtime()>=pending[i])pending[i]=0;
            switches[i].check(on);
            String txt=connected?"已连接":on?"已开启":"已关闭";
            Ui.setText(states[i],pending[i]!=0?(targets[i]?"正在开启":"正在关闭"):txt);
        }
    }
    private void action(LinearLayout line,String icon,String text,int pos,OnClickListener listener){
        LinearLayout b=row();b.setGravity(Gravity.CENTER);
        b.setBackground(HomeMenu.feedback(light?0x1e1269ce:0x23a2caff,pressed,16));
        b.addView(Ui.icon(ctx,icon,24,accent),Ui.lpm(24,24,0,0,0,9,0));
        b.addView(label(text,18,ink));b.setOnClickListener(listener);
        line.addView(b,Ui.lpm(0,-1,1,pos==0?0:10,0,0,0));
    }
    private void buildAppearance(){
        LinearLayout themes=row();
        final View[] swatches=new View[2];
        for(int i=0;i<2;i++){
            final boolean light=i==0;
            LinearLayout sw=row();swatches[i]=sw;
            sw.setGravity(Gravity.CENTER);
            int fg=light?0xff172941:WHITE;
            sw.addView(Ui.icon(ctx,light?StatusBar.SUN:IconPaths.MOON,29,fg),Ui.lpm(29,29,0,0,0,12,0));
            sw.addView(label(light?"浅色":"深色",21,fg));
            sw.setOnClickListener(new OnClickListener(){public void onClick(View v){
                home.setLight(light);
            }});
            themes.addView(sw,Ui.lpm(0,-1,1,i==0?0:12,0,0,0));
        }
        tint(swatches,home.light());add(themes,62);
        LinearLayout strength=line(StatusBar.CONTROLS,"磨砂强度");
        final Slider slider=new Slider(ctx);
        strength.addView(slider,252,60);
        add(strength,60);
        LinearLayout bar=line(SCREEN,"导航栏图标");
        final TextView[] options=new TextView[2];
        for(int i=0;i<2;i++){
            final int count=i+5;
            TextView btn=label(CockpitLayout.dockIcons(home.pageIndex(),count)+" 格",19,ink);
            options[i]=btn;btn.setGravity(Gravity.CENTER);
            btn.setOnClickListener(new OnClickListener(){public void onClick(View v){
                home.dockSlots(count);markChoice(options,home.dockSlots()-5);
            }});
            bar.addView(btn,Ui.lpm(114,46,0,10,0,0,0));
        }
        markChoice(options,home.dockSlots()-5);add(bar,52);
        LinearLayout rhythm=line("M4 9V15 M8 5V19 M12 8V16 M16 3V21 M20 8V16","封面律动");
        final String[] names={"关闭","波形","音柱"};
        final TextView[] choices=new TextView[names.length];
        for(int i=0;i<names.length;i++){
            final int style=i;
            TextView btn=label(names[i],18,ink);
            choices[i]=btn;btn.setGravity(Gravity.CENTER);
            btn.setOnClickListener(new OnClickListener(){public void onClick(View v){
                home.setCoverRhythm(style);markChoice(choices,home.coverRhythm());
            }});
            rhythm.addView(btn,Ui.lpm(78,44,0,6,0,0,0));
        }
        markChoice(choices,home.coverRhythm());add(rhythm,52);
        toggleRow(IconPaths.IMG,"壁纸动效","motion",store.getBoolean("motion",true));
        toggleRow("M5 10L12 17L19 10 M3 4H21","自动收起底栏","autoHide",store.getBoolean("autoHide",true));
        toggleRow(SCREEN,"时钟靠右","right",store.getBoolean("right",false));
        toggleRow(LOCK,"锁定主页","lock",prefs.getHomeLock());
        LinearLayout line=row();
        action(line,IconPaths.IMG,"壁纸",0,new OnClickListener(){public void onClick(View v){close();home.wallpaperMenu();}});
        action(line,IconPaths.GEAR,"设置",1,new OnClickListener(){public void onClick(View v){close();home.actions.onOpenSettings();}});
        add(line,52);
    }
    private void markChoice(TextView[] options,int selected){
        for(int i=0;i<options.length;i++){
            boolean active=i==selected;
            options[i].setSelected(active);
            options[i].setTextColor(active?WHITE:ink);
            options[i].setBackground(HomeMenu.feedback(active?0xff276ac0:light?0x14132440:0x18ffffff,0xff4489d6,15));
        }
    }
    private void tint(View[] buttons,boolean light){
        for(int i=0;i<buttons.length;i++){
            boolean active=light==(i==0);
            GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,i==0
                ?new int[]{0xfffcffff,0xffb5cfe7}:new int[]{0xff354a65,0xff091422});
            g.setCornerRadius(18);if(active)g.setStroke(3,0xff54afff);
            buttons[i].setSelected(active);buttons[i].setBackground(g);
        }
    }
    private void buildModes(){
        LinearLayout row=row();
        String[] labels={"日常桌面","全景座舱","极简封面"};
        for(int i=0;i<3;i++){
            final int index=i;
            boolean selected=home.pageIndex()==i;
            LinearLayout choice=Ui.col(ctx);choice.setGravity(Gravity.CENTER);
            choice.setBackground(HomeMenu.feedback(selected?0xff2766bf:rowTint,selected?0xff397dd3:pressed,20));
            choice.setSelected(selected);
            choice.addView(new Diagram(ctx,i,light&&!selected),226,132);
            TextView t=label(labels[i],20,selected?WHITE:ink);t.setGravity(Gravity.CENTER);
            choice.addView(t,-1,44);
            choice.setOnClickListener(new OnClickListener(){public void onClick(View v){
                close();home.setPage(index,false);
            }});
            row.addView(choice,Ui.lpm(0,202,1,i==0?0:14,0,0,0));
        }
        add(row,202);
    }
    private static final class Diagram extends View {
        final int mode;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF box=new RectF();
        final boolean darkInk;
        Diagram(Context c,int mode,boolean darkInk){super(c);this.mode=mode;this.darkInk=darkInk;}
        private void rect(Canvas c,float l,float t,float r,float b,int color){
            p.setColor(color);box.set(l,t,r,b);c.drawRoundRect(box,6,6,p);
        }
        protected void onDraw(Canvas c){
            int fg=darkInk?0xff496b95:0xd9edf6ff;
            int dock=darkInk?0xff97afcb:0x99e1efff;
            if(mode==0){
                rect(c,1,7,71,101,fg);rect(c,78,7,148,101,fg);rect(c,155,7,225,101,fg);
                rect(c,1,108,225,126,dock);
            }else if(mode==1){
                rect(c,1,7,21,126,dock);rect(c,28,7,147,126,fg);
                rect(c,154,7,225,63,fg);rect(c,154,70,225,126,fg);
            }else{
                rect(c,1,7,225,126, darkInk?0x19285182:0x32c7deff);
                p.setTextSize(36);p.setTypeface(Typeface.DEFAULT_BOLD);p.setColor(darkInk?fg:WHITE);
                c.drawText(android.text.format.DateFormat.format("HH:mm",System.currentTimeMillis()).toString(),15,73,p);
                rect(c,11,101,215,117,dock);
            }
        }
    }
    private final class Toggle extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF box=new RectF();
        boolean on;
        Toggle(Context c){super(c);}
        void check(boolean value){if(value!=on){on=value;setSelected(on);invalidate();}}
        protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight();float mid=h/2f;
            p.setColor(on?0xff1979e6:light?0xffa2b2c6:0x52b3c4dc);box.set(0,0,w,h);c.drawRoundRect(box,mid,mid,p);
            p.setColor(WHITE);c.drawCircle(on?w-mid:mid,mid,mid-3,p);
        }
    }
    /** Each quarter is a full touch target. Only commit the final stop on release. */
    private final class Slider extends SeekBar {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF segment=new RectF();
        private int saved;
        private boolean dragging;
        Slider(Context c){
            super(c);
            saved=GlassLayer.level(home.frost());
            setThumb(null);setProgressDrawable(new android.graphics.drawable.ColorDrawable(0));setBackground(null);
            setPadding(0,0,0,0);setMax(GlassLayer.LEVELS-1);setKeyProgressIncrement(1);
            setProgress(saved);describe(saved);
            setOnSeekBarChangeListener(new OnSeekBarChangeListener(){
                public void onStartTrackingTouch(SeekBar v){}
                public void onStopTrackingTouch(SeekBar v){}
                public void onProgressChanged(SeekBar v,int level,boolean user){
                    describe(level);
                    invalidate();
                    if(!dragging)commit(level);
                }
            });
        }
        private void describe(int level){setContentDescription("磨砂强度，第"+(level+1)+"档");}
        private void commit(int level){
            if(saved==level)return;
            saved=level;
            int value=GlassLayer.percent(level);
            home.frost(value);
        }
        @Override protected void onDraw(Canvas c){
            float mid=getHeight()/2f,step=getWidth()/(float)GlassLayer.LEVELS;
            int active=getProgress();
            for(int i=0;i<GlassLayer.LEVELS;i++){
                paint.setColor(i<=active?(light?0xff1979e6:0xff62adff):(light?0x452d527e:0x45d0e4ff));
                segment.set(step*i+3,mid-6,step*(i+1)-3,mid+6);
                c.drawRoundRect(segment,6,6,paint);
            }
            if(light){
                paint.setColor(0xff1979e6);
                c.drawCircle((active+.5f)*step,mid,dragging?18:16,paint);
            }
            paint.setColor(WHITE);
            c.drawCircle((active+.5f)*step,mid,dragging?15:13,paint);
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            int action=e.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN){
                dragging=true;getParent().requestDisallowInterceptTouchEvent(true);
            }
            if(!dragging)return false;
            if(action==MotionEvent.ACTION_CANCEL){
                setProgress(saved);
            }else{
                setProgress((int)(e.getX()*GlassLayer.LEVELS/Math.max(1,getWidth())));
                if(action==MotionEvent.ACTION_UP)commit(getProgress());
            }
            if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
                dragging=false;getParent().requestDisallowInterceptTouchEvent(false);
            }
            if(action!=MotionEvent.ACTION_MOVE)invalidate();
            return true;
        }
    }
}
