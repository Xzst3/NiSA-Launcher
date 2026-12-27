package io.github.ybshayu.ns.ui.page;

import android.content.Context;
import io.github.ybshayu.ns.ui.home.StatusBar;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.ybshayu.ns.ui.Palette;
import io.github.ybshayu.ns.ui.Ui;

/** Secondary pages share the status bar and reserve the same top inset. */
public abstract class Page extends FrameLayout {
    public interface Host {
        void toast(String msg);
        android.view.ViewGroup overlayHost();
    }

    protected final LinearLayout body;
    protected Host host;

    protected Page(Context c) {
        super(c);
        setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xb00e1e35, 0xf0091628}));
        body = Ui.col(c);
        addView(body, Ui.flpm(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT,
                Gravity.FILL, 24, StatusBar.HEIGHT + 14, 24, 22));
    }

    public void setHost(Host host) { this.host = host; }
    public abstract boolean hasOverlay();
    public abstract boolean closeTop();
    public abstract void dismissOverlays();

    /** 面板（内页里的玻璃卡）。 */
    protected FrameLayout panel(Context c) {
        FrameLayout f = Ui.frame(c);
        if(this instanceof SettingsPage || this instanceof WallpaperPage){
            GradientDrawable pane=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{0xe332465f,0xdb243751,0xd816263c});
            pane.setCornerRadius(22);f.setBackground(pane);
        }else{
            f.setTag(Ui.TAG_CARD);
            f.setBackground(Ui.glass(20f, Palette.card(), Palette.CARD_BD));
        }
        f.setPadding(20, 18, 20, 18);
        return f;
    }

    /** 面板小标题。 */
    protected TextView panelTitle(Context c, String s) {
        boolean large=this instanceof SettingsPage || this instanceof WallpaperPage;
        TextView t = Ui.text(c, s, large?23:14, Palette.TX, true);
        if(!large)t.setAlpha(0.6f);
        return t;
    }

    /** 开关。 */
    protected View toggle(Context c, boolean on, View.OnClickListener l) {
        final FrameLayout sw = Ui.frame(c);
        sw.setBackground(Ui.glass(13f, on ? Palette.GRN : 0x28FFFFFF, 0));
        final View knob = new View(c);
        knob.setBackground(Ui.oval(0xFFFFFFFF, 0));
        sw.addView(knob, Ui.flpm(20, 20, Gravity.START | Gravity.CENTER_VERTICAL, 3, 0, 0, 0));
        sw.setTag(on);
        if (l != null) sw.setOnClickListener(l);
        return sw;
    }

    /** 刷新开关外观。 */
    public static void setToggleState(View sw, boolean on) {
        sw.setBackground(Ui.glass(13f, on ? Palette.GRN : 0x28FFFFFF, 0));
        View knob = ((FrameLayout) sw).getChildAt(0);
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) knob.getLayoutParams();
        p.gravity = (on ? Gravity.END : Gravity.START) | Gravity.CENTER_VERTICAL;
        p.leftMargin = on ? 0 : 3;
        p.rightMargin = on ? 3 : 0;
        knob.setLayoutParams(p);
        sw.setTag(on);
    }

    public static boolean toggleOn(View sw) {
        Object t = sw.getTag();
        return t instanceof Boolean && (Boolean) t;
    }

}
