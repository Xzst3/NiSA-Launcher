package io.github.ybshayu.ns.ui.home;

/** Runs without an emulator or audio. Exercise both directions of a long press and screen edges. */
public final class ListeningTest {
    private static int cases;
    private static void check(boolean ok,String label){
        if(!ok)throw new AssertionError(label);
        cases++;
    }
    public static void main(String[] args){
        check(CoverRhythm.LAYERS==8,"original player trace count");
        CockpitLayout home=new CockpitLayout();
        CoverPress p=new CoverPress();
        for(int[] size:new int[][]{{800,480},{960,540},{1024,600},{1024,768},{1280,480},
                {1280,720},{1920,1080},{1920,720},{2560,720},{854,480}}){
            float scale=Math.min(size[0]/1280f,size[1]/720f);
            int w=Math.round(size[0]/scale),h=Math.round(size[1]/scale);
            home.fit(2,w,h);
            CockpitLayout.Box d=home.dock;
            check(ListeningLayout.inDock(d,true,d.x,d.y),"top-left");
            check(ListeningLayout.inDock(d,true,d.right()-1,d.bottom()-1),"bottom-right");
            check(ListeningLayout.inDock(d,true,home.audio.right()+10,d.y+38),"divider");
            check(!ListeningLayout.inDock(d,false,d.x,d.y),"hidden dock");
            check(!ListeningLayout.inDock(d,true,d.x-1,d.y+28),"outside left");
            check(!ListeningLayout.inDock(d,true,w-1,d.y+51),"outside right");
            check(!ListeningLayout.inDock(d,true,w/2,h-1),"below dock");
            CoverDock dock=new CoverDock();
            float x=w*.5f;
            dock.start(x,h-5,h,d.y,0,12);
            check(dock.move(x,h-57)&&dock.settle(h-57),"swipe up reveals dock");
            check(dock.amount(h-57)>.4f&&dock.amount(h-57)<.6f,"dock follows finger");
            check(dock.amount(h-210)==1&&dock.amount(h)==0,"drag clamp");
            dock.start(x,h-79,h,d.y,1,12);
            check(dock.move(x,h-24)&&!dock.settle(h-24),"swipe down hides dock");
            dock.start(x,h-5,h,d.y,0,12);
            check(!dock.move(x,h-9),"jitter");
            check(dock.move(x,h-34)&&!dock.settle(h-34),"short drag rests");
            dock.start(x,h-70,h,d.y,1,12);
            check(!dock.move(x+65,h-45)&&!dock.armed,"horizontal belongs to apps");
            dock.start(x,h-195,h,d.y,0,12);
            check(!dock.armed&&!dock.move(x,h-300),"middle excluded");
            dock.start(x,h-90,h,d.y,0,12);
            check(!dock.move(x,h-27),"no wrong-way reveal");
            dock.start(x,h-90,h,d.y,1,12);
            check(!dock.move(x,h-167),"no wrong-way hide");
            dock.start(x,h-15,h,d.y,0,12);
            dock.reset();
            check(!dock.move(x,h-90),"cancel");
            {
                ListeningLayout layout=new ListeningLayout();
                layout.fit(w,h);
                check(layout.screenBottom==h,"player always full height");
                check(layout.w>CoverRhythm.WIDTH&&layout.w<=w*.436f,"wave fits progress width");
                check(layout.left>0&&layout.left+layout.side<layout.x&&layout.x+layout.w<w,"columns");
                check(layout.top>88&&layout.top+layout.side<layout.screenBottom,"art bounds");
                float cx=layout.left+layout.side*.5f,cy=layout.top+layout.side*.5f;
                for(float halo:new float[]{1.05f,3.4f*3.4f}){
                    check(layout.starOpacity(cx,cy,halo)==0,"artwork hides the star");
                    check(layout.starOpacity(layout.left-halo,cy,halo)==0&&
                            layout.starOpacity(layout.left+layout.side+halo,cy,halo)==0&&
                            layout.starOpacity(cx,layout.top-halo,halo)==0&&
                            layout.starOpacity(cx,layout.top+layout.side+halo,halo)==0,
                            "no halo bleeds onto any album edge");
                    check(layout.starOpacity(layout.left-1,layout.top-1,halo)==0,"cover corner");
                    float faded=layout.starOpacity(layout.left-halo-8,cy,halo);
                    check(faded>0&&faded<1&&layout.starOpacity(layout.left-halo-18,cy,halo)==1,
                            "stars fade only near artwork");
                }
                check(Math.abs(layout.top+layout.side*.5f-h*.5f-12f)<.01f,"raised artwork centre");
                check(layout.top>92&&layout.target(layout.left+1,layout.top+1)==ListeningLayout.ALBUM,
                        "raised album stays below the top buttons");
                check(Math.abs(layout.wave-(layout.top+layout.side*.442f))<.01f&&
                        Math.abs(layout.controls-(layout.top+layout.side*.866f))<.01f,
                        "wave and controls follow the album");
                check(layout.title-32*layout.size>88&&layout.artist+22*layout.size<layout.wave-30*layout.size,"type bounds");
                check(layout.track-layout.wave>62*layout.size,"scrub and wave separation");
                check(layout.time+16*layout.size<layout.controls-60*layout.size,"time bounds");
                check(layout.controls+61*layout.size<layout.screenBottom,"controls bounds");
                check(layout.target(layout.left+30,layout.top+30)==ListeningLayout.ALBUM,"album");
                check(layout.target(layout.x,layout.wave)==ListeningLayout.WAVE,"wave");
                check(layout.target(layout.x+layout.w,layout.track)==ListeningLayout.SEEK,"end of track");
                check(!layout.toolsVisible&&layout.target(60,46)==ListeningLayout.NONE
                        &&layout.target(w-235,46)==ListeningLayout.NONE,"first frame has no corner controls");
                p.start(true,24,h/2,layout.target(24,h/2),13);
                check(p.finish(25,h/2,layout.target(25,h/2))==ListeningLayout.TOGGLE_TOOLS,"show tools on first tap");
                layout.toolsVisible=true;
                layout.fit(w,h);
                check(layout.target(w-235,46)==ListeningLayout.STYLE,"styles");
                check(layout.target(60,46)==ListeningLayout.BACK,"return");
                p.start(true,24,h/2,layout.target(24,h/2),13);
                check(p.finish(25,h/2,layout.target(25,h/2))==ListeningLayout.TOGGLE_TOOLS,"hide tools");
                layout.toolsVisible=false;
                layout.fit(w,h);
                for(int tx:new int[]{60,w-235}){
                    check(layout.target(tx,46)==ListeningLayout.NONE,"hidden controls lose their hit regions");
                    p.start(true,tx,46,layout.target(tx,46),13);
                    check(p.finish(tx,46,layout.target(tx,46))==ListeningLayout.TOGGLE_TOOLS,"restore instead of activating");
                }
                check(layout.target(layout.left+30,layout.top+30)==ListeningLayout.ALBUM,"album stays interactive");
                check(layout.target(layout.x,layout.track)==ListeningLayout.SEEK,"track stays interactive");
                for(int i=-1;i<=1;i++)check(layout.target(layout.center+i*layout.step,layout.controls)
                        ==ListeningLayout.PLAY+i,"transport");
                layout.toolsVisible=true;
                check(layout.target(60,46)==ListeningLayout.BACK&&layout.target(w-235,46)==ListeningLayout.STYLE,
                        "restore both controls");
                check(layout.ratio(-1)==0&&layout.ratio(w)==1,"clamp");
            }
        }
        for(int key=0;key<=ListeningLayout.STYLE;key++){
            p.start(true,220,220,key,13);
            p.move(221,223);
            check(p.hold()&&!p.hold()&&!p.seeking(),"one long press");
            check(p.finish(220,220,key)==CoverPress.IGNORE,"hold cannot also tap or seek");
            p.start(true,220,220,key,13);
            check(p.finish(220,220,key)==(key==0?ListeningLayout.TOGGLE_TOOLS:key),"tap");
            p.start(true,220,220,key,13);p.reset();
            check(!p.hold()&&p.finish(220,220,key)==CoverPress.IGNORE,"cancel");
        }
        p.start(false,220,220,0,13);
        check(p.hold()&&p.finish(220,220,0)==CoverPress.IGNORE,"enter");
        p.start(false,220,220,0,13);
        check(p.finish(220,220,0)==CoverPress.IGNORE,"cover tap");
        p.start(true,140,120,ListeningLayout.NONE,13);
        check(p.finish(140,170,0)==CoverPress.IGNORE,"vertical drag cannot toggle");
        p.start(true,140,120,ListeningLayout.NONE,13);
        check(p.finish(143,120,ListeningLayout.STYLE)==CoverPress.IGNORE,"tap crossing a button");
        p.start(true,140,120,ListeningLayout.NONE,13);
        check(p.finish(320,122,0)==ListeningLayout.PREV,"blank swipe still changes song");
        check(ListeningLayout.STYLES.length==3&&CoverDock.HIDE_MS==6000,"styles and delay");
        p.start(false,220,220,0,13);p.move(100,220);
        check(!p.hold()&&p.finish(100,220,0)==CoverPress.IGNORE,"cover swipe");
        p.start(true,220,220,ListeningLayout.SEEK,13);p.move(520,220);
        check(!p.hold()&&p.seeking()&&p.finish(520,220,0)==ListeningLayout.SEEK,"drag");
        p.start(true,220,220,ListeningLayout.SEEK,13);p.move(221,300);
        check(!p.seeking()&&p.finish(221,300,0)==CoverPress.IGNORE,"vertical crosses seek");
        p.start(true,220,220,CoverPress.IGNORE,13);
        check(p.finish(30,220,0)==CoverPress.IGNORE,"read-only Bluetooth track cannot skip");
        p.start(true,220,220,CoverPress.IGNORE,13);
        check(p.hold()&&p.finish(220,220,0)==CoverPress.IGNORE,"still long-press on Bluetooth track");
        p.start(true,220,220,ListeningLayout.PLAY,13);
        check(p.finish(75,215,0)==ListeningLayout.NEXT,"swipe next");
        p.start(true,220,220,ListeningLayout.ALBUM,13);
        check(p.finish(421,210,0)==ListeningLayout.PREV,"swipe prev");
        StarField field=new StarField();
        float[] fft=new float[32];fft[0]=1;
        field.step(fft,500);
        float y=field.y[0];
        check(field.brightness[0]>0&&field.brightness[1]==0,"FFT band response");
        field.step(fft,500);check(field.y[0]==y,"no duplicate animation");
        field.step(fft,55000);
        check(Math.abs(y-field.y[0])<.04f,"resume has no burst");
        for(int t=0;t<440;t++){
            field.step(fft,55100+t*66);
            for(int j=0;j<StarField.COUNT;j++)
                if(!(field.y[j]>=0&&field.y[j]<=1&&field.x[j]>=-.02f&&field.x[j]<1.02f))
                    throw new AssertionError("particle bounds");
        }
        System.out.println("Listening OK: "+cases+" checks plus particle simulation");
    }
}
