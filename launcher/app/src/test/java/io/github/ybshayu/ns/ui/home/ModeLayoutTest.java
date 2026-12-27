package io.github.ybshayu.ns.ui.home;

public final class ModeLayoutTest {
    public static void main(String[] args){
        CockpitLayout layout=new CockpitLayout();
        CardControls row=new CardControls();
        ListeningLayout player=new ListeningLayout();
        int count=0;
        for(int w=1280;w<=3200;w+=10){
            for(int h:new int[]{720,768,800,960}){
                player.fit(w,h);
                checkControls(player);
                for(int page=0;page<3;page++){
                    layout.fit(page,w,h);
                    CockpitLayout.Box b=layout.audio;
                    row.fit(page,b.w,b.h,false);
                    float normalTitle=row.titleRight(), normalStep=row.step;
                    assert row.hit(row.center+2*row.step,row.y,b.h,0)==CardControls.NONE;
                    layout.fit(page,w,h,true);
                    row.fit(page,b.w,b.h,true);
                    assert row.step>=50;
                    assert row.hit(row.center+row.step*2,row.y,b.h,0)==2;
                    if(page!=2)assert Math.abs(row.center-b.w*.5f)<.01f;
                    if(page==2){
                        assert row.titleRight()>=normalTitle;
                        assert (layout.dock.right()-b.right()-20)/6>=112;
                    }
                    float track=page==2?0:b.h*(page==0?.810f:.638f);
                    for(int i=-2;i<=2;i++){
                        float x=row.center+i*row.step;
                        assert x>=25&&x<=b.w-25;
                        for(int dx=-24;dx<=24;dx++)
                            assert row.hit(x+dx,row.y,b.h,track)==i;
                        if(track>0)assert row.hit(x,track+25,b.h,track)==CardControls.NONE;
                    }
                    layout.fit(page,w,h,false);
                    row.fit(page,b.w,b.h,false);
                    assert row.step==normalStep;
                    count++;
                }
            }
        }
        System.out.println("Checked "+count+" music card / Dock layouts plus full-screen hit targets");
    }
    private static void checkControls(ListeningLayout box){
        float normal=box.step;
        box.showModes(true);
        assert box.step>=80*box.size;
        int[] actions={ListeningLayout.REPEAT,ListeningLayout.PREV,ListeningLayout.PLAY,ListeningLayout.NEXT,ListeningLayout.SHUFFLE};
        assert Math.abs(box.center-(box.x+box.w*.5f))<.01f;
        for(int i=-2;i<=2;i++){
            float x=box.center+i*box.step;
            assert x-22*box.size>=box.x&&x+22*box.size<=box.x+box.w;
            int key=actions[i+2];
            for(int delta=-30;delta<=30;delta++)
                assert box.target(x+delta*box.size,box.controls)==key;
            if(Math.abs(i)!=2)continue;
            CoverPress p=new CoverPress();
            p.start(true,x,box.controls,key,10);
            assert p.finish(x,box.controls,key)==key;
            p.start(true,x,box.controls,key,10);
            assert p.finish(x+120,box.controls,key)==CoverPress.IGNORE;
            p.start(true,x,box.controls,key,10);
            assert p.hold()&&p.finish(x,box.controls,key)==CoverPress.IGNORE;
            p.start(true,x,box.controls,key,10);
            assert p.finish(x,box.controls,ListeningLayout.NEXT)==CoverPress.IGNORE;
        }
        assert box.target(box.center,box.track)==ListeningLayout.SEEK;
        float outer=2*box.step;
        box.showModes(false);
        assert box.step==normal;
        for(int side:new int[]{-1,1})
            assert !ListeningLayout.modeKey(box.target(box.center+side*outer,box.controls));
    }
}
