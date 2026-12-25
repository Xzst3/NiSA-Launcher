package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.widget.FrameLayout;

/** Keep a drawer drag in the same coordinate space when the drawer is replaced by Home. */
public final class LauncherStage extends FrameLayout {
    private static final int HOVER_MS=350;
    private final RectF portal=new RectF(),slot=new RectF(),label=new RectF();
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private HomeScreen home;
    private Runnable openHome;
    private String pkg;
    private Drawable icon;
    private boolean hovering,placing;
    private float x,y;
    private long downTime;

    public LauncherStage(Context context){
        super(context);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(22);
        paint.setTextAlign(Paint.Align.CENTER);
    }
    public void bind(HomeScreen home,Runnable openHome){
        this.home=home;this.openHome=openHome;
    }
    public boolean transferring(){return pkg!=null;}
    public void drawerDrag(String id){
        // Cancelling the drawer touch during the hand-off must not end the dock drag.
        if(placing)return;
        clearTransfer();
        if(id==null||home==null)return;
        pkg=id;
        icon=home.strip.appIcon(id);
        float cx=getWidth()*.5f;
        portal.set(cx-163,0,cx+163,94);
        invalidate();
    }
    public boolean clearTransfer(){
        if(!transferring())return false;
        removeCallbacks(enterHome);
        if(placing){home.strip.previewPin(null,-1);home.pinning(false);}
        pkg=null;icon=null;hovering=false;placing=false;
        invalidate();return true;
    }
    private final Runnable enterHome=new Runnable(){
        public void run(){
            if(!hovering||!transferring()||!isShown())return;
            placing=true;hovering=false;
            cancelDrawer();
            openHome.run();
            home.pinning(true);
            invalidate();
        }
    };
    private void cancelDrawer(){
        MotionEvent e=MotionEvent.obtain(downTime,SystemClock.uptimeMillis(),MotionEvent.ACTION_CANCEL,x,y,0);
        try{super.dispatchTouchEvent(e);}finally{e.recycle();}
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            clearTransfer();downTime=e.getDownTime();
        }
        x=e.getX();y=e.getY();
        if(!transferring())return super.dispatchTouchEvent(e);
        if(placing){
            if(action==MotionEvent.ACTION_MOVE){
                home.strip.previewPin(pkg,home.strip.slotAt(x,y,slot));
            }else if(action==MotionEvent.ACTION_UP){
                int position=home.strip.slotAt(x,y,slot);
                if(position>0)home.strip.pin(pkg,position);
                clearTransfer();
            }else if(action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN){
                clearTransfer();
            }
            invalidate();return true;
        }
        boolean inside=action==MotionEvent.ACTION_MOVE&&portal.contains(x,y);
        if(inside!=hovering){
            hovering=inside;removeCallbacks(enterHome);
            if(inside)postDelayed(enterHome,HOVER_MS);
        }
        invalidate();
        return super.dispatchTouchEvent(e);
    }
    @Override protected void onDetachedFromWindow(){
        clearTransfer();super.onDetachedFromWindow();
    }
    @Override protected void dispatchDraw(Canvas c){
        super.dispatchDraw(c);
        if(!transferring())return;
        if(!placing){
            // The hint occupies the top of the drawer only for the duration of a drag.
            label.set(portal.left,4,portal.right,72);
            drawLabel(c,label,hovering?"保持按住，进入桌面":"拖到这里进入桌面",hovering);
            if(hovering||y<152)drawIcon(c,x,y+59,54);
            return;
        }
        int position=home.strip.slotAt(x,y,slot);
        if(position>0){
            slot.inset(3,3);
            paint.setColor(0x904c99ff);c.drawRoundRect(slot,17,17,paint);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(3);
            paint.setColor(0xffe7f6ff);c.drawRoundRect(slot,17,17,paint);
            paint.setStyle(Paint.Style.FILL);
        }
        String hint=home.strip.dropHint(position);
        if(hint!=null){
            float cx=getWidth()*.5f;
            label.set(cx-140,3,cx+140,54);
            drawLabel(c,label,hint,false);
        }
        if(position>0&&home.pageIndex()==1)drawIcon(c,slot.right+42,y,62);
        else drawIcon(c,x,y-(position>0?84:48),62);
    }
    private void drawLabel(Canvas c,RectF rect,String hint,boolean active){
        paint.setColor(active?0xff176cda:0xff19324f);
        c.drawRoundRect(rect,23,23,paint);
        paint.setColor(0xfff7fbff);
        c.drawText(hint,rect.centerX(),rect.centerY()-(paint.ascent()+paint.descent())*.5f,paint);
    }
    private void drawIcon(Canvas c,float cx,float cy,int size){
        if(icon==null)return;
        int l=Math.max(0,Math.min((int)cx-size/2,getWidth()-size));
        int t=Math.max(0,Math.min((int)cy-size/2,getHeight()-size));
        icon.setBounds(l,t,l+size,t+size);
        icon.draw(c);
    }
}
