package cn.hoax.tv;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;

/** Fullscreen player. Only the FFT overlay redraws continuously. */
final class ListeningView extends View {
    final ListeningLayout box=new ListeningLayout();
    private final PlayerArt art=new PlayerArt();
    private final Music song;
    private boolean installed;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);
    private final RectF album=new RectF(),tmp=new RectF();
    private final Path triangle=new Path();
    private final ModeIcons modes=new ModeIcons();
    private Bitmap image;
    private Shader picture,back,oldPicture,oldBack;
    private long changed;
    private int pressed;
    int style;
    private boolean active;
    private float drag=-1;
    private String clock="",elapsed="",duration="";
    private int lastSec=-1,lastLength=-1;
    private static final int WHITE=0xfffdfcfc,SOFT=0xc8ffffff;
    private static final long FADE_MS=380;

    ListeningView(Context context,Music song){
        super(context);this.song=song;
        setContentDescription("Hoax 播放页。确定播放或暂停，左右切歌，上键切换样式，下键打开 Poweramp。左端循环，右端随机。长按上键切换随机，长按下键切换循环。");
        triangle.moveTo(-12,-16);
        triangle.quadTo(-12,-21,-7,-18);
        triangle.lineTo(17,-3);
        triangle.quadTo(22,0,17,3);
        triangle.lineTo(-7,18);
        triangle.quadTo(-12,21,-12,16);
        triangle.close();
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        if(w<=0||h<=0)return;
        box.fit(w,h);
        album.set(box.left,box.top,box.left+box.side,box.top+box.side);
        updateImage(w,h,true);
    }
    void running(boolean on){
        active=on;
        if(!on){oldBack=oldPicture=null;touch(0,-1);}
    }
    void touch(int key,float ratio){
        if(pressed==key&&drag==ratio)return;
        pressed=key;drag=ratio;invalidate();
    }
    void refresh(String clock,boolean installed){
        if(!active||getVisibility()!=VISIBLE)return;
        this.clock=clock;this.installed=installed;
        if(getWidth()>0&&!album.isEmpty())updateImage(getWidth(),getHeight(),false);
        invalidate();
    }
    private void updateImage(int w,int h,boolean resize){
        Bitmap b=song.artwork;
        if(b==null||b.isRecycled())b=art.album;
        if(!resize&&b==image)return;
        oldBack=resize||!active?null:back;
        oldPicture=oldBack==null?null:picture;
        changed=SystemClock.uptimeMillis();
        image=b;picture=null;
        Matrix m=new Matrix();
        if(b!=null){
            picture=new BitmapShader(b,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
            float scale=Math.max(box.side/b.getWidth(),box.side/b.getHeight());
            m.setScale(scale,scale);
            m.postTranslate(album.centerX()-scale*b.getWidth()/2,album.centerY()-scale*b.getHeight()/2);
            picture.setLocalMatrix(m);
        }

        // A tiny, precomposed diffuse backdrop. No readback or blur in the animation loop.
        Bitmap light=Bitmap.createBitmap(84,48,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(light);
        c.drawColor(0xff35415f);
        Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG);
        PlayerArt.crop(c,b,84,48,paint);
        PlayerArt.blur(light,6);
        int accent=light.getPixel(22,20)&0x00ffffff;
        paint.setShader(new LinearGradient(0,0,79,48,
                new int[]{0x380b0d1e,0x940e0e22,0xd9070816},null,Shader.TileMode.CLAMP));
        c.drawRect(0,0,84,48,paint);
        paint.setShader(new RadialGradient(24,21,40,0x72000000|accent,accent,Shader.TileMode.CLAMP));
        c.drawRect(0,0,84,48,paint);
        back=new BitmapShader(light,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
        m.setScale(w/84f,h/48f);back.setLocalMatrix(m);
    }
    private void layer(Canvas c,Shader bg,Shader face,int alpha){
        p.setColor(WHITE);p.setShader(bg);p.setAlpha(alpha);
        c.drawRect(0,0,getWidth(),getHeight(),p);
        p.setShader(null);
        float radius=box.side*.074f;
        for(int i=3;i>0;i--){
            tmp.set(album);tmp.inset(-i*4,-i*4);tmp.offset(0,8+i*3);
            p.setColor(0xff090518);p.setAlpha(alpha*(4-i)/23);
            c.drawRoundRect(tmp,radius+i*4,radius+i*4,p);
        }
        p.setColor(WHITE);p.setShader(face);p.setAlpha(alpha);
        c.drawRoundRect(album,radius,radius,p);
        p.setShader(null);
    }
    @Override protected void onDraw(Canvas c){
        if(back==null)return;
        int alpha=255;
        if(oldBack!=null){
            alpha=(int)Math.min(255,(SystemClock.uptimeMillis()-changed)*255/FADE_MS);
            if(alpha<255){
                layer(c,oldBack,oldPicture,255);
                postInvalidateDelayed(33);
            }else oldBack=oldPicture=null;
        }
        layer(c,back,picture,alpha);
        art.number(c,clock,getWidth()-box.safe-51,box.clockY,30,WHITE,true);
        String name=song.title;
        String artist=song.artist;
        if(artist==null||artist.length()==0)artist=song.album;
        if(name==null||name.length()==0){
            name=!installed?"未找到 Poweramp":song.playing?"正在播放":"等待播放";
            artist="";
        }
        float s=box.size;
        boolean single=artist==null||artist.length()==0;
        float offset=style==ListeningLayout.SIMPLE?box.side*.092f:0;
        art.text.setTypeface(Typeface.DEFAULT_BOLD);art.text.setTextSize(56*s);
        float headline=56*s*Math.max(.74f,Math.min(1f,box.w/Math.max(1,art.text.measureText(name))));
        art.type(c,name,box.x-2,(single?(box.title+box.artist)*.5f:box.title)+offset,headline,WHITE,false,box.w);
        if(!single)art.type(c,artist,box.x,box.artist+offset,29*s,SOFT,false,box.w);
        drawTrack(c,song);
        PlaybackModes state=installed&&song.modes.known()?song.modes:null;
        box.showModes(state!=null);
        if(state!=null){
            float scale=box.size*1.68f;
            modes.draw(c,state,false,box.center-2*box.step,box.controls,scale,WHITE,pressed==ListeningLayout.REPEAT);
            modes.draw(c,state,true,box.center+2*box.step,box.controls,scale,WHITE,pressed==ListeningLayout.SHUFFLE);
        }
        for(int i=-1;i<=1;i++)drawButton(c,i,song.playing);
    }
    private static String fmt(int seconds){
        int m=seconds/60,s=seconds%60;
        return (m<10?"0":"")+m+":"+(s<10?"0":"")+s;
    }
    private void drawTrack(Canvas c,Music song){
        long durationMs=Math.max(0,song.durationMs);
        long positionMs=drag>=0?(long)(drag*durationMs):song.progressMs();
        float fraction=durationMs>0?Math.min(1f,(float)positionMs/durationMs):0;
        int length=(int)Math.min(Integer.MAX_VALUE,durationMs/1000L);
        int sec=(int)Math.min(Integer.MAX_VALUE,Math.max(0,positionMs)/1000L);
        if(sec!=lastSec){elapsed=fmt(sec);lastSec=sec;}
        if(length!=lastLength){duration=length==0?"--:--":fmt(length);lastLength=length;}
        float x=box.x,w=box.w,y=box.track,r=drag>=0?9:6;
        tmp.set(x,y-r,x+w,y+r);
        p.setColor(0x3bffffff);c.drawRoundRect(tmp,r,r,p);
        if(fraction>0){
            c.save();c.clipRect(x,y-r,x+w*fraction,y+r);
            p.setColor(WHITE);c.drawRoundRect(tmp,r,r,p);
            c.restore();
        }
        float size=20*box.size;
        art.number(c,elapsed,x,box.time,size,SOFT,false);
        art.number(c,duration,x+w-art.text.measureText(duration),box.time,size,SOFT,false);
    }
    private void drawButton(Canvas c,int index,boolean playing){
        float s=box.size;
        boolean down=pressed==ListeningLayout.PLAY+index;
        c.save();c.translate(box.center+index*box.step,box.controls);
        if(down)s*=.91f;
        c.scale(index<0?-s:s,s);
        p.setColor(WHITE);
        if(index==0){
            // Both states stand 42 units tall, just above the 38-unit skip glyphs.
            if(playing){
                tmp.set(-15,-21,-5,21);
                c.drawRoundRect(tmp,2.5f,2.5f,p);
                tmp.offset(20,0);
                c.drawRoundRect(tmp,2.5f,2.5f,p);
            }else{
                c.scale(1.1f,1.1f);
                c.drawPath(triangle,p);
            }
        }else{
            c.translate(-6,0);c.drawPath(triangle,p);
            tmp.set(19,-19,25,19);c.drawRoundRect(tmp,3,3,p);
        }
        c.restore();
    }
}
