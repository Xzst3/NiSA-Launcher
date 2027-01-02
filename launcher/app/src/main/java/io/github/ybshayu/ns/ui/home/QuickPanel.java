package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Animation;
import android.view.animation.ScaleAnimation;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import io.github.ybshayu.ns.data.AppRepo;
import io.github.ybshayu.ns.data.Prefs;
import io.github.ybshayu.ns.ui.AppLabelSizes;
import io.github.ybshayu.ns.ui.IconPaths;
import io.github.ybshayu.ns.ui.Palette;
import io.github.ybshayu.ns.ui.Ui;

/**
 * 卡片主页 / 信息页的四应用快捷面板（v1.0.2 规范第 1 项）。
 *
 * <p>从卡片主页左/右两侧上滑唤出（手势在 HomeActivity.dispatchTouchEvent 里），
 * 面板以 2×2 显示在触发侧。四个应用独立保存（Prefs.quickApps），与常用应用无关：
 * <ul>
 *   <li>点应用 = 启动；长按 = 弹出更换面板（从全部应用里选一个）；</li>
 *   <li>点面板外任意区域 = 收起（scrim 消费掉那次点击，不会传给底下的按钮）；</li>
 *   <li>挂在 stage 根层，收起/切页时由 Activity 调 dismiss()。</li>
 * </ul>
 *
 * <p>scrim 必须 setClickable(true)：不消费 DOWN 的话，收起那一下会穿透到
 * 出行卡/应用卡的按钮上（规范里"收起时不触发底下的按钮"就是靠它成立）。
 */
public class QuickPanel extends FrameLayout implements AppRepo.Listener {

    /** 与 Activity 的对接：点应用启动、长按换应用。 */
    public interface Listener {
        void onQuickApp(String pkg, String label);
        void onQuickPick(int slot);
    }

    /** 面板边缘离屏幕边距（设计坐标 1280×720）。 */
    private static final int EDGE = 26;
    /** 面板底边离卡片底的距离，盖在导航区下半。 */
    private static final int BOTTOM = 230;
    /** 单格尺寸（2×2）。 */
    private static final int TILE = 148;
    private static final int GAP = 14;

    private final AppRepo repo;
    private final Prefs prefs;
    private final AppLabelSizes sizes;
    private final LinearLayout grid;
    private final TextView title;

    private Listener listener;
    private PickAdapter picker;
    private FrameLayout pickOverlay;

    public QuickPanel(Context c, AppRepo repo, Prefs prefs) {
        super(c);
        this.repo = repo;
        this.prefs = prefs;
        DisplayMetrics display=c.getResources().getDisplayMetrics();
        sizes=new AppLabelSizes(display.widthPixels,display.heightPixels);

        /* 全屏 scrim：可见时消费面板外的一切点击 = 点哪都是收起 */
        setBackgroundColor(0x6605070A);
        setClickable(true);
        setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                dismiss();
            }
        });

        LinearLayout box = Ui.col(c);
        box.setTag("panelBox");
        box.setGravity(Gravity.CENTER);
        box.setPadding(18, 14, 18, 12);
        box.setBackground(Ui.glass(22f, Palette.card(), Palette.CARD_BD));

        title = Ui.text(c, "快捷应用", sizes.drawer-1, Palette.TX, true);
        title.setGravity(Gravity.CENTER);
        title.setAlpha(0.94f);
        box.addView(title, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        grid = Ui.col(c);
        box.addView(grid, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT,0,0,10,0,0));

        addView(box, Ui.flpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, 0, 0, 0));
        setVisibility(GONE);
        repo.addListener(this);
    }

    public void setListener(Listener l) {
        listener = l;
    }

    /**
     * 在触发侧显示面板。side = 1 左边缘上滑 / 2 右边缘上滑，
     * 仅用于把面板贴到对应侧（规范：显示在触发侧）。
     */
    public void show(int side) {
        dismissPickOverlay();
        Ui.setText(title, "快捷应用");
        rebuild();
        /* box = 内容容器（scrim 是 QuickPanel 自身背景）。
         * 用 findViewWithTag 定位：选择器 overlay 打开时它是 child 1，平时是 child 0。 */
        View box = findViewWithTag("panelBox");
        if (box instanceof LinearLayout) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) box.getLayoutParams();
            lp.gravity = Gravity.BOTTOM | (side == 1 ? Gravity.START : Gravity.END);
            lp.leftMargin = side == 1 ? EDGE : 0;
            lp.rightMargin = side == 2 ? EDGE : 0;
            lp.bottomMargin = BOTTOM;
            lp.width = TILE * 2 + GAP + 36;
            box.setLayoutParams(lp);

            /* 从触发侧横向长出：pivot 贴屏幕边缘、底边贴底 */
            box.setPivotX(side == 1 ? 0f : lp.width);
            box.setPivotY(box.getHeight() > 0 ? box.getHeight() : 1f);
            ScaleAnimation sa = new ScaleAnimation(
                    0.72f, 1f, 0.82f, 1f,
                    Animation.RELATIVE_TO_SELF, side == 1 ? 0f : 1f,
                    Animation.RELATIVE_TO_SELF, 1f);
            sa.setDuration(150);
            box.startAnimation(sa);
        }
        setVisibility(VISIBLE);
        bringToFront();
    }

    public void dismiss() {
        pendingIcons.clear();
        dismissPickOverlay();
        grid.removeAllViews();
        setVisibility(GONE);
    }

    public boolean isShowing() {
        return getVisibility() == VISIBLE;
    }

    private final java.util.Map<ImageView,AppRepo.Entry> pendingIcons =
            new java.util.HashMap<ImageView,AppRepo.Entry>();

    @Override public void onAppsChanged() {
        if (!isShowing()) return;
        // The four shortcuts underneath are refreshed once when the picker closes.
        if (picker != null) picker.reload();
        else rebuild();
    }

    @Override public void onIconsChanged() {
        if (picker != null) {
            picker.refreshIcons();
            return;
        }
        java.util.Iterator<java.util.Map.Entry<ImageView,AppRepo.Entry>> it =
                pendingIcons.entrySet().iterator();
        while (it.hasNext()) {
            java.util.Map.Entry<ImageView,AppRepo.Entry> item = it.next();
            Drawable icon = repo.iconOf(item.getValue());
            if (icon == null) continue;
            ImageView target = item.getKey();
            target.setImageDrawable(icon);
            target.setBackground(null);
            it.remove();
        }
    }

    private void bindIcon(FrameLayout wrap, AppRepo.Entry e, int size) {
        ImageView iv = new ImageView(getContext());
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        Drawable icon = repo.iconOf(e);
        iv.setImageDrawable(icon);
        if (icon == null) {
            pendingIcons.put(iv,e);
            iv.setBackground(Ui.glass(10f, 0x14FFFFFF, 0x22FFFFFF));
        }
        wrap.addView(iv, Ui.flGravity(size, size, Gravity.CENTER));
    }

    /* ---------- 2×2 主面板 ---------- */

    private void rebuild() {
        pendingIcons.clear();
        grid.removeAllViews();
        Context c = getContext();
        ArrayList<String> quick = prefs != null ? prefs.getQuickApps() : new ArrayList<String>();
        for (int row = 0; row < 2; row++) {
            LinearLayout r = Ui.row(c);
            for (int colIdx = 0; colIdx < 2; colIdx++) {
                int slot = row * 2 + colIdx;
                String pkg = slot < quick.size() ? quick.get(slot) : "";
                r.addView(tile(c, slot, pkg),
                        Ui.lpm(TILE, TILE, 0, colIdx == 0 ? 0 : GAP, 0, 0, 0));
            }
            LinearLayout.LayoutParams lp = Ui.lpm(LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT, 0, 0, row == 0 ? 0 : GAP, 0, 0);
            grid.addView(r, lp);
        }
    }

    private View tile(Context c, final int slot, String pkg) {
        FrameLayout cell = Ui.frame(c);
        cell.setTag(Ui.TAG_CARD);
        cell.setBackground(Ui.glass(16f, 0x1FFFFFFF, 0x20FFFFFF));

        AppRepo.Entry e = findByPkg(pkg);
        if (e == null) {
            /* 空槽：虚位提示"长按设置" */
            TextView empty = Ui.text(c, "+", 44, Palette.TX, true);
            empty.setAlpha(0.7f);
            empty.setGravity(Gravity.CENTER);
            cell.addView(empty, Ui.flpm(LayoutParams.MATCH_PARENT,
                    LayoutParams.MATCH_PARENT, Gravity.CENTER,0,0,0,32));
            TextView hint = Ui.text(c, "长按设置", sizes.side, Palette.TX, true);
            hint.setAlpha(0.82f);
            hint.setGravity(Gravity.CENTER);
            cell.addView(hint, Ui.flpm(LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL,
                    0, 0, 0, 20));
        } else {
            LinearLayout col = Ui.col(c);
            col.setGravity(Gravity.CENTER);
            cell.addView(col, new FrameLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

            FrameLayout iconWrap = Ui.frame(c);
            iconWrap.setBackground(Ui.glass(14f, 0x1FFFFFFF, 0x14FFFFFF));
            bindIcon(iconWrap, e, 58);
            col.addView(iconWrap, Ui.lp(70, 70));

            TextView n = Ui.text(c, e.label, sizes.dock, Palette.TX, true);
            n.setSingleLine(true);
            n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            n.setGravity(Gravity.CENTER);
            n.setPadding(4, 6, 4, 0);
            col.addView(n, Ui.lpm(LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT, 0, 0, 4, 0, 0));
        }

        cell.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                AppRepo.Entry entry = findByPkg(slotPkg(slot));
                if (listener == null) return;
                if (entry != null) {
                    listener.onQuickApp(entry.pkg, entry.label);
                    dismiss();
                } else {
                    /* 空槽点击 = 直接进更换 */
                    listener.onQuickPick(slot);
                }
            }
        });
        cell.setOnLongClickListener(new OnLongClickListener() {
            public boolean onLongClick(View v) {
                if (listener != null) listener.onQuickPick(slot);
                return true;
            }
        });
        return cell;
    }

    private String slotPkg(int slot) {
        ArrayList<String> quick = prefs != null ? prefs.getQuickApps() : new ArrayList<String>();
        return slot < quick.size() ? quick.get(slot) : "";
    }

    private AppRepo.Entry findByPkg(String pkg) {
        if (pkg == null || pkg.length() == 0) return null;
        for (AppRepo.Entry e : repo.apps()) {
            if (pkg.equals(e.pkg)) return e;
        }
        return null;
    }

    /* ---------- 更换面板（选择器） ---------- */

    /** 由 Activity 打开更换面板（规范第 1 项"长按更换"）。 */
    public void openPick(int slot) {
        if (slot < 0 || slot >= 4 || !isShowing()) return;
        dismissPickOverlay();
        Ui.setText(title, "更换 · 第 " + (slot + 1) + " 格");
        Context c = getContext();
        final PickAdapter adapter = new PickAdapter(c, slot);
        picker = adapter;

        FrameLayout overlay = Ui.frame(c);
        overlay.setBackgroundColor(0xF205070A);
        overlay.setClickable(true);

        LinearLayout wrap = Ui.col(c);
        wrap.setPadding(48, 40, 48, 32);

        LinearLayout head = Ui.row(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(c, "选择应用（第 " + (slot + 1) + " 格）", sizes.drawer+2, Palette.TX, true));
        head.addView(Ui.spacer(c));
        TextView close = Ui.text(c, "取消", sizes.drawer-1, Palette.TX, true);
        close.setBackground(Ui.glass(14f, 0x22FFFFFF, 0x33FFFFFF));
        close.setGravity(Gravity.CENTER);
        close.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (picker == adapter) closePick();
            }
        });
        head.addView(close,Ui.lp(108,56));
        wrap.addView(head, Ui.lpm(LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT, 0, 0, 0, 0, 14));

        wrap.addView(adapter.list, Ui.lpm(LayoutParams.MATCH_PARENT, 0, 1f, 0, 0, 0, 0));
        overlay.addView(wrap, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        addView(overlay, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        overlay.bringToFront();
        pickOverlay = overlay;
    }

    /** Hold the immutable app snapshot used by ListView until the next repository notification. */
    private final class PickAdapter extends BaseAdapter implements AdapterView.OnItemClickListener, OnTouchListener {
        private static final int APP = 0, CLEAR = 1, EMPTY = 2;
        final ListView list;
        final int slot, first;
        final String selected;
        private List<AppRepo.Entry> apps = repo.apps();
        private boolean changedDuringTouch;

        PickAdapter(Context c, int slot) {
            this.slot = slot;
            selected = slotPkg(slot);
            first = selected == null || selected.length() == 0 ? 0 : 1;
            list = new ListView(c);
            list.setVerticalScrollBarEnabled(false);
            list.setOverScrollMode(OVER_SCROLL_NEVER);
            list.setCacheColorHint(0);
            list.setDivider(new ColorDrawable(0));
            list.setDividerHeight(10);
            list.setPadding(0, 0, 0, 10);
            list.setOnTouchListener(this);
            list.setOnItemClickListener(this);
            list.setAdapter(this);
        }

        void reload() {
            // If an app vanished between DOWN and UP, don't accept its replacement.
            changedDuringTouch = true;
            apps = repo.apps();
            notifyDataSetChanged();
        }
        @Override public boolean onTouch(View v, MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) changedDuringTouch = false;
            return false;
        }
        @Override public int getCount() { return first + Math.max(1, apps.size()); }
        @Override public int getViewTypeCount() { return 3; }
        @Override public int getItemViewType(int pos) {
            return pos < first ? CLEAR : apps.isEmpty() ? EMPTY : APP;
        }
        @Override public boolean areAllItemsEnabled() { return false; }
        @Override public boolean isEnabled(int pos) { return getItemViewType(pos) != EMPTY; }
        @Override public long getItemId(int pos) { return pos; }
        @Override public AppRepo.Entry getItem(int pos) {
            return getItemViewType(pos) == APP ? apps.get(pos - first) : null;
        }
        @Override public View getView(int pos, View reused, ViewGroup parent) {
            Context c = parent.getContext();
            int type = getItemViewType(pos);
            if (type == APP) {
                PickRow row = reused instanceof PickRow ? (PickRow) reused : new PickRow(c);
                row.bind(getItem(pos), selected);
                return row;
            }
            if (reused != null) return reused;
            if (type == CLEAR) return clearRow(c);
            TextView empty = Ui.text(c, "没有可选的应用", sizes.drawer-1, Palette.TX, true);
            empty.setAlpha(0.8f);
            empty.setPadding(0, 24, 0, 0);
            return empty;
        }
        void refreshIcons() {
            for (int i = 0; i < list.getChildCount(); i++) {
                View row = list.getChildAt(i);
                if (row instanceof PickRow) ((PickRow) row).loadIcon();
            }
        }
        @Override public void onItemClick(AdapterView<?> parent, View row, int pos, long id) {
            if (picker != this || parent != list || apps != repo.apps()
                    || pos < 0 || pos >= getCount() || !isEnabled(pos)
                    || (changedDuringTouch && list.isInTouchMode())) return;
            AppRepo.Entry app = getItem(pos);
            if (app != null && (!(row instanceof PickRow) || ((PickRow) row).entry != app)) return;
            if (prefs != null) {
                ArrayList<String> quick = prefs.getQuickApps();
                quick.set(slot, app == null ? "" : app.pkg);
                prefs.setQuickApps(quick);
            }
            closePick();
        }
        private View clearRow(Context c) {
            LinearLayout rm = Ui.row(c);
            rm.setGravity(Gravity.CENTER);
            rm.setPadding(14, 0, 14, 0);
            rm.setBackground(Ui.glass(12f, 0x2EB3261E, 0x66B3261E));

            LinearLayout inner = Ui.row(c);
            inner.setGravity(Gravity.CENTER_VERTICAL);
            inner.addView(Ui.icon(c, IconPaths.TRASH, 26, 0xFFFF9A90), Ui.lp(28, 28));
            TextView rmTxt = Ui.text(c, "移除第 " + (slot + 1) + " 格快捷方式",
                    sizes.drawer-1, 0xFFFF9A90, true);
            inner.addView(rmTxt, Ui.lpm(LayoutParams.WRAP_CONTENT,
                    LayoutParams.WRAP_CONTENT, 0, 12, 0, 0, 0));
            rm.addView(inner, Ui.lpm(LayoutParams.WRAP_CONTENT,
                    LayoutParams.WRAP_CONTENT, 0, 0, 0, 0, 0));

            FrameLayout row = Ui.frame(c);
            row.addView(rm, Ui.flGravity(LayoutParams.MATCH_PARENT, 70, Gravity.CENTER_VERTICAL));
            return row;
        }
    }

    private final class PickRow extends LinearLayout {
        final ImageView icon;
        final TextView name;
        final View check;
        final Drawable placeholder = Ui.glass(10f, 0x14FFFFFF, 0x22FFFFFF);
        AppRepo.Entry entry;

        PickRow(Context c) {
            super(c);
            setLayoutParams(new AbsListView.LayoutParams(LayoutParams.MATCH_PARENT, 70));
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(14, 10, 14, 10);
            setBackground(Ui.glass(12f, 0x14FFFFFF, 0x22FFFFFF));
            FrameLayout wrap = Ui.frame(c);
            icon = new ImageView(c);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            wrap.addView(icon, Ui.flGravity(46, 46, Gravity.CENTER));
            addView(wrap, Ui.lp(50, 50));
            name = Ui.text(c, "", sizes.drawer-1, Palette.TX, true);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            addView(name, Ui.lpm(0, LayoutParams.WRAP_CONTENT, 1f, 12, 0, 0, 0));
            check = Ui.icon(c, IconPaths.CHECK, 28, 0xFF2E6BF0);
            addView(check, Ui.lp(28, 28));
        }
        void bind(AppRepo.Entry app, String selected) {
            if (entry != app) {
                entry = app;
                Ui.setText(name, app.label);
                check.setVisibility(app.pkg.equals(selected) ? VISIBLE : GONE);
                icon.setImageDrawable(null);
            }
            loadIcon();
        }
        void loadIcon() {
            if (icon.getDrawable() != null || entry == null) return;
            Drawable drawable = repo.iconOf(entry);
            icon.setImageDrawable(drawable);
            icon.setBackground(drawable == null ? placeholder : null);
        }
    }

    private void closePick() {
        Ui.setText(title, "快捷应用");
        dismissPickOverlay();
        rebuild();
    }

    private void dismissPickOverlay() {
        if (pickOverlay == null) return;
        picker = null;
        removeView(pickOverlay);
        pickOverlay = null;
    }
}
