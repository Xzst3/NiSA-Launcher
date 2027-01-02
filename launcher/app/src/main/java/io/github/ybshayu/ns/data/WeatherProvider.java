package io.github.ybshayu.ns.data;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.AsyncTask;
import android.os.Handler;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStreamReader;
import javax.net.ssl.SSLException;

import io.github.ybshayu.ns.data.WeatherCities.Place;

/** Foreground-only Open-Meteo weather. City IDs are local preferences, never sent to a server. */
public final class WeatherProvider {
    public interface Done { void onDone(boolean ok, String msg); }
    public static final long STALE_MS = WeatherRules.VISIBLE;

    private static final String FORECAST = "https://api.open-meteo.com/v1/forecast?"
            + "current=temperature_2m,weather_code,wind_speed_10m,wind_direction_10m"
            + "&daily=weather_code,temperature_2m_max,temperature_2m_min"
            + "&wind_speed_unit=ms&forecast_days=3&timezone=auto";
    private final Context app;
    private final DataHub hub;
    private final DataHub.Weather weather;
    private final Handler main;
    private final Prefs prefs;
    private final WeatherHttps https;

    private volatile boolean active;
    private volatile int revision;
    private int loadingRevision;
    private boolean started, registered;
    private int failures;
    private long failedAt, locatedAt;
    private Place place;
    private Done callback;
    private AsyncTask<Void,Void,Boolean> probe;
    private boolean forcePending;

    private final Runnable due = new Runnable() {
        public void run() { check(false); }
    };
    private final BroadcastReceiver network = new BroadcastReceiver() {
        public void onReceive(Context context, Intent intent) {
            if (!active) return;
            // Old Wi-Fi stacks send several broadcasts per transition.
            main.removeCallbacks(due);
            main.postDelayed(due, 250);
        }
    };

    public WeatherProvider(Context context, DataHub hub, Handler main) {
        app = context.getApplicationContext();
        this.hub = hub;
        this.main = main;
        weather = hub.weather;
        prefs = hub.prefs();
        https = new WeatherHttps(app);
    }

    public void start() {
        if (started) return;
        started = true;
        restore();
    }

    public void setActive(boolean on) {
        if (!started || active == on) return;
        active = on;
        if (on) {
            try {
                app.registerReceiver(network, new IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION));
                registered = true;
            } catch (RuntimeException ignored) { }
            check(false);
        } else {
            callback = null;
            forcePending = false;
            if (probe != null) { probe.cancel(false); probe = null; }
            main.removeCallbacks(due);
            if (registered) {
                try { app.unregisterReceiver(network); } catch (IllegalArgumentException ignored) { }
                registered = false;
            }
        }
    }

    public void stop() {
        setActive(false);
        started = false;
        weather.loading = false;
        revision++;
    }

    public void refreshNow(Done done) {
        if (!active || weather.loading || callback != null) {
            if (done != null) done.onDone(false, active ? "正在获取天气…" : "天气服务未启动");
            return;
        }
        callback = done;
        check(true);
    }

    public void setManualCity(int id, String name) {
        String canonical = WeatherCities.nameFor(id);
        if (id != 0 && canonical.isEmpty()) return;
        if (prefs.getWeatherManualAdcode() != id) {
            revision++;
            callback = null;
            prefs.setWeatherManual(id, canonical);
            prefs.setWeatherCache("");
            weather.clear();
            weather.failMsg = "";
            place = null;
            locatedAt = failures = 0;
            hub.notifyWeatherPublic();
        }
        check(true);
    }

    private boolean connected() {
        try {
            ConnectivityManager cm = (ConnectivityManager) app.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo info = cm.getActiveNetworkInfo();
            return info != null && info.isConnected();
        } catch (RuntimeException unavailable) { return true; }
    }

    /** One timer for the next due read. No minute poll and no idle network thread. */
    private void check(boolean force) {
        if (!active) return;
        main.removeCallbacks(due);
        // getActiveNetworkInfo() is a Binder call. Never wait for it while
        // inflating the desktop or resuming from the navigation app.
        forcePending |= force;
        if (probe != null) return;
        probe = new AsyncTask<Void,Void,Boolean>() {
            protected Boolean doInBackground(Void... unused) { return connected(); }
            protected void onPostExecute(Boolean online) {
                if (probe != this || !active) return;
                probe = null;
                boolean forced = forcePending;
                forcePending = false;
                schedule(online, forced);
            }
        };
        try { probe.executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR); }
        catch (java.util.concurrent.RejectedExecutionException busy) {
            probe = null;
            main.postDelayed(due, 1500);
        }
    }

    private void schedule(boolean online, boolean force) {
        boolean changed = !weather.networkKnown || weather.online != online;
        boolean reconnected = !weather.online && online;
        weather.online = online;
        weather.networkKnown = true;
        if (changed) hub.notifyWeatherPublic();
        if (weather.loading) return;
        if (!weather.online) {
            finishCallback(false, "当前没有网络");
            if (!registered) main.postDelayed(due, 60000L);
            return;
        }
        long wait = WeatherRules.remaining(weather.ageMs(), failures,
                SystemClock.elapsedRealtime() - failedAt, reconnected);
        if (!force && wait > 0) {
            main.postDelayed(due, wait);
            return;
        }
        weather.loading = true;
        final int token = revision, manual = prefs.getWeatherManualAdcode();
        loadingRevision = token;
        hub.notifyWeatherPublic();
        final Place cached = manual != 0 || WeatherRules.recent(System.currentTimeMillis(), locatedAt,
                WeatherRules.RELOCATE) ? place : null;
        final long locationTime = locatedAt;
        new Thread("NiSA-weather") {
            public void run() {
                final Result result = new Result();
                try {
                    result.place = cached != null ? cached : locate(manual, token);
                    result.located = cached != null ? locationTime : System.currentTimeMillis();
                    if (active && token == revision) {
                        String url = FORECAST + "&latitude=" + result.place.lat + "&longitude=" + result.place.lon;
                        JSONObject data = new JSONObject(https.get(url));
                        result.read(data.getJSONObject("current"), data.optJSONObject("daily"));
                        result.at = System.currentTimeMillis();
                    }
                } catch (Exception unavailable) {
                    result.error = unavailable instanceof SSLException ? "天气安全连接失败，请检查系统时间"
                            : result.place == null ? "无法定位，请手动选择城市" : "天气更新失败";
                }
                main.post(new Runnable() {
                    public void run() { complete(token, manual, result); }
                });
            }
        }.start();
    }

    private void finishCallback(boolean ok, String message) {
        Done done = callback;
        callback = null;
        if (done != null && active) done.onDone(ok, message);
    }

    private void complete(int token, int manual, Result result) {
        // An older worker can finish after stop()/start(), even while a new request is pending.
        if (!started || !weather.loading || token != loadingRevision) return;
        weather.loading = false;
        if (token != revision) {
            check(true);
            return;
        }
        if (result.place != null) {
            place = result.place;
            locatedAt = result.located;
        }
        if (result.at > 0) {
            failures = 0;
            result.publish(weather);
            try { prefs.setWeatherCache(result.cache(manual)); } catch (Exception ignored) { }
            finishCallback(true, "天气已更新 · " + weather.city + " " + weather.temp + "° " + weather.text);
        } else if (result.error != null) {
            failures = Math.min(failures + 1, 6);
            failedAt = SystemClock.elapsedRealtime();
            weather.failMsg = result.error;
            finishCallback(false, result.error);
        }
        hub.notifyWeatherPublic();
        if (active && probe == null) check(false);
    }

    // Query the network's approximate location, never the car's GPS or navigation coordinates.
    private Place locate(int manual, int token) throws Exception {
        if (manual != 0) return localCity(null, WeatherCities.nameFor(manual));
        Place ip;
        boolean china;
        try {
            JSONObject data = new JSONObject(https.get("https://ipwho.is/"));
            if (!data.optBoolean("success", true)) throw new IOException();
            ip = new Place(data.optString("city"), data.getDouble("latitude"), data.getDouble("longitude"));
            china = "CN".equalsIgnoreCase(data.optString("country_code"));
        } catch (Exception first) {
            if (!active || token != revision) throw first;
            JSONObject data = new JSONObject(https.get("https://ipinfo.io/json"));
            String[] loc = data.getString("loc").split(",");
            ip = new Place(data.optString("city"), Double.parseDouble(loc[0]), Double.parseDouble(loc[1]));
            china = "CN".equalsIgnoreCase(data.optString("country"));
        }
        if (china) {
            try { return localCity(ip, null); } catch (IOException missing) { /* use original city */ }
        }
        return ip;
    }

    private Place localCity(Place ip, String manual) throws IOException {
        InputStreamReader data = new InputStreamReader(app.getAssets().open("weather/cities-cn.tsv"), "UTF-8");
        try { return WeatherCities.lookup(data, ip, manual); } finally { data.close(); }
    }

    private void restore() {
        String saved = prefs.getWeatherCache();
        if (saved.isEmpty()) return;
        try {
            JSONObject data = new JSONObject(saved);
            int manual = prefs.getWeatherManualAdcode();
            if (data.getInt("selected") != manual) return;
            Result r = new Result();
            r.place = new Place(data.getString("city"), data.getDouble("lat"), data.getDouble("lon"));
            r.located = data.getLong("located");
            r.at = data.getLong("at");
            place = r.place;
            locatedAt = r.located;
            if (!WeatherRules.recent(System.currentTimeMillis(), r.at, STALE_MS)) return;
            r.read(data.getJSONObject("current"), data.optJSONObject("daily"));
            r.publish(weather);
        } catch (Exception invalid) { /* Legacy or incomplete cache. */ }
    }

    /** Decode in isolation. Only complete, current-city readings reach the dashboard. */
    private static final class Result {
        Place place;
        String error;
        long at, located;
        JSONObject current, daily;
        int temperature, code;
        final int[] low = new int[3], high = new int[3], conditions = new int[3];

        void read(JSONObject current, JSONObject daily) throws Exception {
            this.current = current;
            this.daily = daily;
            temperature = WeatherRules.temperature(current.getDouble("temperature_2m"));
            code = current.getInt("weather_code");
            if (temperature == Integer.MIN_VALUE || WeatherRules.condition(code).isEmpty()) throw new IOException();
            JSONArray lows = daily == null ? null : daily.optJSONArray("temperature_2m_min");
            JSONArray highs = daily == null ? null : daily.optJSONArray("temperature_2m_max");
            JSONArray codes = daily == null ? null : daily.optJSONArray("weather_code");
            for (int i = 0; i < 3; i++) {
                low[i] = lows == null ? Integer.MIN_VALUE : WeatherRules.temperature(lows.optDouble(i, Double.NaN));
                high[i] = highs == null ? Integer.MIN_VALUE : WeatherRules.temperature(highs.optDouble(i, Double.NaN));
                conditions[i] = codes == null ? -1 : codes.optInt(i, -1);
            }
        }

        void publish(DataHub.Weather w) {
            w.city = place.city;
            w.code = code;
            w.text = WeatherRules.condition(code);
            w.temp = temperature;
            w.tempMax = high[0];
            w.tempMin = low[0];
            w.reportTime = current.optString("time").replace('T', ' ');
            w.windDir = WeatherRules.direction(current.optDouble("wind_direction_10m", Double.NaN));
            w.windPower = WeatherRules.force(current.optDouble("wind_speed_10m", Double.NaN));
            for (int i = 0; i < 3; i++) {
                w.conditions[i] = WeatherRules.condition(conditions[i]);
                w.forecasts[i] = low[i] == Integer.MIN_VALUE || high[i] == Integer.MIN_VALUE ? ""
                        : low[i] + "° / " + high[i] + "°";
            }
            w.fetchedAtMs = at;
            w.updatedMs = SystemClock.elapsedRealtime();
            w.failMsg = "";
        }

        String cache(int manual) throws Exception {
            return new JSONObject().put("selected", manual).put("city", place.city)
                    .put("lat", place.lat).put("lon", place.lon).put("located", located).put("at", at)
                    .put("current", current).put("daily", daily).toString();
        }
    }
}
