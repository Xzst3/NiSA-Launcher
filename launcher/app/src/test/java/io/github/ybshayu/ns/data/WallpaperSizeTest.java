package io.github.ybshayu.ns.data;

public final class WallpaperSizeTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args) {
        check(WallpaperSize.screen(3840,2160,1920,1080,128L<<20)==2);
        check(WallpaperSize.screen(3840,2160,800,480,64L<<20)==4);
        check(WallpaperSize.screen(3840,2160,1024,600,64L<<20)==2);
        check(WallpaperSize.screen(3840,2160,1024,600,32L<<20)==4);
        check(WallpaperSize.screen(3840,2160,1920,1080,16L<<20)==4);
        check(WallpaperSize.screen(1920,1080,1024,600,64L<<20)==1);
        check(WallpaperSize.screen(2400,2400,1024,600,64L<<20)==2);
        check(WallpaperSize.screen(0,0,1024,600,64L<<20)==0);
        check(WallpaperSize.thumbnail(180,18000,256)>=32);
        int count=0;
        for(int w:new int[]{1,64,640,789,1920,4096,14000,65535,Integer.MAX_VALUE})
        for(int h:new int[]{1,85,480,1080,2160,16384,65535,Integer.MAX_VALUE})
        for(int limit:new int[]{16,32,48,64,128,256}){
            int s=WallpaperSize.screen(w,h,800,480,(long)limit<<20);
            check(s>0&&(s&(s-1))==0);
            long a=(w+(long)s-1)/s,b=(h+(long)s-1)/s;
            check(a<=2400&&b<=2400&&a*b*4<=((long)limit<<17));
            int thumb=WallpaperSize.thumbnail(w,h,256);
            check(thumb>0&&(thumb&(thumb-1))==0);
            check(((w+(long)thumb-1)/thumb)*((h+(long)thumb-1)/thumb)<=2*256*256);
            count++;
        }
        System.out.println("PASS "+count+" wallpaper and thumbnail bounds");
    }
}
