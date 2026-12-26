package io.github.ybshayu.ns.ui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.GridView;

/** One in-window drag for a GridView or a shortcut strip. No system drag service or overlays. */
public abstract class AppDrag {
    private final ViewGroup host;
    private final GridView grid;
    private final int minIndex,slop;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF bounds=new RectF();
    private int source=-1,target=-1;
    private float downX,downY,x,y,offsetX,offsetY;
    private boolean tracking,moved,forwardCancel;
    private Bitmap shadow;

    public AppDrag(ViewGroup parent,int minIndex){
        host=parent;
        grid=parent instanceof GridView?(GridView)parent:null;
        this.minIndex=minIndex;
        slop=ViewConfiguration.get(parent.getContext()).getScaledTouchSlop();
    }

    protected abstract void drop(int from,int to);
    protected abstract void menu(int position);
    protected void started(int position,View tile){}
    protected void moving(){}
    protected void stopped(boolean selecting){}

    private int first(){return grid==null?0:grid.getFirstVisiblePosition();}
    public boolean active(){return source>=0;}

    /** Called by a tile's long-click listener. Keyboard long clicks still open its menu. */
    public void begin(View v){
        int index=host.indexOfChild(v);
        if(index<0||active())return;
        int position=first()+index;
        if(!tracking||position<minIndex||v.getWidth()<1||v.getHeight()<1){
            menu(position);return;
        }
        v.setPressed(false);
        try{
            shadow=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
            v.draw(new Canvas(shadow));
        }catch(OutOfMemoryError error){
            shadow=null;menu(position);return;
        }
        source=target=position;
        moved=false;
        offsetX=v.getLeft()-downX;offsetY=v.getTop()-downY;
        started(source,v);
        host.requestDisallowInterceptTouchEvent(true);
        host.invalidate();
    }

    public boolean handle(MotionEvent e){
        if(forwardCancel)return false;
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            cancel();
            tracking=true;
            downX=x=e.getX();downY=y=e.getY();
            return false;
        }
        if(!active()){
            if(action!=MotionEvent.ACTION_MOVE)tracking=false;
            return false;
        }
        x=e.getX();y=e.getY();
        if(!moved&&(Math.abs(x-downX)>slop||Math.abs(y-downY)>slop)){
            moved=true;
            moving();
        }
        if(action==MotionEvent.ACTION_MOVE){
            target=nearest();
            if(grid!=null&&moved&&!autoScrolling)scroll.run();
            host.invalidate();
        }else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL
                ||action==MotionEvent.ACTION_POINTER_DOWN){
            int from=source,to=nearest();
            boolean reorder=moved;
            // Retire the original child gesture without launching the app on release.
            MotionEvent cancel=MotionEvent.obtain(e);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            forwardCancel=true;
            try{host.dispatchTouchEvent(cancel);}
            finally{forwardCancel=false;cancel.recycle();}
            end(action==MotionEvent.ACTION_UP&&!reorder);
            if(action==MotionEvent.ACTION_UP){
                if(!reorder)menu(from);
                else if(to>=minIndex&&to!=from)drop(from,to);
            }
        }
        return true;
    }

    public void cancel(){end(false);}

    private void end(boolean selecting){
        tracking=false;
        if(!active())return;
        source=target=-1;
        stopped(selecting);
        shadow=null;
        host.removeCallbacks(scroll);
        autoScrolling=false;
        host.requestDisallowInterceptTouchEvent(false);
        host.invalidate();
    }

    private boolean autoScrolling;
    private final Runnable scroll=new Runnable(){
        public void run(){
            autoScrolling=false;
            if(!active()||grid==null||x<0||x>=grid.getWidth()||y<0||y>=grid.getHeight())return;
            int edge=Math.min(54,grid.getHeight()/5);
            int direction=y<edge?-1:y>=grid.getHeight()-edge?1:0;
            if(direction==0||!grid.canScrollVertically(direction))return;
            autoScrolling=true;
            grid.smoothScrollBy(direction*edge,140);
            grid.postDelayed(this,155);
        }
    };

    private int nearest(){
        if(!moved)return source;
        if(x<0||y<0||x>=host.getWidth()||y>=host.getHeight())return -1;
        int best=-1;
        float distance=Float.MAX_VALUE;
        for(int i=0;i<host.getChildCount();i++){
            View item=host.getChildAt(i);
            // Use the same half-open slot bounds as pinning an app from the drawer.
            if(grid==null&&x>=item.getLeft()&&x<item.getRight()
                    &&y>=item.getTop()&&y<item.getBottom())return i<minIndex?-1:i;
            float dx=x-(item.getLeft()+item.getRight())*.5f;
            float dy=y-(item.getTop()+item.getBottom())*.5f;
            float d=dx*dx+dy*dy;
            if(d<distance){distance=d;best=first()+i;}
        }
        return best<minIndex?-1:best;
    }

    /** Translate only while drawing. Hit targets and recycled child views stay unmodified. */
    public boolean position(Canvas c,View child){
        int n=first()+host.indexOfChild(child);
        if(n==source)return false;
        int to=AppOrder.preview(n,source,target);
        if(to!=n){
            View next=host.getChildAt(to-first());
            if(next==null)return false;
            c.translate(next.getLeft()-child.getLeft(),next.getTop()-child.getTop());
        }
        return true;
    }
    public void beforeDraw(){
        if(active())target=nearest();
    }
    public void draw(Canvas c){
        if(!active()||shadow==null)return;
        View slot=host.getChildAt((target<0?source:target)-first());
        if(slot!=null){
            bounds.set(slot.getLeft()+3,slot.getTop()+2,slot.getRight()-3,slot.getBottom()-2);
            paint.setColor(0x55378bf9);
            c.drawRoundRect(bounds,18,18,paint);
        }
        float left=x+offsetX,top=y+offsetY;
        if(grid==null){
            left=Math.max(0,Math.min(left,host.getWidth()-shadow.getWidth()));
            top=Math.max(0,Math.min(top,host.getHeight()-shadow.getHeight()));
        }
        paint.setColor(0xeeffffff);
        c.save();
        c.scale(1.08f,1.08f,left+shadow.getWidth()*.5f,top+shadow.getHeight()*.5f);
        c.drawBitmap(shadow,left,top,paint);c.restore();
    }
}
