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
    private final CockpitLayout layout;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final GlassSurface car=new GlassSurface(this), audio=new GlassSurface(this),
            weather=new GlassSurface(this), dock=new GlassSurface(this);
    Shader frost(){return frost;}
    private Bitmap image, custom;
    private final CoverPhoto cover;
    private final StatusBar status;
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
        apps.addView(drawer,0,new android.widget.FrameLayout.LayoutParams(-1,-1));
    }
    private String name, loaded;
    private int page;
    private volatile int generation;
    private boolean light, bar;
    private View underlay;
    private int revision;
    private String cacheKey;

    GlassLayer(Context c, CockpitLayout layout, CoverPhoto cover, StatusBar status) {
        super(c);this.layout=layout;this.cover=cover;this.status=status;
    }

    void set(int page, boolean light, boolean bar, String name, Bitmap custom, View underlay, int revision){
        this.page=page;this.light=light;this.bar=bar;this.name=name;
        this.custom=custom;this.underlay=underlay;this.revision=revision;
        prepare();invalidate();
    }
    protected void onSizeChanged(int w,int h,int oldW,int oldH){prepare();}
    protected void onDetachedFromWindow(){generation++;removeCallbacks(updateFrost);cacheKey=null;super.onDetachedFromWindow();}
    protected void onAttachedToWindow(){super.onAttachedToWindow();prepare();}
    private void prepare(){
        final int w=getWidth(),h=getHeight();
        if(w==0||h==0||name==null)return;
        final int radius=2+Math.round(strength/10f);
        final String key=radius+":"+name+":"+w+"x"+h+":"+revision+":"+System.identityHashCode(custom);
        if(key.equals(cacheKey))return;
        cacheKey=key;
        final int token=++generation;
        final String requested=name;
        final int smallH=Math.max(60,Math.round(320f*h/w));
        final Bitmap snapshot;
        if(underlay!=null&&custom==null&&requested.isEmpty()){
            snapshot=Bitmap.createBitmap(320,smallH,Bitmap.Config.ARGB_8888);
            Canvas c=new Canvas(snapshot);c.scale(320f/w,smallH/(float)h);underlay.draw(c);
        }else snapshot=null;
        final Bitmap input=custom!=null?custom:requested.equals(loaded)?image:null;
        if(!requested.equals(loaded)||requested.isEmpty()){
            image=null;cover.show(null);
            if(!requested.equals(loaded)){frost=null;status.setFrost(null);}
        }
        final Context context=getContext().getApplicationContext();
        WORK.execute(new Runnable(){public void run(){
            if(token!=generation)return;
            Bitmap decoded=input;
            try{
                if(decoded==null&&!requested.isEmpty()){
                    if(requested.startsWith("/")){
                        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
                        BitmapFactory.decodeFile(requested,opts);
                        opts.inSampleSize=1;
                        while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>2400)opts.inSampleSize*=2;
                        opts.inJustDecodeBounds=false;
                        decoded=BitmapFactory.decodeFile(requested,opts);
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
                // Fixed blur for the 60-unit bar. Include the three box-pass margins.
                final int stripRadius=7;
                int rows=Math.min(smallH,(int)Math.ceil(60f*smallH/h)+3*stripRadius+1);
                final Bitmap top=Bitmap.createBitmap(blurred,0,0,320,rows);
                blur(top,stripRadius);
                blur(blurred,radius);
                post(new Runnable(){public void run(){
                    if(token!=generation)return;
                    image=requested.isEmpty()?null:wall;loaded=requested;cover.show(image);
                    Matrix m=new Matrix();m.setScale(w/320f,h/(float)smallH);
                    frost=new BitmapShader(blurred,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
                    frost.setLocalMatrix(m);
                    Shader strip=new BitmapShader(top,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
                    strip.setLocalMatrix(m);status.setFrost(strip);
                    if(drawer!=null)drawer.setImageBitmap(blurred);
                    invalidate();
                }});
            }catch(OutOfMemoryError e){android.util.Log.w("Cockpit","Wallpaper too large",e);}
        }});
    }
    // Three separable box passes. No RenderEffect, GPU readback or per-frame blur.
    private static void blur(Bitmap b,int radius){
        int w=b.getWidth(),h=b.getHeight();
        int[] a=new int[w*h],tmp=new int[w*h];
        b.getPixels(a,0,w,0,0,w,h);
        for(int n=0;n<3;n++){pass(a,tmp,w,h,1,w,radius);pass(tmp,a,h,w,w,1,radius);}
        b.setPixels(a,0,w,0,0,w,h);
    }
    private static void pass(int[] in,int[] out,int n,int rows,int step,int pitch,int radius){
        int width=radius*2+1;
        for(int y=0;y<rows;y++){
            int base=y*pitch,r=0,g=0,b=0;
            for(int i=-radius;i<=radius;i++){
                int v=in[base+Math.max(0,i)*step];r+=(v>>16)&255;g+=(v>>8)&255;b+=v&255;
            }
            for(int i=0;i<n;i++){
                out[base+i*step]=0xff000000|((r/width)<<16)|((g/width)<<8)|(b/width);
                int a=in[base+Math.min(n-1,i+radius+1)*step],d=in[base+Math.max(0,i-radius)*step];
                r+=((a>>16)&255)-((d>>16)&255);g+=((a>>8)&255)-((d>>8)&255);b+=(a&255)-(d&255);
            }
        }
    }
    protected void onDraw(Canvas c){
        int w=getWidth(),h=getHeight();
        p.setShader(null);p.setColor(Color.WHITE);
        if(page==2&&image==null)c.drawColor(0xff172945);
        if(page==2){
            p.setShader(new LinearGradient(0,0,0,h,0x0007162d,0x4d020914,Shader.TileMode.CLAMP));
            c.drawRect(0,0,w,h,p);
        }else{
            status.drawStrip(c,w,layout.status);
            panel(c,car,layout.car,25);panel(c,audio,layout.audio,25);panel(c,weather,layout.weather,25);
        }
        if(page!=2||bar)panel(c,dock,layout.dock,page==1?25:21);
        if(page==2&&bar){
            p.setShader(null);p.setColor(light?0x440f2541:0x60ffffff);p.setStrokeWidth(1);
            float x=layout.audio.right()+10;
            c.drawLine(x,layout.dock.y+22,x,layout.dock.bottom()-22,p);
        }
        p.setShader(null);
    }
    private void panel(Canvas c,GlassSurface surface,CockpitLayout.Box b,float radius){
        int a=light?0xc9ffffff:page==2?0x44475b77:0x6132578b;
        int z=light?0xbce1ebfb:page==2?0x86121c32:0xba061428;
        if(frost==null){a|=0xff000000;z|=0xff000000;}
        else {
            int shift=Math.round((strength-50)*.80f);
            a=(a&0xffffff)|(Math.min(250,(a>>>24)+shift)<<24);
            z=(z&0xffffff)|(Math.min(250,(z>>>24)+shift)<<24);
        }
        surface.panel(c,b,radius,a,z);
    }
}
