package io.github.ybshayu.ns.data;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;

/** No Android runtime required. */
public final class MusicTargetTest {
    private static void equal(String expected,String value){
        if(expected==null?value!=null:!expected.equals(value))
            throw new AssertionError("Expected "+expected+", got "+value);
    }
    public static void main(String[] args){
        String pa=MusicTarget.POWERAMP,bt=MusicTarget.BLUETOOTH;
        Set<String> apps=new LinkedHashSet<String>(Arrays.asList(bt,pa,"other.player"));
        equal(null,MusicTarget.resolve("","",apps));
        equal(pa,MusicTarget.remember("",pa,false,5000));
        equal("",MusicTarget.remember("",pa,false,0));
        String last=MusicTarget.remember("",pa,true,0);
        equal(pa,MusicTarget.resolve("",last,apps));
        equal(pa,MusicTarget.remember(last,bt,false,5000));
        equal(bt,MusicTarget.resolve(bt,last,apps));
        equal("other.player",MusicTarget.resolve("other.player",last,apps));
        last=MusicTarget.remember(last,bt,true,0);
        equal(bt,MusicTarget.resolve("",last,apps));
        equal(bt,MusicTarget.remember(last,"",true,0));
        equal(pa,MusicTarget.resolve(pa,last,apps));
        apps.remove(pa);
        equal(null,MusicTarget.resolve(pa,last,apps));
        equal(null,MusicTarget.resolve("",pa,apps));
        equal(bt,MusicTarget.resolve("",last,apps));
        System.out.println("PASS music target, pause, manual pin, switching, unavailable apps");
    }
}
