package io.github.ybshayu.ns.diag;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Opt-in, process-local diagnostics. The default off state has no worker, timer or file I/O. */
public final class FlightLog {
    private static final String TAG = "FlightLog", DIR = "nisalog";
    private static final int LIMIT = 3000;
    private static final long RETENTION = 14L * 86400000;
    private static FlightLog instance;
    private final Context ctx;
    private final long startedAt = SystemClock.elapsedRealtime();
    private volatile Session active;
    private ScheduledThreadPoolExecutor io;
    private final Object files = new Object();
    private long cleanEpoch, cleanedThrough;

    private FlightLog(Context c) { ctx = c.getApplicationContext(); }

    public static synchronized FlightLog get(Context c) {
        if (instance == null) instance = new FlightLog(c);
        return instance;
    }

    /** One queue serializes periodic, final and user-requested writes across rapid toggles. */
    private synchronized ScheduledThreadPoolExecutor worker() {
        if (io == null) {
            io = new ScheduledThreadPoolExecutor(1);
            io.setKeepAliveTime(12, TimeUnit.SECONDS);
            io.allowCoreThreadTimeOut(true);
        }
        return io;
    }

    private static final class Line {
        final long at = System.currentTimeMillis();
        final String tag, text;
        Line(String tag, String text) { this.tag = tag; this.text = text; }
    }

    private final class Session implements Runnable {
        final ArrayDeque<Line> pending = new ArrayDeque<Line>();
        final Handler main = new Handler(Looper.getMainLooper());
        final Runnable heartbeat = new Runnable() {
            public void run() { awaitingSince = 0; }
        };
        volatile long awaitingSince;
        long nextStack, nextMemory, nextBackup;
        String mount;
        ScheduledFuture<?> timer;

        public void run() {
            if (active != this) return;
            try {
                long now = SystemClock.uptimeMillis();
                if (nextMemory == 0) {
                    record(this, "FLIGHT", "版本 v" + version());
                    cleanLocal(false);
                }
                if (active != this) return;
                if (now >= nextMemory) {
                    nextMemory = now + 60000;
                    record(this, "MEM", memory());
                }
                checkMain();
                flush(this, false);
            } catch (RuntimeException failure) {
                Log.w(TAG, "Diagnostic update failed", failure);
            }
        }

        private void checkMain() {
            long now = SystemClock.uptimeMillis();
            long sent;
            synchronized (FlightLog.this) {
                if (active != this) return;
                sent = awaitingSince;
                if (sent == 0) {
                    awaitingSince = now;
                    main.post(heartbeat);
                    return;
                }
            }
            // Never queue additional heartbeats behind a blocked UI thread.
            if (now - sent < 8000 || now < nextStack) return;
            nextStack = now + 60000;
            StringBuilder info = new StringBuilder("主线程 ").append((now - sent) / 1000).append("s 未响应");
            StackTraceElement[] stack = Looper.getMainLooper().getThread().getStackTrace();
            for (int i = 0; i < stack.length && i < 20; i++) info.append(" | ").append(stack[i]);
            record(this, "WATCHDOG", info.toString());
        }
    }

    public boolean isLogEnabled() { return active != null; }

    public synchronized void setLogEnabled(boolean enabled) {
        if (enabled == (active != null)) return;
        if (enabled) {
            Session session = new Session();
            active = session;
            record(session, "FLIGHT", "日志记录已开启");
            session.timer = worker().scheduleWithFixedDelay(session, 0, 5, TimeUnit.SECONDS);
        } else {
            final Session session = active;
            record(session, "FLIGHT", "日志记录已关闭");
            active = null;
            session.timer.cancel(false);
            session.main.removeCallbacks(session.heartbeat);
            io.purge();
            // Drain just this session. Any subsequent recording gets its own queue.
            io.execute(new Runnable() {
                public void run() { flush(session, true); }
            });
        }
    }

    public void log(String tag, String msg) {
        Session session = active;
        if (session != null) record(session, tag, msg);
    }

    private synchronized void record(Session session, String tag, String msg) {
        if (session != active) return;
        if (session.pending.size() >= LIMIT) session.pending.removeFirst();
        session.pending.addLast(new Line(tag, msg));
    }

    private void flush(Session session, boolean last) {
        Line[] batch;
        long epoch;
        synchronized (this) {
            if ((!last && session != active) || cleanedThrough != cleanEpoch) return;
            epoch = cleanEpoch;
            batch = session.pending.toArray(new Line[session.pending.size()]);
            session.pending.clear();
        }
        File source = null;
        if (batch.length != 0) {
            SimpleDateFormat clock = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US);
            StringBuilder body = new StringBuilder();
            for (Line line : batch) {
                body.append('[').append(clock.format(new Date(line.at))).append("][")
                        .append(line.tag).append("] ").append(line.text).append('\n');
            }
            source = append(body.toString());
            if (source == null) {
                synchronized (this) {
                    if (cleanEpoch == epoch && !last) {
                        for (int i = batch.length - 1; i >= 0 && session.pending.size() < LIMIT; i--)
                            session.pending.addFirst(batch[i]);
                    }
                }
                return;
            }
        }
        long now = SystemClock.uptimeMillis();
        if (!last && session == active && now >= session.nextBackup) {
            session.nextBackup = now + 10000;
            if (source == null) source = latestFile();
            mirror(source, session);
        }
    }

    /** A single explicit export is allowed even with automatic recording off. */
    public void export(final String tag, List<String> lines) {
        final String[] snapshot = lines.toArray(new String[lines.size()]);
        worker().execute(new Runnable() {
            public void run() {
                StringBuilder body = new StringBuilder();
                String stamp = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(new Date());
                body.append('[').append(stamp).append("][").append(tag).append("] 网络诊断\n");
                for (String line : snapshot) body.append('[').append(tag).append("] ").append(line).append('\n');
                mirror(append(body.toString()), null);
            }
        });
    }

    private String version() {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return pi.versionName + " (" + pi.versionCode + ")";
        } catch (Exception unavailable) { return "?"; }
    }

    private String memory() {
        Runtime rt = Runtime.getRuntime();
        String info = "Java " + ((rt.totalMemory() - rt.freeMemory()) >> 20) + "/" + (rt.maxMemory() >> 20)
                + " MB · native " + (android.os.Debug.getNativeHeapAllocatedSize() >> 20) + " MB";
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(memory);
            info += " · 系统可用 " + (memory.availMem >> 20) + "/" + (memory.totalMem >> 20) + " MB"
                    + (memory.lowMemory ? " 低内存" : "");
        } catch (RuntimeException unavailable) { /* Heap data still useful. */ }
        return info;
    }

    /** During process termination only the local append can be relied on. Never wait for USB. */
    public void crash(Thread thread, Throwable error) {
        StringWriter text = new StringWriter();
        PrintWriter out = new PrintWriter(text);
        out.println("\n========== [CRASH] ==========");
        out.println("[CRASH] v" + version() + " 运行 " + ((SystemClock.elapsedRealtime() - startedAt) / 1000)
                + "s 线程=" + (thread == null ? "?" : thread.getName()));
        if (error != null) error.printStackTrace(out);
        out.println("========== [CRASH END] ==========");
        out.flush();
        append(text.toString());
    }

    /** Keep the existing shared and private file locations, in preference order. */
    private File location(int index) {
        try {
            if (index == 0) {
                File root = Environment.getExternalStorageDirectory();
                return root == null ? null : new File(root, DIR);
            }
            if (index == 1) return ctx.getExternalFilesDir(null);
            return ctx.getFilesDir();
        } catch (RuntimeException unavailable) { return null; }
    }

    private static String today() {
        return "log-" + new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date()) + ".txt";
    }

    private File latestFile() {
        String name = today();
        for (int i = 0; i < 3; i++) {
            File dir = location(i);
            if (dir == null) continue;
            File file = new File(dir, name);
            if (file.isFile()) return file;
        }
        return null;
    }

    private File append(String text) {
        synchronized (files) {
            String name = today();
            byte[] bytes = text.getBytes(java.nio.charset.Charset.forName("UTF-8"));
            for (int i = 0; i < 3; i++) {
                File folder = location(i);
                if (folder == null) continue;
                File file = new File(folder, name);
                try {
                    if (!folder.isDirectory() && !folder.mkdirs()) continue;
                    FileOutputStream out = new FileOutputStream(file, true);
                    try { out.write(bytes); }
                    finally { out.close(); }
                    return file;
                } catch (IOException ignored) {
                } catch (SecurityException ignored) {}
            }
            Log.w(TAG, "Log storage unavailable");
            return null;
        }
    }

    public synchronized void cleanNow() {
        final long epoch = ++cleanEpoch;
        if (active != null) active.pending.clear();
        worker().execute(new Runnable() {
            public void run() {
                try { cleanLocal(true); }
                finally { synchronized (FlightLog.this) { cleanedThrough = epoch; } }
            }
        });
    }

    private void cleanLocal(boolean all) {
        for (int i = 0; i < 3; i++) clean(location(i), all);
    }

    private static void clean(File dir, boolean all) {
        if (dir == null) return;
        try {
            File[] entries = dir.listFiles();
            if (entries == null) return;
            SimpleDateFormat day = new SimpleDateFormat("yyyyMMdd", Locale.US);
            day.setLenient(false);
            long cutoff = System.currentTimeMillis() - RETENTION;
            for (File file : entries) {
                String name = file.getName();
                if (name.length() != 16 || !name.startsWith("log-") || !name.endsWith(".txt")) continue;
                try {
                    String part = name.substring(4, 12);
                    Date date = day.parse(part);
                    if (part.equals(day.format(date)) && (all || date.getTime() < cutoff) && file.isFile())
                        file.delete();
                } catch (java.text.ParseException ignored) {}
            }
        } catch (SecurityException ignored) {}
    }

    private void mirror(File src, Session session) {
        if (src == null) return;
        try {
            File usb = usbFolder();
            if (usb == null) {
                if (session != null) session.mount = null;
                return;
            }
            if (session != null && !usb.getPath().equals(session.mount)) {
                session.mount = usb.getPath();
                clean(usb, false);
            }
            File dest = new File(usb, src.getName());
            if (session != null && dest.isFile() && dest.length() == src.length()
                    && dest.lastModified() >= src.lastModified()) return;
            File tmp = File.createTempFile("nisa", ".tmp", usb);
            try {
                FileInputStream in = new FileInputStream(src);
                try {
                    FileOutputStream out = new FileOutputStream(tmp);
                    try {
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    } finally { out.close(); }
                } finally { in.close(); }
                if (!tmp.renameTo(dest)) {
                    // Some removable volumes refuse to replace a file on rename.
                    // Move the prior export aside, and restore it if publishing fails.
                    File prior = new File(tmp.getPath() + ".previous");
                    if (!dest.isFile() || prior.exists() || !dest.renameTo(prior))
                        throw new IOException("USB rename failed");
                    if (!tmp.renameTo(dest)) {
                        prior.renameTo(dest);
                        throw new IOException("USB replacement failed");
                    }
                    prior.delete();
                }
            } finally { tmp.delete(); }
        } catch (Exception failure) {
            Log.w(TAG, "USB mirror failed", failure);
        }
    }

    private static File usbFolder() {
        for (String root : new String[]{"/storage", "/mnt"}) {
            File[] dirs = new File(root).listFiles();
            if (dirs == null) continue;
            for (File dir : dirs) {
                String name = dir.getName().toLowerCase(Locale.US);
                if (!(name.contains("usb") || name.contains("udisk") || name.contains("u_disk")
                        || name.contains("otg"))) continue;
                if (!dir.isDirectory() || !dir.canWrite()) continue;
                File log = new File(dir, DIR);
                if ((log.isDirectory() || log.mkdirs()) && log.canWrite()) return log;
            }
        }
        return null;
    }
}
