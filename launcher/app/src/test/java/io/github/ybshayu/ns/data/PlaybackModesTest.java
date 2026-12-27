package io.github.ybshayu.ns.data;

public final class PlaybackModesTest {
    public static void main(String[] args){
        PlaybackModes m=new PlaybackModes();
        assert !m.known()&&m.label(false).isEmpty();
        assert m.update(100,0,null)&&!m.known();
        assert m.update(100,null,0L)&&m.known();
        int s=m.revision(true),r=m.revision(false);
        assert !m.update(101,0,0)&&!m.update(100,1,3);
        assert !m.update(104,-1,6)&&!m.update(104,1L<<32,"1");
        assert m.revision(true)==s&&m.revision(false)==r;
        assert m.update(102,2,0)&&m.revision(true)==s+1&&m.revision(false)==r;
        assert m.update(103,null,3)&&m.label(false).equals("单曲循环");
        assert m.selected(true)==2&&m.revision(true)==s+1&&m.revision(false)==r+1;
        // Multiple broadcasts can arrive in a single UI frame.
        assert m.update(104,1,null)&&m.update(105,2,null);
        assert m.revision(true)==s+3&&m.selected(true)==2;
        assert !m.update(102,0,0);
        // 104 is late for shuffle, but newer than the last repeat at 103.
        assert m.update(104,0,1)&&m.selected(true)==2&&m.selected(false)==1;
        assert m.timestamp(true)==105&&m.timestamp(false)==104;
        assert !m.update(0,1,0,true)&&!m.update(104,1,0,true);
        assert !m.update(106,2,1,true)&&m.timestamp(false)==106;
        assert m.update(108,null,2)&&m.update(107,4,null);
        assert m.selected(true)==4&&m.selected(false)==2;
        assert !m.update(109,-1,99)&&m.timestamp(true)==107;
        m.clear();
        assert m.update(200,3,null)&&m.update(150,null,1,true)&&m.known();
        assert !m.update(0,2,null,true)&&m.selected(true)==3;
        assert m.update(201,4,null,true)&&m.selected(true)==4;
        long now=System.currentTimeMillis();
        assert m.update(now+3600000,2,3);
        assert m.update(now,0,1)&&!m.update(now-1,1,2);
        assert !m.update(now,4,3,true);
        assert m.update(now,2,2);
        for(boolean random:new boolean[]{true,false}){
            java.util.HashSet<String> labels=new java.util.HashSet<String>();
            for(int v=0;v<(random?5:6);v++){
                m.update(0,random?v:null,random?null:v);
                assert m.selected(random)==v;
                assert !m.label(random).isEmpty()&&labels.add(m.label(random));
            }
        }
        m.clear();
        assert !m.known()&&m.update(1,0,0)&&m.known();
        assert PlaybackModes.SHUFFLE==9&&PlaybackModes.REPEAT==8;
        assert PlaybackModes.EVENT.equals("com.maxmpz.audioplayer.PLAYING_MODE_CHANGED");
        System.out.println("Poweramp mode labels, independent revisions, stale and malformed events OK");
    }
}
