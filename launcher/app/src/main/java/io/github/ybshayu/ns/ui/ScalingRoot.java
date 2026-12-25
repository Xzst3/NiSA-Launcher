package io.github.ybshayu.ns.ui;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;

public class ScalingRoot extends FrameLayout {

    /**
     * 设计空间按 UI 规范 §1 定为 1280×720。实车 1920×1080 时缩放恰好 1.5×，
     * 手机上横向铺满、宽度按比例外扩（中间带权重的列吸收多余宽度）。
     */
    public static final float DESIGN_W = 1280f;
    public static final float DESIGN_H = 720f;

    public ScalingRoot(Context c) {
        super(c);
    }

    @Override
    protected void onMeasure(int wms, int hms) {
        int w = MeasureSpec.getSize(wms);
        int h = MeasureSpec.getSize(hms);
        View child = getChildCount() > 0 ? getChildAt(0) : null;
        if (child != null) {
            float scale = Math.max(0.001f, Math.min(w / DESIGN_W, h / DESIGN_H));
            int childW = Math.round(w / scale);
            int childH = Math.round(h / scale);
            child.measure(
                    MeasureSpec.makeMeasureSpec(childW, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(childH, MeasureSpec.EXACTLY));
            child.setPivotX(0);
            child.setPivotY(0);
            child.setScaleX(scale);
            child.setScaleY(scale);
            child.setTranslationX((w - childW * scale) / 2f);
            child.setTranslationY((h - childH * scale) / 2f);
        }
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        View child = getChildCount() > 0 ? getChildAt(0) : null;
        if (child != null) {
            // Must match the width chosen in onMeasure, otherwise children
            // measured against the extended width overflow the layout bounds
            // and the right column slides off screen.
            child.layout(0, 0, child.getMeasuredWidth(), child.getMeasuredHeight());
        }
    }
}
