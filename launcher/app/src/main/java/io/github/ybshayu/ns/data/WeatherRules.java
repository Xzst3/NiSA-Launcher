package io.github.ybshayu.ns.data;

/** Time, WMO condition and wind conversions shared by live data and cached readings. */
final class WeatherRules {
    static final long HOUR = 3600000L;
    static final long VISIBLE = 12 * HOUR;
    static final long RELOCATE = 24 * HOUR;
    private static final String[] WIND = {"北", "东北", "东", "东南", "南", "西南", "西", "西北"};
    private static final double[] FORCE = {.3, 1.6, 3.4, 5.5, 8, 10.8, 13.9, 17.2, 20.8, 24.5, 28.5, 32.7};

    private WeatherRules() {}

    static long remaining(long age, int failures, long sinceFailure, boolean reconnected) {
        if (failures == 0) return age < 0 || age >= HOUR ? 0 : HOUR - age;
        if (reconnected || sinceFailure < 0) return 0;
        long backoff = Math.min(HOUR, 180000L << Math.min(5, failures - 1));
        return Math.max(0, backoff - sinceFailure);
    }

    static boolean recent(long now, long at, long maxAge) {
        return at >= 1600000000000L && now >= at && now - at < maxAge;
    }

    static String condition(int code) {
        switch (code) {
            case 0: return "晴";
            case 1: case 2: return "多云";
            case 3: return "阴";
            case 45: case 48: return "雾";
            case 51: case 53: case 55: return "毛毛雨";
            case 56: case 57: case 66: case 67: return "冻雨";
            case 61: return "小雨";
            case 63: return "中雨";
            case 65: return "大雨";
            case 71: case 77: return "小雪";
            case 73: return "中雪";
            case 75: return "大雪";
            case 80: case 81: case 82: return "阵雨";
            case 85: case 86: return "阵雪";
            case 95: case 96: case 99: return "雷阵雨";
            default: return "";
        }
    }

    static int temperature(double value) {
        return value >= -100 && value <= 70 ? (int) Math.round(value) : Integer.MIN_VALUE;
    }

    static String direction(double degrees) {
        return degrees >= 0 && degrees <= 360 ? WIND[(int) Math.round(degrees / 45) % 8] + "风" : "";
    }

    static String force(double metersPerSecond) {
        if (!(metersPerSecond >= 0 && metersPerSecond <= 130)) return "";
        int i = 0;
        while (i < FORCE.length && metersPerSecond >= FORCE[i]) i++;
        return i == FORCE.length ? "≥12 级" : i + " 级";
    }
}
