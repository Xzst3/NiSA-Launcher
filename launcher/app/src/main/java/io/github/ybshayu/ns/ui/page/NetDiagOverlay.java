package io.github.ybshayu.ns.ui.page;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.AsyncTask;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.ybshayu.ns.data.WeatherHttps;
import io.github.ybshayu.ns.diag.FlightLog;
import io.github.ybshayu.ns.ui.Palette;
import io.github.ybshayu.ns.ui.Ui;

import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import javax.net.ssl.SSLException;

/** User-initiated connectivity check. No city lookup, location or weather data request. */
final class NetDiagOverlay extends FrameLayout {

    interface Listener {
        void onClose();
        void onToast(String msg);
    }

    private final Context app;
    private final FlightLog log;
    private final TextView network, service, again, save;
    private Check running;

    NetDiagOverlay(Context c, final Listener listener) {
        super(c);
        app = c.getApplicationContext();
        log = FlightLog.get(app);
        setBackgroundColor(0xF2080B12);
        setPadding(36, 76, 36, 30);
        setClickable(true);

        LinearLayout col = Ui.col(c);
        addView(col, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout head = Ui.row(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(c, "网络诊断", 24, Palette.TX, true));
        head.addView(Ui.spacer(c));
        again = button(c, "重新诊断", new OnClickListener() {
            public void onClick(View v) { start(); }
        });
        head.addView(again);
        save = button(c, "保存到日志", new OnClickListener() {
            public void onClick(View v) {
                if (running != null) return;
                ArrayList<String> snapshot = new ArrayList<String>(2);
                snapshot.add(network.getText().toString());
                snapshot.add(service.getText().toString());
                log.export("NET", snapshot);
                listener.onToast("已提交诊断日志，连接 U 盘时同步导出");
            }
        });
        head.addView(save, Ui.lpm(-2, -2, 0, 12, 0, 0, 0));
        head.addView(button(c, "关闭", new OnClickListener() {
            public void onClick(View v) { listener.onClose(); }
        }), Ui.lpm(-2, -2, 0, 12, 0, 0, 0));
        col.addView(head, Ui.lp(-1, -2));
        network = row(c, col);
        service = row(c, col);
        col.addView(Ui.text(c, "只检查系统网络和 Open-Meteo 的 HTTPS 连接，不请求天气和城市定位。",
                17, Palette.TX2, false), Ui.lpm(-1, -2, 0, 0, 20, 0, 0));
        start();
    }

    private static TextView button(Context c, String label, OnClickListener click) {
        TextView t = Ui.text(c, label, 20, Palette.TX, true);
        t.setBackground(Ui.chip());
        t.setPadding(18, 11, 18, 11);
        t.setOnClickListener(click);
        return t;
    }

    private static TextView row(Context c, LinearLayout col) {
        TextView t = Ui.text(c, "", 20, Palette.TX, true);
        t.setBackground(Ui.glass(14f, 0x12FFFFFF, 0));
        t.setPadding(18, 18, 18, 18);
        col.addView(t, Ui.lpm(-1, -2, 0, 0, 20, 0, 0));
        return t;
    }

    private void enabled(boolean on) {
        again.setEnabled(on);
        save.setEnabled(on);
        again.setAlpha(on ? 1f : .5f);
        save.setAlpha(on ? 1f : .5f);
    }

    private void start() {
        if (running != null) return;
        enabled(false);
        network.setText("正在检查系统网络");
        service.setText("正在检查天气服务");
        service.setTextColor(Palette.TX);
        running = new Check();
        try {
            running.executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR);
        } catch (RuntimeException unavailable) {
            running = null;
            enabled(true);
            network.setText("系统忙，请稍后重试");
            service.setText("尚未检查天气服务");
        }
    }

    @Override protected void onDetachedFromWindow() {
        if (running != null) running.cancel(true);
        running = null;
        super.onDetachedFromWindow();
    }

    private final class Check extends AsyncTask<Void, Void, String> {
        private String state = "无法读取系统网络状态";
        private boolean reached;

        @Override protected String doInBackground(Void... ignored) {
            try {
                ConnectivityManager cm = (ConnectivityManager) app.getSystemService(Context.CONNECTIVITY_SERVICE);
                NetworkInfo net = cm.getActiveNetworkInfo();
                if (net == null || !net.isConnected()) {
                    state = "系统网络未连接";
                    return "请联网后重试";
                }
                state = "已连接 · " + net.getTypeName();
            } catch (RuntimeException unavailable) {
                // Some legacy firmwares hide network state but allow HTTPS.
            }
            if (isCancelled()) return "";
            long start = SystemClock.elapsedRealtime();
            try {
                int code = WeatherHttps.probe(app);
                if (code < 100) return "未收到有效 HTTP 响应";
                // A 404/405 on the root path still confirms HTTPS reachability.
                reached = true;
                return "HTTPS 已响应 · HTTP " + code + " · " + (SystemClock.elapsedRealtime() - start) + " ms";
            } catch (UnknownHostException e) {
                return "域名解析失败";
            } catch (SSLException e) {
                return "安全连接失败，请检查系统时间和证书";
            } catch (SocketTimeoutException e) {
                return "连接超时";
            } catch (Exception e) {
                return "连接失败 · " + e.getClass().getSimpleName();
            }
        }

        @Override protected void onPostExecute(String result) {
            if (running != this) return;
            running = null;
            enabled(true);
            String summary = "Open-Meteo · " + result;
            network.setText(state);
            service.setText(summary);
            service.setTextColor(reached ? Palette.GRN : Palette.AMB);
            log.log("NET", state + " · " + summary);
        }
    }
}
