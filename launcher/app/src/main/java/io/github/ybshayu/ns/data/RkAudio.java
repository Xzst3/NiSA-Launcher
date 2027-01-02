package io.github.ybshayu.ns.data;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;

import static io.github.ybshayu.ns.data.RkAudioState.fileTitle;
import static io.github.ybshayu.ns.data.RkAudioState.frequency;
import static io.github.ybshayu.ns.data.RkAudioState.text;
import static io.github.ybshayu.ns.data.RkSignals.BT;
import static io.github.ybshayu.ns.data.RkSignals.MEDIA;
import static io.github.ybshayu.ns.data.RkSignals.RADIO;

/** OEM media snapshots live on RkCarLink's worker. No global media keys or input injection. */
final class RkAudio {
    private final Context context;
    private final RkCarLink link;
    private final RkAudioState bt = new RkAudioState();
    private String station = "", rds = "", title = "", artist = "", album = "", file = "";
    private boolean mediaPlaying;
    private int sourceId = -1, revision;
    private DataHub.Music published;
    private Controls current;
    private long lastToggle = -1;

    RkAudio(Context context, RkCarLink link) {
        this.context = context;
        this.link = link;
    }

    void reset() {
        bt.clear();
        station = rds = title = artist = album = file = "";
        mediaPlaying = false;
        sourceId = -1;
        published = null;
        current = null;
        lastToggle = -1;
    }

    private byte[] readData(int type) throws Exception {
        Bundle result = new Bundle();
        return link.request(type, 1, result) == 1 ? result.getByteArray("arg_byte_array") : null;
    }

    // Read initial state once on attach/resume. Main media.* values arrive with other data keys.
    void snapshot() {
        try {
            bt.snapshot(readData(4));
            radio(readData(2));
        } catch (Exception lost) {
            reset();
        }
    }

    boolean bluetoothConnected() { return bt.connected(); }
    boolean bluetoothPlaying() { return bt.playing(); }
    boolean bluetoothKnown() { return bt.known(); }
    boolean bluetoothOn() { return bt.on(); }
    boolean inCall() { return bt.inCall(); }

    private void radio(byte[] bytes) {
        String freq = frequency(bytes);
        if (!freq.equals(station)) rds = "";
        station = freq;
    }

    void event(int type, int what, Bundle data) {
        if (data == null) return;
        if (type == 4) {
            if (what >= 65537 && what <= 65540) bt.update(what, data.getInt("curr_state", -1));
        } else if (type == 2) {
            if (what >= 65537 && what <= 65539) radio(data.getByteArray("arg_byte_array"));
            else if (what == 5) rds = text(data.get("arg_string"));
        } else if (type == 1 && what == 1) {
            String key = data.getString("key");
            Object value = data.get("value");
            if ("media.is_playing".equals(key)) {
                mediaPlaying = Boolean.TRUE.equals(value) || Integer.valueOf(1).equals(value);
            } else if ("media.id3".equals(key) || "media.index".equals(key)) {
                boolean id3 = "media.id3".equals(key);
                if (!(value instanceof Bundle)) {
                    if (id3) title = artist = album = file = "";
                    return;
                }
                Bundle track = (Bundle)value;
                String name = fileTitle(track.get("file"));
                if (id3) {
                    title = text(track.get("title"));
                    artist = text(track.get("artist"));
                    album = text(track.get("album"));
                } else if (!name.isEmpty() && !name.equals(file)) {
                    // New index can arrive before its ID3. Don't carry the previous artist forward.
                    title = artist = album = "";
                }
                if (id3 || !name.isEmpty()) file = name;
            }
        }
    }

    // Snapshot objects are never edited after they are passed to the UI.
    DataHub.Music music(int source) {
        String name = "", by = "", record = "";
        boolean playing = false;
        if (source != sourceId) {
            sourceId = source;
            current = null;
            published = null;
        }
        if (!inCall()) {
            if (source == RADIO && !station.isEmpty()) {
                name = station;
                by = rds;
                playing = true;
            } else if (source == BT && bt.streaming()) {
                // The OEM has no AVRCP title in its public snapshot. Do not use a phone name.
                playing = bt.playing();
                name = playing ? "正在播放" : "已暂停";
            } else if (source == MEDIA) {
                playing = mediaPlaying;
                name = title.isEmpty() ? file : title;
                if (name.isEmpty() && playing) name = "正在播放";
                by = artist;
                record = album;
            }
        }
        if (name.isEmpty()) {
            current = null;
            published = null;
            return null;
        }
        if (published != null && name.equals(published.title) && by.equals(published.artist)
                && record.equals(published.album) && playing == published.playing) return published;
        DataHub.Music next = new DataHub.Music();
        next.title = name;
        next.artist = by;
        next.album = record;
        next.playing = playing;
        next.trackRevision = ++revision;
        published = next;
        return next;
    }

    VendorAudio controls(int source) {
        if (music(source) == null) return null;
        if (current == null) current = new Controls(source);
        return current;
    }

    private final class Controls implements VendorAudio {
        final int source;
        Controls(int source) { this.source = source; }

        public String packageName() {
            return source == BT ? "android.car.app.bt" :
                    source == RADIO ? "android.car.app.radio" : "android.car.app.media";
        }

        public boolean canSeek() { return false; }

        public boolean command(final Action action, long ignored) {
            if (action == null || action == Action.SEEK || (source == RADIO &&
                    action != Action.NEXT && action != Action.PREVIOUS)) return false;
            final long tapped = SystemClock.elapsedRealtime();
            link.execute(new Runnable() {
                public void run() {
                    try { send(action, tapped); }
                    catch (Exception unavailable) { /* No fallback key, retries or source switching. */ }
                }
            });
            return true;
        }

        private void send(Action action, long tapped) throws Exception {
            if (current != this || inCall() || SystemClock.elapsedRealtime() - tapped > 900) return;
            Bundle query = new Bundle();
            for (int special = RkSignals.CAMERA; special <= RkSignals.CALL; special++) {
                query.putInt("arg_int", special);
                if (link.request(1, 9, query) != 0) return;
            }
            int function = 0;
            if (source == BT) {
                RkAudioState live = new RkAudioState();
                if (!live.snapshot(readData(4))) return;
                function = live.btFunction(action);
                if (function == 0 || (function == 13 && lastToggle >= 0 && tapped - lastToggle < 600)) return;
            }
            if (link.request(1, 4, null) != source || SystemClock.elapsedRealtime() - tapped > 900) return;
            if (source == BT) {
                if (function == 13) lastToggle = tapped;
                Bundle args = new Bundle();
                args.putInt("bt_fun", function);
                link.request(4, 2, args);
            } else {
                String cmd = action == Action.NEXT ? "next" : action == Action.PREVIOUS ? "prev"
                        : action == Action.PLAY ? "play" : "pause";
                boolean radio = source == RADIO;
                Intent intent = new Intent(radio ? "android.car.action.RADIO_CMD" : "android.car.action.MEDIA_CMD");
                String pkg = packageName();
                intent.setClassName(pkg, pkg + (radio ? ".RadioReceiver" : ".MediaReceiver"));
                intent.putExtra(radio ? "_cmd" : "cmd", cmd);
                context.sendBroadcast(intent);
            }
        }
    }
}
