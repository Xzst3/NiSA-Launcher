package io.github.ybshayu.ns.data;

/** Power-of-two sampling for old BitmapFactory decoders. Dimensions are physical pixels. */
public final class WallpaperSize {
    private WallpaperSize() {}

    public static int screen(int w,int h,int screenW,int screenH,long heapBytes) {
        int targetW=Math.max(1,Math.max(screenW,screenH));
        int targetH=Math.max(1,Math.min(screenW,screenH));
        // Allow at most one eighth of the VM heap per full-size ARGB picture.
        long pixels=Math.max(512L*1024,heapBytes/32);
        return sample(w,h,targetW,targetH,2400,pixels);
    }
    public static int thumbnail(int w,int h,int target) {
        return sample(w,h,target,1,target*2,2L*target*target);
    }
    private static int sample(int w,int h,int minW,int minH,int maxSide,long pixels) {
        if(w<1||h<1||minW<1||minH<1||maxSide<1)return 0;
        int factor=1;
        while(w>maxSide||h>maxSide||(long)w*h>pixels||(w/2>=minW&&h/2>=minH)) {
            if(factor>(1<<29))return 0;
            factor*=2;
            w=w/2+(w&1);
            h=h/2+(h&1);
        }
        return factor;
    }
}
