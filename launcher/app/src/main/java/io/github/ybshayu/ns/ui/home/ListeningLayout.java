package io.github.ybshayu.ns.ui.home;

/** Shared by the artwork, FFT overlay and hit tests in logical launcher pixels. */
final class ListeningLayout {
    static final int NONE=0, BACK=1, ALBUM=2, WAVE=3, SEEK=4, PREV=5, PLAY=6, NEXT=7, STYLE=8;
    static final int TOGGLE_TOOLS=9;
    boolean toolsVisible=true;
    static final int SIMPLE=0, DESKTOP=1, STARS=2;
    static final String[] STYLES={"简洁","全屏频谱","星尘光影"};
    int screenWidth,screenBottom;
    float left, top, side, x, w, title, artist, wave, track, time, controls;
    float center, step, size;

    void fit(int width, int height) {
        screenWidth=width;screenBottom=height;
        float available=height-56;
        side=Math.min(width*.365f, available*.81f);
        // Keep the controls close to the art even on panoramic screens.
        w=Math.min(width*.436f,side*1.56f);
        float gap=Math.min(width*.085f,side*.29f);
        left=(width-side-w-gap)*.5f;
        // Keep the columns together and leave a little extra room for the top controls.
        top=(height-side)*.5f+12f;
        x=left+side+gap;
        center=x+w*.5f;
        step=Math.min(w*.33f,218);
        size=Math.min(1.14f,side/442);
        title=top+side*.111f;
        artist=top+side*.257f;
        wave=top+side*.442f;
        track=top+side*.584f;
        time=track+38*size;
        controls=top+side*.866f;
    }
    static boolean inDock(CockpitLayout.Box d,boolean visible,float x,float y) {
        return visible&&x>=d.x&&x<d.right()&&y>=d.y&&y<d.bottom();
    }
    // The spectrum overlay draws last. Hide the entire halo before it intersects
    // the album, even while the artwork itself is fading between tracks.
    float starOpacity(float px,float py,float outerRadius) {
        float dx=Math.max(left-px,px-(left+side));
        float dy=Math.max(top-py,py-(top+side));
        float clearance=Math.max(dx,dy)-outerRadius-2f;
        return Math.max(0f,Math.min(1f,clearance/12f));
    }
    int target(float px,float py) {
        if(toolsVisible&&px<=116&&py<=92)return BACK;
        if(toolsVisible&&px>=screenWidth-338&&px<=screenWidth-148&&py<88)return STYLE;
        if(px>=left&&px<left+side&&py>=top&&py<top+side)return ALBUM;
        if(px<x-18||px>x+w+18)return NONE;
        if(Math.abs(py-track)<=30*size)return SEEK;
        if(Math.abs(py-wave)<=32*size)return WAVE;
        if(Math.abs(py-controls)<=61*size){
            for(int i=-1;i<=1;i++)if(Math.abs(px-center-i*step)<=66*size)return PLAY+i;
        }
        return NONE;
    }
    float ratio(float px){return Math.min(1f,Math.max(0f,(px-x)/w));}
}
