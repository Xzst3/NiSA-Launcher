package io.github.ybshayu.ns.data;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/** PackageManager work runs on one loader. Only the main thread publishes lists or touches views. */
public final class AppRepo {
    public static final class Entry {
        public final String label, pkg, searchName;
        private long retryIconAt;
        public final boolean system;
        private final ResolveInfo info;
        private final int order;

        Entry(ResolveInfo info, PackageManager pm) {
            this.info = info;
            pkg = info.activityInfo.packageName;
            order = Apps.orderOf(pkg);
            String name = Apps.labelAt(order);
            if (name.length() == 0) {
                try {
                    CharSequence value = info.loadLabel(pm);
                    if (value != null) name = value.toString();
                } catch (RuntimeException removed) { /* Package changed during scan. */ }
            }
            label = name.length() == 0 ? "未命名应用" : name;
            String trimmed = label.trim();
            searchName = trimmed.isEmpty() || trimmed.equals(pkg) ? "未命名应用" : trimmed.toLowerCase(java.util.Locale.ROOT);
            system = info.activityInfo.applicationInfo != null
                    && (info.activityInfo.applicationInfo.flags
                        & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0;
        }
    }

    public interface Listener {
        void onAppsChanged();
        void onIconsChanged();
    }

    private final Context ctx;
    private final Handler main = new Handler(Looper.getMainLooper());
    private List<Entry> apps = Collections.emptyList();
    private final List<Listener> listeners = new ArrayList<Listener>();
    private final Set<String> requested = new HashSet<String>();
    private ExecutorService loader;
    private volatile int generation;
    private int published = -1;
    private boolean loaded, iconNoticePosted;
    private int pendingIconBytes;

    // Size by actual bytes. Never recycle an evicted bitmap: a visible tile may still own it.
    private final LruCache<String, Bitmap> icons = new LruCache<String, Bitmap>(
            (int)Math.min(8L << 20, Math.max(1L << 20, Runtime.getRuntime().maxMemory()/16))) {
        @Override protected int sizeOf(String key, Bitmap image) { return image.getByteCount(); }
    };
    private final Runnable iconNotice = new Runnable() {
        public void run() {
            iconNoticePosted = false;
            pendingIconBytes = 0;
            for (Listener listener : new ArrayList<Listener>(listeners)) listener.onIconsChanged();
        }
    };
    private final BroadcastReceiver pkgWatcher = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (loader == null || intent == null || intent.getData() == null) return;
            String pkg = intent.getData().getSchemeSpecificPart();
            if (pkg == null || ctx.getPackageName().equals(pkg)) return;
            icons.remove(pkg);
            // An upgrade broadcasts REMOVED, ADDED and REPLACED for the same app.
            // Ignore the interim removal so pins and gestures survive the upgrade.
            if (Intent.ACTION_PACKAGE_REMOVED.equals(intent.getAction())
                    && intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return;
            generation++;
            main.removeCallbacks(scan);
            main.postDelayed(scan, 120);
        }
    };

    public AppRepo(Context context) { ctx = context.getApplicationContext(); }

    public void start() {
        if (loader != null) return;
        loader = Executors.newSingleThreadExecutor(new ThreadFactory() {
            public Thread newThread(final Runnable task) {
                return new Thread("NiSA-apps") {
                    public void run() {
                        try { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND); }
                        catch (SecurityException ignored) {}
                        task.run();
                    }
                };
            }
        });
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REPLACED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        try { ctx.registerReceiver(pkgWatcher, f); }
        catch (RuntimeException unavailable) { /* Initial list still works. */ }
        scan.run();
    }

    public void stop() {
        if (loader == null) return;
        generation++;
        try { ctx.unregisterReceiver(pkgWatcher); } catch (IllegalArgumentException ignored) {}
        loader.shutdownNow();
        loader = null;
        main.removeCallbacksAndMessages(null);
        requested.clear();
        listeners.clear();
        icons.evictAll();
        apps = Collections.emptyList();
        loaded = iconNoticePosted = false;
        pendingIconBytes = 0;
    }

    public void trimMemory(int level) {
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
                || level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
            icons.evictAll();
        }
    }

    public void addListener(Listener l) {
        if (l != null && !listeners.contains(l)) listeners.add(l);
    }
    public void removeListener(Listener l) { listeners.remove(l); }
    public List<Entry> apps() { return apps; }
    public boolean loaded() { return loaded; }

    private final Runnable scan = new Runnable() {
        public void run() {
            final int token = generation;
            requested.clear();
            loader.execute(new Runnable() {
                public void run() {
                    if (token != generation) return;
                    final List<Entry> result = query();
                    if (token != generation) return;
                    main.post(new Runnable() {
                        public void run() {
                            if (token != generation || loader == null) return;
                            if (result != null) apps = Collections.unmodifiableList(result);
                            published = token;
                            loaded = true;
                            for (Listener listener : new ArrayList<Listener>(listeners)) listener.onAppsChanged();
                        }
                    });
                }
            });
        }
    };

    private List<Entry> query() {
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        PackageManager pm = ctx.getPackageManager();
        List<Entry> result = new ArrayList<Entry>();
        try {
            List<ResolveInfo> matches = pm.queryIntentActivities(intent, 0);
            if (matches == null) return null;
            for (ResolveInfo ri : matches) {
                if (ri == null || ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (pkg == null || pkg.equals(ctx.getPackageName())) continue;
                result.add(new Entry(ri, pm));
            }
        } catch (RuntimeException unavailable) {
            return null; // Keep the last complete list on a transient PackageManager failure.
        }
        Collections.sort(result, new Comparator<Entry>() {
            public int compare(Entry a, Entry b) {
                int ia = a.order, ib = b.order;
                if (ia >= 0 && ib >= 0) return ia - ib;
                if (ia >= 0) return -1;
                if (ib >= 0) return 1;
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        Set<String> seen = new HashSet<String>();
        java.util.Iterator<Entry> it = result.iterator();
        while (it.hasNext()) if (!seen.add(it.next().pkg)) it.remove();
        return result;
    }

    /** Each view needs its own Drawable callback. The underlying pixels are shared. */
    public Drawable iconOf(final Entry e) {
        if (e == null || loader == null) return null;
        Bitmap bitmap = icons.get(e.pkg);
        if (bitmap != null) {
            BitmapDrawable icon = new BitmapDrawable(ctx.getResources(), bitmap);
            icon.setFilterBitmap(true);
            return icon;
        }
        if (generation != published || (e.retryIconAt > 0 && android.os.SystemClock.uptimeMillis() < e.retryIconAt)
                || !requested.add(e.pkg)) return null;
        final int token = generation;
        loader.execute(new Runnable() {
            public void run() {
                if (token != generation) return;
                final Bitmap result = loadIcon(e);
                if (token != generation) return;
                main.post(new Runnable() {
                    public void run() {
                        if (token != generation || loader == null) return;
                        requested.remove(e.pkg);
                        // A broken package must not retry decoding on every other icon delivery.
                        e.retryIconAt = result == null ? android.os.SystemClock.uptimeMillis() + 5000 : 0;
                        if (result == null) return;
                        icons.put(e.pkg, result);
                        // On small heaps a burst can fill the LRU before the 80 ms batch
                        // fires. Let visible views take ownership before eviction.
                        pendingIconBytes += result.getByteCount();
                        if (pendingIconBytes >= icons.maxSize() / 2) {
                            main.removeCallbacks(iconNotice);
                            iconNotice.run();
                        } else if (!iconNoticePosted) {
                            iconNoticePosted = true;
                            main.postDelayed(iconNotice, 80);
                        }
                    }
                });
            }
        });
        return null;
    }

    private Bitmap loadIcon(Entry e) {
        try {
            PackageManager pm = ctx.getPackageManager();
            Drawable icon = null;
            int id = e.info.getIconResource();
            if (id != 0 && e.info.activityInfo.applicationInfo != null) {
                try {
                    int dpi = ctx.getResources().getDisplayMetrics().densityDpi;
                    icon = pm.getResourcesForApplication(e.info.activityInfo.applicationInfo)
                            .getDrawableForDensity(id, Math.max(320, Math.min(dpi, 480)));
                } catch (Exception missing) { /* Try the package fallback. */ }
            }
            if (icon == null) icon = e.info.loadIcon(pm);
            if (icon == null) return null;
            if (icon instanceof BitmapDrawable) {
                Bitmap b = ((BitmapDrawable) icon).getBitmap();
                if (b != null && !b.isRecycled() && b.getWidth() <= 160 && b.getHeight() <= 160) return b;
            }
            int w = Math.max(1, icon.getIntrinsicWidth()), h = Math.max(1, icon.getIntrinsicHeight());
            float scale = 160f / Math.max(w,h);
            Bitmap b = Bitmap.createBitmap(Math.max(1, Math.round(w*scale)),
                    Math.max(1, Math.round(h*scale)), Bitmap.Config.ARGB_8888);
            icon.setBounds(0, 0, b.getWidth(), b.getHeight());
            icon.setFilterBitmap(true);
            icon.draw(new Canvas(b));
            return b;
        } catch (RuntimeException removed) { return null; }
        catch (OutOfMemoryError constrained) { return null; }
    }

    /** Android owns the uninstall confirmation dialog. */
    public static void openSystemUninstaller(Context c, String pkg) {
        Intent it = new Intent(Intent.ACTION_DELETE, android.net.Uri.parse("package:" + pkg));
        it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(it);
    }

    /** 启动应用；返回 false 表示没找到入口。 */
    public static boolean launch(Context c, String pkg) {
        try {
            Intent it = c.getPackageManager().getLaunchIntentForPackage(pkg);
            if (it == null) return false;
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            c.startActivity(it);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
