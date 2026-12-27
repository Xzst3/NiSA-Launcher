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
        if (custom == b) return;
        custom = b;
        invalidate();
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
        updateGradient(getHeight());
        invalidate();
    }

    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
        updateGradient(h);
    }

    private void updateGradient(int height) {
        if (topScrim <= .015f || height <= 0) {
            scrimP.setShader(null);
            return;
        }
        int dark=Color.argb(Math.round(255*topScrim),0,0,0);
        scrimP.setShader(new LinearGradient(0,0,0,height*96f/720f,
                new int[]{dark,dark,Color.TRANSPARENT},new float[]{0f,.62f,1f},Shader.TileMode.CLAMP));
    }

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (custom != null && !custom.isRecycled()) drawCustom(canvas, w, h);
        else canvas.drawColor(0xff172945);
        if (scrimP.getShader()!=null) canvas.drawRect(0,0,w,h*96f/720f,scrimP);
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
