package io.github.ybshayu.ns.ui;

/** Sizes before ScalingRoot applies its single, uniform landscape scale. */
public final class AppLabelSizes {
    public final int dock, side, drawer;
    public static final int GRID_EDGE=14, GRID_GAP=8, LABEL_INSET=5;

    public AppLabelSizes(int width,int height){
        float scale=Math.max(.1f,Math.min(width/1280f,height/720f));
        // A smaller screen needs larger design text. Keep enough room for the icons.
        dock=Math.max(20,Math.min(24,Math.round(18/scale)));
        side=Math.min(22,dock-1);
        drawer=Math.max(24,Math.min(28,Math.round(21/scale)));
    }

    public int columns(int width){
        // Leave space for seven full-width characters, even on the smaller 480p units.
        int pitch=Math.max(196,7*drawer+2*LABEL_INSET+GRID_GAP);
        return Math.max(4,Math.min(10,(width-2*GRID_EDGE+GRID_GAP)/pitch));
    }

    public int dockText(boolean vertical){return vertical?side:dock;}
    public static int dockIcon(boolean vertical){return vertical?44:40;}
    public static int dockGap(boolean vertical){return vertical?4:2;}
    public static int dockLine(boolean vertical){return vertical?30:32;}

    // Make a small adjustment for names like Poweramp on the side rail. Longer
    // labels stay at a readable size and let TextView place the ellipsis.
    public static int fit(int normal,int width,float measured){
        if(measured<=width||width<=0)return normal;
        int size=(int)(normal*(width-1)/measured);
        return Math.max(Math.max(17,normal-5),size);
    }
}
