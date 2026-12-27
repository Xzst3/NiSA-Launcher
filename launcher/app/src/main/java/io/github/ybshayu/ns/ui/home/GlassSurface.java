package io.github.ybshayu.ns.ui.home;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;

/**
 * Precompose glass on a small software canvas. Text and icons remain full-size.
 * Inspired by the continuous corners and fading highlights of Aerial Lite's Shapes.kt.
 */
final class GlassSurface extends Drawable {
    private final GlassLayer layer;
    private final Paint image=new Paint(Paint.FILTER_BITMAP_FLAG);
    private Bitmap tile;
    private Shader source;
    private boolean simplified;
    private final RectF fallbackBounds=new RectF();
    private int x,y,w,h,top,bottom;
    private float corner;

    private final boolean controls;
    GlassSurface(GlassLayer layer){this(layer,false);}
    GlassSurface(GlassLayer layer,boolean controls){this.layer=layer;this.controls=controls;}

    // Reuse the dashboard blur and its opacity setting for all control center sheets.
    @Override public void draw(Canvas canvas){
        Rect bounds=getBounds();
        View v=getCallback() instanceof View ? (View)getCallback() : null;
        int left=v==null?0:v.getLeft(), up=v==null?0:v.getTop();
        boolean day=controls&&layer.light();
        int a=day?0xc9f2f8ff:0xa7213148,z=day?0xd7dbe9fb:0xd0081428;
        prepare(left,up,bounds.width(),bounds.height(),28,controls?layer.tint(a):a,controls?layer.tint(z):z);
        drawTile(canvas,bounds);
    }
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    @Override public void setColorFilter(ColorFilter f){image.setColorFilter(f);invalidateSelf();}
    @Override public void setAlpha(int alpha){image.setAlpha(alpha);invalidateSelf();}

    private final Rect target=new Rect();
    void panel(Canvas canvas,CockpitLayout.Box b,float radius,int a,int z){
        prepare(b.x,b.y,b.w,b.h,radius,a,z);
        target.set(b.x,b.y,b.right(),b.bottom());
        drawTile(canvas,target);
    }
    void release(){
        tile=null;source=null;simplified=false;
    }
    private void drawTile(Canvas canvas,Rect bounds){
        if(tile!=null)canvas.drawBitmap(tile,null,bounds,image);
        else if(simplified){
            fallbackBounds.set(bounds);
            int alpha=image.getAlpha();
            image.setColor(top|0xff000000);
            image.setAlpha(alpha);
            canvas.drawRoundRect(fallbackBounds,corner,corner,image);
        }
    }

    private void prepare(int left,int up,int width,int height,float radius,int a,int z){
        if(width<=0||height<=0)return;
        Shader frost=layer.frost();
        if((tile!=null||simplified) && source==frost && x==left && y==up && w==width && h==height
                && corner==radius && top==a && bottom==z)return;
        source=frost;x=left;y=up;w=width;h=height;corner=radius;top=a;bottom=z;
        // At 1280x720 the entire set of cards uses less than 1.6 MiB.
        int tw=Math.max(1,Math.round(w*.66f)),th=Math.max(1,Math.round(h*.66f));
        if(tile==null||tile.getWidth()!=tw||tile.getHeight()!=th){
            tile=null;
            try{
                tile=Bitmap.createBitmap(tw,th,Bitmap.Config.ARGB_8888);
                simplified=false;
            }catch(OutOfMemoryError low){
                // Keep text readable and avoid retrying an allocation on every frame.
                simplified=true;
                return;
            }
        }else tile.eraseColor(0);
        Canvas c=new Canvas(tile);
        c.scale(tw/(float)w,th/(float)h);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        if(source!=null){
            c.save();
            c.translate(-x,-y);p.setShader(source);
            c.drawRect(x,y,x+w,y+h,p);c.restore();
        }else{
            a|=0xff000000;z|=0xff000000;
        }
        p.setShader(new LinearGradient(0,0,w,h,a,z,Shader.TileMode.CLAMP));
        c.drawRect(0,0,w,h,p);
        // Broad diffuse reflection, strongest near the top, gone halfway down.
        p.setShader(new LinearGradient(0,0,0,h*.52f,0x18ffffff,0x00ffffff,Shader.TileMode.CLAMP));
        c.drawRect(0,0,w,h,p);
        Path shape=outline(w,h,corner);
        // Only a trace of reflection at opposite corners. No continuous white border.
        p.setShader(new LinearGradient(0,0,w,h,
                new int[]{0x40ffffff,0x09ffffff,0x02ffffff,0x23ffffff},
                new float[]{0,.30f,.73f,1},Shader.TileMode.CLAMP));
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.2f);
        c.drawPath(shape,p);
        // Resolve the curved edge once, including the tint and reflection.
        shape.addRect(-2,-2,w+2,h+2,Path.Direction.CW);
        shape.setFillType(Path.FillType.EVEN_ODD);
        p.setShader(null);p.setStyle(Paint.Style.FILL);
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        c.drawPath(shape,p);
    }

    private static Path outline(float w,float h,float radius){
        // Each cubic starts tangent to the flat edge with zero initial curvature.
        float r=Math.min(radius,Math.min(w,h)/3f);
        float span=1.5f*r,near=.87f*r,mid=.30f*r,k=mid*2;
        Path s=new Path();
        s.moveTo(span,0);s.lineTo(w-span,0);
        s.cubicTo(w-near,0,w-k,0,w-mid,mid);
        s.cubicTo(w,k,w,near,w,span);
        s.lineTo(w,h-span);
        s.cubicTo(w,h-near,w,h-k,w-mid,h-mid);
        s.cubicTo(w-k,h,w-near,h,w-span,h);
        s.lineTo(span,h);
        s.cubicTo(near,h,k,h,mid,h-mid);
        s.cubicTo(0,h-k,0,h-near,0,h-span);
        s.lineTo(0,span);
        s.cubicTo(0,near,0,k,mid,mid);
        s.cubicTo(k,0,near,0,span,0);
        s.close();return s;
    }
}
