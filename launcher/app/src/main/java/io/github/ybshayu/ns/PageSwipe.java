package io.github.ybshayu.ns;

/** Resolves one stream of raw window coordinates. A negative mode denotes a secondary page. */
final class PageSwipe {
    static final int NONE=0, APPS=1, SETTINGS=2, CONTROLS=3, QUICK_LEFT=4, QUICK_RIGHT=5, NEXT=6, PREVIOUS=7;
    private boolean active, locked;
    private int mode;
    private float x, y, width, height, top;

    void begin(float x, float y, int w, int h, int mode, int barHeight, boolean locked) {
        this.x=x;
        this.y=y;
        this.width=w;
        this.height=h;
        this.mode=mode;
        this.locked=locked;
        top=barHeight*Math.min(w/1280f,h/720f);
        active=w>0&&h>0;
    }
    void cancel(){active=false;}

    int move(float px, float py, boolean music, boolean seeking) {
        if(!active||seeking)return NONE;
        float dx=px-x,dy=py-y;
        float horizontal=Math.abs(dx),vertical=Math.abs(dy);
        // A gesture that began on the player belongs to the player, even past its bounds.
        if(music&&horizontal>=vertical)return NONE;
        if(mode!=2&&y<=top&&dy>65*Math.min(width/1280f,height/720f)&&dy>horizontal*1.5f)
            return CONTROLS;
        if(mode==0||mode==1){
            // The bezel can hide the status bar. Start on the upper right card
            // below it too, leaving the lower half for music and Dock gestures.
            if(!music&&x>=width*2f/3f&&y<height*.45f
                    &&dy>height*.10f&&dy>horizontal*1.5f)return CONTROLS;
            if(-dy>height*.14f&&-dy>horizontal*1.5f){
                if(x<=width*.15f)return QUICK_LEFT;
                if(x>=width*.85f)return QUICK_RIGHT;
            }
        }
        if(music)return NONE;
        if(mode>=0){
            // Reserve just the outermost pixels. A wider edge steals ordinary swipes.
            if(x<=6)return dx>90&&dx>vertical*1.5f?APPS:NONE;
            if(x>=width-6)return -dx>90&&-dx>vertical*1.5f?SETTINGS:NONE;
            if(locked)return NONE;
        }
        if(horizontal<=width*(mode<0?.12f:.10f)||horizontal<=vertical*1.6f)return NONE;
        return dx<0?NEXT:PREVIOUS;
    }
}
