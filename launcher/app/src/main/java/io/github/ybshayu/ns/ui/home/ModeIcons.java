package io.github.ybshayu.ns.ui.home;

import io.github.ybshayu.ns.data.PlaybackModes;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** Classic repeat on the left and shuffle on the right. All glyphs inherit the transport ink. */
final class ModeIcons {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF dst=new RectF();
    private final Path repeat=new Path(),one=new Path(),advance=new Path(),shuffle=new Path();

    ModeIcons(){
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(1.9f);
        // Two opposing curved arrows. Reverse both axes for the lower half.
        for(int d=-1;d<=1;d+=2){
            repeat.moveTo(-10*d,-.4f*d);
            repeat.cubicTo(-10*d,-5*d,-6.6f*d,-8.6f*d,-2*d,-8.6f*d);
            repeat.lineTo(3*d,-8.6f*d);repeat.lineTo(3*d,-11.6f*d);
            repeat.lineTo(10.5f*d,-6.4f*d);repeat.lineTo(3*d,-1.2f*d);
            repeat.lineTo(3*d,-4.2f*d);repeat.lineTo(-2*d,-4.2f*d);
            repeat.quadTo(-5.1f*d,-4.2f*d,-5.5f*d,-.4f*d);repeat.close();
        }
        one.moveTo(-2,-1.3f);one.lineTo(0,-3);one.lineTo(1.4f,-3);
        one.lineTo(1.4f,3);one.lineTo(-.65f,3);one.lineTo(-.65f,-.5f);
        one.lineTo(-2,.5f);one.close();

        advance.moveTo(-.5f,-2.5f);advance.lineTo(3,-2.5f);advance.lineTo(3,-5.7f);
        advance.lineTo(11,0);advance.lineTo(3,5.7f);advance.lineTo(3,2.5f);
        advance.lineTo(-.5f,2.5f);advance.close();
        // A single silhouette keeps the crossing legible even as a small outline.
        shuffle.moveTo(-10,-8.7f);
        shuffle.cubicTo(-5.9f,-8.7f,-3.6f,-6.5f,-1.3f,-3.5f);
        shuffle.quadTo(1.2f,-7.2f,4,-8.2f);
        shuffle.lineTo(4,-11.6f);shuffle.lineTo(11,-6.1f);shuffle.lineTo(4,-.8f);
        shuffle.lineTo(4,-3.8f);shuffle.quadTo(2.4f,-3.1f,1.1f,0);
        shuffle.quadTo(2.4f,3.1f,4,3.8f);shuffle.lineTo(4,.8f);
        shuffle.lineTo(11,6.1f);shuffle.lineTo(4,11.6f);shuffle.lineTo(4,8.2f);
        shuffle.quadTo(1.2f,7.2f,-1.3f,3.5f);
        shuffle.cubicTo(-3.6f,6.5f,-5.9f,8.7f,-10,8.7f);
        shuffle.lineTo(-10,4.2f);shuffle.quadTo(-6.6f,4.2f,-3.9f,0);
        shuffle.quadTo(-6.6f,-4.2f,-10,-4.2f);shuffle.close();
    }
    private void block(Canvas c,float l,float t,float r,float b){
        dst.set(l,t,r,b);c.drawRoundRect(dst,.45f,.45f,paint);
    }
    void draw(Canvas c,PlaybackModes modes,boolean random,float x,float y,float scale,int ink,boolean down){
        int mode=modes.selected(random);
        paint.setColor(ink);paint.setStyle(Paint.Style.FILL);
        c.save();c.translate(x,y);
        if(down)c.scale(.90f,.90f);
        if(!PowerampGlyphs.draw(c,random,mode,24*scale,dst,paint)){
            if(mode==0){paint.setStyle(Paint.Style.STROKE);scale*=.95f;}
            c.scale(scale,scale);
            if(random)drawShuffle(c,mode);else drawRepeat(c,mode);
        }
        c.restore();
    }
    private void drawShuffle(Canvas c,int mode){
        boolean songs=mode==2||mode==4,lists=mode==3||mode==4;
        if(songs){
            for(int i=-1;i<=1;i++)block(c,-12,i*5-1.45f,-6.8f,i*5+1.45f);
            c.translate(3,0);c.scale(.77f,.87f);
        }
        if(lists){
            block(c,-10,8.1f,-6.2f,11.5f);block(c,-4.5f,8.1f,-.7f,11.5f);
            c.translate(0,-1.8f);c.scale(1,.87f);
        }
        c.drawPath(shuffle,paint);
    }
    private void drawRepeat(Canvas c,int mode){
        if(mode==2||mode==5){
            if(mode==5){block(c,9.2f,-6,12,6);c.translate(-2,0);c.scale(.88f,1);}
            block(c,-11,-2.5f,-7.4f,2.5f);block(c,-5.8f,-2.5f,-2.2f,2.5f);
            c.drawPath(advance,paint);
        }else if(mode==4){
            c.drawPath(one,paint);
            block(c,-7,-7,-4,7);block(c,4,-7,7,7);
        }else{
            c.drawPath(repeat,paint);
            if(mode==3)c.drawPath(one,paint);
        }
    }
}
