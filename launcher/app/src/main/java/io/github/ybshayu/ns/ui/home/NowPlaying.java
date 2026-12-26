package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import io.github.ybshayu.ns.data.DataHub;

/** Same seek gesture and ten-unit track in both full players. */
final class NowPlaying extends View {
    private final CockpitArt art;
    private final DataHub hub;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF album=new RectF(),r=new RectF(),track=new RectF();
    private final Path triangle=new Path();
    private final int slop;
    private BitmapShader picture;
    private Bitmap displayed;
    private int page;
    private float cx,cy,step,downX,downY,drag=-1;
    private boolean moved,choosing,tracking,readOnlyTrack;
    private DataHub.Music dragSource;
    private int dragRevision;

    private void cancelStaleDrag(){
        if(drag>=0&&(dragSource!=hub.now||dragRevision!=dragSource.trackRevision))cancelTouch();
    }
    boolean tracking(){return tracking;}
    boolean choosingPlayer(){return choosing;}
    private void cancelTouch(){
        removeCallbacks(hold);
        tracking=choosing=moved=false;
        drag=-1;pressedKey=2;invalidate();
    }
    private final Runnable hold=new Runnable(){
        @Override public void run(){
            if(!isShown()||!hasWindowFocus()||moved||drag>=0||host.hasMenu())return;
            choosing=true;
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            host.choosePlayer();
        }
    };
    @Override protected void onDetachedFromWindow(){cancelTouch();super.onDetachedFromWindow();}
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(!focused)cancelTouch();
    }
    private int pressedKey=2;
    private final HomeScreen host;
    NowPlaying(Context c, CockpitArt art, DataHub hub, HomeScreen host) {
        super(c);this.art=art;this.hub=hub;this.host=host;
        slop=ViewConfiguration.get(c).getScaledTouchSlop();
        setContentDescription("音乐播放控制，轻点封面或曲名打开播放器，长按选择播放器，左滑下一首，右滑上一首");
    }
    void configure(int index){if(page!=index)cancelTouch();page=index;arrange();invalidate();}
    boolean dragging(){return drag>=0;}
    RectF progressTrack(){return track;}
    float spectrumHeight(){
        float clearance=page==0?getHeight()*.675f+16:Math.max(album.bottom,album.centerY()+34);
        return Math.min(28,track.top-clearance-12);
    }
    protected void onSizeChanged(int w,int h,int ow,int oh){arrange();}
    private void arrange(){
        float w=getWidth(),h=getHeight();
        if(w==0||h==0)return;
        track.setEmpty();cx=w/2;
        if(page==0){
            float s=Math.min(w*.68f,h*.45f),top=(h*.57f-s)/2;
            album.set(cx-s/2,top,cx+s/2,top+s);
            track.set(w*.09f,h*.810f-5,w*.91f,h*.810f+5);
            cy=h*.90f;step=w*.23f;
        }else if(page==1){
            float s=Math.min(h*.34f,w*.30f),top=h*.26f-s*.5f;
            album.set(24,top,24+s,top+s);
            track.set(28,h*.638f-5,w-28,h*.638f+5);
            cy=h*.81f;step=w*.26f;
        }else{
            album.set(5,(h-55)/2,60,(h+55)/2);
            cx=w-82;cy=h/2;step=52;
        }
        updateCover(hub.now,true);
    }
    private void updateCover(DataHub.Music song,boolean resize){
        Bitmap bmp=song.artwork!=null?song.artwork:art.album;
        if(!resize&&displayed==bmp)return;
        if(displayed!=bmp){
            displayed=bmp;
            picture=bmp==null?null:new BitmapShader(bmp,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
        }
        if(picture==null)return;
        float scale=Math.max(album.width()/bmp.getWidth(),album.height()/bmp.getHeight());
        Matrix m=new Matrix();m.setScale(scale,scale);
        m.postTranslate(album.centerX()-bmp.getWidth()*scale*.5f,album.centerY()-bmp.getHeight()*scale*.5f);
        picture.setLocalMatrix(m);
    }
    private static String safe(String s){return s==null?"":s;}
    protected void onDraw(Canvas c){
        cancelStaleDrag();
        DataHub.Music m=hub.now;
        updateCover(m,false);
        float w=getWidth(),h=getHeight(),rad=album.width()*.165f;
        p.setColor(picture!=null?Color.WHITE:art.sub);p.setShader(picture);
        c.drawRoundRect(album,rad,rad,p);p.setShader(null);
        String title=safe(m.title),artist=safe(m.artist);
        if(title.isEmpty())title=m.source==1&&m.freq>0?String.valueOf(m.freq):m.playing?"正在播放":"未在播放";
        if(m.source==1)artist="";
        boolean single=artist.trim().length()==0;
        if(page==0){
            art.type(c,title,w/2,h*(single?.63f:.595f),31,art.ink,true,w-44);
            art.type(c,artist,w/2,h*.675f,21,art.sub,true,w-48);
        }else{
            float x=album.right+(page==2?16:20);
            float available=(page==2?cx-step-28:w-18)-x;
            art.type(c,title,x,album.centerY()-(single?0:page==2?12:19),page==2?21:28,art.ink,false,available);
            art.type(c,artist,x,album.centerY()+(page==2?14:21),page==2?16:20,art.sub,false,available);
        }
        if(!track.isEmpty()&&m.source!=1){
            p.setColor(art.ink);p.setAlpha(46);c.drawRoundRect(track,5,5,p);
            float ratio=drag>=0?drag:m.durationMs>0?Math.min(1,m.progressSec()*1000f/m.durationMs):0;
            if(ratio>0){
                c.save();c.clipRect(track.left,track.top,track.left+track.width()*ratio,track.bottom);
                p.setColor(art.ink);c.drawRoundRect(track,5,5,p);c.restore();
            }
        }
        p.setColor(art.ink);
        for(int i=-1;i<=1;i++){
            c.save();c.translate(cx+i*step,cy);
            if(pressedKey==i){p.setColor(art.ink);p.setAlpha(42);c.drawCircle(0,0,page==2?23:32,p);p.setColor(art.ink);}
            float s=(page==2?.83f:1.08f)*(i==0?1.28f:1f);c.scale(i<0?-s:s,s);
            if(i==0&&m.playing){
                r.set(-9,-12,-2,12);c.drawRoundRect(r,1.4f,1.4f,p);
                r.offset(11,0);c.drawRoundRect(r,1.4f,1.4f,p);
            }else{
                triangle.reset();triangle.moveTo(i==0?-7:-10,-10);triangle.lineTo(i==0?10:7,0);
                triangle.lineTo(i==0?-7:-10,10);triangle.close();c.drawPath(triangle,p);
                if(i!=0){r.set(7,-11,11,11);c.drawRoundRect(r,1,1,p);}
            }
            c.restore();
        }
    }
    private float ratio(float x){return Math.min(1,Math.max(0,(x-track.left)/track.width()));}
    // The seek bar reserves a touch band even when the current source cannot seek.
    private boolean overControls(float x,float y){
        return (track.isEmpty()||y>track.centerY()+25)
                && Math.abs(y-cy)<=Math.max(34,getHeight()*.105f)&&Math.abs(x-cx)<step*1.5f;
    }
    public boolean onTouchEvent(MotionEvent e){
        cancelStaleDrag();
        float x=e.getX(),y=e.getY();
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                removeCallbacks(hold);tracking=true;choosing=false;pressedKey=2;drag=-1;
                moved=false;downX=x;downY=y;
                readOnlyTrack=!track.isEmpty()&&hub.now.source!=1&&!hub.canSeek()
                        &&Math.abs(y-track.centerY())<=25&&x>=track.left&&x<=track.right;
                if(overControls(x,y)){
                    pressedKey=Math.round((x-cx)/step);invalidate();
                }
                if(!track.isEmpty()&&Math.abs(y-track.centerY())<=25&&hub.canSeek()){
                    dragSource=hub.now;dragRevision=dragSource.trackRevision;
                    drag=ratio(x);invalidate();
                }
                if(pressedKey==2&&drag<0&&(track.isEmpty()||y<track.centerY()-25))
                    postDelayed(hold,ViewConfiguration.getLongPressTimeout());
                return true;
            case MotionEvent.ACTION_MOVE:
                if(!tracking||choosing)return true;
                if(Math.abs(x-downX)>slop||Math.abs(y-downY)>slop)moved=true;
                if(moved)removeCallbacks(hold);
                if(moved&&pressedKey!=2){pressedKey=2;invalidate();}
                if(drag>=0){drag=ratio(x);invalidate();}
                return true;
            case MotionEvent.ACTION_UP:
                if(!tracking)return true;
                tracking=false;
                removeCallbacks(hold);
                if(choosing){choosing=false;return true;}
                boolean wasControl=pressedKey!=2;
                pressedKey=2;invalidate();
                if(readOnlyTrack)return true;
                if(drag>=0){drag=-1;host.actions.onSeek(ratio(x));invalidate();return true;}
                // Resolve only once on release. A scrub or a long press already returned above.
                float dx=x-downX,dy=y-downY;
                float threshold=Math.max(48,Math.min(76,getWidth()*.15f));
                if(Math.abs(dx)>=threshold&&Math.abs(dx)>1.5f*Math.abs(dy)){
                    if(dx<0)host.actions.onMusicNext();else host.actions.onMusicPrev();
                    return true;
                }
                if(moved||Math.abs(dx)>slop||Math.abs(dy)>slop)return true;
                if(wasControl&&overControls(x,y)){
                    if(x<cx-step*.5f)host.actions.onMusicPrev();
                    else if(x>cx+step*.5f)host.actions.onMusicNext();
                    else performClick();
                }else if(!wasControl&&(track.isEmpty()||Math.max(y,downY)<track.centerY()-25))host.openMusic();
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:cancelTouch();return true;
            default:return true;
        }
    }
    public boolean performClick(){super.performClick();host.actions.onMusicToggle();return true;}
}
