package io.github.ybshayu.ns.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** Shared center-cropped wallpaper surface for builtin and imported pictures. */
public class WallpaperView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean dynamicWallpaper;

    public boolean isDynamic() { return dynamicWallpaper; }

    public void setDynamic(boolean dynamic) { dynamicWallpaper = dynamic; }

    private Bitmap custom;
    /**
     * v2.7.4：顶栏补黑强度（0~1）。壁纸顶部太亮时由 {@code HomeActivity} 算出来，
     * 保证顶栏那一条的合成亮度 ≤ 118，白字因此永远过 4.5:1。
     */
    private float topScrim;
    private final Paint scrimP = new Paint();
    private final RectF dst = new RectF();

    public WallpaperView(Context c) {
        super(c);
    }

    public void setCustom(Bitmap b) {
        custom = b;
        invalidate();
    }

    public boolean isCustom() {
        return custom != null;
    }

    /**
     * v2.7.4：顶栏那条（设计坐标 y 0~96）压一层黑渐变。
     *
     * <p>这是业界对"文字压在任意图片上"的标准解法（scrim）：**先保证背景够暗，
     * 再用固定的白字**。比"按亮度猜字色"稳得多 —— 猜错的代价是深字糊在深底上。
     *
     * <p>为什么画在壁纸里而不是另加一个 View 层：这台 i.MX6 上多一个全宽图层要多吃一次合成，
     * 换壁纸是低频操作，画在同一个 canvas 上零额外开销（v2.6.5 实测过这条路径可靠）。
     *
     * @param a 0 = 不压；0.55 = 最深的补黑（纯白壁纸也就需要 0.41）
     */
    public void setTopScrim(float a) {
        if (a < 0f) a = 0f;
        if (a > 0.6f) a = 0.6f;
        if (Math.abs(a - topScrim) < 0.005f) return;
        topScrim = a;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (custom != null && !custom.isRecycled()) drawCustom(canvas, w, h);
        else canvas.drawColor(0xff172945);
        if (topScrim > 0.015f && w > 0 && h > 0) {
            /* 顶部 96 设计 px 内保持满强度（顶栏 0~60 + 呼吸位），之后渐隐到 0。
             * 渐变收尾是为了不留一条硬边（v2.6.x 试过硬切，画面上能看到横线）。 */
            float bandH = h * 96f / 720f;
            int full = Math.round(255 * topScrim);
            scrimP.setShader(new LinearGradient(0, 0, 0, bandH,
                    new int[]{Color.argb(full, 0, 0, 0), Color.argb(full, 0, 0, 0),
                            Color.argb(0, 0, 0, 0)},
                    new float[]{0f, 0.62f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, bandH, scrimP);
            scrimP.setShader(null);
        }
    }

    private void drawScrim(Canvas c, int w, int h, float alpha) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.BLACK);
        p.setAlpha((int) (255 * alpha));
        c.drawRect(0, 0, w, h, p);
        p.setAlpha(255);
    }

    /** 用户图片：等比 center-crop 铺满。 */
    private void drawCustom(Canvas c, int w, int h) {
        int bw = custom.getWidth(), bh = custom.getHeight();
        float s = Math.max(w / (float) bw, h / (float) bh);
        float dw = bw * s, dh = bh * s;
        dst.set((w - dw) / 2f, (h - dh) / 2f, (w + dw) / 2f, (h + dh) / 2f);
        p.setShader(null);
        p.setFilterBitmap(true);
        c.drawBitmap(custom, null, dst, p);
        drawScrim(c, w, h, 0.22f);
    }
}
