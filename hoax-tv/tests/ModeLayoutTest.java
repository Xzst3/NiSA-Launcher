package cn.hoax.tv;

public final class ModeLayoutTest {
    public static void main(String[] args){
        ListeningLayout player=new ListeningLayout();
        for(int w=960;w<=2720;w+=10){
            player.fit(w,720);
            checkControls(player);
        }
        RemoteModes r=new RemoteModes();
        for(int shortKey:new int[]{ListeningLayout.ALBUM,ListeningLayout.STYLE}){
            int longKey=shortKey==ListeningLayout.STYLE?ListeningLayout.SHUFFLE:ListeningLayout.REPEAT;
            r.start(shortKey,80,true);
            assert r.finish(shortKey,80+RemoteModes.HOLD_MS-1,false)==shortKey;
            r.start(shortKey,80,true);
            assert r.finish(shortKey,80+RemoteModes.HOLD_MS,false)==longKey;
            assert r.finish(shortKey,1700,false)==ListeningLayout.NONE;
            r.start(shortKey,80,false);
            assert r.finish(shortKey,2000,false)==shortKey;
            r.start(shortKey,80,true);
            assert r.finish(shortKey,2000,true)==ListeningLayout.NONE;
            r.start(shortKey,80,true);r.cancel();
            assert r.finish(shortKey,2000,false)==ListeningLayout.NONE;
        }
        System.out.println("TV mode keys: 177 layouts, short/long releases, cancel and repeat OK");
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
