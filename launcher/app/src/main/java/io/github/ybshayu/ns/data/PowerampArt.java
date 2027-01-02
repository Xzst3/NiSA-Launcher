package io.github.ybshayu.ns.data;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.AsyncTask;
import android.os.Bundle;
import android.os.Environment;
import java.io.File;
import java.io.IOException;

/** Poweramp sends album art independently, sometimes just once per folder.
 * File paths are optional. Never read the filesystem on the receiver thread. */
abstract class PowerampArt {
    private long stamp;
    private boolean loaded;
    private LoadArt pending;

    abstract void publish(Bitmap bitmap);

    void cancel() {
        if (pending!=null) pending.cancel(false);
        pending=null;
    }

    void clear() {
        cancel();
        stamp=0;
        loaded=false;
    }

    void receive(Bundle data,long ts,long wall,boolean snapshot) {
        if (stamp>wall+5000) stamp=0;
        if (ts>0 && (ts<stamp || (snapshot && loaded && ts==stamp))) return;
        Object image=data.get("aaBitmap");
        Bitmap bitmap=image instanceof Bitmap?(Bitmap)image:null;
        if (bitmap!=null && bitmap.isRecycled()) bitmap=null;
        Object raw=data.get("aaPath");
        String path=raw instanceof String?(String)raw:"";
        if (bitmap==null && path.length()==0 && data.getBoolean("delayed",false)) return;
        if (ts>0) stamp=ts;
        cancel();
        loaded=false;
        if (bitmap==null && path.length()>0) {
            pending=new LoadArt();
            try { pending.execute(path); return; }
            catch (java.util.concurrent.RejectedExecutionException busy) { pending=null; }
        }
        loaded=bitmap!=null && ts>0;
        publish(bitmap);
    }

    private final class LoadArt extends AsyncTask<String,Void,Bitmap> {
        @Override protected Bitmap doInBackground(String... paths) {
            try {
                if (isCancelled()) return null;
                File file=new File(paths[0]).getCanonicalFile();
                String root=Environment.getExternalStorageDirectory().getCanonicalPath()+File.separator;
                if (!file.getPath().startsWith(root) || !file.isFile() || file.length()>12L*1024*1024)
                    return null;
                BitmapFactory.Options opts=new BitmapFactory.Options();
                opts.inJustDecodeBounds=true;
                BitmapFactory.decodeFile(file.getPath(),opts);
                if (opts.outWidth<=0 || opts.outHeight<=0 ||
                        !("image/jpeg".equals(opts.outMimeType) || "image/png".equals(opts.outMimeType)
                          || "image/webp".equals(opts.outMimeType))) return null;
                int size=Math.max(opts.outHeight,opts.outWidth);
                if (size>16384 || isCancelled()) return null;
                opts.inJustDecodeBounds=false;
                opts.inSampleSize=1;
                while (size/opts.inSampleSize>768) opts.inSampleSize*=2;
                return BitmapFactory.decodeFile(file.getPath(),opts);
            } catch (IOException inaccessible) { return null; }
            catch (RuntimeException corrupt) { return null; }
            catch (OutOfMemoryError lowMemory) { return null; }
        }
        @Override protected void onPostExecute(Bitmap bitmap) {
            if (pending!=this) return;
            pending=null;
            loaded=bitmap!=null;
            publish(bitmap);
        }
    }
}
