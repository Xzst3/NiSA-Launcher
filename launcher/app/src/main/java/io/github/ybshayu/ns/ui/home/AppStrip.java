package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.widget.ImageView;
import io.github.ybshayu.ns.ui.IconPaths;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.Paint;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import io.github.ybshayu.ns.ui.AppDrag;
import io.github.ybshayu.ns.ui.AppLabelSizes;
import io.github.ybshayu.ns.ui.AppOrder;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

import io.github.ybshayu.ns.data.AppRepo;
import io.github.ybshayu.ns.data.MusicTarget;
import io.github.ybshayu.ns.data.RkPlatform;
import io.github.ybshayu.ns.data.DataHub;
import io.github.ybshayu.ns.data.Prefs;

/** A fixed action group followed by four or five user-managed apps. */
final class AppStrip extends LinearLayout implements AppRepo.Listener {
    private final AppRepo repo;
    private final HomeScreen host;
    private final Prefs prefs;
    private final AppLabelSizes sizes;
    private final SharedPreferences store;
    private static final String APPS="@apps", EMPTY="-";
    private static final String[] NAV={"com.autonavi.amapauto","com.autonavi.minimap","com.baidu.BaiduMap"};
    private static final String[] COMMON={"com.android.dialer","com.android.music","com.android.browser",
            "com.android.filemanager","com.android.gallery3d"};

    private final Map<String,AppRepo.Entry> installed=new LinkedHashMap<String,AppRepo.Entry>();
    private final ArrayList<String> order=new ArrayList<String>();
    private static final String[] MUSIC={"com.netease.cloudmusic","com.tencent.qqmusic","cn.kuwo.kwmusiccar",
            "com.kugou.android",MusicTarget.POWERAMP};
    private static final Pattern COMMON_LABEL=Pattern.compile("文件管理|浏览器|音乐|电话|地图|导航|收音机");
    private static final Pattern PLAYER_LABEL=Pattern.compile(
            "蓝牙|音乐|音频|播放器|收音机|电台|播客|music|bluetooth|audio|player|radio|spotify",Pattern.CASE_INSENSITIVE);
    private int page,ink;
    private int pinFrom=-1,pinTo=-1;
    private final AppDrag drag=new AppDrag(this,1){
        protected void drop(int from,int to){
            if(to<slots()&&AppOrder.move(order,from,to))save();
        }
        protected void menu(int index){edit(index);}
    };
    boolean dragging(){return drag.active();}
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        if(page==0&&getChildCount()>0&&MeasureSpec.getMode(widthSpec)==MeasureSpec.EXACTLY){
            // Use one integer pitch for every icon. Gravity.CENTER leaves rounding at the outer edges.
            int cell=CockpitLayout.dailyDockCell(MeasureSpec.getSize(widthSpec),getChildCount());
            LinearLayout fixed=(LinearLayout)getChildAt(0);
            fixed.getLayoutParams().width=cell*fixed.getChildCount();
            for(int i=0;i<fixed.getChildCount();i++)fixed.getChildAt(i).getLayoutParams().width=cell;
            for(int i=1;i<getChildCount();i++)getChildAt(i).getLayoutParams().width=cell;
        }
        super.onMeasure(widthSpec,heightSpec);
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        return drag.handle(e)||super.dispatchTouchEvent(e);
    }
    @Override protected boolean drawChild(Canvas c,View child,long time){
        if(pinFrom>0&&pinTo>0){
            int index=indexOfChild(child);
            if(index==pinFrom)return false;
            int dest=AppOrder.preview(index,pinFrom,pinTo);
            if(dest!=index){
                View next=getChildAt(dest);
                if(next==null)return false;
                c.save();c.translate(next.getLeft()-child.getLeft(),next.getTop()-child.getTop());
                try{return super.drawChild(c,child,time);}finally{c.restore();}
            }
        }
        if(!drag.active())return super.drawChild(c,child,time);
        c.save();
        try{return drag.position(c,child)&&super.drawChild(c,child,time);}
        finally{c.restore();}
    }
    private final Paint divider=new Paint(Paint.ANTI_ALIAS_FLAG);
    @Override protected void dispatchDraw(Canvas canvas){
        drag.beforeDraw();super.dispatchDraw(canvas);drag.draw(canvas);
        if(getChildCount()<2)return;
        View first=getChildAt(0);
        boolean side=getOrientation()==VERTICAL;
        float cx=side?getWidth()*.5f:first.getRight();
        float cy=side?first.getBottom():getHeight()*.5f;
        CockpitArt.dockDivider(canvas,divider,cx,cy,side,host.light());
    }
    private final java.util.HashSet<String> hidden=new java.util.HashSet<String>();

    AppStrip(Context c, HomeScreen host,AppRepo repo,Prefs prefs,SharedPreferences store){
        super(c);this.host=host;this.repo=repo;this.prefs=prefs;this.store=store;
        DisplayMetrics display=c.getResources().getDisplayMetrics();
        sizes=new AppLabelSizes(display.widthPixels,display.heightPixels);
        setBaselineAligned(false);
        setGravity(Gravity.CENTER);
    }
    protected void onAttachedToWindow(){super.onAttachedToWindow();repo.addListener(this);onAppsChanged();}
    protected void onDetachedFromWindow(){drag.cancel();repo.removeListener(this);super.onDetachedFromWindow();}
    private String key(){return "pins."+page;}
    int slots(){return store.getInt("slots."+page,6)==5?5:6;}
    void slots(int count){
        if(count==slots()||(count!=5&&count!=6))return;
        store.edit().putInt("slots."+page,count).apply();
        rebuild();
    }
    private void fill(String id){
        if(order.size()<6 && installed.containsKey(id) && !order.contains(id)
                && !"com.android.settings".equals(id))order.add(id);
    }
    private void defaults(){
        for(String id:store.getString("bar."+page,"").split(","))fill(id);
        for(String id:prefs.getFavApps())fill(id);
        if(RkPlatform.supported()&&installed.containsKey("android.car.app.gps"))fill("android.car.app.gps");
        else for(String id:NAV)fill(id);
        if(RkPlatform.supported()){
            fill(MusicTarget.POWERAMP);
            fill("android.car.app.bt");
            fill("android.car.app.media");
            fill("android.car.app.radio");
        }
        for(String id:MUSIC)fill(id);
        for(String id:COMMON)fill(id);
        for(AppRepo.Entry e:installed.values()){
            if(order.size()>=6)return;
            if(COMMON_LABEL.matcher(e.label).find())fill(e.pkg);
        }
        for(String id:installed.keySet()){
            if(order.size()>=6)return;
            fill(id);
        }
    }
    public void onIconsChanged(){
        // An icon arriving must not tear down a tile being dragged.
        for(int i=1;i<getChildCount()&&i<order.size();i++){
            LinearLayout tile=(LinearLayout)getChildAt(i);
            ImageView picture=(ImageView)tile.getChildAt(0);
            if(picture.getDrawable()==null)picture.setImageDrawable(appIcon(order.get(i)));
        }
        if(host.menu!=null)host.menu.refreshIcons();
    }
    public void onAppsChanged(){
        hidden.clear();hidden.addAll(prefs.getHiddenApps());
        installed.clear();
        for(AppRepo.Entry e:repo.apps())if(!hidden.contains(e.pkg))installed.put(e.pkg,e);
        order.clear();order.add(APPS);
        // Keep the sixth assignment when switching to five, and leave a hole when
        // a pinned app is hidden or uninstalled so its neighbours never jump.
        boolean initial=!store.contains(key());
        if(initial)defaults();
        else for(String id:store.getString(key(),"").split(",")){
            if(order.size()<6&&!id.isEmpty()&&(EMPTY.equals(id)||!order.contains(id)))order.add(id);
        }
        while(order.size()<6)order.add(EMPTY);
        if(initial&&repo.loaded()&&!installed.isEmpty()&&page>=0)persist();
        if(host.menu!=null)host.menu.refreshIcons();
        rebuild();
    }
    void configure(int index,int color){
        if(index==page&&ink==color&&getChildCount()>0)return;
        page=index;ink=color;setOrientation(page==1?VERTICAL:HORIZONTAL);
        setPadding(0,page==1?12:0,0,page==1?12:0);onAppsChanged();
    }
    private String name(String id){
        if(APPS.equals(id))return "应用";
        if(!installed.containsKey(id))return "添加";
        if(id.equals("com.android.settings"))return "系统设置";
        AppRepo.Entry e=installed.get(id);return e==null||e.label==null||id.equals(e.label)?"未命名应用":e.label;
    }
    private String fixedPlayer(){return store.getString(MusicTarget.FIXED,"");}
    String musicTarget(){
        String fixed=fixedPlayer();
        String source=DataHub.get(getContext()).activeCarPackage();
        if(fixed.isEmpty()&&!source.isEmpty()&&installed.containsKey(source))return source;
        return MusicTarget.resolve(fixed,store.getString(MusicTarget.LAST,""),installed.keySet());
    }
    void openMusic(){
        String target=musicTarget();
        if(target!=null)open(target);
        else choosePlayer();
    }
    int slotAt(float x,float y,android.graphics.RectF bounds){
        if(!isShown()||x<getLeft()||x>=getRight()||y<getTop()||y>=getBottom())return -1;
        for(int i=1;i<getChildCount();i++){
            View v=getChildAt(i);
            bounds.set(getLeft()+v.getLeft(),getTop()+v.getTop(),getLeft()+v.getRight(),getTop()+v.getBottom());
            if(bounds.contains(x,y))return i;
        }
        return -1;
    }
    void previewPin(String pkg,int slot){
        int source=AppOrder.pinSource(order,slots(),slot,pkg,EMPTY,installed.keySet());
        if(pinFrom==source&&pinTo==slot)return;
        pinFrom=source;pinTo=slot;
        invalidate();
    }
    String dropHint(int slot){
        if(slot>0)return null;
        for(int i=1;i<slots();i++){
            if(!installed.containsKey(order.get(i)))return page==1?"拖到左侧常用栏":"拖到底部常用栏";
        }
        return null;
    }
    void pin(String pkg,int slot){
        if(installed.containsKey(pkg)&&AppOrder.pin(order,slots(),slot,pkg,EMPTY,installed.keySet()))save();
    }
    Drawable appIcon(String id){
        return repo.iconOf(installed.get(id));
    }
    private void addPlayer(ArrayList<String> players,String id){
        if(installed.containsKey(id)&&!players.contains(id))players.add(id);
    }
    private void pinAndOpen(String id){
        if(!installed.containsKey(id)){choosePlayer();return;}
        store.edit().putString(MusicTarget.FIXED,id).apply();
        open(id);
    }
    void choosePlayer(){
        final ArrayList<String> players=new ArrayList<String>();
        addPlayer(players,fixedPlayer());
        addPlayer(players,store.getString(MusicTarget.LAST,""));
        if(RkPlatform.supported()){
            addPlayer(players,"android.car.app.bt");
            addPlayer(players,"android.car.app.media");
            addPlayer(players,"android.car.app.radio");
        }
        for(String id:MUSIC)addPlayer(players,id);
        // OEMs ship their Bluetooth and USB players under different package names.
        for(AppRepo.Entry item:installed.values()){
            if(PLAYER_LABEL.matcher(item.label).find())addPlayer(players,item.pkg);
        }
        final String[] names=new String[players.size()+2];
        names[0]="跟随上次播放";
        for(int i=0;i<players.size();i++)names[i+1]=name(players.get(i));
        names[names.length-1]="其他应用";
        String fixed=fixedPlayer();
        int selected=fixed.isEmpty()?0:players.contains(fixed)?1+players.indexOf(fixed):-1;
        host.menu.show("音乐卡片打开方式",names,names.length<=3?1:2,selected,new HomeMenu.Icons(){
            public Drawable get(int i){
                if(i==0)return new CockpitArt.Glyph("M3 4V10H9 M3 10A9 9 0 1 1 5 18 M12 7V12L16 14",0xffeaf5ff,false);
                if(i==names.length-1)return new CockpitArt.Glyph(IconPaths.GRID,0xffeaf5ff,false);
                return appIcon(players.get(i-1));
            }
        },new HomeMenu.Pick(){
            public void select(int i){
                if(i==0){
                    store.edit().remove(MusicTarget.FIXED).apply();
                    android.widget.Toast.makeText(getContext(),"已跟随上次播放的播放器",0).show();
                }else if(i==names.length-1)chooseOtherPlayer();
                else pinAndOpen(players.get(i-1));
            }
        });
    }
    private void chooseOtherPlayer(){
        final ArrayList<String> apps=new ArrayList<String>(installed.keySet());
        if(apps.isEmpty()){host.actions.onOpenApps();return;}
        String[] names=new String[apps.size()];
        for(int i=0;i<apps.size();i++)names[i]=name(apps.get(i));
        host.menu.show("固定打开的应用",names,2,apps.indexOf(fixedPlayer()),new HomeMenu.Icons(){
            public Drawable get(int i){return appIcon(apps.get(i));}
        },new HomeMenu.Pick(){
            public void select(int i){pinAndOpen(apps.get(i));}
        });
    }
    private void open(String k){
        if(APPS.equals(k))host.actions.onOpenApps();
        else host.actions.onOpenApp(k,name(k));
    }
    private static final class DockLabel extends TextView {
        private final int normal;
        private final float measured;
        DockLabel(Context c,String title,int color,int size){
            super(c);
            normal=size;
            setGravity(Gravity.CENTER);setTextColor(color);setSingleLine(true);
            setTypeface(Typeface.DEFAULT_BOLD);setIncludeFontPadding(false);
            setTextSize(TypedValue.COMPLEX_UNIT_PX,size);
            setEllipsize(TextUtils.TruncateAt.END);setText(title);
            measured=getPaint().measureText(title);
        }
        @Override protected void onMeasure(int w,int h){
            int size=AppLabelSizes.fit(normal,MeasureSpec.getSize(w),measured);
            if(getTextSize()!=size)setTextSize(TypedValue.COMPLEX_UNIT_PX,size);
            super.onMeasure(w,h);
        }
    }
    private LinearLayout tile(String title,Drawable icon){
        LinearLayout button=new LinearLayout(getContext());
        button.setOrientation(VERTICAL);button.setGravity(Gravity.CENTER);
        button.setBackground(HomeMenu.feedback(0,(ink&0x00ffffff)|0x22000000,18));
        // With centre gravity, twice the optical offset in top padding moves only the content.
        if(page!=1)button.setPadding(0,2*CockpitLayout.DOCK_TILE_OFFSET,0,0);
        ImageView picture=new ImageView(getContext());
        picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
        picture.setImageDrawable(icon);
        boolean side=page==1;
        int size=AppLabelSizes.dockIcon(side);
        button.addView(picture,size,size);
        TextView label=new DockLabel(getContext(),title,ink,sizes.dockText(side));
        LayoutParams text=new LayoutParams(-1,AppLabelSizes.dockLine(side));
        int inset=side?2:4;
        text.setMargins(inset,AppLabelSizes.dockGap(side),inset,0);button.addView(label,text);
        return button;
    }
    private void addFixedActions(LinearLayout apps){
        // Keep all fixed actions at child index zero so pins and drag previews share their indices.
        LinearLayout fixed=new LinearLayout(getContext());
        fixed.setOrientation(HORIZONTAL);
        fixed.setBaselineAligned(false);
        fixed.addView(apps,new LayoutParams(0,-1));
        LinearLayout wallpaper=tile("壁纸",new CockpitArt.Glyph(IconPaths.IMG,ink,false));
        wallpaper.setOnClickListener(new OnClickListener(){
            public void onClick(View view){host.wallpaperMenu();}
        });
        fixed.addView(wallpaper,new LayoutParams(0,-1));
        LinearLayout settings=tile("设置",new CockpitArt.Glyph(IconPaths.GEAR_FILL,ink,true));
        settings.setOnClickListener(new OnClickListener(){
            public void onClick(View view){host.actions.onOpenSettings();}
        });
        fixed.addView(settings,new LayoutParams(0,-1));
        addView(fixed,new LayoutParams(0,-1));
    }
    private void rebuild(){
        drag.cancel();pinFrom=pinTo=-1;removeAllViews();
        for(int i=0;i<slots();i++){
            final int slot=i;final String key=order.get(i);
            Drawable icon;
            final boolean empty=!APPS.equals(key)&&!installed.containsKey(key);
            if(empty)icon=new CockpitArt.Glyph("M12 4V20M4 12H20",ink,false);
            else if(APPS.equals(key))icon=new CockpitArt.Glyph(IconPaths.GRID_FILL,ink,true);
            else icon=appIcon(key);
            LinearLayout button=tile(name(key),icon);
            button.setOnClickListener(new OnClickListener(){public void onClick(View v){if(empty)choose(slot);else open(key);}});
            button.setOnLongClickListener(new OnLongClickListener(){public boolean onLongClick(View v){
                if(empty||slot==0)edit(slot);else drag.begin(v);
                return true;
            }});
            if(page==0&&slot==0)addFixedActions(button);
            else if(page==0)addView(button,new LayoutParams(0,-1));
            else addView(button,page==1?new LayoutParams(-1,0,1):new LayoutParams(0,-1,1));
        }
    }
    private void persist(){store.edit().putString(key(),TextUtils.join(",",order)).apply();}
    private void save(){persist();rebuild();}
    private Drawable actionIcon(String action){
        String path;
        if(action.equals("上移"))path=IconPaths.UP;
        else if(action.equals("下移"))path="M12 5V19M5 12L12 19L19 12";
        else if(action.equals("左移"))path="M20 12H4M11 5L4 12L11 19";
        else if(action.equals("右移"))path="M4 12H20M13 5L20 12L13 19";
        else if(action.equals("添加"))path="M12 4V20M4 12H20";
        else if(action.equals("移除"))path="M4 12H20";
        else if(action.equals("恢复默认排列"))path="M4 4V10H10M4 10A8 8 0 1 1 5 17";
        else if(action.equals("替换"))path="M3 8H20L16 4M21 16H4L8 20";
        else if(action.startsWith("切换"))path="M3 5H21V19H3Z M9 5V19 M15 5V19";
        else path=IconPaths.SLIDERS;
        return new CockpitArt.Glyph(path,action.equals("移除")?0xffff998e:0xff92c6ff,false);
    }
    private void edit(final int n){
        if(n>=slots())return;
        ArrayList<String> items=new ArrayList<String>();
        boolean filled=installed.containsKey(order.get(n));
        if(n>0)items.add(filled?"替换":"添加");
        if(n>1)items.add(page==1?"上移":"左移");
        if(n>0&&n+1<slots())items.add(page==1?"下移":"右移");
        if(n>0&&filled)items.add("移除");
        items.add("切换为 "+CockpitLayout.dockIcons(page,slots()==6?5:6)+" 格");
        items.add("恢复默认排列");
        final String[] names=items.toArray(new String[0]);
        host.menu.show(name(order.get(n)),names,2,-1,new HomeMenu.Icons(){
            public Drawable get(int i){return actionIcon(names[i]);}
        },new HomeMenu.Pick(){
            public void select(int i){
                if(n>=order.size())return;
                String opt=names[i];
                if(opt.equals("替换")||opt.equals("添加")){choose(n);return;}
                if(opt.startsWith("切换")){slots(slots()==6?5:6);return;}
                if(opt.equals("恢复默认排列")){
                    store.edit().remove(key()).remove("bar."+page).remove("slots."+page).apply();
                    onAppsChanged();return;
                }
                if(opt.equals("移除"))order.set(n,EMPTY);
                else Collections.swap(order,n,n+(opt.equals("左移")||opt.equals("上移")?-1:1));
                save();
            }
        });
    }
    private void choose(final int n){
        final ArrayList<String> all=new ArrayList<String>(installed.keySet());
        all.remove(order.get(n));
        String[] names=new String[all.size()];
        for(int i=0;i<names.length;i++){
            String id=all.get(i);
            int other=order.indexOf(id);
            names[i]=name(id)+(other>0&&other<slots()?"  ·  交换":"");
        }
        if(names.length==0){
            android.widget.Toast.makeText(getContext(),"暂无其他可用应用",0).show();
            return;
        }
        host.menu.show("选择快捷入口",names,2,-1,new HomeMenu.Icons(){
            public Drawable get(int i){
                return appIcon(all.get(i));
            }
        },new HomeMenu.Pick(){
            public void select(int i){
                String id=all.get(i);
                if(!installed.containsKey(id)||n<1||n>=slots())return;
                int old=order.indexOf(id);
                if(old>0)Collections.swap(order,n,old);
                else order.set(n,id);
                save();
            }
        });
    }
}
