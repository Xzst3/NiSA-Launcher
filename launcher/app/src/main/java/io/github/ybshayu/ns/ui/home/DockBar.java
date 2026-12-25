package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.ybshayu.ns.ui.IconPaths;
import io.github.ybshayu.ns.ui.IconView;
import io.github.ybshayu.ns.ui.Palette;
import io.github.ybshayu.ns.ui.Ui;

/**
 * Dock（规范 §7）。
 *
 * 左 = 首页圆环 + 导航/应用/壁纸/设置；中 = 专辑图 + 歌名·歌手 + 歌词行 + 三键控制；
 * 内页保留媒体操作，目的地交给导航应用。
 *
 * v1.6.0：Dock 常驻（内页也显示），所以加了"当前页高亮"——点过哪个入口，
 * 那个图标就变强调色，用户随时知道自己在哪一页。高亮由 Activity 的 showPage 驱动。
 */
public class DockBar extends FrameLayout {

    public interface Listener {
        void onMusicToggle();
        void onPrev();
        void onNext();
        void onGoHome();
        void onGoCompany();
        void onSeek(float ratio);
    }

    private final IconView playIcon;
    private final TextView song;
    private final TextView artist;
    private final TextView lyric;
    private final LinearLayout lyricBox;
    private final View progressFill;
    private final FrameLayout progressTrack;
    private final View musicGroup;

    private Listener listener;
    private boolean playing;

    private static final int WRAP = LayoutParams.WRAP_CONTENT;

    public DockBar(Context c) {
        super(c);
        setBackground(Ui.glass(20f, Palette.DOCK_BG, Palette.CARD_BD));
        setPadding(16, 0, 16, 0);

        LinearLayout row = Ui.row(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        /* v2.2.0：首页圆环 + 应用/壁纸/设置 4 个入口整组删除，已搬到顶栏。
         * 歌词区是 weight=1，会自动吸收空出来的宽度，不用手动重排。 */

        /* ---- 音乐：专辑图 + 歌名/歌手 ---- */
        LinearLayout mini = Ui.row(c);
        mini.setGravity(Gravity.CENTER_VERTICAL);
        mini.setPadding(5, 5, 14, 5);
        AlbumView album = new AlbumView(c);
        mini.addView(album, Ui.lp(46, 46));
        LinearLayout mt = Ui.col(c);
        mt.setGravity(Gravity.CENTER_VERTICAL);
        song = Ui.text(c, "未在播放", 14, Palette.TX, true);
        song.setSingleLine(true);
        song.setEllipsize(android.text.TextUtils.TruncateAt.END);
        mt.addView(song);
        artist = Ui.text(c, "", 11, Palette.TX, false);
        artist.setVisibility(GONE);
        artist.setSingleLine(true);
        artist.setEllipsize(android.text.TextUtils.TruncateAt.END);
        mt.addView(artist, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 2, 0, 0));
        mini.addView(mt, Ui.lpm(150, LayoutParams.WRAP_CONTENT, 0, 11, 0, 0, 0));
        row.addView(mini, Ui.lp(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));

        /* ---- 中间歌词 ---- */
        lyricBox = Ui.row(c);
        lyricBox.setGravity(Gravity.CENTER);
        lyricBox.setPadding(16, 0, 16, 0);
        /* v1.9.16：用户反馈歌词太小，15 → 20px（Dock 高 72，单行仍放得下）。 */
        lyric = Ui.text(c, "", 20, Palette.LYRIC, false);
        lyric.setSingleLine(true);
        lyric.setEllipsize(android.text.TextUtils.TruncateAt.END);
        lyricBox.addView(lyric);
        row.addView(lyricBox, Ui.lp(0, LayoutParams.MATCH_PARENT, 1f));

        /* ---- 音乐控制 ---- */
        musicGroup = Ui.row(c);
        ((LinearLayout) musicGroup).setGravity(Gravity.CENTER_VERTICAL);

        IconView prev = Ui.icon(c, IconPaths.PREV, 20, Palette.TX);
        prev.setAlpha(0.9f);
        prev.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (listener != null) listener.onPrev();
            }
        });
        ((LinearLayout) musicGroup).addView(prev, Ui.lp(24, 24));

        FrameLayout playBtn = Ui.frame(c);
        playIcon = Ui.iconFill(c, IconPaths.PLAY, 22, Palette.TX);
        playBtn.addView(playIcon, Ui.flGravity(22, 22, Gravity.CENTER));
        playBtn.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (listener != null) listener.onMusicToggle();
            }
        });
        ((LinearLayout) musicGroup).addView(playBtn, Ui.lpm(34, 34, 0, 12, 0, 0, 0));

        IconView next = Ui.icon(c, IconPaths.NEXT, 20, Palette.TX);
        next.setAlpha(0.9f);
        next.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (listener != null) listener.onNext();
            }
        });
        ((LinearLayout) musicGroup).addView(next, Ui.lpm(24, 24, 0, 12, 0, 0, 0));
        row.addView(musicGroup, Ui.lp(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));

        /* ---- 顶部进度线 ---- */
        progressTrack = Ui.frame(c);
        progressTrack.setBackgroundColor(0x1AFFFFFF);
        progressFill = new View(c);
        progressFill.setBackground(Ui.glass(2f, 0xFF7CC4FF, 0));
        progressTrack.addView(progressFill, new LayoutParams(0, LayoutParams.MATCH_PARENT));
        progressTrack.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (listener != null && v.getWidth() > 0) {
                    listener.onSeek(Math.max(0f, Math.min(1f, lastX / v.getWidth())));
                }
            }
        });
        addView(progressTrack, Ui.flpm(LayoutParams.MATCH_PARENT, 3, Gravity.TOP, 22, 0, 22, 0));
    }

    private float lastX;

    public void setListener(Listener l) {
        listener = l;
    }

    /** v2.2.0：页面高亮已搬到顶栏，DockBar 不再维护 activeIndex。 */

    public void setMusic(String title, String artistName, boolean isPlaying) {
        String t = title == null || title.length() == 0 ? "未在播放" : title;
        String a = artistName == null ? "" : artistName;
        // refresh 是每秒跑一次的，值没变就别重设（TextView.setText + 图标重解析在车机上都是白费）
        if (t.equals(song.getText().toString()) && a.equals(artist.getText().toString())
                && isPlaying == playing) {
            return;
        }
        playing = isPlaying;
        song.setText(t);
        artist.setText(a);
        artist.setVisibility(a.length()==0 ? GONE : VISIBLE);
        playIcon.setPath(isPlaying ? IconPaths.PAUSE : IconPaths.PLAY,
                IconPaths.VB, IconPaths.VB, isPlaying ? IconPaths.STROKE : 0f);
        playIcon.setFillMode(!isPlaying);
        playIcon.setColor(Palette.TX);
    }

    public void setLyric(String line) {
        String s = line == null ? "" : line;
        if (s.equals(lyric.getText().toString())) return;
        lyric.setText(s);
    }

    public void setProgress(float ratio) {
        /* v2.8.0：传负数表示「这个音源没有进度」（FM），整条隐藏，
         * 而不是留一条空槽在底下看着像坏了。 */
        if (ratio < 0) {
            if (progressTrack.getVisibility() != GONE) progressTrack.setVisibility(GONE);
            return;
        }
        if (progressTrack.getVisibility() != VISIBLE) progressTrack.setVisibility(VISIBLE);
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) progressFill.getLayoutParams();
        int w = progressTrack.getWidth();
        p.width = (int) (w * Math.max(0f, Math.min(1f, ratio)));
        progressFill.setLayoutParams(p);
    }

    public void setMusicConnected(boolean connected) {
        musicGroup.setVisibility(connected ? VISIBLE : GONE);
        if (!connected) progressTrack.setVisibility(GONE);
    }

    /** 记下点击位置用于进度跳转。 */
    @Override
    public boolean onInterceptTouchEvent(android.view.MotionEvent ev) {
        lastX = ev.getX();
        return super.onInterceptTouchEvent(ev);
    }

    /** 专辑图占位：没有真实封面时画一块渐变（原型同款）。 */
    private static class AlbumView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        AlbumView(Context c) {
            super(c);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            r.set(0, 0, w, h);
            p.setShader(new LinearGradient(0, 0, w, h,
                    new int[]{0xFF1D3A5F, 0xFF4C1D95, 0xFF9F7AEA},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(r, 12, 12, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2f);
            p.setColor(0x40FFFFFF);
            float cx = w / 2f, cy = h / 2f;
            canvas.drawCircle(cx, cy, w * 0.21f, p);
            p.setColor(0x2EFFFFFF);
            canvas.drawCircle(cx, cy, w * 0.34f, p);
            p.setStyle(Paint.Style.FILL);
        }
    }
}
