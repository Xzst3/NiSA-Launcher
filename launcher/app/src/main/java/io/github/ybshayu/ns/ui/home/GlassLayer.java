package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import io.github.ybshayu.ns.data.BuiltinWallpaper;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** One reduced wallpaper per composition. All panels sample it in screen coordinates. */
final class GlassLayer extends View {
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    private final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
    private final CockpitLayout layout;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final GlassSurface car=new GlassSurface(this), audio=new GlassSurface(this),
            weather=new GlassSurface(this), dock=new GlassSurface(this);
    final GlassSurface controls=new GlassSurface(this,true);
    private Shader playerBackground;
    void playerBackground(Shader shader){
        if(playerBackground==shader)return;
        playerBackground=shader;invalidate();
    }
    Shader frost(){return playerBackground!=null?playerBackground:frost;}
    boolean light(){return light;}
    private Bitmap image, custom, drawerImage;
    private final CoverPhoto cover;
    private Shader frost;
    private android.widget.ImageView drawer;
    // Keep older percentage preferences compatible with the four fixed stops.
    static final int LEVELS=4;
    static int level(int percent){
        return Math.max(0,Math.min(LEVELS-1,Math.round(percent*(LEVELS-1)/100f)));
    }
    static int percent(int level){return Math.round(level*100f/(LEVELS-1));}
    private int strength=percent(level(50));
    private final Runnable updateFrost=new Runnable(){
        public void run(){prepare();}
    };
    void strength(int value){
        value=percent(level(value));
        if(strength==value)return;
        strength=value;
        removeCallbacks(updateFrost);
        postDelayed(updateFrost,85);
    }
    void attachDrawer(android.view.ViewGroup apps){
        drawer=new android.widget.ImageView(getContext());
        drawer.setScaleType(android.widget.ImageView.ScaleType.FIT_XY);
        drawer.setColorFilter(0xac08152b, PorterDuff.Mode.SRC_OVER);
        drawer.setImageBitmap(drawerImage);
        apps.addView(drawer,0,new android.widget.FrameLayout.LayoutParams(-1,-1));
    }
    private String name, loaded;
    private int page;
    private volatile int generation;
    private boolean light;
    private float dockAmount=1;
    private final Shader topShade=new LinearGradient(0,0,0,125,0x75051023,0x00051023,Shader.TileMode.CLAMP);
    private Shader coverShade;
    void dockAmount(float amount){
        if(dockAmount!=amount){dockAmount=amount;invalidate();}
    }
    private View underlay;
    private int revision;
    private String cacheKey;

    GlassLayer(Context c, CockpitLayout layout, CoverPhoto cover) { super(c); this.layout=layout;this.cover=cover; }

    void set(int page, boolean light, String name, Bitmap custom, View underlay, int revision){
        this.page=page;this.light=light;this.name=name; // The two driving layouts share one blur.
        this.custom=custom;this.underlay=underlay;this.revision=revision;
        prepare();invalidate();
    }
    protected void onSizeChanged(int w,int h,int oldW,int oldH){
        coverShade=new LinearGradient(0,0,0,Math.max(1,h),0x0007162d,0x4d020914,Shader.TileMode.CLAMP);
        prepare();
    }
    void releaseIdleTiles(boolean hidden){
        if(hidden||page==2){
            car.release();
            audio.release();
            weather.release();
        }
        if(hidden||page==2&&dockAmount<=0)dock.release();
        controls.release();
    }
    protected void onDetachedFromWindow(){
        generation++;
        removeCallbacks(updateFrost);
        main.removeCallbacksAndMessages(null);
        cacheKey=null;
        releaseIdleTiles(true);
        super.onDetachedFromWindow();
    }
    protected void onAttachedToWindow(){super.onAttachedToWindow();prepare();}
    private void prepare(){
        final int w=getWidth(),h=getHeight();
        if(w==0||h==0||name==null)return;
        final int radius=2+Math.round(strength/10f);
        final String wallpaperKey=name+":"+w+"x"+h+":"+revision+":"+System.identityHashCode(custom);
        final String key=radius+":"+wallpaperKey;
        if(key.equals(cacheKey))return;
        cacheKey=key;
        final int token=++generation;
        final String requested=name;
        final int smallH=Math.max(60,Math.round(320f*h/w));
        final Bitmap snapshot;
        if(underlay!=null&&custom==null&&requested.isEmpty()){
            try{
                snapshot=Bitmap.createBitmap(320,smallH,Bitmap.Config.ARGB_8888);
                Canvas c=new Canvas(snapshot);c.scale(320f/w,smallH/(float)h);underlay.draw(c);
            }catch(OutOfMemoryError low){
                cacheKey=null;
                return;
            }
        }else snapshot=null;
        final Bitmap input=custom!=null?custom:requested.equals(loaded)?image:null;
        if(!requested.equals(loaded)||requested.isEmpty()){
            image=null;cover.show(null);
            if(!requested.equals(loaded)){frost=null;controls.invalidateSelf();}
        }
        final Context context=getContext().getApplicationContext();
        WORK.execute(new Runnable(){public void run(){
            if(token!=generation)return;
            Bitmap decoded=input;
            try{
                if(decoded==null&&!requested.isEmpty()){
                    if(requested.startsWith("/")){
                        decoded=BuiltinWallpaper.fromFile(context,requested);
                    }else{
                        BuiltinWallpaper item=BuiltinWallpaper.find(requested);
                        if(item!=null)decoded=item.screen(context);
                    }
                    if(decoded==null)decoded=BuiltinWallpaper.LOL.screen(context);
                }
                if(token!=generation)return;
                final Bitmap wall=decoded;
                final Bitmap blurred=snapshot==null?Bitmap.createBitmap(320,smallH,Bitmap.Config.ARGB_8888):snapshot;
                if(snapshot==null)CockpitArt.crop(new Canvas(blurred),wall,320,smallH,new Paint(Paint.FILTER_BITMAP_FLAG));
                blur(blurred,radius);
                if(token!=generation)return;
                main.post(new Runnable(){public void run(){
                    if(token!=generation)return;
                    image=requested.isEmpty()?null:wall;loaded=requested;cover.show(image);
                    Matrix m=new Matrix();m.setScale(w/320f,h/(float)smallH);
                    frost=new BitmapShader(blurred,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
                    frost.setLocalMatrix(m);
                    controls.invalidateSelf();
                    drawerImage=blurred;
                    if(drawer!=null)drawer.setImageBitmap(blurred);
                    invalidate();
                }});
            }catch(OutOfMemoryError low){
                // Keep an already decoded cover even if its extra blur buffer did not fit.
                final Bitmap wall=decoded;
                main.post(new Runnable(){public void run(){
                    if(token!=generation)return;
                    cacheKey=null;
                    if(wall!=null&&!requested.isEmpty()){
                        image=wall;loaded=requested;cover.show(image);invalidate();
                    }
                }});
            }
        }});
    }
    // Three separable box passes. No RenderEffect, GPU readback or per-frame blur.
    static void blur(Bitmap b,int radius){
        int w=b.getWidth(),h=b.getHeight();
        int[] pixels=new int[w*h];
        b.getPixels(pixels,0,w,0,0,w,h);
        BoxBlur.apply(pixels,w,h,radius);
        b.setPixels(pixels,0,w,0,0,w,h);
    }
    protected void onDraw(Canvas c){
        if(playerBackground!=null)return;
        int w=getWidth(),h=getHeight();
        p.setShader(null);p.setColor(Color.WHITE);
        if(page==2&&image==null)c.drawColor(0xff172945);
        if(page==2){
            p.setShader(coverShade);
            c.drawRect(0,0,w,h,p);
        }else{
            p.setShader(topShade);
            c.drawRect(0,0,w,125,p);
            panel(c,car,layout.car,25);panel(c,audio,layout.audio,25);panel(c,weather,layout.weather,25);
        }
        if(page==2){
            if(dockAmount<=0)return;
            c.save();
            c.translate(0,(1-dockAmount)*(h-layout.dock.y));
            panel(c,dock,layout.dock,21);
            CockpitArt.dockDivider(c,p,layout.audio.right()+10,layout.dock.y+layout.dock.h*.5f,false,light);
            c.restore();
        }else panel(c,dock,layout.dock,page==1?25:21);
        p.setShader(null);
    }
    int tint(int color){
        int alpha=(color>>>24)+Math.round((strength-50)*.80f);
        return (color&0xffffff)|(Math.max(0,Math.min(250,alpha))<<24);
    }
    private void panel(Canvas c,GlassSurface surface,CockpitLayout.Box b,float radius){
        int a=light?0xc9ffffff:0x6132578b;
        int z=light?0xbce1ebfb:0xba061428;
        if(frost()==null){a|=0xff000000;z|=0xff000000;}
        else {a=tint(a);z=tint(z);}
        surface.panel(c,b,radius,a,z);
    }
}
