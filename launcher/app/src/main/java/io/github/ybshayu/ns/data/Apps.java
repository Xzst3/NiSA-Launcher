package io.github.ybshayu.ns.data;

/** Cross-device favorites. Other apps retain the names reported by Android. */
final class Apps {
    private Apps() {}
    private static final String[][] KNOWN = {
        {"com.autonavi.amapauto", "高德导航"},
        {"cn.kuwo.kwmusiccar", "酷我音乐"},
        {"com.baidu.carlifevehicle", "百度 CarLife"},
        {"com.moji.tvweather", "墨迹天气"}
    };

    static int orderOf(String pkg) {
        for (int i = 0; i < KNOWN.length; i++) {
            if (KNOWN[i][0].equals(pkg)) return i;
        }
        return -1;
    }

    static String labelAt(int order) { return order < 0 ? "" : KNOWN[order][1]; }
}
