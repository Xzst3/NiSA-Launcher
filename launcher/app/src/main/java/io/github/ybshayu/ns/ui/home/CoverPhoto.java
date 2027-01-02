package io.github.ybshayu.ns.ui.home;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.ImageView;

/** Only the picture is transformed. Controls and blur stay in screen coordinates. */
final class CoverPhoto extends ImageView {
    private boolean active, foreground;
    private View underlay;
    void underlay(View view) {
        underlay = view;
        updateUnderlay();
    }
    private void updateUnderlay() {
        // An opaque center-crop covers the entire screen, even at the widest point
        // of the pan. Keep the original backdrop for transparent user images.
        if (underlay != null) {
            boolean opaque = foreground && picture != null && !picture.hasAlpha();
            underlay.setVisibility(opaque ? INVISIBLE : VISIBLE);
        }
    }
    private ObjectAnimator pan;
    private Bitmap picture;
    CoverPhoto(Context context) {
        super(context);
        setScaleType(ScaleType.CENTER_CROP);
    }
    void show(Bitmap next) {
        if (picture == next) return;
        stopPan();
        picture = next;
        setImageBitmap(next);
        updateUnderlay();
        sync();
    }
    void running(boolean on, boolean foreground) {
        this.foreground = foreground;
        updateUnderlay();
        active = on;
        sync();
    }
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w,h,ow,oh);
        stopPan();
        sync();
    }
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        sync();
    }
    protected void onDetachedFromWindow() {
        stopPan();
        super.onDetachedFromWindow();
    }
    private void sync() {
        if (!active || picture == null || getWidth() == 0 || !isHardwareAccelerated()) {
            stopPan();
            return;
        }
        if (pan != null) return;
        // Stay within the 2% per-edge overscan at the widest point.
        float dx = Math.min(20f, getWidth() * .0156f);
        pan = ObjectAnimator.ofPropertyValuesHolder(this,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1.04f, 1.12f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1.04f, 1.12f),
                PropertyValuesHolder.ofFloat(View.TRANSLATION_X, -dx, dx));
        pan.setDuration(20000);
        pan.setRepeatMode(ValueAnimator.REVERSE);
        pan.setRepeatCount(ValueAnimator.INFINITE);
        pan.setInterpolator(new AccelerateDecelerateInterpolator());
        pan.start();
    }
    private void stopPan() {
        if (pan == null) return;
        pan.cancel();
        pan = null;
        setScaleX(1);setScaleY(1);setTranslationX(0);
    }
}
