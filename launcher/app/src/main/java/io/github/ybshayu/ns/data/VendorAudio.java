package io.github.ybshayu.ns.data;

/** Optional vehicle player bridge. Only the verified, active source receives controls.
 * Calls run on the UI thread. Implementations must queue slow work and report the
 * resulting playback state separately, never infer it from accepting a command. */
interface VendorAudio {
    enum Action { PREVIOUS, NEXT, PLAY, PAUSE, SEEK }

    /** Launchable app for this source, or an empty string if unknown. */
    String packageName();
    boolean canSeek();
    boolean command(Action action, long positionMs);
}
