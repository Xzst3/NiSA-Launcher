package cn.hoax.tv;

import android.graphics.*;
import android.text.TextPaint;
import android.text.TextUtils;

final class PlayerArt {
    final TextPaint text=new TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    final Bitmap album=placeholder();

    // Draw once. The placeholder needs no packaged wallpaper or network request.
    private static Bitmap placeholder(){
        final int w=416;
        Bitmap b=Bitmap.createBitmap(w,w,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);
        p.setShader(new LinearGradient(20,-20,340,425,
                new int[]{0xff85e2f3,0xff506fd9,0xff442d8d,0xff161933},null,Shader.TileMode.CLAMP));
        c.drawRect(0,0,w,w,p);
        p.setShader(new RadialGradient(392,180,268,0x95ed8cdc,0x00e98aff,Shader.TileMode.CLAMP));
        c.drawRect(0,0,w,w,p);
        c.translate(w/2,w/2);
        p.setShader(new SweepGradient(0,0,new int[]{
                0xff11122b,0xff333254,0xff19162d,0xff0c1022,0xff282e50,
                0xff18182d,0xff11122b,0xff434a6b,0xff11122b},null));
        c.drawCircle(0,0,156,p);
        p.setShader(null);p.setStyle(Paint.Style.STROKE);
        for(int i=61;i<=154;i+=4){
            p.setColor(i%3==0?0x1dabbde7:0x148797d4);
            c.drawCircle(0,0,i,p);
        }
        p.setColor(0x609db5f1);p.setStrokeWidth(1.7f);c.drawCircle(0,0,156,p);
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(-40,-30,20,43,0xff70f0ea,0xff9775ff,Shader.TileMode.CLAMP));
        c.drawCircle(0,0,53,p);p.setShader(null);
        p.setColor(0xff171b35);c.drawCircle(0,0,8,p);
        return b;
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
        text.setTypeface(Typeface.DEFAULT_BOLD);
        text.setTextSize(size); text.setColor(color);
        text.setTextAlign(center?Paint.Align.CENTER:Paint.Align.LEFT);
        c.drawText(s,x,cy-(text.ascent()+text.descent())*.5f,text);
    }
    static void blur(Bitmap b,int radius){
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
}
