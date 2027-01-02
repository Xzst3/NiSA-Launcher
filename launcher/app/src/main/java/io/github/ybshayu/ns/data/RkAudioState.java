package io.github.ybshayu.ns.data;

/** rkpx3, ARM KitKat. Only the non-personal scalar prefix of each OEM Parcel is used. */
final class RkAudioState {
    private int power = -1, hfp = -1, a2dp = -1, voice = -1;

    void clear() { power = hfp = a2dp = voice = -1; }

    private static int integer(byte[] bytes, int offset) {
        return (bytes[offset] & 255) | ((bytes[offset+1] & 255) << 8)
                | ((bytes[offset+2] & 255) << 16) | (bytes[offset+3] << 24);
    }

    // BtData contains pairs (current, previous) of 32-bit enum ordinals.
    boolean snapshot(byte[] bytes) {
        clear();
        if (bytes == null || bytes.length < 24) return false;
        int p = integer(bytes, 0), h = integer(bytes, 8), a = integer(bytes, 16);
        if (p < 0 || p > 2 || h < 0 || h > 6 || a < 0 || a > 3) return false;
        power = p;
        if (p == 1) {
            hfp = h;
            a2dp = a;
            if (bytes.length >= 32) voice = integer(bytes, 24);
        }
        return true;
    }

    void update(int what, int value) {
        switch (what) {
            case 65537:
                power = value >= 0 && value <= 2 ? value : -1;
                if (power != 1) hfp = a2dp = voice = -1;
                break;
            case 65538:
                hfp = value >= 0 && value <= 6 ? value : -1;
                // HFP can be disabled while A2DP remains connected for music.
                if (hfp < 3) voice = -1;
                break;
            case 65539: a2dp = value >= 0 && value <= 3 ? value : -1; break;
            case 65540: voice = value == 0 || value == 1 ? value : -1; break;
        }
    }

    boolean known() { return power >= 0 || hfp >= 0 || a2dp >= 0; }
    boolean on() { return power == 1 || (power < 0 && (hfp > 0 || streaming())); }
    // A2DP 3 is also sent on disconnect; only 1 and 2 indicate an audio link.
    boolean streaming() { return (power < 0 || power == 1) && (a2dp == 1 || a2dp == 2); }
    boolean connected() { return on() && (hfp >= 3 || streaming()); }
    boolean inCall() { return hfp >= 4 || voice == 1; }
    boolean playing() { return streaming() && a2dp == 1 && !inCall(); }

    /** 13 toggles, so never turn a stale pause request into a play command. */
    int btFunction(VendorAudio.Action action) {
        if (!streaming() || inCall()) return 0;
        switch (action) {
            case NEXT: return 15;
            case PREVIOUS: return 16;
            case PLAY: return playing() ? 0 : 13;
            case PAUSE: return playing() ? 13 : 0;
            default: return 0;
        }
    }

    static String frequency(byte[] bytes) {
        if (bytes == null || bytes.length < 12) return "";
        int band = integer(bytes, 0), f = integer(bytes, 8);
        if (band < 0 || band > 18 || f <= 0 || f > 65535) return "";
        if (band <= 3 || band == 9) {
            if (f < 5000 || f > 18000) return "";
            return (band == 9 ? "WB " : "FM ") + f / 100 + "." + f / 10 % 10
                    + (f % 10 == 0 ? "" : String.valueOf(f % 10)) + " MHz";
        }
        return (band < 7 ? "AM " : band < 9 ? "LW " : "SW ") + f + " kHz";
    }

    static String text(Object value) {
        if (!(value instanceof String)) return "";
        String s = ((String)value).trim();
        if (s.isEmpty() || "<unknown>".equalsIgnoreCase(s)) return "";
        return s.length() <= 160 ? s : s.substring(0, 160);
    }

    static String fileTitle(Object value) {
        if (!(value instanceof String)) return "";
        String file = (String)value;
        if (file.contains("://")) return "";
        file = file.substring(Math.max(file.lastIndexOf('/'),file.lastIndexOf('\\')) + 1);
        int dot = file.lastIndexOf('.');
        return text(dot > 0 ? file.substring(0, dot) : file);
    }
}
