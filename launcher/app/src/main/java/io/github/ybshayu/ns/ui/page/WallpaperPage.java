package io.github.ybshayu.ns.ui.page;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import io.github.ybshayu.ns.data.Prefs;
import io.github.ybshayu.ns.data.WallpaperStore;
import io.github.ybshayu.ns.data.DynamicWallpaperStore;
import io.github.ybshayu.ns.data.WallpaperMedia;
import io.github.ybshayu.ns.ui.IconPaths;
import io.github.ybshayu.ns.ui.Palette;
import io.github.ybshayu.ns.ui.Ui;
import io.github.ybshayu.ns.data.BuiltinWallpaper;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Day/night wallpaper slots, local library and removable-media picker. */
public class WallpaperPage extends Page {

    public interface Listener {
        void onCoverPicked(String path);
        void onWallpaperChanged();
        void onModeChanged(int mode);
        void toast(String msg);
    }

    /* ---------- 缩略图：全页共用一个缓存与线程池 ---------- */
    private static final int CACHE_BYTES = (int) Math.min(8L << 20,
            Math.max(1L << 20, Runtime.getRuntime().maxMemory() / 16));
    private static final LruCache<String, Bitmap> THUMB_CACHE = new LruCache<String, Bitmap>(CACHE_BYTES) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getByteCount(); }
    };

    public static void trimMemory() { THUMB_CACHE.evictAll(); }
    private static final ExecutorService THUMB_POOL = Executors.newFixedThreadPool(2);

    /* v1.9.24：自动扫描上限与壁纸门槛（横屏、至少 1280×720、≤30MB） */
    private static final int SCAN_MAX_RESULTS = 240;
    private static final int SCAN_MAX_VISITED = 6000;
    private static final int SCAN_MIN_W = 1280, SCAN_MIN_H = 720;
    private static final long SCAN_MAX_BYTES = 30L * 1024 * 1024;

    private final LinearLayout dayThumbs;
    private final LinearLayout nightThumbs;
    private final LinearLayout mineGrid;
    private final LinearLayout dynamicGrid;
    private final ScrollView libraryScroll;
    private final TextView libraryHint;
    private final LinearLayout modeRow;
    private TextView confirmButton;
    private final Handler main = new Handler(Looper.getMainLooper());

    private Listener listener;
    private Prefs prefs;

    /* 文件选择器状态 */
    private FrameLayout picker;
    private ListView pickerList;
    private TextView pickerHint;
    private View[] shortcuts;
    private TextView pickerPath;
    private File pickerDir;
    private final Set<String> picked = new LinkedHashSet<String>();
    private TextView pickedCount;
    private int targetSlot = -1;
    private boolean pickerDynamic;
    private boolean coverPick;
    public void pickCover() {
        if (!importing) { showPicker(false); coverPick = true; confirmButton.setText("设为封面"); }
    }
    private boolean importing;

    // Directory reads and auto-scans share one worker. Keep only the newest pending request.
    private final ThreadPoolExecutor browser = new ThreadPoolExecutor(0, 1, 12, TimeUnit.SECONDS,
            new ArrayBlockingQueue<Runnable>(1), new ThreadPoolExecutor.DiscardOldestPolicy());
    private Future<?> browsing;
    private volatile int scanToken;

    private static final class ScanItem {
        final File file;
        final int w, h;
        final boolean usb, directory;
        ScanItem(File file, int w, int h, boolean usb) {
            this.file = file; this.w = w; this.h = h; this.usb = usb;
            directory = false;
        }
        ScanItem(File file, boolean directory) {
            this.file = file; this.directory = directory;
            w = h = 0; usb = false;
        }
    }

    private final Runnable reloadMedia = new Runnable() {
        public void run() {
            if (isShown()) rebuild();
            if (picker != null && !importing) {
                shortcuts[0].setTag(null);
                browse(pickerDir);
            }
        }
    };
    private final BroadcastReceiver mediaWatcher = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            THUMB_CACHE.evictAll();
            main.removeCallbacks(reloadMedia);
            main.postDelayed(reloadMedia, 1200);
        }
    };

    public WallpaperPage(Context c) {
        super(c);

        LinearLayout wrap = Ui.row(c);
        body.addView(wrap, Ui.lp(LayoutParams.MATCH_PARENT, 0, 1f));

        ScrollView sv = new ScrollView(c);
        libraryScroll = sv;
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(OVER_SCROLL_NEVER);
        LinearLayout slots = Ui.col(c);
        sv.addView(slots, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        LinearLayout header = Ui.row(c);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(Ui.text(c, "桌面壁纸", 32, Palette.TX, true));
        header.addView(Ui.spacer(c));
        modeRow = Ui.row(c);
        modeRow.setBackground(Ui.glass(19f, 0x4A071423, 0x26FFFFFF));
        modeRow.setPadding(5, 5, 5, 5);
        header.addView(modeRow, Ui.lp(436, 60));
        slots.addView(header, Ui.lp(LayoutParams.MATCH_PARENT, 72));

        LinearLayout cards = Ui.row(c);
        dayThumbs = Ui.row(c);
        nightThumbs = Ui.row(c);
        cards.addView(dayThumbs, Ui.lp(0, LayoutParams.MATCH_PARENT, 1f));
        cards.addView(nightThumbs, Ui.lpm(0, LayoutParams.MATCH_PARENT, 1f, 18, 0, 0, 0));
        slots.addView(cards, Ui.lpm(LayoutParams.MATCH_PARENT, 334, 0, 0, 14, 0, 20));

        FrameLayout library = panel(c);
        LinearLayout content = Ui.col(c);
        library.addView(content, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        LinearLayout actions = Ui.row(c);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout label = Ui.col(c);
        label.addView(Ui.text(c, "我的壁纸", 24, Palette.TX, true));
        libraryHint = Ui.text(c, "", 17, 0xD4DCEBFF, false);
        label.addView(libraryHint, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 6, 0, 0));
        actions.addView(label, Ui.lp(0, LayoutParams.WRAP_CONTENT, 1f));
        for (int i = 0; i < 2; i++) {
            final boolean dynamic = i == 1;
            TextView add = action(c, dynamic ? "＋ 动态壁纸" : "＋ 静态壁纸", dynamic ? 0x22FFFFFF : 0xFF2873D1);
            add.setOnClickListener(new OnClickListener() {
                public void onClick(View view) { showPicker(dynamic); }
            });
            actions.addView(add, Ui.lpm(186, 60, 0, 14, 0, 0, 0));
        }
        content.addView(actions);
        mineGrid = Ui.col(c);
        dynamicGrid = Ui.col(c);
        content.addView(mineGrid, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 18, 0, 0));
        content.addView(dynamicGrid, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 18, 0, 0));
        slots.addView(library, Ui.lp(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        wrap.addView(sv, Ui.lp(0, LayoutParams.MATCH_PARENT, 1f));

    }

    @Override
    protected void onDetachedFromWindow() {
        cancelBrowse();
        main.removeCallbacks(reloadMedia);
        getViewTreeObserver().removeOnScrollChangedListener(scroll);
        main.removeCallbacks(bindVisible);
        updatePending = false;
        listener = null;
        super.onDetachedFromWindow();
        try {
            getContext().unregisterReceiver(mediaWatcher);
        } catch (Throwable ignored) {
        }
    }

    public void setListener(Listener l) {
        listener = l;
    }

    /** 离开页面时收起浮层（删除确认 / 文件选择器）。 */
    public boolean hasOverlay() {
        return deleteOverlay!=null || picker!=null && picker.getVisibility()==VISIBLE;
    }

    public boolean closeTop() {
        if (!hasOverlay()) return false;
        if (deleteOverlay!=null) dismissDeleteOverlay();
        else if (!importing) dismissOverlays();
        return true;
    }

    public void dismissOverlays() {
        dismissDeleteOverlay();
        closePicker();
    }

    private void cancelBrowse() {
        scanToken++;
        if (browsing != null) {
            browsing.cancel(true);
            browser.getQueue().clear();
        }
        browsing = null;
    }

    private void closePicker() {
        cancelBrowse();
        if (picker != null) removeView(picker);
        picker = null;
        pickerList = null;
        pickerDir = null;
        shortcuts = null;
        pickerHint = pickerPath = pickedCount = confirmButton = null;
        picked.clear();
    }

    public void bind(Prefs p) {
        prefs = p;
        rebuild();
    }

    /* ================= 重建 ================= */

    public void refreshMode() {
        if (prefs == null) return;
        Context c = getContext();
        modeRow.removeAllViews();
        int mode = prefs.getWallpaperMode();
        String[] labels = {"自动", "白天", "夜间"};
        for (int i = 0; i < labels.length; i++) {
            final int m = i;
            TextView t = Ui.text(c, labels[i], 20, mode == i ? 0xff11243b : 0xffe6ecf5, true);
            t.setGravity(Gravity.CENTER);
            t.setBackground(Ui.glass(15f, mode == i ? 0xfff0f6ff : 0, 0));
            t.setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    if (prefs.getWallpaperMode() == m) return;
                    prefs.setWallpaperMode(m);
                    refreshMode();
                    if (listener != null) listener.onModeChanged(m);
                }
            });
            modeRow.addView(t, Ui.lp(0, LayoutParams.MATCH_PARENT, 1f));
        }
    }

    public void rebuild() {
        if (prefs == null) return;
        refreshMode();
        ArrayList<String> pictures = prefs.getWallpaperList();
        ArrayList<String> videos = prefs.getDynamicWallpaperList();
        boolean empty = pictures.isEmpty() && videos.isEmpty();
        libraryHint.setText(empty ? "从车机或 U 盘导入图片、视频或实况照片" : "轻点设为白天壁纸，长按设为夜间壁纸");
        fillPresets(dayThumbs, false);
        fillPresets(nightThumbs, true);
        fillLibrary(mineGrid, pictures, false);
        fillLibrary(dynamicGrid, videos, true);
    }

    /** 槽位当前状态文字。 */
    private String slotLabel(boolean night) {
        String video = prefs.getWallpaperVideo(night);
        if (video.length() > 0) return "动态 · " + DynamicWallpaperStore.label(video);
        String img = prefs.getWallpaperImage(night);
        if (img != null && img.length() > 0) {
            return "静态 · " + new File(img).getName();
        }
        return "内置 · " + prefs.getBuiltin(night).label;
    }

    /* ---------- 预设槽 ---------- */

    private TextView action(Context c, String text, int color) {
        TextView v = Ui.text(c, text, 19, Palette.TX, true);
        v.setGravity(Gravity.CENTER);
        android.graphics.drawable.StateListDrawable bg = new android.graphics.drawable.StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_pressed}, Ui.glass(16f, 0xFF4999EF, 0));
        bg.addState(new int[]{}, Ui.glass(16f, color, 0x20FFFFFF));
        v.setBackground(bg);
        return v;
    }

    /** Keep the preview round on API 16 without clipping a hardware layer. */
    private final class Preview extends Thumb {
        final android.graphics.RectF bounds = new android.graphics.RectF();
        final android.graphics.Paint paint = new android.graphics.Paint(
                android.graphics.Paint.ANTI_ALIAS_FLAG | android.graphics.Paint.FILTER_BITMAP_FLAG);
        final android.graphics.Matrix transform = new android.graphics.Matrix();
        android.graphics.BitmapShader photo;
        android.graphics.LinearGradient shade;
        Bitmap bitmap;

        Preview(Context c) { super(c); }

        @Override public void setImageBitmap(Bitmap value) {
            bitmap = value;
            photo = value == null ? null : new android.graphics.BitmapShader(value, android.graphics.Shader.TileMode.CLAMP,
                    android.graphics.Shader.TileMode.CLAMP);
            align();
            invalidate();
        }
        private void align() {
            if (bitmap == null || getWidth() == 0 || getHeight() == 0) return;
            float scale = Math.max(getWidth() / (float)bitmap.getWidth(), getHeight() / (float)bitmap.getHeight());
            transform.setScale(scale, scale);
            transform.postTranslate((getWidth()-bitmap.getWidth()*scale)/2, (getHeight()-bitmap.getHeight()*scale)/2);
            photo.setLocalMatrix(transform);
        }
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            bounds.set(0, 0, w, h);
            shade = new android.graphics.LinearGradient(0, 0, 0, h,
                    new int[]{0x92031121, 0x00031121, 0x00031121, 0xCF031121},
                    new float[]{0,.34f,.55f,1}, android.graphics.Shader.TileMode.CLAMP);
            align();
        }
        @Override protected void onDraw(android.graphics.Canvas canvas) {
            paint.setColor(0xff213852);
            paint.setShader(photo);
            canvas.drawRoundRect(bounds, 22, 22, paint);
            paint.setShader(shade);
            canvas.drawRoundRect(bounds, 22, 22, paint);
        }
    }

    private void fillPresets(LinearLayout row, final boolean night) {
        Context c = getContext();
        row.removeAllViews();
        String path = prefs.getWallpaperImage(night);
        String video = prefs.getWallpaperVideo(night);
        if (video.length() > 0) path = DynamicWallpaperStore.coverPath(video);
        boolean custom = path != null && !path.isEmpty();

        FrameLayout box = Ui.frame(c);
        Preview preview = new Preview(c);
        loadThumb(preview, custom ? path : prefs.getBuiltin(night).file);
        box.addView(preview, Ui.flGravity(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER));
        TextView title = Ui.text(c, night ? "夜间" : "白天", 26, 0xffffffff, true);
        box.addView(title, Ui.flpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                Gravity.START | Gravity.TOP, 24, 20, 0, 0));
        if (custom) {
            TextView undo = action(c, "恢复默认", 0x99061830);
            undo.setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    prefs.setBuiltin(night, BuiltinWallpaper.defaultFor(night));
                    rebuild();
                    if (listener != null) listener.onWallpaperChanged();
                }
            });
            box.addView(undo, Ui.flpm(130, 52, Gravity.END | Gravity.TOP, 0, 14, 16, 0));
        }
        TextView tag = Ui.text(c, slotLabel(night), 18, 0xfff1f6ff, true);
        tag.setSingleLine(true);
        tag.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        tag.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(tag, Ui.flpm(LayoutParams.MATCH_PARENT, 52,
                Gravity.START | Gravity.BOTTOM, 24, 0, 148, 18));
        TextView change = action(c, "更换", 0xA423334A);
        OnClickListener pick = new OnClickListener() {
            public void onClick(View v) {
                if (importing) return;
                showPicker(false);
                targetSlot = night ? 1 : 0;
                confirmButton.setText(night ? "设为夜间壁纸" : "设为白天壁纸");
            }
        };
        change.setOnClickListener(pick);
        box.setOnClickListener(pick);
        box.addView(change, Ui.flpm(112, 52, Gravity.END | Gravity.BOTTOM, 0, 0, 18, 18));
        row.addView(box, Ui.lp(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    /* ---------- 我的图片 ---------- */

    private void fillLibrary(LinearLayout grid, ArrayList<String> list, boolean dynamic) {
        Context c = getContext();
        grid.removeAllViews();

        grid.setVisibility(list.isEmpty() ? GONE : VISIBLE);
        if (list.isEmpty()) return;
        final int cols = 4;   // v2.7.2：5→4 列，格子变大、比例接近 16:9
        for (int i = 0; i < list.size(); i += cols) {
            LinearLayout row = Ui.row(c);
            for (int j = 0; j < cols; j++) {
                int idx = i + j;
                if (idx < list.size()) {
                    row.addView(imageCell(c, list.get(idx), dynamic),
                            Ui.lpm(0, LayoutParams.WRAP_CONTENT, 1f, j == 0 ? 0 : 10, 0, 0, 0));
                } else {
                    row.addView(Ui.spacer(c), Ui.lpm(0, 1, 1f, j == 0 ? 0 : 10, 0, 0, 0));
                }
            }
            grid.addView(row, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT,
                    0, 0, i == 0 ? 0 : 10, 0, 0));
        }
    }

    private View imageCell(Context c, final String path, final boolean dynamic) {
        FrameLayout box = Ui.frame(c);
        box.setBackground(Ui.glass(14f, 0x14203040, 0x1AFFFFFF));

        LinearLayout col = Ui.col(c);
        col.setGravity(Gravity.CENTER);
        box.addView(col, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        Thumb iv = new Thumb(c);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        loadThumb(iv, dynamic ? DynamicWallpaperStore.coverPath(path) : path);
        col.addView(iv, Ui.lp(LayoutParams.MATCH_PARENT, 165));

        boolean isDay = path.equals(dynamic ? prefs.getWallpaperVideo(false) : prefs.getWallpaperImage(false));
        boolean isNight = path.equals(dynamic ? prefs.getWallpaperVideo(true) : prefs.getWallpaperImage(true));
        String name = dynamic ? DynamicWallpaperStore.label(path) : new File(path).getName();
        box.setContentDescription((dynamic ? "动态壁纸 " : "静态壁纸 ") + name);
        if (dynamic) {
            TextView type = Ui.text(c, "动态 · 无声循环", 15, Palette.TX, true);
            type.setGravity(Gravity.CENTER);
            type.setPadding(6, 4, 6, 4);
            type.setBackgroundColor(0x663D6AA3);
            col.addView(type, Ui.lp(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        }
        TextView n = Ui.text(c, name, 16, Palette.TX, false);
        n.setSingleLine(true);
        n.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        n.setGravity(Gravity.CENTER);
        n.setAlpha(0.7f);
        col.addView(n, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 4, 6, 4, 4));

        if (isDay || isNight) {
            // 角标做成浮层（左上角），不进列流——否则一设壁纸整行就被撑高，
            // 下面几行跟着跳，删除角标会挪位（2026-10-14 实测踩到过）。
            TextView badge = Ui.text(c, isDay && isNight ? "昼/夜使用中" : (isDay ? "昼间使用中" : "夜间使用中"),
                    15, Palette.TX, true);
            badge.setBackground(Ui.glass(999f, isDay ? 0xCCFF9F43 : 0xCC5B7CFF, 0));
            badge.setPadding(8, 2, 8, 2);
            badge.setGravity(Gravity.CENTER);
            box.addView(badge, Ui.flpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                    Gravity.START | Gravity.TOP, 6, 6, 0, 0));
        }

        box.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (dynamic) applyVideo(path, false);
                else applyImage(path, false);
            }
        });
        box.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                if (dynamic) applyVideo(path, true);
                else applyImage(path, true);
                return true;
            }
        });

        /* 删除角标（v1.6.0，用户要求）：点=设昼间、长按=设夜间，两个手势都被占了，
         * 所以删除做成右上角的小按钮，点了先弹确认，不直接删。 */
        FrameLayout del = Ui.frame(c);
        del.setBackground(Ui.oval(0xB3000000, 0x40FFFFFF));
        del.addView(Ui.icon(c, IconPaths.CROSS, 13, Palette.TX),
                Ui.flGravity(13, 13, Gravity.CENTER));
        del.setContentDescription("删除 " + name);
        del.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                confirmDelete(path, dynamic);
            }
        });
        box.addView(del, Ui.flpm(40, 40, Gravity.END | Gravity.TOP, 0, 6, 6, 0));
        return box;
    }

    /* ---------- 删除壁纸 ---------- */

    private View deleteOverlay;

    /** 删除确认浮层（内嵌 View，不用 PopupWindow / 系统 Dialog——车机 ROM 上会渲染成黑块）。 */
    private void confirmDelete(final String path, final boolean dynamic) {
        // Import and delete share the video store lock. Never wait for a USB copy on the UI thread.
        if (importing) {
            if (listener != null) listener.toast("正在导入，请稍等");
            return;
        }
        dismissDeleteOverlay();
        Context c = getContext();

        final FrameLayout scrim = Ui.frame(c);
        scrim.setBackgroundColor(0x99000000);
        scrim.setClickable(true);

        LinearLayout panel = Ui.col(c);
        panel.setBackground(Ui.glass(20f, 0xF20D1018, 0));
        panel.setPadding(30, 24, 30, 24);
        panel.setGravity(Gravity.CENTER);

        panel.addView(Ui.text(c, dynamic ? "删除这张动态壁纸？" : "删除这张静态壁纸？", 17, Palette.TX, true));

        TextView nm = Ui.text(c, dynamic ? DynamicWallpaperStore.label(path) : new File(path).getName(), 17, Palette.TX, false);
        nm.setAlpha(0.55f);
        nm.setSingleLine(true);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        nm.setGravity(Gravity.CENTER);
        nm.setMaxWidth(360);
        panel.addView(nm, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 0, 6, 0, 0));

        boolean inUse = path.equals(dynamic ? prefs.getWallpaperVideo(false) : prefs.getWallpaperImage(false))
                || path.equals(dynamic ? prefs.getWallpaperVideo(true) : prefs.getWallpaperImage(true));
        boolean ours = dynamic ? DynamicWallpaperStore.isManaged(c, path) : WallpaperStore.isManaged(c, path);
        String note = inUse
                ? "正在用作昼间/夜间壁纸，删除后该槽位恢复预设。"
                : (ours ? "文件会从车机存储里删掉。" : "只从列表里移除，U 盘上的原文件不动。");
        TextView hint = Ui.text(c, note, 16, Palette.TX, false);
        hint.setAlpha(0.5f);
        hint.setGravity(Gravity.CENTER);
        hint.setLineSpacing(0, 1.5f);
        panel.addView(hint, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 0, 12, 0, 0));

        LinearLayout btns = Ui.row(c);
        btns.setGravity(Gravity.CENTER);
        btns.addView(confirmBtn(c, "取消", 0xE53A4450, 0xFFFFFFFF, new OnClickListener() {
            public void onClick(View v) {
                dismissDeleteOverlay();
            }
        }), Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 0, 0, 12, 0));
        btns.addView(confirmBtn(c, "删除", 0xE5B3261E, 0xFFFFFFFF, new OnClickListener() {
            public void onClick(View v) {
                dismissDeleteOverlay();
                deleteImage(path, dynamic);
            }
        }), Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 12, 0, 0, 0));
        panel.addView(btns);

        scrim.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                dismissDeleteOverlay();
            }
        });
        scrim.addView(panel, Ui.flGravity(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        addView(scrim, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        deleteOverlay = scrim;
    }

    private static LinearLayout confirmBtn(Context c, String label, int fill, int fg,
                                           OnClickListener l) {
        LinearLayout btn = Ui.row(c);
        btn.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(20f);
        bg.setColor(fill);
        btn.setBackground(bg);
        btn.setPadding(26, 12, 26, 12);
        btn.addView(Ui.text(c, label, 16, fg, true));
        btn.setOnClickListener(l);
        return btn;
    }

    private void dismissDeleteOverlay() {
        if (deleteOverlay == null) return;
        ViewGroup p = (ViewGroup) deleteOverlay.getParent();
        if (p != null) p.removeView(deleteOverlay);
        deleteOverlay = null;
    }

    /** 真删：列表 + 昼夜槽 + 缩略图缓存 + 文件（只删托管目录里的）。 */
    private void deleteImage(String path, boolean dynamic) {
        if (prefs == null) return;

        ArrayList<String> list = dynamic ? prefs.getDynamicWallpaperList() : prefs.getWallpaperList();
        boolean removed = list.remove(path);
        if (removed) {
            if (dynamic) prefs.setDynamicWallpaperList(list);
            else prefs.setWallpaperList(list);
        }

        boolean slotCleared = false;
        if (path.equals(dynamic ? prefs.getWallpaperVideo(false) : prefs.getWallpaperImage(false))) {
            prefs.clearWallpaperImage(false);
            slotCleared = true;
        }
        if (path.equals(dynamic ? prefs.getWallpaperVideo(true) : prefs.getWallpaperImage(true))) {
            prefs.clearWallpaperImage(true);
            slotCleared = true;
        }

        String thumbnail = dynamic ? DynamicWallpaperStore.coverPath(path) : path;
        THUMB_CACHE.remove("thumb:" + thumbnail);
        THUMB_CACHE.remove("preview:" + thumbnail);
        boolean fileGone = dynamic ? DynamicWallpaperStore.delete(getContext(), path) : WallpaperStore.delete(getContext(), path);
        rebuild();

        if (listener != null) {
            if (slotCleared) listener.onWallpaperChanged();   // 槽位空了，壁纸要重刷
            if (fileGone) {
                listener.toast("已删除" + (slotCleared ? "，该槽位已恢复预设" : ""));
            } else {
                listener.toast("已从列表移除（原文件不在车机存储里）");
            }
        }
    }

    private void applyImage(String path, boolean night) {
        if (importing) return;
        if (!WallpaperStore.isManaged(getContext(), path)) {
            // Older preferences may refer to a removable drive. Copy on the import worker.
            importBatch(Collections.singletonList(path), false, false, night ? 1 : 0);
            return;
        }
        prefs.setWallpaperImage(night, path);
        rebuild();
        if (listener != null) {
            listener.onWallpaperChanged();
            listener.toast((night ? "夜间" : "昼间") + "壁纸已设置");
        }
    }

    private void applyVideo(String path, boolean night) {
        if (!DynamicWallpaperStore.isManaged(getContext(), path) || !new File(path).isFile()) {
            if (listener != null) listener.toast("视频文件无法读取，请重新添加动态壁纸");
            return;
        }
        prefs.setWallpaperVideo(night, path);
        rebuild();
        if (listener != null) {
            listener.onWallpaperChanged();
            listener.toast((night ? "夜间" : "昼间") + "动态壁纸已设置，回到主页自动循环");
        }
    }

    /* ================= 缩略图 ================= */

    // Only bind the part of the library or picker inside the scroll viewport. A
    // 240-item scan must not leave 240 decoded images referenced by hidden views.
    private final List<Thumb> thumbnails = new ArrayList<Thumb>();
    private final android.graphics.Rect visibleBounds = new android.graphics.Rect();
    private boolean updatePending;
    private final Runnable bindVisible = new Runnable() {
        public void run() {
            updatePending = false;
            boolean visible = isShown() && getWindowVisibility() == VISIBLE;
            for (int i = 0; i < thumbnails.size(); i++) {
                Thumb cell = thumbnails.get(i);
                if (visible && cell.isShown() && cell.getLocalVisibleRect(visibleBounds)) cell.request();
                else cell.release();
            }
        }
    };
    private final android.view.ViewTreeObserver.OnScrollChangedListener scroll =
            new android.view.ViewTreeObserver.OnScrollChangedListener() {
                public void onScrollChanged() {
                    if (isShown()) scheduleThumbs(65);
                }
            };
    private void scheduleThumbs(int delay) {
        if (updatePending || getWindowToken() == null) return;
        updatePending = true;
        main.postDelayed(bindVisible, delay);
    }
    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnScrollChangedListener(scroll);
        IntentFilter media = new IntentFilter(Intent.ACTION_MEDIA_MOUNTED);
        media.addAction(Intent.ACTION_MEDIA_UNMOUNTED);
        media.addDataScheme("file");
        try {
            getContext().registerReceiver(mediaWatcher, media);
        } catch (RuntimeException ignored) {
        }
    }
    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        scheduleThumbs(0);
    }
    @Override protected void onVisibilityChanged(View source, int visibility) {
        super.onVisibilityChanged(source, visibility);
        if (main != null) scheduleThumbs(0);
    }
    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (main != null) scheduleThumbs(0);
    }

    private class Thumb extends ImageView {
        String path, key;
        private volatile int revision;
        private boolean requested;
        Thumb(Context context) { super(context); }
        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            thumbnails.add(this);
            scheduleThumbs(0);
        }
        @Override protected void onDetachedFromWindow() {
            thumbnails.remove(this);
            release();
            super.onDetachedFromWindow();
        }
        void release() {
            if (!requested) return;
            requested = false;
            revision++;
            setImageBitmap(null);
        }
        void request() {
            if (requested || path == null || path.length() == 0) return;
            requested = true;
            Bitmap cached = THUMB_CACHE.get(key);
            if (cached != null && !cached.isRecycled()) {
                setImageBitmap(cached);
                return;
            }
            final String source = path, cacheKey = key;
            final int token = ++revision;
            final boolean preview = this instanceof Preview;
            final Context app = getContext().getApplicationContext();
            THUMB_POOL.execute(new Runnable() {
                public void run() {
                    if (token != revision) return;
                    Bitmap found = THUMB_CACHE.get(cacheKey);
                    if (found == null) {
                        BuiltinWallpaper item = BuiltinWallpaper.find(source);
                        found = item == null ? decode(source, preview ? 480 : 256) : item.thumb(app, preview);
                    }
                    final Bitmap image = found;
                    if (image == null || token != revision) return;
                    main.post(new Runnable() {
                        public void run() {
                            if (token != revision) return;
                            THUMB_CACHE.put(cacheKey, image);
                            setImageBitmap(image);
                        }
                    });
                }
            });
        }
    }
    private void loadThumb(Thumb cell, String path) {
        if (android.text.TextUtils.equals(cell.path, path)) return;
        cell.release();
        cell.path = path;
        cell.key = (cell instanceof Preview ? "preview:" : "thumb:") + path;
        if (cell.getWindowToken() != null) scheduleThumbs(0);
    }

    private static Bitmap decode(String path, int maxW) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            o.inSampleSize = io.github.ybshayu.ns.data.WallpaperSize.thumbnail(o.outWidth, o.outHeight, maxW);
            if (o.inSampleSize < 1) return null;
            o.inJustDecodeBounds = false;
            return BitmapFactory.decodeFile(path, o);
        } catch (RuntimeException unreadable) {
            return null;
        } catch (OutOfMemoryError pressure) {
            return null;
        }
    }

    private static final String[] LOCATIONS = {"/sdcard/Pictures", "/sdcard/DCIM", "/sdcard/Download", "/sdcard"};

    private void showPicker(boolean dynamic) {
        if (importing) {
            if (listener != null) listener.toast("正在导入，请稍等");
            return;
        }
        Context c = getContext();
        closePicker();
        pickerDynamic = dynamic;
        coverPick = false;
        targetSlot = -1;
        picker = Ui.frame(c);
        picker.setBackgroundColor(0xF2080B12);
        picker.setClickable(true);
        picker.setPadding(28, 80, 28, 24);

        LinearLayout col = Ui.col(c);
        picker.addView(col, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        /* 头部：返回上级 / 路径 / 关闭 */
        LinearLayout head = Ui.row(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView up = Ui.text(c, "返回上级", 19, Palette.TX, false);
        up.setBackground(Ui.glass(12f, 0x0FFFFFFF, 0x28FFFFFF));
        up.setPadding(14, 8, 14, 8);
        up.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                File parent = pickerDir == null ? null : pickerDir.getParentFile();
                if (parent != null) browse(parent);
            }
        });
        head.addView(up);

        pickerPath = Ui.text(c, "", 20, Palette.TX, true);
        pickerPath.setSingleLine(true);
        pickerPath.setEllipsize(android.text.TextUtils.TruncateAt.START);
        head.addView(pickerPath, Ui.lpm(0, LayoutParams.WRAP_CONTENT, 1f, 16, 0, 0, 0));

        TextView close = Ui.text(c, "关闭", 19, Palette.TX, false);
        close.setBackground(Ui.glass(12f, 0x0FFFFFFF, 0x28FFFFFF));
        close.setPadding(14, 8, 14, 8);
        close.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                closePicker();
            }
        });
        head.addView(close);
        col.addView(head, Ui.lp(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        /* 快捷目录 */
        LinearLayout quick = Ui.row(c);
        /* v1.9.24：默认入口——自动扫描 U 盘和车机上的合格壁纸 */
        TextView scan = Ui.text(c, "自动扫描 U 盘/车机", 17, Palette.TX, true);
        scan.setBackground(Ui.glass(999f, 0x334DA3FF, Palette.ACC));
        scan.setPadding(14, 7, 14, 7);
        scan.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                browse(null);
            }
        });
        quick.addView(scan, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 0, 0, 10, 0));
        String[] labels = {"相册", "相机", "下载", "存储根目录", "U 盘"};
        shortcuts = new View[labels.length];
        for (int i = 0; i < labels.length; i++) {
            final TextView shortcut = Ui.text(c, labels[i], 17, Palette.TX, false);
            shortcuts[i] = shortcut;
            shortcut.setVisibility(GONE);
            shortcut.setBackground(Ui.glass(999f, 0x14FFFFFF, 0x1AFFFFFF));
            shortcut.setPadding(14, 7, 14, 7);
            shortcut.setOnClickListener(new OnClickListener() {
                public void onClick(View v) { browse((File) v.getTag()); }
            });
            quick.addView(shortcut, Ui.lpm(-2, -2, 0, 0, 0, 10, 0));
        }
        col.addView(quick, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 12, 0, 0));
        TextView typeHint = Ui.text(c, dynamic
                ? "H.264 MP4 或实况 JPG · 横屏 720p / 30 帧以内 · 最长 2 分钟 · 最大 100 MB · 静音循环"
                : "照片会保存到车机，拔出 U 盘后仍可使用", 17, Palette.TX, true);
        col.addView(typeHint, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 10, 0, 0));

        FrameLayout results = Ui.frame(c);
        pickerList = new ListView(c);
        pickerList.setCacheColorHint(0);
        pickerList.setVerticalScrollBarEnabled(false);
        pickerList.setDivider(new android.graphics.drawable.ColorDrawable(0));
        pickerList.setDividerHeight(8);
        pickerHint = Ui.text(c, "", 18, Palette.TX2, false);
        pickerHint.setLineSpacing(0, 1.5f);
        pickerHint.setPadding(0, 18, 0, 0);
        results.addView(pickerList, new FrameLayout.LayoutParams(-1, -1));
        results.addView(pickerHint, new FrameLayout.LayoutParams(-1, -2));
        pickerList.setEmptyView(pickerHint);
        col.addView(results, Ui.lp(-1, 0, 1f));

        /* 底部：计数 + 导入 */
        LinearLayout foot = Ui.row(c);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        pickedCount = Ui.text(c, "已选 0 张", 19, Palette.TX, true);
        foot.addView(pickedCount, Ui.lp(0, LayoutParams.WRAP_CONTENT, 1f));
        TextView confirm = Ui.text(c, dynamic ? "加入动态壁纸" : "加入静态壁纸", 20, Palette.TX, true);
        confirmButton = confirm;
        confirm.setBackground(Ui.glass(15f, 0xff2873d1, 0));
        confirm.setPadding(24, 11, 24, 11);
        confirm.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                confirmPick();
            }
        });
        foot.addView(confirm);
        col.addView(foot, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 12, 0, 0));

        addView(picker, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        browse(null);
    }

    /** U 盘根目录（本机实测的几个常见挂载点）。 */
    private static String udiskRoot() {
        String[] cands = {"/storage/udisk", "/mnt/usb", "/storage/usb0",
                "/mnt/usb_storage", "/storage/usbhost"};
        for (String p : cands) {
            if (new File(p).isDirectory()) return p;
        }
        return null;
    }

    /** Null means auto-scan. A close or directory change invalidates both queued and in-flight posts. */
    private void browse(final File dir) {
        if (picker == null || importing) return;
        cancelBrowse();
        final int token = scanToken;
        final boolean dynamic = pickerDynamic;
        final boolean auto = dir == null;
        final boolean checkRoots = auto || shortcuts[0].getTag() == null;
        pickerDir = dir;
        pickerPath.setText(auto ? "自动扫描 · U 盘和车机" : dir.getAbsolutePath());
        pickerHint.setText(auto ? "正在扫描壁纸…" : "正在读取目录…");
        pickerList.setAdapter(null);
        browsing = browser.submit(new Runnable() {
            public void run() {
                List<ScanItem> items = null;
                try {
                    String usb = checkRoots ? udiskRoot() : null;
                    if (checkRoots) loadShortcuts(token, usb);
                    items = auto ? scanWallpapers(dynamic, token, usb) : listDirectory(dir, dynamic, token);
                } catch (RuntimeException unavailable) {
                    // A removable volume may vanish at any point in the scan.
                }
                if (scanToken != token) return;
                final List<ScanItem> results = items;
                main.post(new Runnable() {
                    public void run() {
                        if (scanToken != token || picker == null) return;
                        browsing = null;
                        if (results == null) {
                            pickerHint.setText("无法读取该目录，请检查存储设备和读取权限");
                        } else if (results.isEmpty()) {
                            pickerHint.setText(dynamic ? "没有找到 MP4 或实况 JPG，请换个目录。"
                                    : auto ? "未找到 1280 × 720 及以上的横屏图片，可手动浏览目录。"
                                    : "没有找到图片，请换个目录。");
                        } else {
                            if (auto) pickerPath.setText((dynamic ? "动态素材" : "静态图片")
                                    + " · " + results.size() + " 张");
                            pickerList.setAdapter(new PickerAdapter(results, auto));
                        }
                    }
                });
            }
        });
    }

    private void loadShortcuts(final int token, String usb) {
        final File[] paths = new File[LOCATIONS.length + 1];
        final boolean[] available = new boolean[paths.length];
        for (int i = 0; i < paths.length && token == scanToken; i++) {
            String path = i < LOCATIONS.length ? LOCATIONS[i] : usb;
            if (path == null) continue;
            paths[i] = new File(path);
            available[i] = paths[i].isDirectory();
        }
        main.post(new Runnable() {
            public void run() {
                if (token != scanToken || shortcuts == null) return;
                for (int i = 0; i < paths.length; i++) {
                    shortcuts[i].setTag(paths[i]);
                    shortcuts[i].setVisibility(available[i] ? VISIBLE : GONE);
                }
            }
        });
    }

    private List<ScanItem> listDirectory(File dir, boolean dynamic, int token) {
        String[] names = dir.list();
        if (names == null) return null;
        List<ScanItem> items = new ArrayList<ScanItem>();
        for (String name : names) {
            if (token != scanToken) return null;
            if (name.startsWith(".")) continue;
            File file = new File(dir, name);
            boolean folder = file.isDirectory();
            if (folder || (dynamic ? isDynamicCandidate(name) : isImage(name))) {
                items.add(new ScanItem(file, folder));
            }
        }
        if (token != scanToken) return null;
        Collections.sort(items, new Comparator<ScanItem>() {
            public int compare(ScanItem a, ScanItem b) {
                if (a.directory != b.directory) return a.directory ? -1 : 1;
                return a.file.getName().compareToIgnoreCase(b.file.getName());
            }
        });
        return items;
    }

    /** Recycle the visible rows for both the four-column scan and the single-column browser. */
    private final class PickerAdapter extends BaseAdapter {
        private final List<ScanItem> items;
        private final int columns;

        PickerAdapter(List<ScanItem> items, boolean grid) {
            this.items = items;
            columns = grid ? 4 : 1;
        }
        public int getCount() { return (items.size() + columns - 1) / columns; }
        public ScanItem getItem(int position) { return items.get(position * columns); }
        public long getItemId(int position) { return position; }
        public int getViewTypeCount() { return 2; }
        public int getItemViewType(int position) { return getItem(position).directory ? 1 : 0; }
        public View getView(int position, View reused, ViewGroup parent) {
            Context c = parent.getContext();
            ScanItem first = getItem(position);
            if (first.directory) {
                Folder row = reused == null ? new Folder(c) : (Folder) reused;
                row.setTag(first.file);
                row.name.setText(first.file.getName());
                return row;
            }
            LinearLayout row = (LinearLayout) reused;
            if (row == null) {
                row = Ui.row(c);
                for (int i = 0; i < columns; i++) {
                    row.addView(new PickerCell(c, columns > 1), Ui.lpm(0, -2, 1f, i == 0 ? 0 : 10, 0, 0, 0));
                }
            }
            for (int i = 0; i < columns; i++) {
                int index = position * columns + i;
                ((PickerCell) row.getChildAt(i)).bind(index < items.size() ? items.get(index) : null);
            }
            return row;
        }
    }

    private final class Folder extends LinearLayout implements View.OnClickListener {
        final TextView name;
        Folder(Context c) {
            super(c);
            setGravity(Gravity.CENTER_VERTICAL);
            setBackground(Ui.glass(12f, 0x0FFFFFFF, 0x14FFFFFF));
            setPadding(16, 12, 16, 12);
            addView(Ui.icon(c, IconPaths.FOLDER, 18, Palette.TX), Ui.lpm(18, 18, 0, 0, 0, 10, 0));
            name = Ui.text(c, "", 19, Palette.TX, false);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            addView(name, Ui.lp(0, -2, 1f));
            setOnClickListener(this);
        }
        public void onClick(View v) { browse((File) v.getTag()); }
    }

    private final class PickerCell extends LinearLayout implements View.OnClickListener {
        final boolean grid;
        final Thumb image;
        final TextView name, mark;
        String path, details, location;
        private boolean highlighted;

        PickerCell(Context c, boolean grid) {
            super(c);
            this.grid = grid;
            setOrientation(grid ? VERTICAL : HORIZONTAL);
            if (!grid) setGravity(Gravity.CENTER_VERTICAL);
            setPadding(8, 8, 8, 8);
            image = new Thumb(c);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setBackgroundColor(0x22000000);
            addView(image, grid ? Ui.lp(-1, 150) : Ui.lp(96, 54));
            name = Ui.text(c, "", grid ? 16 : 18, Palette.TX, false);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            addView(name, grid ? Ui.lpm(-1, -2, 0, 0, 6, 0, 0) : Ui.lpm(0, -2, 1f, 14, 0, 0, 0));
            mark = Ui.text(c, "", grid ? 14 : 18, Palette.TX, false);
            addView(mark);
            setOnClickListener(this);
        }
        void bind(ScanItem item) {
            setVisibility(item == null ? INVISIBLE : VISIBLE);
            if (item == null) {
                path = null;
                loadThumb(image, null);
                return;
            }
            path = item.file.getAbsolutePath();
            name.setText(item.file.getName());
            loadThumb(image, pickerDynamic && !isImage(item.file.getName()) ? null : path);
            if (grid) {
                details = pickerDynamic ? "动态素材" : item.w + "×" + item.h;
                location = item.usb ? "U 盘" : "车机";
            }
            paintSelection();
        }
        private void paintSelection() {
            boolean selected = picked.contains(path);
            if (getBackground() == null || highlighted != selected) {
                highlighted = selected;
                setBackground(Ui.glass(grid ? 14f : 12f, selected ? 0x552E6BF0 : 0x0FFFFFFF,
                        selected ? Palette.ACC : 0x14FFFFFF));
            }
            mark.setText(grid ? (selected ? "已选 · " + details : details + " · " + location)
                    : selected ? "已选" : "点选");
            mark.setAlpha(selected ? 1f : 0.6f);
        }
        public void onClick(View v) {
            if (path == null || importing || pickedCount == null) return;
            if (!picked.remove(path)) picked.add(path);
            paintSelection();
            pickedCount.setText("已选 " + picked.size() + " 张");
        }
    }

    private void confirmPick() {
        if (importing) return;
        if (picked.isEmpty()) {
            if (listener != null) listener.toast("请先选择素材");
            return;
        }
        if ((coverPick || targetSlot >= 0) && picked.size() > 1) {
            if (listener != null) listener.toast("请选择一张图片");
            return;
        }
        importBatch(new ArrayList<String>(picked), pickerDynamic, coverPick, targetSlot);
    }

    private void importBatch(final List<String> batch, final boolean dynamic, final boolean forCover, final int slot) {
        cancelBrowse();
        final int token = scanToken;
        final Context app = getContext().getApplicationContext();
        importing = true;
        if (pickedCount != null) pickedCount.setText("正在导入…");
        if (listener != null) listener.toast("正在导入 " + batch.size() + " 张…");

        new Thread(new Runnable() {
            public void run() {
                final ArrayList<String> imported = new ArrayList<String>();
                final ArrayList<String> errors = new ArrayList<String>();
                int failed = 0;
                for (String src : batch) {
                    if (token != scanToken) break;
                    String local = null;
                    try {
                        local = dynamic ? DynamicWallpaperStore.importVideo(app, src)
                                : WallpaperStore.isManaged(app, src) ? src : WallpaperStore.importImage(app, src, "pick");
                    } catch (Exception error) {
                        errors.add(new File(src).getName() + "：" + (error instanceof java.io.IOException
                                ? error.getMessage() : "视频无法读取，请先转为 H.264 MP4"));
                    }
                    if (local == null) {
                        failed++;
                        continue;
                    }
                    if (!imported.contains(local)) imported.add(local);
                }
                final int fFailed = failed;
                main.post(new Runnable() {
                    public void run() {
                        importing = false;
                        ArrayList<String> list = dynamic ? prefs.getDynamicWallpaperList() : prefs.getWallpaperList();
                        int fAdded = 0;
                        for (String path : imported) {
                            if (!list.contains(path)) {
                                list.add(path);
                                fAdded++;
                            }
                        }
                        if (fAdded > 0) {
                            if (dynamic) prefs.setDynamicWallpaperList(list);
                            else prefs.setWallpaperList(list);
                        }
                        // Preserve completed imports, but never change a slot or open UI after leaving.
                        if (listener == null) return;
                        if (token != scanToken) {
                            if (fAdded > 0) rebuild();
                            return;
                        }
                        closePicker();
                        if (forCover && !imported.isEmpty()) {
                            rebuild();
                            listener.onCoverPicked(imported.get(0));
                            return;
                        }
                        if (!imported.isEmpty() && slot >= 0) {
                            applyImage(imported.get(0), slot == 1);
                            libraryScroll.smoothScrollTo(0, 0);
                            return;
                        }
                        if (fAdded > 0) rebuild();
                        if (!imported.isEmpty()) {
                            libraryScroll.post(new Runnable() {
                                public void run() {
                                    if (picker != null || !isShown()) return;
                                    View grid = dynamic ? dynamicGrid : mineGrid;
                                    android.graphics.Rect rect = new android.graphics.Rect();
                                    grid.getDrawingRect(rect);
                                    libraryScroll.offsetDescendantRectToMyCoords(grid, rect);
                                    libraryScroll.smoothScrollBy(0, rect.top - libraryScroll.getScrollY() - 112);
                                }
                            });
                        }
                        if (!errors.isEmpty()) {
                            showImportErrors(fAdded, errors);
                            return;
                        }
                        if (fAdded > 0 && fFailed > 0) {
                            listener.toast("已导入 " + fAdded + " 张，" + fFailed + " 张失败");
                        } else if (fAdded > 0) {
                            listener.toast("已导入 " + fAdded + " 张（存车机，拔 U 盘不影响）");
                        } else if (fFailed > 0) {
                            listener.toast("导入失败：" + fFailed + " 张无法写入车机存储");
                        } else {
                            listener.toast("这些图片已在列表中");
                        }
                    }
                });
            }
        }, "wp-import").start();
    }

    /** 扫描 U 盘 + 车机常见目录，返回符合壁纸要求的图片（去重、限量）。 */
    private List<ScanItem> scanWallpapers(boolean dynamic, int token, String usb) {
        List<ScanItem> out = new ArrayList<ScanItem>();
        Set<String> seen = new HashSet<String>();

        String managed = WallpaperStore.dirPath(getContext()) + File.separator;
        String[] roots = {usb, "/sdcard/Pictures", "/sdcard/DCIM", "/sdcard/Download", "/sdcard/Images",
                "/sdcard/壁纸", "/sdcard/wallpaper", "/sdcard"};
        int visited = 0;
        for (String root : roots) {
            if (root == null) continue;
            if (token != scanToken || out.size() >= SCAN_MAX_RESULTS || visited >= SCAN_MAX_VISITED) break;
            visited = walk(new File(root), 0, "/sdcard".equals(root) ? 2 : 4, out, seen,
                    root.equals(usb), managed, visited, dynamic, token);
        }
        return out;
    }

    private int walk(File dir, int depth, int maxDepth,
                     List<ScanItem> out, Set<String> seen,
                     boolean usb, String managed, int visitedCount, boolean dynamic, int token) {
        if (token != scanToken || depth > maxDepth || dir == null
                || visitedCount >= SCAN_MAX_VISITED || out.size() >= SCAN_MAX_RESULTS) {
            return visitedCount;
        }
        String[] names;
        try {
            if (!seen.add(dir.getCanonicalPath())) return visitedCount;
            names = dir.list();
        } catch (Exception unavailable) {
            return visitedCount;
        }
        if (names == null) return visitedCount;

        for (String n : names) {
            if (token != scanToken || visitedCount >= SCAN_MAX_VISITED || out.size() >= SCAN_MAX_RESULTS) break;
            if (n.startsWith(".")) continue;
            File f = new File(dir, n);
            if (f.isDirectory()) {
                if (n.equalsIgnoreCase("Android") || n.equalsIgnoreCase("LOST.DIR")
                        || n.equalsIgnoreCase("System Volume Information")
                        || n.equalsIgnoreCase("nisalog")) {
                    continue;
                }
                visitedCount = walk(f, depth + 1, maxDepth, out, seen, usb, managed, visitedCount + 1, dynamic, token);
                continue;
            }
            visitedCount++;
            if (dynamic ? !isDynamicCandidate(n) : !isImage(n)) continue;

            String path;
            try {
                path = f.getCanonicalPath();
            } catch (Throwable t) {
                path = f.getAbsolutePath();
            }
            if (!seen.add(path)) continue;
            if (path.startsWith(managed)) continue;
            long len = f.length();
            if (len <= 0 || len > (dynamic ? WallpaperMedia.MAX_BYTES : SCAN_MAX_BYTES)) continue;
            if (dynamic) {
                try {
                    WallpaperMedia.sourceRange(f);
                    out.add(new ScanItem(f, 0, 0, usb));
                } catch (Exception ignored) {
                }
                continue;
            }

            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try {
                BitmapFactory.decodeFile(path, o);
            } catch (Throwable t) {
                continue;
            }
            int w = o.outWidth, h = o.outHeight;
            if (w < SCAN_MIN_W || h < SCAN_MIN_H || w < h) continue;
            out.add(new ScanItem(f, w, h, usb));
        }
        return visitedCount;
    }

    private static boolean isImage(String name) {
        String n = name.toLowerCase(java.util.Locale.US);
        return n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png")
                || n.endsWith(".bmp") || n.endsWith(".webp");
    }

    private static boolean isDynamicCandidate(String name) {
        String lower = name.toLowerCase(java.util.Locale.US);
        return lower.endsWith(".mp4") || lower.endsWith(".jpg") || lower.endsWith(".jpeg");
    }

    private void showImportErrors(int added, List<String> errors) {
        dismissDeleteOverlay();
        final FrameLayout overlay = Ui.frame(getContext());
        overlay.setBackgroundColor(0xCC080B12);
        overlay.setClickable(true);
        LinearLayout content = Ui.col(getContext());
        content.setBackground(Ui.glass(18, 0xFF17202D, 0x33FFFFFF));
        content.setPadding(24, 24, 24, 24);
        content.addView(Ui.text(getContext(), "已导入 " + added + " 张，以下素材未加入", 16, Palette.TX, true));
        ScrollView scroll = new ScrollView(getContext());
        StringBuilder details = new StringBuilder();
        for (String error : errors) details.append(error).append("\n\n");
        TextView text = Ui.text(getContext(), details.toString(), 18, Palette.TX, false);
        text.setLineSpacing(0, 1.4f);
        scroll.addView(text);
        content.addView(scroll, Ui.lpm(LayoutParams.MATCH_PARENT, 230, 0, 0, 16, 0, 16));
        content.addView(confirmBtn(getContext(), "知道了", 0xFF315C8F, 0xFFFFFFFF, new OnClickListener() {
            public void onClick(View view) {
                dismissDeleteOverlay();
            }
        }));
        overlay.addView(content, Ui.flGravity(700, LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        addView(overlay, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        deleteOverlay = overlay;
    }
}
