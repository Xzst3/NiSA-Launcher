package cn.hoax.tv;

public final class TVControlsTest {
    private static int count;
    private static void check(boolean ok){
        if(!ok)throw new AssertionError("TV control check "+(count+1));
        count++;
    }
    public static void main(String[] args){
        ListeningLayout box=new ListeningLayout();
        for(int[] screen:new int[][]{{640,480},{720,480},{720,576},{800,480},{854,480},
                {960,540},{1024,768},{1280,720},{1366,768},{1920,1080},{2560,1080},{3840,2160}}){
            float scale=ListeningLayout.scale(screen[0],screen[1]);
            int w=(int)Math.ceil(screen[0]/scale),h=(int)Math.ceil(screen[1]/scale);
            box.fit(w,h);
            check(box.left>=box.safe-1 && box.x+box.w<=w-box.safe+1);
            check(box.top>=box.clockY+26 && box.top+box.side<h*.95f-42);
            check(box.time>box.track && box.controls-51*box.size>box.time+11*box.size);
            check(box.target(box.safe+33,box.clockY)==ListeningLayout.NONE);
            check(box.target(w-box.safe-208,box.clockY)==ListeningLayout.NONE);
            check(box.target(box.left+box.side/2,h/2f)==ListeningLayout.ALBUM);
            check(box.target(box.center,box.track)==ListeningLayout.SEEK);
            check(box.target(box.center,box.wave)==ListeningLayout.WAVE);
            check(Math.abs(box.ratio(box.center)-.5f)<.0001f);
            check(box.ratio(0)==0 && box.ratio(w)==1);
            for(int i=-1;i<=1;i++)check(box.target(box.center+box.step*i,box.controls)==ListeningLayout.PLAY+i);
            check(box.starOpacity(box.left+box.side/2,h/2f,10)==0);
            check(box.target(w-box.safe-51,box.clockY)==ListeningLayout.NONE);
        }
        check(ListeningLayout.nextStyle(ListeningLayout.SIMPLE)==ListeningLayout.DESKTOP);
        check(ListeningLayout.nextStyle(ListeningLayout.DESKTOP)==ListeningLayout.STARS);
        check(ListeningLayout.nextStyle(ListeningLayout.STARS)==ListeningLayout.SIMPLE);
        RemoteSeek keys=new RemoteSeek();
        for(int direction:new int[]{1,-1}){
            keys.start(direction,20,1,30000,92000);
            check(!keys.repeat(direction,370,1));
            check(keys.finish(direction,1,false)==ListeningLayout.PLAY+direction);
            check(keys.finish(direction,1,false)==ListeningLayout.NONE);
            keys.start(direction,20,1,30000,92000);
            check(keys.repeat(direction,450,1));
            check(keys.position==30000+direction*10000);
            check(keys.repeat(direction,9900,1));
            check(keys.ratio()==(direction>0?1:0));
            check(keys.finish(direction,1,false)==ListeningLayout.SEEK);
            keys.start(direction,0,2,5000,12000);
            check(!keys.repeat(direction,900,3));
            check(keys.finish(direction,3,false)==ListeningLayout.NONE);
            keys.start(direction,0,3,6000,12000);
            check(keys.finish(direction,3,true)==ListeningLayout.NONE);
            keys.start(direction,0,4,0,0);
            check(!keys.repeat(direction,880,4));
        }
        CoverPress touch=new CoverPress();
        touch.start(true,400,200,ListeningLayout.NONE,10);
        check(touch.finish(400,200,ListeningLayout.NONE)==ListeningLayout.NONE);
        touch.start(true,400,200,ListeningLayout.ALBUM,10);
        check(touch.finish(200,210,ListeningLayout.NONE)==ListeningLayout.NEXT);
        touch.start(true,400,200,ListeningLayout.SEEK,10);
        touch.move(520,205);
        check(touch.seeking() && touch.finish(530,205,ListeningLayout.NONE)==ListeningLayout.SEEK);
        touch.start(true,400,200,ListeningLayout.NONE,10);
        check(touch.hold() && touch.finish(400,200,ListeningLayout.NONE)==CoverPress.IGNORE);
        System.out.println(count+" TV controls and layout checks passed");
    }
}
