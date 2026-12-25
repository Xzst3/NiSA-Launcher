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
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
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
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 壁纸页（规范 §5/§9）。
 *
 * - 昼夜双槽：内置壁纸与用户图片；点=设昼间，长按=设夜间
 * - 每槽独立「恢复默认」按钮
 * - 「我的图片」网格 + 「添加壁纸」打开**内置文件选择器**（逐层浏览，不自动递归扫描）
 * - 缩略图 LRU 缓存 + 双线程解码，U 盘插拔自动清缓存
 * - 冷启动时把还在 U 盘上的旧壁纸路径迁回内部存储
 */
public class WallpaperPage extends Page {

    public interface Listener {
        void onCoverPicked(String path);
        void onWallpaperChanged();
        void onModeChanged(int mode);
        void toast(String msg);
    }

    /* ---------- 缩略图：全页共用一个缓存与线程池 ---------- */
    private static final LruCache<String, Bitmap> THUMB_CACHE = new LruCache<String, Bitmap>(24);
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
    private LinearLayout pickerList;
    private TextView pickerPath;
    private File pickerDir;
    private final List<String> picked = new ArrayList<String>();
    private TextView pickedCount;
    private int targetSlot = -1;
    private boolean pickerDynamic;
    private boolean coverPick;
    public void pickCover() {
        if (!importing) { showPicker(false); coverPick = true; confirmButton.setText("设为封面"); }
    }
    private boolean importing;

    /* v1.9.24：自动扫描（U 盘 + 车机）的取消令牌；切到手动目录时作废旧扫描结果 */
    private volatile int scanToken;

    /** 一张扫描命中的壁纸（缓存分辨率与来源，网格直接用，避免 UI 线程重复解码）。 */
    private static final class ScanItem {
        final File file;
        final int w, h;
        final boolean usb;
        ScanItem(File f, int w, int h, boolean usb) {
            this.file = f; this.w = w; this.h = h; this.usb = usb;
        }
    }

    private BroadcastReceiver mediaWatcher;

    public WallpaperPage(Context c) {
        super(c, "壁纸", "点=设昼间 · 长按=设夜间");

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

        /* U 盘插拔 → 清缩略图缓存并重建 */
        mediaWatcher = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String a = intent.getAction();
                if (a != null && a.endsWith("MEDIA_MOUNTED")) {
                    THUMB_CACHE.evictAll();
                    main.postDelayed(new Runnable() {
                        public void run() {
                            rebuild();
                        }
                    }, 2000);
                }
            }
        };
        IntentFilter mf = new IntentFilter();
        mf.addAction("android.intent.action.MEDIA_MOUNTED");
        mf.addDataScheme("file");
        try {
            c.registerReceiver(mediaWatcher, mf);
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        try {
            if (mediaWatcher != null) getContext().unregisterReceiver(mediaWatcher);
        } catch (Throwable ignored) {
        }
        mediaWatcher = null;
    }

    public void setListener(Listener l) {
        listener = l;
    }

    /** v2.4.5：调试用 —— 直接打开文件选择器（手机上 adb 点击被系统拦，用它截图核对布局）。 */
    public void openPickerForDebug() {
        showPicker();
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
        scanToken++;
        if (picker != null) picker.setVisibility(GONE);
    }

    public void bind(Prefs p) {
        prefs = p;
        rebuild();
        migrateLegacyAsync();   // 冷启动：旧 U 盘路径迁回内部存储（**后台线程**）
    }

    /**
     * 壁纸恢复放后台跑。
     *
     * 恢复要递归扫 U 盘找同名文件（深度 2），放主线程会在车机上卡启动；
     * 因此在 wpExec 线程执行，并且**只有 prefs 真的变了才重载界面**。
     */
    private void migrateLegacyAsync() {
        final Context app = getContext().getApplicationContext();
        new Thread(new Runnable() {
            public void run() {
                final boolean changed = migrateLegacy(app);
                if (!changed) return;
                main.post(new Runnable() {
                    public void run() {
                        rebuild();
                        if (listener != null) listener.onWallpaperChanged();
                    }
                });
            }
        }, "wp-rescue").start();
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
                    prefs.setWallpaperMode(m);
                    rebuild();
                    if (listener != null) listener.onModeChanged(m);
                }
            });
            modeRow.addView(t, Ui.lp(0, LayoutParams.MATCH_PARENT, 1f));
        }
    }

    public void rebuild() {
        if (prefs == null) return;
        refreshMode();
        boolean empty = prefs.getWallpaperList().isEmpty() && prefs.getDynamicWallpaperList().isEmpty();
        libraryHint.setText(empty ? "从车机或 U 盘导入图片、视频或实况照片" : "轻点设为白天壁纸，长按设为夜间壁纸");
        fillPresets(dayThumbs, false);
        fillPresets(nightThumbs, true);
        fillMine();
        fillLibrary(dynamicGrid, prefs.getDynamicWallpaperList(), true);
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
    private static final class Preview extends ImageView {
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
            photo = new android.graphics.BitmapShader(value, android.graphics.Shader.TileMode.CLAMP,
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

    private void fillMine() {
        fillLibrary(mineGrid, prefs.getWallpaperList(), false);
    }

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

        ImageView iv = new ImageView(c);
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

        THUMB_CACHE.remove(path);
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
        String local = toLocal(path);
        if (local == null) {
            if (listener != null) listener.toast("设置失败：图片无法读取");
            return;
        }
        prefs.setWallpaperImage(night, local);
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

    private void loadThumb(final ImageView iv, final String path) {
        final boolean preview = iv instanceof Preview;
        final String key = (preview ? "preview:" : "thumb:") + path;
        Bitmap cached = THUMB_CACHE.get(key);
        if (cached != null && !cached.isRecycled()) {
            iv.setImageBitmap(cached);
            return;
        }
        THUMB_POOL.execute(new Runnable() {
            public void run() {
                BuiltinWallpaper item = BuiltinWallpaper.find(path);
                final Bitmap b = item == null ? decode(path, preview ? 480 : 256)
                        : preview ? previewBitmap(item) : item.thumb(getContext());
                if (b == null) return;
                THUMB_CACHE.put(key, b);
                main.post(new Runnable() {
                    public void run() {
                        iv.setImageBitmap(b);
                    }
                });
            }
        });
    }

    private Bitmap previewBitmap(BuiltinWallpaper item) {
        java.io.InputStream in = null;
        try {
            in = getContext().getAssets().open("cockpit/" + item.file);
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = 4;
            return BitmapFactory.decodeStream(in, null, opts);
        } catch (java.io.IOException e) {
            return item.thumb(getContext());
        } catch (OutOfMemoryError e) {
            return null;
        } finally {
            if (in != null) try { in.close(); } catch (java.io.IOException ignored) {}
        }
    }

    /** 按目标宽度算 inSampleSize（比固定倍数省内存）。 */
    static Bitmap decode(String path, int maxW) {
        if (path == null || path.length() == 0) return null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            if (o.outWidth <= 0) return null;
            int s = 1;
            while (o.outWidth / (s * 2) >= maxW) s *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = s;
            return BitmapFactory.decodeFile(path, o2);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 拷进应用私有目录；已在本地或失败返回相应结果。 */
    private String toLocal(String src) {
        if (src == null || src.length() == 0) return null;
        if (WallpaperStore.isManaged(getContext(), src)) return src;
        return WallpaperStore.importImage(getContext(), src, "pick");
    }

    /* ================= 旧路径迁移 ================= */

    /** @return true 表示有路径被迁回（需要重载界面）。跑在后台线程。 */
    private boolean migrateLegacy(Context ctx) {
        try {
            ArrayList<String> list = prefs.getWallpaperList();
            boolean changed = false;
            for (int i = 0; i < list.size(); i++) {
                String p = list.get(i);
                if (WallpaperStore.isManaged(ctx, p)) continue;
                if (!WallpaperStore.isRemovable(p)) continue;
                String np = WallpaperStore.rescue(ctx, p);
                if (np != null && !np.equals(p)) {
                    list.set(i, np);
                    changed = true;
                }
            }
            if (changed) prefs.setWallpaperList(list);

            String day = prefs.getWallpaperImage(false);
            String night = prefs.getWallpaperImage(true);
            boolean slotChanged = false;
            if (day != null && day.length() > 0 && !WallpaperStore.isManaged(ctx, day)
                    && WallpaperStore.isRemovable(day)) {
                String np = WallpaperStore.rescue(ctx, day);
                if (np != null) {
                    prefs.setWallpaperImage(false, np);
                    slotChanged = true;
                }
            }
            if (night != null && night.length() > 0 && !WallpaperStore.isManaged(ctx, night)
                    && WallpaperStore.isRemovable(night)) {
                String np = WallpaperStore.rescue(ctx, night);
                if (np != null) {
                    prefs.setWallpaperImage(true, np);
                    slotChanged = true;
                }
            }
            return changed || slotChanged;
        } catch (Throwable ignored) {
        }
        return false;
    }

    /* ================= 文件选择器（逐层浏览，不自动递归扫描） ================= */

    private void showPicker() {
        showPicker(false);
    }

    private void showPicker(boolean dynamic) {
        if (importing) {
            if (listener != null) listener.toast("正在导入，请稍等");
            return;
        }
        Context c = getContext();
        if (picker != null) {
            scanToken++;
            removeView(picker);
        }
        pickerDynamic = dynamic;
        coverPick = false;
        targetSlot = -1;
        picked.clear();
        picker = Ui.frame(c);
        picker.setBackgroundColor(0xF2080B12);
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
                if (parent != null && parent.canRead()) openDir(parent);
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
                scanToken++;
                picker.setVisibility(GONE);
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
                startAutoScan();
            }
        });
        quick.addView(scan, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 0, 0, 10, 0));
        String[][] shortcuts = {
                {"相册", "/sdcard/Pictures"},
                {"相机", "/sdcard/DCIM"},
                {"下载", "/sdcard/Download"},
                {"存储根目录", "/sdcard"},
                {"U 盘", udiskRoot()},
        };
        for (String[] s : shortcuts) {
            if (s[1] == null || !new File(s[1]).isDirectory()) continue;
            final String dir = s[1];
            TextView t = Ui.text(c, s[0], 17, Palette.TX, false);
            t.setBackground(Ui.glass(999f, 0x14FFFFFF, 0x1AFFFFFF));
            t.setPadding(14, 7, 14, 7);
            t.setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    openDir(new File(dir));
                }
            });
            quick.addView(t, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 0, 0, 10, 0));
        }
        col.addView(quick, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 12, 0, 0));
        TextView typeHint = Ui.text(c, dynamic
                ? "H.264 MP4 或实况 JPG · 横屏 720p / 30 帧以内 · 最长 2 分钟 · 最大 100 MB · 静音循环"
                : "照片会保存到车机，拔出 U 盘后仍可使用", 17, Palette.TX, true);
        col.addView(typeHint, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 10, 0, 0));

        /* 文件列表 */
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        pickerList = Ui.col(c);
        /* v2.7.2（P1-10）：底部留白，否则最后一排缩略图被底部操作条压住。 */
        pickerList.setPadding(0, 0, 0, 26);
        sv.addView(pickerList, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        col.addView(sv, Ui.lpm(LayoutParams.MATCH_PARENT, 0, 1f, 0, 0, 0, 0));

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

        File start = new File("/sdcard/Pictures");
        if (!start.isDirectory()) start = new File("/sdcard");
        /* v1.9.24：打开选择器先自动扫描，图片直接铺出来；仍可用上面的目录手动浏览 */
        startAutoScan();
    }

    /** U 盘根目录（本机实测的几个常见挂载点）。 */
    static String udiskRoot() {
        String[] cands = {"/storage/udisk", "/mnt/usb", "/storage/usb0",
                "/mnt/usb_storage", "/storage/usbhost"};
        for (String p : cands) {
            if (new File(p).isDirectory()) return p;
        }
        return null;
    }

    private void openDir(File dir) {
        if (dir == null || !dir.isDirectory()) return;
        scanToken++;   // 切到手动目录：作废还在跑的扫描结果
        pickerDir = dir;
        pickerPath.setText(dir.getAbsolutePath());
        pickerList.removeAllViews();
        Context c = getContext();

        File[] fs = dir.listFiles();
        if (fs == null) {
            pickerList.addView(Ui.text(c, "无法读取该目录", 18, Palette.TX, false),
                    Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 20, 0, 0));
            return;
        }

        List<File> dirs = new ArrayList<File>();
        List<File> imgs = new ArrayList<File>();
        int shown = 0;
        for (File f : fs) {
            String n = f.getName();
            if (n.startsWith(".")) continue;
            if (f.isDirectory()) {
                dirs.add(f);
            } else if (pickerDynamic ? isDynamicCandidate(n) : isImage(n)) {
                if (shown < 300) {   // 单目录最多列 300 张
                    imgs.add(f);
                    shown++;
                }
            }
        }
        Comparator<File> byName = new Comparator<File>() {
            public int compare(File a, File b) {
                return a.getName().compareToIgnoreCase(b.getName());
            }
        };
        Collections.sort(dirs, byName);
        Collections.sort(imgs, byName);

        if (dirs.isEmpty() && imgs.isEmpty()) {
            pickerList.addView(Ui.text(c, pickerDynamic ? "此目录没有 MP4 或 JPG，可用「返回上级」换目录"
                    : "此目录没有图片，可用「返回上级」换目录",
                    18, Palette.TX, false),
                    Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 20, 0, 0));
            return;
        }

        for (final File d : dirs) {
            LinearLayout row = Ui.row(c);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(Ui.glass(12f, 0x0FFFFFFF, 0x14FFFFFF));
            row.setPadding(16, 12, 16, 12);
            row.addView(Ui.icon(c, IconPaths.FOLDER, 18, Palette.TX), Ui.lpm(18, 18, 0, 0, 0, 10, 0));
            row.addView(Ui.text(c, d.getName(), 19, Palette.TX, false));
            row.setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    openDir(d);
                }
            });
            pickerList.addView(row, Ui.lpm(LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT, 0, 0, 0, 6, 0));
        }
        for (final File f : imgs) {
            pickerList.addView(imgRow(c, f), Ui.lpm(LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT, 0, 0, 0, 6, 0));
        }
    }

    private View imgRow(Context c, final File f) {
        final String path = f.getAbsolutePath();
        final LinearLayout row = Ui.row(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(12, 8, 12, 8);
        row.setBackground(Ui.glass(12f, 0x0FFFFFFF, 0x14FFFFFF));

        ImageView iv = new ImageView(c);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackgroundColor(0x22000000);
        if (!pickerDynamic || isImage(f.getName())) loadThumb(iv, path);
        row.addView(iv, Ui.lp(96, 54));

        TextView name = Ui.text(c, f.getName(), 18, Palette.TX, false);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        row.addView(name, Ui.lpm(0, LayoutParams.WRAP_CONTENT, 1f, 14, 0, 0, 0));

        final TextView mark = Ui.text(c, "点选", 18, Palette.TX, false);
        mark.setAlpha(0.6f);
        row.addView(mark);

        row.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (picked.contains(path)) {
                    picked.remove(path);
                    row.setBackground(Ui.glass(12f, 0x0FFFFFFF, 0x14FFFFFF));
                    mark.setText("点选");
                    mark.setAlpha(0.6f);
                } else {
                    picked.add(path);
                    row.setBackground(Ui.glass(12f, 0x552E6BF0, Palette.ACC));
                    mark.setText("已选");
                    mark.setAlpha(1f);
                }
                pickedCount.setText("已选 " + picked.size() + " 张");
            }
        });
        return row;
    }

    private void confirmPick() {
        if (importing) return;
        if (picked.isEmpty()) {
            if (listener != null) listener.toast("还没选图片");
            return;
        }
        final Context app = getContext().getApplicationContext();
        final List<String> batch = new ArrayList<String>(picked);
        final boolean dynamic = pickerDynamic;
        final boolean forCover = coverPick;
        final int slot = targetSlot;
        if ((forCover || slot >= 0) && picked.size() > 1) {
            if (listener != null) listener.toast("请选择一张图片");
            return;
        }
        importing = true;
        picked.clear();
        pickedCount.setText("已选 0 张");
        if (listener != null) listener.toast("正在导入 " + batch.size() + " 张…");

        new Thread(new Runnable() {
            public void run() {
                final ArrayList<String> imported = new ArrayList<String>();
                final ArrayList<String> errors = new ArrayList<String>();
                int failed = 0;
                for (String src : batch) {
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
                        if (dynamic) prefs.setDynamicWallpaperList(list);
                        else prefs.setWallpaperList(list);
                        if (picker != null) picker.setVisibility(GONE);
                        scanToken++;
                        rebuild();
                        if (forCover && !imported.isEmpty() && listener != null) {
                            listener.onCoverPicked(imported.get(0));
                            return;
                        }
                        if (!imported.isEmpty() && slot >= 0) {
                            applyImage(imported.get(0), slot == 1);
                            libraryScroll.smoothScrollTo(0, 0);
                            return;
                        }
                        if (!imported.isEmpty()) {
                            libraryScroll.post(new Runnable() {
                                public void run() {
                                    View grid = dynamic ? dynamicGrid : mineGrid;
                                    android.graphics.Rect rect = new android.graphics.Rect();
                                    grid.getDrawingRect(rect);
                                    libraryScroll.offsetDescendantRectToMyCoords(grid, rect);
                                    libraryScroll.smoothScrollBy(0, rect.top - libraryScroll.getScrollY() - 112);
                                }
                            });
                        }
                        if (listener == null) return;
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

    /* ==================== v1.9.24 自动扫描 U 盘 / 车机 ==================== */

    /** 打开选择器时默认执行：后台扫描，找到的合格壁纸直接铺成网格。 */
    private void startAutoScan() {
        final int token = ++scanToken;
        final boolean dynamic = pickerDynamic;
        pickerDir = null;
        if (pickerPath != null) pickerPath.setText("自动扫描：U 盘 + 车机");
        if (pickerList == null) return;
        pickerList.removeAllViews();
        Context c = getContext();
        TextView loading = Ui.text(c, "正在扫描 U 盘和车机上的壁纸…", 18, Palette.TX, false);
        loading.setAlpha(0.7f);
        pickerList.addView(loading, Ui.lpm(LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT, 0, 0, 18, 0, 0));

        new Thread(new Runnable() {
            public void run() {
                final List<ScanItem> found = scanWallpapers(dynamic, token);
                main.post(new Runnable() {
                    public void run() {
                        if (token != scanToken || picker == null) return;
                        showScanResults(found);
                    }
                });
            }
        }, "wp-scan").start();
    }

    private void showScanResults(List<ScanItem> found) {
        if (pickerList == null) return;
        pickerList.removeAllViews();
        Context c = getContext();
        if (found.isEmpty()) {
            pickerPath.setText(pickerDynamic ? "动态素材：未找到可读取的视频或实况照片"
                    : "自动扫描：没有找到符合要求的图片");
            TextView t = Ui.text(c,
                    (pickerDynamic ? "没有找到 MP4 或可识别的实况 JPG。\n可点上面的目录手动浏览；GIF、WebP 等请先转为 H.264 MP4。\n"
                    : "没有找到符合要求的图片。\n要求：横屏、分辨率 ≥ 1280×720；支持 jpg / png / bmp / webp。\n")
                            + "也可以点上面的「相册 / 下载 / U 盘」手动浏览。",
                    18, Palette.TX, false);
            t.setAlpha(0.7f);
            t.setLineSpacing(0, 1.6f);
            pickerList.addView(t, Ui.lpm(LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT, 0, 0, 18, 0, 0));
            return;
        }
        pickerPath.setText((pickerDynamic ? "动态素材：" : "静态图片：") + found.size() + " 张 · 点选后加入");

        int perRow = 4;
        for (int i = 0; i < found.size(); i += perRow) {
            LinearLayout row = Ui.row(c);
            for (int j = 0; j < perRow; j++) {
                int k = i + j;
                if (k < found.size()) {
                    row.addView(scanCell(c, found.get(k)),
                            Ui.lpm(0, LayoutParams.WRAP_CONTENT, 1f, j == 0 ? 0 : 10, 0, 0, 10));
                } else {
                    row.addView(Ui.spacer(c),
                            Ui.lpm(0, 1, 1f, j == 0 ? 0 : 10, 0, 0, 10));
                }
            }
            pickerList.addView(row, Ui.lp(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        }
    }

    /** 扫描结果的一格：缩略图 + 文件名 + 分辨率/来源，点一下选中。 */
    private View scanCell(Context c, final ScanItem item) {
        final String path = item.file.getAbsolutePath();
        final LinearLayout cell = Ui.col(c);
        cell.setPadding(8, 8, 8, 8);

        ImageView iv = new ImageView(c);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackgroundColor(0x22000000);
        if (!pickerDynamic || isImage(item.file.getName())) loadThumb(iv, path);
        cell.addView(iv, Ui.lp(LayoutParams.MATCH_PARENT, 150));

        TextView name = Ui.text(c, item.file.getName(), 16, Palette.TX, false);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        cell.addView(name, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT,
                0, 0, 6, 0, 0));

        final TextView meta = Ui.text(c, "", 14, Palette.TX, false);
        cell.addView(meta);

        final boolean[] sel = {picked.contains(path)};
        final Runnable paint = new Runnable() {
            public void run() {
                cell.setBackground(Ui.glass(14f,
                        sel[0] ? 0x552E6BF0 : 0x0FFFFFFF,
                        sel[0] ? Palette.ACC : 0x14FFFFFF));
                meta.setText(sel[0]
                        ? "已选 · " + (pickerDynamic ? "动态素材" : item.w + "×" + item.h)
                        : (pickerDynamic ? "动态素材" : item.w + "×" + item.h) + " · " + (item.usb ? "U 盘" : "车机"));
                meta.setAlpha(sel[0] ? 1f : 0.55f);
            }
        };
        paint.run();

        cell.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (picked.contains(path)) picked.remove(path);
                else picked.add(path);
                sel[0] = picked.contains(path);
                paint.run();
                if (pickedCount != null) pickedCount.setText("已选 " + picked.size() + " 张");
            }
        });
        return cell;
    }

    /** 扫描 U 盘 + 车机常见目录，返回符合壁纸要求的图片（去重、限量）。 */
    private List<ScanItem> scanWallpapers(boolean dynamic, int token) {
        LinkedHashMap<String, ScanItem> out = new LinkedHashMap<String, ScanItem>();
        Set<String> seen = new HashSet<String>();
        String usb = udiskRoot();

        ArrayList<String> roots = new ArrayList<String>();
        ArrayList<Integer> depths = new ArrayList<Integer>();
        if (usb != null) {
            roots.add(usb);
            depths.add(4);
        }
        String[] carDirs = {"/sdcard/Pictures", "/sdcard/DCIM", "/sdcard/Download",
                "/sdcard/Images", "/sdcard/壁纸", "/sdcard/wallpaper"};
        for (String p : carDirs) {
            if (new File(p).isDirectory() && !roots.contains(p)) {
                roots.add(p);
                depths.add(4);
            }
        }
        if (new File("/sdcard").isDirectory() && !roots.contains("/sdcard")) {
            roots.add("/sdcard");
            depths.add(2);   // 根目录只浅扫两层，避免把整个存储翻一遍
        }

        int visited = 0;
        for (int i = 0; i < roots.size() && out.size() < SCAN_MAX_RESULTS; i++) {
            if (token != scanToken) break;
            visited = walk(new File(roots.get(i)), 0, depths.get(i), out, seen, usb, visited, dynamic, token);
            if (visited >= SCAN_MAX_VISITED) break;
        }
        return new ArrayList<ScanItem>(out.values());
    }

    private int walk(File dir, int depth, int maxDepth,
                     LinkedHashMap<String, ScanItem> out, Set<String> seen,
                     String usb, int visitedCount, boolean dynamic, int token) {
        if (dir == null || !dir.isDirectory() || depth > maxDepth
                || visitedCount >= SCAN_MAX_VISITED || out.size() >= SCAN_MAX_RESULTS) {
            return visitedCount;
        }
        File[] fs;
        try {
            fs = dir.listFiles();
        } catch (Throwable t) {
            return visitedCount;
        }
        if (fs == null) return visitedCount;

        for (File f : fs) {
            if (token != scanToken || visitedCount >= SCAN_MAX_VISITED || out.size() >= SCAN_MAX_RESULTS) break;
            String n = f.getName();
            if (n.startsWith(".")) continue;
            if (f.isDirectory()) {
                if (n.equalsIgnoreCase("Android") || n.equalsIgnoreCase("LOST.DIR")
                        || n.equalsIgnoreCase("System Volume Information")
                        || n.equalsIgnoreCase("nisalog")) {
                    continue;
                }
                visitedCount = walk(f, depth + 1, maxDepth, out, seen, usb, visitedCount, dynamic, token);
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
            if (WallpaperStore.isManaged(getContext(), path)) continue;
            long len = f.length();
            if (len <= 0 || len > (dynamic ? WallpaperMedia.MAX_BYTES : SCAN_MAX_BYTES)) continue;
            if (dynamic) {
                try {
                    WallpaperMedia.sourceRange(f);
                    out.put(path, new ScanItem(f, 0, 0, usb != null && path.startsWith(usb)));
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
            boolean isUsb = usb != null && path.startsWith(usb);
            out.put(path, new ScanItem(f, w, h, isUsb));
        }
        return visitedCount;
    }

    private static boolean isImage(String name) {
        String n = name.toLowerCase();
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
