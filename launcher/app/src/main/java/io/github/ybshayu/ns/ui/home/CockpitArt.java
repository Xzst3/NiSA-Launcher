package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.text.TextPaint;
import io.github.ybshayu.ns.ui.PathParser;
import java.io.InputStream;

/** Per-home assets. The two driving pages share the very same bitmap and text face. */
final class CockpitArt {
    final Bitmap car, album;
    final Typeface bold;
    final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    final RectF r = new RectF();
    int ink, sub;
    boolean light;
    CockpitArt(Context c) {
        Typeface t;
        try { t=Typeface.createFromAsset(c.getAssets(),"cockpit/Inter-Bold.ttf"); }
        catch (RuntimeException e) { t=Typeface.DEFAULT_BOLD; }
        bold=t;
        car=load(c,"encore.png",c.getResources().getDisplayMetrics().widthPixels<=1280?2:1);
        album=load(c,"album.png",1);
        theme(false);
    }
    void theme(boolean day) {
        light=day;
        ink=day?0xff132440:0xfff8fbff;
        sub=day?0xff334865:0xffd2def2;
    }
    static void dockDivider(Canvas canvas,Paint paint,float cx,float cy,boolean side,boolean light){
        paint.setShader(null);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(1.6f);
        paint.setColor(light?0x65314459:0x85e1e5eb);
        if(side)canvas.drawLine(cx-18,cy,cx+18,cy,paint);
        else canvas.drawLine(cx,cy-18,cx,cy+18,paint);
    }
    static Bitmap load(Context c,String name,int sample) {
        InputStream in=null;
        try {
            in=c.getAssets().open("cockpit/"+name);
            BitmapFactory.Options o=new BitmapFactory.Options();
            o.inSampleSize=sample;
            return BitmapFactory.decodeStream(in,null,o);
        } catch(Exception e) { return null; }
        finally { if(in!=null)try{in.close();}catch(Exception ignored){} }
    }
    static void crop(Canvas c,Bitmap b,int w,int h,Paint paint) {
        if(b==null||b.isRecycled())return;
        float scale=Math.max(w/(float)b.getWidth(),h/(float)b.getHeight());
        float x=(w-b.getWidth()*scale)/2, y=(h-b.getHeight()*scale)/2;
        c.drawBitmap(b,null,new RectF(x,y,w-x,h-y),paint);
    }
    void type(Canvas c, String s,float x,float cy,float size,int color,boolean center,float max) {
        if(s==null||s.length()==0||max<=0)return;
        text.setTypeface(Typeface.DEFAULT_BOLD);
        text.setTextSize(size);
        text.setColor(color);
        text.setTextAlign(center?Paint.Align.CENTER:Paint.Align.LEFT);
        if(text.measureText(s)>max)s=TextUtils.ellipsize(s,text,max,TextUtils.TruncateAt.END).toString();
        c.drawText(s,x,cy-(text.ascent()+text.descent())*.5f,text);
    }
    void number(Canvas c, String s,float x,float cy,float size,int color,boolean center) {
        text.setTypeface(bold);
        text.setTextSize(size); text.setColor(color);
        text.setTextAlign(center?Paint.Align.CENTER:Paint.Align.LEFT);
        c.drawText(s,x,cy-(text.ascent()+text.descent())*.5f,text);
    }
    static final class Glyph extends Drawable {
        final Path path;
        private final Path scaled = new Path();
        private final Matrix matrix = new Matrix();
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Glyph(String data, int color, boolean fill) {
            path=PathParser.parse(data); p.setColor(color); p.setStrokeWidth(2);
            p.setStyle(fill?Paint.Style.FILL:Paint.Style.STROKE);
            p.setStrokeJoin(Paint.Join.ROUND); p.setStrokeCap(Paint.Cap.ROUND);
        }
        // Pre-scale before rasterization. Older Android hardware renderers cache
        // tiny paths at their local size when only the canvas is scaled up.
        protected void onBoundsChange(Rect b){
            float s=Math.min(b.width(),b.height())/24f;
            matrix.setScale(s*2,s*2);
            path.transform(matrix,scaled);
            p.setStrokeWidth(3.8f*s);
        }
        public void draw(Canvas c){
            Rect b=getBounds();c.save();c.translate(b.left,b.top);
            c.scale(.5f,.5f);c.drawPath(scaled,p);c.restore();
        }
        public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        public void setAlpha(int alpha){p.setAlpha(alpha);}
        public void setColorFilter(ColorFilter filter){p.setColorFilter(filter);}
    }
}
