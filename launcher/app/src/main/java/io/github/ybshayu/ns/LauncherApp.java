package io.github.ybshayu.ns;

import android.app.Application;
import android.content.Context;
import android.content.pm.PackageManager;

import io.github.ybshayu.ns.diag.FlightLog;

/** Install the crash hook without doing preference, package or storage I/O on startup. */
public class LauncherApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        try {
            final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
                public void uncaughtException(Thread thread, Throwable error) {
                    try {
                        FlightLog.get(LauncherApp.this).crash(thread, error);
                    } catch (Throwable ignored) {
                        // A recorder failure must never hide the original crash.
                    }
                    if (previous != null) previous.uncaughtException(thread, error);
                }
            });
        } catch (RuntimeException ignored) {
            // Some firmware locks the process exception handler.
        }
    }

    public static String versionName(Context c) {
        try {
            String name = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
            return name == null ? "?" : name;
        } catch (PackageManager.NameNotFoundException e) {
            return "?";
        } catch (RuntimeException e) {
            return "?";
        }
    }
}
