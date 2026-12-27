package io.github.ybshayu.ns.data;

import java.util.Set;

/** Routing for the artwork/title shortcut only. Playback controls use DataHub.now. */
public final class MusicTarget {
    public static final String LAST="music.lastPlayed", FIXED="music.fixedPlayer";
    public static final String POWERAMP="com.maxmpz.audioplayer";

    private MusicTarget(){}

    /** A paused track with progress can seed history after an upgrade, never replace it. */
    public static String remember(String previous,String source,boolean playing,long positionMs){
        if(source==null||source.isEmpty())return previous;
        return playing||(previous.isEmpty()&&positionMs>0)?source:previous;
    }

    /** Return null to offer the picker instead of launching a different installed player. */
    public static String resolve(String fixed,String last,Set<String> installed){
        String target=fixed.isEmpty()?last:fixed;
        return installed.contains(target)?target:null;
    }
}
