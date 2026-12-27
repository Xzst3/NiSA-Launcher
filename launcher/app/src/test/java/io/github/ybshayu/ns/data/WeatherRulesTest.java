package io.github.ybshayu.ns.data;

import java.io.IOException;
import java.io.StringReader;

public final class WeatherRulesTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static final String CITIES = "# City, English name, latitude, longitude, rank\n"
            + "苏州\tSuzhou\t3130\t12060\t1\n宿州\tSuzhou\t3364\t11698\t1\n"
            + "郑州\tZhengzhou\t3476\t11365\t0\n中原\tZhongyuan\t3476\t11364\t2\n";

    private static String automatic(String city, double lat, double lon) throws IOException {
        return WeatherCities.lookup(new StringReader(CITIES), new WeatherCities.Place(city, lat, lon), "").city;
    }

    public static void main(String[] args) throws Exception {
        long hour = WeatherRules.HOUR, now = 1750000000000L;
        check(WeatherRules.remaining(-1, 0, 0, false) == 0, "no cache");
        check(WeatherRules.remaining(hour - 1000, 0, 0, false) == 1000, "remaining refresh time");
        check(WeatherRules.remaining(hour, 0, 0, false) == 0, "due now");
        check(WeatherRules.remaining(-1, 1, 0, false) == 180000, "first retry");
        check(WeatherRules.remaining(-1, 2, 30000, false) == 330000, "retry backoff");
        check(WeatherRules.remaining(-1, 50, 0, false) == hour, "retry cap");
        check(WeatherRules.remaining(-1, 5, 0, true) == 0, "network restored");
        check(WeatherRules.recent(now, now - 12 * hour + 1, WeatherRules.VISIBLE), "valid cache");
        check(!WeatherRules.recent(now, now - 12 * hour, WeatherRules.VISIBLE), "expired cache");
        check(!WeatherRules.recent(now, now + 1, WeatherRules.VISIBLE), "clock moved back");
        check(!WeatherRules.recent(now, now - 24 * hour, WeatherRules.RELOCATE), "IP location expired");

        check("雷阵雨".equals(WeatherRules.condition(99)), "thunderstorm");
        check("冻雨".equals(WeatherRules.condition(67)), "freezing rain");
        check(WeatherRules.condition(-1).isEmpty(), "invalid WMO code");
        check(WeatherRules.temperature(-3.6) == -4, "temperature");
        check(WeatherRules.temperature(Double.NaN) == Integer.MIN_VALUE, "missing temperature");
        check("北风".equals(WeatherRules.direction(360)), "north");
        check("东风".equals(WeatherRules.direction(90)), "east");
        check(WeatherRules.direction(-1).isEmpty(), "missing direction");
        check("4 级".equals(WeatherRules.force(5.5)), "wind in m/s");
        check("≥12 级".equals(WeatherRules.force(32.7)), "wind upper bound");

        check("苏州".equals(WeatherCities.nameFor(320500)), "existing city ID");
        check(WeatherCities.nameFor(-1).isEmpty(), "unknown city ID");
        WeatherCities.Place p = WeatherCities.lookup(new StringReader(CITIES), null, "苏州");
        check(p.lat == 31.30 && p.lon == 120.60, "manual coordinates");
        check("宿州".equals(automatic("Suzhou", 33.6, 116.9)), "homonyms");
        check("郑州".equals(automatic("", 34.76, 113.64)), "local city over district");
        check("Paris".equals(automatic("Paris", 48.86, 2.35)), "outside local table");
        try {
            WeatherCities.lookup(new StringReader(CITIES), null, "未知");
            throw new AssertionError("missing manual city");
        } catch (IOException expected) {}
        try {
            new WeatherCities.Place("Invalid", Double.NaN, 0);
            throw new AssertionError("invalid coordinates");
        } catch (IllegalArgumentException expected) {}
        System.out.println("WeatherRulesTest passed");
    }
}
