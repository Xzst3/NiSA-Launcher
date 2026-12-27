package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.AsyncTask;
import android.view.View;

/** Optional artwork from the installed Poweramp classic (700 series) skin. */
final class PowerampGlyphs {
    private static final String PKG="com.maxmpz.audioplayer";
    // Names from Poweramp's classic skin SDK, values/default_styles.xml.
    private static final String[] NAMES={"repeat_none","repeat","repeat_advance","repeat_song",
            "shuffle_none","shuffle_all","shuffle_songs","shuffle_cats","shuffle_songs_and_cats"};
    private static boolean started;
    private static PowerampGlyphs[] loaded;
    private final Bitmap mask;
    private final Rect bounds;

    private PowerampGlyphs(Bitmap mask,Rect bounds){this.mask=mask;this.bounds=bounds;}

    // Called on the main thread after the first valid mode broadcast. Never do package or
    // resource lookups while drawing. Retain only the small alpha masks, not the source APK.
    static void prepare(final View first,final View second){
        if(started)return;
        started=true;
        final Context context=first.getContext().getApplicationContext();
        try{
            new AsyncTask<Void,Void,PowerampGlyphs[]>(){
                protected PowerampGlyphs[] doInBackground(Void... unused){
                    try{
                        Resources res=context.getPackageManager().getResourcesForApplication(PKG);
                        PowerampGlyphs[] result=new PowerampGlyphs[NAMES.length];
                        for(int i=0;i<NAMES.length;i++){
                            int id=res.getIdentifier("matte_"+NAMES[i],"drawable",PKG);
                            if(id!=0)result[i]=read(res,id);
                        }
                        return result;
                    }catch(Exception missing){return null;}
                }
                protected void onPostExecute(PowerampGlyphs[] result){
                    loaded=result;
                    if(result!=null){first.invalidate();if(second!=null)second.invalidate();}
                }
            }.execute();
        }catch(RuntimeException unavailable){/* Vector paths are always available. */}
    }

    private static PowerampGlyphs read(Resources res,int id){
        BitmapFactory.Options opt=new BitmapFactory.Options();
        opt.inScaled=false;opt.inJustDecodeBounds=true;
        BitmapFactory.decodeResource(res,id,opt);
        if(opt.outWidth<24||opt.outHeight<24||opt.outWidth>256||opt.outHeight>256)return null;
        opt.inJustDecodeBounds=false;
        Bitmap b=BitmapFactory.decodeResource(res,id,opt);
        if(b==null)return null;
        try{
            if(!b.hasAlpha())return null;
            int w=b.getWidth(),h=b.getHeight();
            int[] row=new int[w];
            int l=w,t=h,r=0,bottom=0;
            for(int y=0;y<h;y++){
                b.getPixels(row,0,w,0,y,w,1);
                for(int x=0;x<w;x++)if((row[x]>>>24)>=32){
                    l=Math.min(l,x);r=Math.max(r,x+1);
                    t=Math.min(t,y);bottom=y+1;
                }
            }
            if(Math.max(r-l,bottom-t)<24||Math.min(r-l,bottom-t)<8)return null;
            return new PowerampGlyphs(b.extractAlpha(),new Rect(l,t,r,bottom));
        }finally{b.recycle();}
    }

    static boolean draw(Canvas c,boolean random,int mode,float size,RectF dst,Paint ink){
        if(loaded==null||mode<0||mode>=(random?5:4))return false;
        PowerampGlyphs icon=loaded[random?4+mode:mode];
        if(icon==null)return false;
        int w=icon.bounds.width(),h=icon.bounds.height();
        float factor=size/Math.max(w,h);
        if(factor>1)return false;
        float dx=w*factor*.5f,dy=h*factor*.5f;
        dst.set(-dx,-dy,dx,dy);
        c.drawBitmap(icon.mask,icon.bounds,dst,ink);
        return true;
    }
}
