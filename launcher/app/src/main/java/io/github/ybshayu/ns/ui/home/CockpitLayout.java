package io.github.ybshayu.ns.ui.home;

/** Logical dimensions, scaled uniformly by ScalingRoot. No 16:9 letterboxing. */
public final class CockpitLayout {
    public static final int STATUS_HEIGHT=57;
    static final int DOCK_TILE_OFFSET=3;
    // Slot zero is the fixed group. The persisted app positions still start at one.
    static int fixedDockIcons(int page){return page==0?3:1;}
    static int dockIcons(int page,int slots){return slots-1+fixedDockIcons(page);}
    static int dailyDockCell(int width,int slots){return width/dockIcons(0,slots);}
    public static final class Box {
        public int x, y, w, h;
        void set(int x, int y, int w, int h) {
            this.x=x; this.y=y; this.w=w; this.h=h;
        }
        public int right() { return x+w; }
        public int bottom() { return y+h; }
    }
    public final Box car=new Box(), audio=new Box(), weather=new Box(), dock=new Box();
    public int status;
    boolean coverModes;
    public void fit(int page, int w, int h) {fit(page,w,h,false);}
    void fit(int page, int w, int h, boolean showModes) {
        coverModes=page==2&&showModes;
        status=page==2 ? 0 : STATUS_HEIGHT;
        car.set(0,0,0,0); weather.set(0,0,0,0); audio.set(0,0,0,0);
        if (page==0) {
            int col=(w-52)/3;
            int height=h-status-114;
            car.set(14,status,col,height);
            audio.set(26+col,status,w-52-2*col,height);
            weather.set(w-14-col,status,col,height);
            dock.set(14,h-88-10,w-28,88);
        } else if (page==1) {
            int side=Math.max(361, Math.min(520,Math.round(w*.282f)));
            int height=h-status-13, upper=Math.round((height-12)*.525f);
            dock.set(12,status,94,height);
            car.set(118,status,w-144-side,height);
            weather.set(w-14-side,status,side,upper);
            audio.set(weather.x,status+12+upper,side,height-12-upper);
        } else {
            dock.set(17,h-94-12,w-34,94);
            // Borrow space from all shortcuts equally. Keep title width and every app slot.
            audio.set(34,dock.y,Math.min(540,Math.round(w*.316f))+(coverModes?114:0),dock.h);
        }
    }
}
