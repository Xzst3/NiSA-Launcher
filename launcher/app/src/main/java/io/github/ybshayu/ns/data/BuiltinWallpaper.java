package io.github.ybshayu.ns.data;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.DisplayMetrics;

import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;

/** The packaged wallpaper supplies the day, night and independent cover pickers. */
public enum BuiltinWallpaper {
    LOL("lol.jpg", "LOL · 动漫人物");

    public final String file;
    public final String label;
    private WeakReference<Bitmap> cached;

    BuiltinWallpaper(String file, String label) {
        this.file = file;
        this.label = label;
    }

    public static BuiltinWallpaper find(String name) {
        for (BuiltinWallpaper item : values()) if (item.file.equals(name)) return item;
        return null;
    }

    public static BuiltinWallpaper defaultFor(boolean night) {
        return LOL;
    }

    // Both home and cover can request the same file. Keep only a weak reference
    // here so a picture can be reclaimed when neither surface uses it.
    public synchronized Bitmap screen(Context context) {
        Bitmap bitmap = cached == null ? null : cached.get();
        if (bitmap != null && !bitmap.isRecycled()) return bitmap;
        DisplayMetrics d = context.getResources().getDisplayMetrics();
        int width = Math.max(d.widthPixels, d.heightPixels);
        int sample = width <= 960 ? 4 : width <= 1920 || Runtime.getRuntime().maxMemory() < 160L*1024*1024 ? 2 : 1;
        bitmap = decode(context, sample);
        if (bitmap == null) bitmap = decode(context, sample * 2);
        if (bitmap != null) cached = new WeakReference<Bitmap>(bitmap);
        return bitmap;
    }

    public Bitmap thumb(Context context) {
        return decode(context, 16);
    }

    private Bitmap decode(Context context, int sample) {
        InputStream in = null;
        try {
            in = context.getAssets().open("cockpit/" + file);
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            return BitmapFactory.decodeStream(in, null, options);
        } catch (IOException e) {
            android.util.Log.w("Wallpaper", file, e);
            return null;
        } catch (OutOfMemoryError e) {
            return null;
        } finally {
            if (in != null) try { in.close(); } catch (IOException ignored) { }
        }
    }
}
