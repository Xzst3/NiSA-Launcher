package io.github.ybshayu.ns;

public class PageSwipeTest {
    private static int count;
    private static void check(int actual,int expected) {
        count++;
        if(actual!=expected)throw new AssertionError(count+": "+actual+" expected "+expected);
    }
    public static void main(String[] args) {
        for(int[] screen:new int[][]{{800,480},{1024,600},{1280,720},{1920,1080},{1280,480}}){
            int w=screen[0],h=screen[1];
            for(int page=-1;page<3;page++){
                PageSwipe g=new PageSwipe();
                check(g.move(0,0,false,false),PageSwipe.NONE);
                g.begin(.5f*w,.5f*h,w,h,page,56,false);
                check(g.move(.25f*w,.5f*h,false,false),PageSwipe.NEXT);
                check(g.move(.75f*w,.5f*h,false,false),PageSwipe.PREVIOUS);
                check(g.move(.53f*w,.5f*h,false,false),PageSwipe.NONE);
                check(g.move(.08f*w,.5f*h,true,false),PageSwipe.NONE);
                check(g.move(.9f*w,.5f*h,true,true),PageSwipe.NONE);
                g.cancel();
                check(g.move(.9f*w,.5f*h,false,false),PageSwipe.NONE);
                g.begin(w*.4f,4,w,h,page,56,false);
                check(g.move(w*.4f,h*.5f,false,false),page==2?PageSwipe.NONE:PageSwipe.CONTROLS);
                int rightPull=page==0||page==1?PageSwipe.CONTROLS:PageSwipe.NONE;
                g.begin(w*.71f,h*.31f,w,h,page,57,false);
                check(g.move(w*.71f,h*.36f,false,false),PageSwipe.NONE);
                check(g.move(w*.71f,h*.51f,true,false),PageSwipe.NONE);
                check(g.move(w*.71f,h*.51f,true,true),PageSwipe.NONE);
                check(g.move(w*.71f,h*.51f,false,false),rightPull);
                g.cancel();
                check(g.move(w*.71f,h*.51f,false,false),PageSwipe.NONE);
                g.begin(w-4,h*.18f,w,h,page,57,true);
                check(g.move(w-4-h*.04f,h*.34f,false,false),rightPull);
                g.begin(w*.82f,h*.44f,w,h,page,57,false);
                check(g.move(w*.82f-h*.12f,h*.56f,false,false),PageSwipe.NONE);
                check(g.move(w*.56f,h*.46f,false,false),PageSwipe.NEXT);
                g.begin(w*.59f,h*.22f,w,h,page,57,false);
                check(g.move(w*.59f,h*.55f,false,false),PageSwipe.NONE);
                g.begin(w*.91f,h*.44f,w,h,page,57,false);
                check(g.move(w*.91f,h*.62f,false,false),rightPull);
                g.begin(w*.91f,h*.48f,w,h,page,57,false);
                check(g.move(w*.91f,h*.75f,false,false),PageSwipe.NONE);
                g.begin(w*.9f,h*.86f,w,h,page,57,false);
                check(g.move(w*.9f,h*.99f,false,false),PageSwipe.NONE);
                g.begin(w*.1f,.7f*h,w,h,page,56,false);
                check(g.move(w*.1f,.3f*h,false,false),page==0||page==1?PageSwipe.QUICK_LEFT:PageSwipe.NONE);
                g.begin(w*.9f,.7f*h,w,h,page,56,false);
                check(g.move(w*.9f,.3f*h,false,false),page==0||page==1?PageSwipe.QUICK_RIGHT:PageSwipe.NONE);
                g.begin(.7f*w,.4f*h,w,h,page,56,true);
                check(g.move(.25f*w,.4f*h,false,false),page<0?PageSwipe.NEXT:PageSwipe.NONE);
                g.begin(0,240,w,h,page,56,false);
                check(g.move(w*.4f,240,false,false),page<0?PageSwipe.PREVIOUS:PageSwipe.APPS);
                g.begin(w-1,240,w,h,page,56,false);
                check(g.move(w*.5f,240,false,false),page<0?PageSwipe.NEXT:PageSwipe.SETTINGS);
            }
        }
        System.out.println("PASS "+count+" gesture checks on 5 screens");
    }
}
