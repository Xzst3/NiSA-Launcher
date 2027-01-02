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
    // Keep the stored asset key so existing day, night and cover selections survive upgrades.
    LOL("lol.jpg", "金克丝");

    public final String file;
    public final String label;
    private WeakReference<Bitmap> cached;
    private int cachedSample;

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
        DisplayMetrics d = context.getResources().getDisplayMetrics();
        // lol.jpg is 3840 x 2160. Apply the same heap limit as imported wallpaper.
        int sample = WallpaperSize.screen(3840, 2160, d.widthPixels, d.heightPixels,
                Runtime.getRuntime().maxMemory());
        Bitmap bitmap = cached == null ? null : cached.get();
        if (sample == cachedSample && bitmap != null && !bitmap.isRecycled()) return bitmap;
        bitmap = decode(context, sample);
        if (bitmap == null) bitmap = decode(context, sample * 2);
        if (bitmap != null) {
            cached = new WeakReference<Bitmap>(bitmap);
            cachedSample = sample;
        }
        return bitmap;
    }

    /** Called on a loader thread for imported day/night images, video posters and covers. */
    public static Bitmap fromFile(Context context, String path) {
        if (path == null || path.length() == 0) return null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            DisplayMetrics d = context.getResources().getDisplayMetrics();
            o.inSampleSize = WallpaperSize.screen(o.outWidth, o.outHeight,
                    d.widthPixels, d.heightPixels, Runtime.getRuntime().maxMemory());
            if (o.inSampleSize == 0) return null;
            o.inJustDecodeBounds = false;
            try { return BitmapFactory.decodeFile(path, o); }
            catch (OutOfMemoryError low) {
                o.inSampleSize *= 2;
                return BitmapFactory.decodeFile(path, o);
            }
        } catch (RuntimeException unavailable) { return null; }
        catch (OutOfMemoryError low) { return null; }
    }

    public Bitmap thumb(Context context, boolean preview) {
        return decode(context, preview ? 8 : 16);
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
