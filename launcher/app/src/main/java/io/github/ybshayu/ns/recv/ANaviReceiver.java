package io.github.ybshayu.ns.recv;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import io.github.ybshayu.ns.data.DataHub;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * AUTONAVI_STANDARD_BROADCAST_SEND dispatcher.
 *
 * Verified against the 0910 real-car log:
 *   60073  traffic light  {dir, greenLightLastSecond, redLightCountDownSeconds,
 *                          trafficLightStatus, waitRound}
 *   10001  nav guide      {CUR_ROAD_NAME, CUR_SPEED, ICON, NEW_ICON,
 *                          NEXT_ROAD_NAME, NEXT_SEG_REMAIN_DIS/TIME,
 *                          ROUTE_REMAIN_DIS/TIME, LIMITED_SPEED, CAMERA_*}
 *   13012  lane guidance  {EXTRA_DRIVE_WAY = {"drive_way_info":[
 *                          {drive_way_number, trafficLaneType,
 *                           trafficLaneAdvised, ...}]}}
 */
public class ANaviReceiver extends BroadcastReceiver {

    public static final String ACTION = "AUTONAVI_STANDARD_BROADCAST_SEND";

    private static final int KEY_TRAFFIC_LIGHT = 60073;
    private static final int KEY_GUIDE = 10001;
    private static final int KEY_LANE = 13012;
    // v3.3.3: TMC segment (traffic on the route ahead) - arrives 25~60 times a
    // minute while navigating and was previously dropped entirely
    private static final int KEY_TMC = 13011;
    // v2.6.0 (verified in the 0910/0911 real-car probe logs):
    // 60021 cruise road name {curRoadName} - pushed while cruising only
    // 10019 Amap state machine {EXTRA_STATE} - 40 = cruising, 15 = navigating
    private static final int KEY_CRUISE_ROAD = 60021;
    private static final int KEY_AMAP_STATE = 10019;

    private final DataHub hub;

    // v3.5.4: raw-frame sampling. The parsed fields are only as good as the
    // guessed field names - the 60073 "dir" semantics are STILL unproven and
    // the 13012 disabled-frame shape is unknown, so both payloads land in the
    // log (throttled) for debugging.
    private long lastTlRawAt, lastLaneRawAt;

    public ANaviReceiver(DataHub hub) {
        this.hub = hub;
    }

    private static String dumpExtras(Intent it) {
        try {
            android.os.Bundle b = it.getExtras();
            if (b == null) return "null";
            StringBuilder sb = new StringBuilder();
            for (String k : b.keySet()) {
                if (sb.length() > 0) sb.append(' ');
                String s = String.valueOf(b.get(k));
                if (s.length() > 80) s = s.substring(0, 80) + "..";
                sb.append(k).append('=').append(s);
            }
            return sb.toString();
        } catch (Throwable t) {
            return "dump:" + t;
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION.equals(intent.getAction())) return;
        try {
            receive(intent);
        } catch (android.os.BadParcelableException invalid) {
            // A vendor-specific extra that cannot be unparcelled must not kill Home.
        } catch (ClassCastException invalid) {
            // Different navigation versions sometimes disagree about extra types.
        }
    }

    private void receive(Intent intent) {
        // KitKat's typed getters return the fallback on a type mismatch. Inspect the
        // actual values from a single Bundle copy, including string-valued broadcasts.
        android.os.Bundle extras = intent.getExtras();
        if (extras == null) return;
        int keyType = NavNumber.integer(extras.get("KEY_TYPE"), -1);
        hub.countKeyType(keyType);   // 60s histogram in FlightLog
        // No current desktop draws these overlays. Avoid parsing large JSON broadcasts
        // on the main thread. Always keep guide speed, position and route state.
        if ((keyType == KEY_LANE || keyType == KEY_TMC || keyType == KEY_TRAFFIC_LIGHT)
                && !hub.navigationDiagnostics()) return;
        if (keyType == KEY_TRAFFIC_LIGHT) {
            // v3.5.4: raw 60073 sample (max once per 5 s - the frame itself
            // arrives at most ~13/min) for the dir-semantics evidence drive
            long now = android.os.SystemClock.elapsedRealtime();
            if (now - lastTlRawAt > 5000) {
                lastTlRawAt = now;
                hub.logPublic("TL", "原始 " + dumpExtras(intent));
            }
            // v3.3.3: tolerant extras. getIntExtra returned the default
            // (-1 = "no light") whenever the value arrived as a string, which
            // actively blanked a lamp we already knew about.
            hub.updateTrafficLight(
                    NavNumber.integer(extras.get("trafficLightStatus"), -1),
                    NavNumber.integer(extras.get("redLightCountDownSeconds"), 0),
                    NavNumber.integer(extras.get("greenLightLastSecond"), 0),
                    NavNumber.integer(extras.get("dir"), 0),
                    NavNumber.integer(extras.get("waitRound"), 0));
        } else if (keyType == KEY_GUIDE) {
            // v3.3.3: this Amap build delivers the usable distance in
            // SEG_REMAIN_DIS - NEXT_SEG_REMAIN_DIS stays 0 for the whole first
            // leg, which is why the banner read "前方 0m"; SEG_REMAIN_DIS
            // carries the usable distance in that case.
            int seg = NavNumber.integer(extras.get("NEXT_SEG_REMAIN_DIS"), -1);
            int segAlt = NavNumber.integer(extras.get("SEG_REMAIN_DIS"), -1);
            if (seg <= 0 && segAlt > 0) seg = segAlt;
            /* v1.9.11：个别高德版本用 65/66 表示左前/右前 */
            int icon = NavNumber.integer(extras.get("ICON"), -1);
            int newIcon = NavNumber.integer(extras.get("NEW_ICON"), -1);
            if (icon == 65) icon = 4; else if (icon == 66) icon = 5;
            if (newIcon == 65) newIcon = 4; else if (newIcon == 66) newIcon = 5;
            /* v1.9.11：CAMERA_SPEED < 20 视为无效，别拿 0/1 当限速显示 */
            int camSpeed = NavNumber.integer(extras.get("CAMERA_SPEED"), -1);
            if (camSpeed < 20) camSpeed = -1;
            // Navigation position is local. Weather uses the selected city or IP.
            double carLat = NavNumber.decimal(extras.get("CAR_LATITUDE"));
            double carLon = NavNumber.decimal(extras.get("CAR_LONGITUDE"));
            if (!Double.isNaN(carLat) && !Double.isNaN(carLon)) {
                hub.updateCarPosition(carLat, carLon);
            }
            hub.updateGuide(
                    extras.getString("CUR_ROAD_NAME"),
                    extras.getString("NEXT_ROAD_NAME"),
                    extras.getString("NEXT_NEXT_ROAD_NAME"),
                    icon,
                    newIcon,
                    NavNumber.integer(extras.get("NEXT_NEXT_TURN_ICON"), -1),
                    seg,
                    NavNumber.integer(extras.get("NEXT_SEG_REMAIN_TIME"), -1),
                    NavNumber.integer(extras.get("ROUTE_REMAIN_DIS"), -1),
                    NavNumber.integer(extras.get("ROUTE_REMAIN_TIME"), -1),
                    NavNumber.integer(extras.get("LIMITED_SPEED"), 0),
                    NavNumber.integer(extras.get("CAMERA_DIST"), -1),
                    NavNumber.integer(extras.get("CAMERA_TYPE"), -1),
                    camSpeed,
                    NavNumber.integer(extras.get("CUR_SPEED"), -1),
                    NavNumber.integer(extras.get("CAR_DIRECTION"), -1),
                    NavNumber.integer(extras.get("ROUTE_ALL_DIS"), -1),
                    NavNumber.integer(extras.get("ROUTE_ALL_TIME"), -1),
                    NavNumber.integer(extras.get("ROUNG_ABOUT_NUM"), 0));
        } else if (keyType == KEY_LANE) {
            // v3.5.4: raw 13012 sample (max once per 10 s) - shows what the
            // disabled/invalid frames really look like
            long now = android.os.SystemClock.elapsedRealtime();
            if (now - lastLaneRawAt > 10000) {
                lastLaneRawAt = now;
                String laneJson = extras.getString("EXTRA_DRIVE_WAY");
                hub.logPublic("LANE", "原始 " + (laneJson == null ? "null"
                        : laneJson.length() > 400 ? laneJson.substring(0, 400) + ".."
                        : laneJson));
            }
            parseLanes(extras.getString("EXTRA_DRIVE_WAY"));
        } else if (keyType == KEY_TMC) {
            parseTmc(extras.getString("EXTRA_TMC_SEGMENT"));
        } else if (keyType == KEY_CRUISE_ROAD) {
            hub.updateCruiseRoad(extras.getString("curRoadName"));
        } else if (keyType == KEY_AMAP_STATE) {
            hub.updateAmapState(NavNumber.integer(extras.get("EXTRA_STATE"), -1));
        }
    }

    // ---------------------------------------------------------------- TMC

    /**
     * v3.3.3: 13011 EXTRA_TMC_SEGMENT - per-segment traffic on the route ahead.
     * Field names support snake/camel fallbacks; the raw payload is logged
     * by DataHub.updateTmc so a real-car run can confirm them.
     */
    private boolean tmcRawLogged;

    private void parseTmc(String json) {
        if (json == null || json.length() == 0) return;
        if (!tmcRawLogged) {
            // one-off: pins the real field names down from a car log
            tmcRawLogged = true;
            hub.logPublic("TMC", "原始 " + (json.length() > 400
                    ? json.substring(0, 400) + "…" : json));
        }
        try {
            JSONObject root = new JSONObject(json);
            boolean enabled = optBool(root, true,
                    "tmc_segment_enabled", "tmcSegmentEnabled");
            int finish = optInt(root, -1, "finish_distance", "finishDistance");
            int residual = optInt(root, -1, "residual_distance", "residualDistance");
            int total = optInt(root, -1, "total_distance", "totalDistance");
            DataHub.TmcSeg[] segs = new DataHub.TmcSeg[0];
            if (enabled) {
                JSONArray arr = root.optJSONArray("tmc_info");
                if (arr == null) arr = root.optJSONArray("tmcInfo");
                if (arr != null) {
                    segs = new DataHub.TmcSeg[arr.length()];
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        DataHub.TmcSeg s = new DataHub.TmcSeg();
                        if (o != null) {
                            s.distance = optInt(o, 0, "tmc_segment_distance",
                                    "tmcSegmentDistance");
                            s.percent = optInt(o, 0, "tmc_segment_percent",
                                    "tmcSegmentPercent");
                            s.status = optInt(o, 0, "tmc_status", "tmcStatus",
                                    "tmc_segment_status");
                            s.number = optInt(o, 0, "tmc_segment_number",
                                    "tmcSegmentNumber");
                        }
                        segs[i] = s;
                    }
                }
            }
            hub.updateTmc(enabled, finish, residual, total, segs);
        } catch (Throwable t) {
            android.util.Log.w("ANavi", "tmc parse: " + t);
        }
    }

    private static int optInt(JSONObject o, int def, String... keys) {
        for (String k : keys) {
            Object v = o.opt(k);
            if (v instanceof Number) return ((Number) v).intValue();
            if (v instanceof String) {
                try {
                    return (int) Float.parseFloat(((String) v).trim());
                } catch (Throwable ignored) {
                }
            }
        }
        return def;
    }

    private static boolean optBool(JSONObject o, boolean def, String... keys) {
        for (String k : keys) {
            Object v = o.opt(k);
            if (v instanceof Boolean) return (Boolean) v;
            if (v instanceof String) return Boolean.parseBoolean(((String) v).trim());
        }
        return def;
    }

    private void parseLanes(String json) {
        if (json == null) return;
        try {
            JSONObject root = new JSONObject(json);
            // v2.6.0 (DUOGU parity): the payload carries a master switch.
            // v3.5.4: a disabled frame no longer wipes the bar - real-car
            // log-20260916 shows valid/disabled frames alternating every
            // 20~60 s, and wiping on each disabled frame is what made the
            // lane card blink away. The 120 s freshness gate in HomeActivity
            // is the single place that hides the card.
            if (!root.optBoolean("drive_way_enabled", true)) {
                return;
            }
            JSONArray arr = root.getJSONArray("drive_way_info");
            DataHub.Lane[] lanes = new DataHub.Lane[arr.length()];
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                DataHub.Lane l = new DataHub.Lane();
                l.number = o.optInt("drive_way_number", i);
                l.type = o.optInt("trafficLaneType", -1);
                // v2.4.0: the real per-lane turn icon (trafficLaneType is
                // useless on this Amap build - only ever -1/0)
                String back = o.optString("drive_way_lane_Back_icon", "-1");
                try {
                    l.backIcon = Integer.parseInt(back.trim());
                } catch (NumberFormatException e) {
                    l.backIcon = -1;
                }
                l.advised = o.optBoolean("trafficLaneAdvised", false);
                l.updatedMs = android.os.SystemClock.elapsedRealtime();
                lanes[i] = l;
            }
            // v2.6.0 (DUOGU parity): render in road order, not payload order
            java.util.Arrays.sort(lanes, new java.util.Comparator<DataHub.Lane>() {
                public int compare(DataHub.Lane a, DataHub.Lane b) {
                    return a.number - b.number;
                }
            });
            hub.updateLanes(lanes);
        } catch (Throwable t) {
            android.util.Log.w("ANavi", "lane parse: " + t);
        }
    }
}
