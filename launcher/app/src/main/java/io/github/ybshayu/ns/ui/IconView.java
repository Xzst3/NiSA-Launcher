package io.github.ybshayu.ns.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

public class IconView extends View {

    private final Path path = new Path();
    private final Path scaled = new Path();
    private final android.graphics.Matrix matrix = new android.graphics.Matrix();
    private boolean recalc = true;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float vw, vh, strokeW;

    public IconView(Context c, String d, float vw, float vh, float strokeW) {
        super(c);
        if (d != null) {
            path.set(PathParser.parse(d));
        }
        this.vw = vw;
        this.vh = vh;
        this.strokeW = strokeW;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(0xFF000000);
    }

    public void setPath(String d, float viewW, float viewH, float stroke) {
        path.set(PathParser.parse(d));
        this.vw = viewW;
        this.vh = viewH;
        this.strokeW = stroke;
        recalc = true;
        invalidate();
    }

    public void setFillMode(boolean fill) {
        paint.setStyle(fill ? Paint.Style.FILL : Paint.Style.STROKE);
        invalidate();
    }

    public void setColor(int color) {
        paint.setColor(color);
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w,int h,int oldw,int oldh) {
        super.onSizeChanged(w,h,oldw,oldh);
        recalc = true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (vw <= 0 || vh <= 0) return;
        if (recalc) {
            float s = Math.min(getWidth()/vw, getHeight()/vh);
            matrix.setScale(2*s,2*s);
            matrix.postTranslate(getWidth()-vw*s,getHeight()-vh*s);
            path.transform(matrix,scaled);
            paint.setStrokeWidth(strokeW*2*s);
            recalc=false;
        }
        canvas.save();
        canvas.scale(.5f,.5f);
        canvas.drawPath(scaled,paint);
        canvas.restore();
    }
}
