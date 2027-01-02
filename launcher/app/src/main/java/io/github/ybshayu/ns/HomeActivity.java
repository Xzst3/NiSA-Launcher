package io.github.ybshayu.ns;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.AsyncTask;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

import io.github.ybshayu.ns.data.AppRepo;
import io.github.ybshayu.ns.data.BuiltinWallpaper;
import io.github.ybshayu.ns.data.DataHub;
import io.github.ybshayu.ns.data.UiUpdates;
import io.github.ybshayu.ns.data.Prefs;
import io.github.ybshayu.ns.data.RkPlatform;
import io.github.ybshayu.ns.data.DynamicWallpaperStore;
import io.github.ybshayu.ns.ui.DynamicWallpaperView;
import io.github.ybshayu.ns.ui.Palette;
import io.github.ybshayu.ns.ui.ScalingRoot;
import io.github.ybshayu.ns.ui.Ui;
import io.github.ybshayu.ns.ui.WallpaperView;
import io.github.ybshayu.ns.ui.home.StatusBar;
import io.github.ybshayu.ns.diag.FlightLog;
import io.github.ybshayu.ns.ui.home.HomeScreen;
import io.github.ybshayu.ns.ui.home.LauncherStage;
import io.github.ybshayu.ns.ui.page.AppsPage;
import io.github.ybshayu.ns.ui.page.Page;
import io.github.ybshayu.ns.ui.page.SettingsPage;
import io.github.ybshayu.ns.ui.page.WallpaperPage;

import java.util.Calendar;

/**
 * NiSA桌面（UI设计规范 v1.0 实现）。
 *
 * 一棵 Activity：ScalingRoot 把 1280×720 设计空间缩放到实屏，
 * stage 里依次是壁纸 → 主页 → 内页 → 悬浮窗 → toast。
 * DataHub 汇总系统、导航、天气与音乐数据。
 */
public class HomeActivity extends Activity implements UiUpdates.Listener, DataHub.CarListener {

    /* 内页索引 */
    private static final int PAGE_APPS = 0;
    private static final int PAGE_WALLPAPER = 1;
    static final int PAGE_SETTINGS = 2;
    private static final int PAGE_COUNT = 3;

    DataHub hub;
    private Prefs prefs;
    private AppRepo appRepo;

    private ScalingRoot scalingRoot;
    LauncherStage stage;
    private WallpaperView wallpaper;
    private DynamicWallpaperView dynamicWallpaper;
    private boolean wallpaperResumed;
    private boolean leftForApp;
    private boolean screenBlank;
    private float savedBrightness;
    private int savedSystemUi;
    HomeScreen home;
    private StatusBar statusBar;
    private TextView toast;
    /* v1.0.2 规范第 1 项：卡片主页两侧上滑弹出的四应用快捷面板（挂 stage，toast 之下）。 */
    private io.github.ybshayu.ns.ui.home.QuickPanel quickPanel;

    // The wallpaper already has a 22% black overlay. Only dim the top band
    // further when the resulting contrast would be too low for white icons.
    private static final double SCRIM_TARGET_V = 118.0;
    /** 自定义壁纸在 WallpaperView.drawCustom() 里叠的全局压暗。 */
    private static final double CUSTOM_SCRIM = 0.78;
    /** 顶栏补黑的强度上限（再深就明显发黑了）。 */
    private static final double SCRIM_MAX = 0.55;

    private final Page[] pages = new Page[PAGE_COUNT];
    private int current = -1;

    private final Handler main = new Handler(Looper.getMainLooper());


    // An explicit launch from any shortcut must suppress boot-time reassertion.
    private long lastUserJumpMs;

    /* v2.1.0：开机后把桌面拉回前台（车机自己的高德自启动会抢焦点）。 */
    private final Runnable bootReassertTask = new Runnable() {
        public void run() {
            bringToFront();
        }
    };

    /* v1.9.29：性能观测（只有飞行日志开启时才会落盘）。 */
    private FlightLog flightLog;
    private long perfLastLog, perfCount, perfSum, perfMax;

    private AsyncTask<Void, Void, Bitmap> wallpaperTask;
    private String requestedWallpaper, shownWallpaper;
    private boolean wallpaperNight;
    private View navDimLayer;
    private boolean navDimShown;

    // Keep a manual override until an actual change in vehicle lighting.
    private Boolean manualNight;
    private int lastLightsForManual = Integer.MIN_VALUE;

    private long clockMinute = -1;
    private final Runnable tick = new Runnable() {
        public void run() {
            if (!wallpaperResumed || screenBlank) return;
            hub.checkPlayer();
            int fields = UiUpdates.ROAD | UiUpdates.STATUS;
            if (System.currentTimeMillis() / 60000L != clockMinute) {
                updateClock();
                if (wallpaperNight != effectiveNight()) applyWallpaper();
                fields |= UiUpdates.WEATHER;
            }
            if (current < 0 && home.playbackChanged()) fields |= UiUpdates.MUSIC;
            refresh(fields);
            main.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        hub = DataHub.get(this);
        flightLog = FlightLog.get(getApplicationContext());
        prefs = hub.prefs();
        hub.start();

        /* 应用仓库：PackageManager 动态查询 + 安装/卸载广播同步 */
        appRepo = new AppRepo(this);
        appRepo.start();

        /* 保活服务：把进程优先级抬到前台级，防低内存车机 LMK 杀桌面 */
        try {
            startService(new Intent(this, io.github.ybshayu.ns.data.KeepAliveService.class));
        } catch (Throwable ignored) {
        }

        buildUi();
        /* v2.2.0：冷启动也要刷一次顶栏主题。上次停在极简页时
         * setPage(..., false) 不触发 onPageChanged，浅底白字会看不见。 */
        updateTopbarTheme();

        lastLightsForManual = hub.lights();

        /* 用户自定义配色：默认全 0，等于规范原样 */
        Palette.loadUserColors(prefs.getUserColors());

        applyWallpaper();
        io.github.ybshayu.ns.data.WallpaperStore.rescueLegacy(getApplicationContext(), prefs, new Runnable() {
            public void run() {
                if (isFinishing() || destroyed) return;
                if (pages[PAGE_WALLPAPER] != null) ((WallpaperPage) pages[PAGE_WALLPAPER]).rebuild();
                applyWallpaper();
            }
        });
        showPage(-1);
        updateClock();
        applyColors();

        /* v2.1.0：开机窗口内把桌面拉回前台。实车 2026-10-20 反馈：开机后桌面出来一下，
         * 车机自己的高德自启动又盖上来，必须手动按 Home。这里在 8/20/35 秒各复位一次。 */
        boolean bootWindow = (getIntent() != null
                && getIntent().getBooleanExtra("fromBoot", false))
                || SystemClock.elapsedRealtime() < 60000;
        // rkpx3 can display an OEM surface before reporting it to Android.
        // Let the selected HOME handler run naturally. Never race it with timers.
        if (bootWindow && !RkPlatform.factoryBoot()) {
            main.postDelayed(bootReassertTask, 8000);
            main.postDelayed(bootReassertTask, 20000);
            main.postDelayed(bootReassertTask, 35000);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent == null) return;
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            setScreenBlank(false);
            home.dismissMenu();
            openDesktop();
        }
    }

    private void hideSystemBar() {
        View decor=getWindow().getDecorView();
        int flags=decor.getSystemUiVisibility();
        int full=flags | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE;
        if(flags!=full)decor.setSystemUiVisibility(full);
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if(focused)hideSystemBar();
        else setScreenBlank(false);
    }

    // This is a window-local blackout. Never write system brightness or suspend the device.
    private void setScreenBlank(boolean blank) {
        if (screenBlank == blank || (blank && (!wallpaperResumed || !hasWindowFocus() || hub.carBusy()))) return;
        screenBlank = blank;
        swipe.cancel();
        swipeConsumed = false;
        Window window = getWindow();
        WindowManager.LayoutParams attrs = window.getAttributes();
        View decor = window.getDecorView();
        if (blank) {
            savedBrightness = attrs.screenBrightness;
            savedSystemUi = decor.getSystemUiVisibility();
            scalingRoot.setBackgroundColor(0xff000000);
            stage.setVisibility(View.INVISIBLE);
            if (android.os.Build.VERSION.SDK_INT >= 19) {
                decor.setSystemUiVisibility(savedSystemUi | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            }
        } else {
            decor.setSystemUiVisibility(savedSystemUi);
            stage.setVisibility(View.VISIBLE);
            scalingRoot.setBackground(null);
        }
        attrs.screenBrightness = blank ? WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF : savedBrightness;
        window.setAttributes(attrs);
        home.running(!blank && wallpaperResumed && current < 0 && !hub.carBusy());
        updateWallpaperPlayback();
        bindUi();
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        userLeftDesktop();
    }

    private void userLeftDesktop() {
        lastUserJumpMs = SystemClock.elapsedRealtime();
        main.removeCallbacks(bootReassertTask);
        leftForApp = true;
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemBar();
        swipe.cancel();
        swipeConsumed = false;
        // Close the full-screen player before the first resumed frame. A focus change
        // or ordinary pause alone (e.g. a system dialog) must not dismiss it.
        if (leftForApp) {
            leftForApp = false;
            home.closePlayer();
        }
        wallpaperResumed = true;
        hub.observeCar(this);
        onCarAvailabilityChanged();
    }

    @Override public void onCarAvailabilityChanged() {
        if (!wallpaperResumed || destroyed) return;
        if (hub.carBusy() && screenBlank) {
            setScreenBlank(false);
            return;
        }
        home.running(current < 0 && !screenBlank && !hub.carBusy());
        updateWallpaperPlayback();
        bindUi();
    }

    private void bindUi() {
        main.removeCallbacks(tick);
        if (screenBlank || !wallpaperResumed || hub.carBusy()) {
            hub.pauseUi(this);
            return;
        }
        hub.resumeUi(this);
        if (requestedWallpaper == null || wallpaperNight != effectiveNight()) applyWallpaper();
        updateClock();
        onDataChanged(UiUpdates.ALL);
        main.postDelayed(tick, 1000);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (stage != null) stage.clearTransfer();
        swipe.cancel();
        swipeConsumed = false;
        wallpaperResumed = false;
        hub.unobserveCar(this);
        heldMediaKey=0;
        setScreenBlank(false);
        home.running(false);
        updateWallpaperPlayback();
        bindUi();
    }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (appRepo != null) appRepo.trimMemory(level);
        if (level >= TRIM_MEMORY_RUNNING_LOW) {
            if (home != null) home.releaseIdleImages();
            if (pages[PAGE_WALLPAPER] != null) WallpaperPage.trimMemory();
        }
    }

    private boolean destroyed;

    @Override
    protected void onDestroy() {
        destroyed = true;
        if (wallpaperTask != null) {
            wallpaperTask.cancel(false);
            wallpaperTask = null;
        }
        if (dynamicWallpaper != null) dynamicWallpaper.setVideo("");
        if (hub != null) {hub.unobserveCar(this);hub.pauseUi(this);}
        if (appRepo != null) appRepo.stop();
        main.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    /* ================= UI 搭建 ================= */

    private void buildUi() {
        scalingRoot = new ScalingRoot(this);
        setContentView(scalingRoot);

        stage = new LauncherStage(this);
        scalingRoot.addView(stage, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        /* 壁纸铺底 */
        wallpaper = new WallpaperView(this);
        stage.addView(wallpaper, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        dynamicWallpaper = new DynamicWallpaperView(this);
        dynamicWallpaper.setListener(new DynamicWallpaperView.Listener() {
            public void onPlaybackError() {
                toast("动态壁纸暂时无法播放，已显示静态封面");
            }
        });
        stage.addView(dynamicWallpaper, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        /* v2.6.0：壁纸之上、所有内容之下的两层（业界 scrim 的标准放法）：
         *  navDimLayer —— 导航中压暗 30%（设置页开关控制）。
         *  （死区提亮不在这里，画在 WallpaperView 内部，少一个合成图层。）
         * 都是 setClickable(false)，不会吞掉卡片/内页的点击。 */
        navDimLayer = new View(this);
        navDimLayer.setBackgroundColor(0x4D000000);     // 黑 30%
        navDimLayer.setClickable(false);
        navDimLayer.setFocusable(false);
        navDimLayer.setVisibility(View.GONE);
        stage.addView(navDimLayer, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        /* 主页。v2.2.0：顶栏实例由这里创建并挂到 stage，HomeScreen 只持引用刷数据。 */
        statusBar = new StatusBar(this);
        home = new HomeScreen(this, appRepo, prefs, statusBar);
        // 恢复上次选的布局（卡片式 / 信息页）
        stage.bind(home, new Runnable() {
            public void run() { showPage(-1); }
        });
        home.setPage(prefs.getHomePage(), false);
        home.setListener(new HomeScreen.Listener() {
            public void onToggleDayNight() {
                toggleDayNight();   // 顶栏昼夜图标 / 极简卡品牌点击
            }

            public void onHomeLockChanged(boolean locked) {
                refreshHomeLockDesc();
                toast(locked ? "主页已锁定" : "主页已解锁");
            }

            public void onBlankScreen() {
                setScreenBlank(true);
            }

            public void onOpenHome() {
                openDesktop();
            }

            public void onSwitchHomeLayout() {
                if (current >= 0) showPage(-1);   // 在内页就先回桌面
                home.togglePage();                // 三套主页循环
            }

            public void onPickCover() {
                showPage(PAGE_WALLPAPER);
                ((WallpaperPage) pages[PAGE_WALLPAPER]).pickCover();
            }

            public void onOpenApps() {
                showPage(PAGE_APPS);
            }

            public void onOpenWallpaper() {
                showPage(PAGE_WALLPAPER);
            }

            public void onOpenSettings() {
                showPage(PAGE_SETTINGS);
            }

            public void onOpenApp(String pkg, String label) {
                launchPkg(pkg, label);
            }

            public void onMusicToggle() {
                hub.musicPlayPause(home.idlePowerampTarget());
                refresh();
            }

            public void onMusicPrev() {
                hub.musicPrev(home.idlePowerampTarget());
            }

            public void onMusicNext() {
                hub.musicNext(home.idlePowerampTarget());
            }

            public void onSeek(float ratio) {
                DataHub.Music m = hub.now;
                if (m.durationMs > 0) {
                    long pos = (long) (ratio * m.durationMs);
                    hub.seekTo(pos);
                    refresh();
                }
            }

            public void onWeatherRefresh() {
                refreshWeather(true);
            }

            public boolean onToggle(int which, boolean on, Runnable rejected) {
                return onConnToggle(which, on, rejected);
            }

            public void onPageChanged(int index) {
                prefs.setHomePage(index);
                updateWallpaperPlayback();
                /* v1.0.2：面板只属于卡片页；主页间切换（顶栏长按等路径）也收起 */
                if (quickPanel != null && quickPanel.isShowing()) quickPanel.dismiss();
                updateTopbarTheme();
                /* v1.0.2 第 6 项：设置页锁定行的副文字跟随当前主页。 */
                refreshHomeLockDesc();
                /* v1.9.29：切页不再弹 toast。立即刷新，目标页第一帧就是完整数据。 */
                updateClock();
                refresh();
            }
        });
        stage.addView(home, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        stage.addView(statusBar, Ui.flpm(FrameLayout.LayoutParams.MATCH_PARENT, StatusBar.HEIGHT,
                Gravity.TOP, 0, 0, 0, 0));

        quickPanel = new io.github.ybshayu.ns.ui.home.QuickPanel(this, appRepo, prefs);
        quickPanel.setListener(new io.github.ybshayu.ns.ui.home.QuickPanel.Listener() {
            public void onQuickApp(String pkg, String label) {
                launchPkg(pkg, label);
            }

            public void onQuickPick(int slot) {
                quickPanel.openPick(slot);
            }
        });
        stage.addView(quickPanel, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        home.attachControls(stage);
        /* toast */
        toast = Ui.shadowText(this, "", 15, Palette.TX, false);
        toast.setBackground(Ui.glass(13f, 0xEB080A0F, 0x28FFFFFF));
        toast.setPadding(24, 11, 24, 11);
        toast.setAlpha(0f);
        toast.setVisibility(View.GONE);
        stage.addView(toast, Ui.flpm(FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM, 0, 0, 0, 200));
    }

    private final Page.Host pageHost = new Page.Host() {
        public void toast(String msg) { HomeActivity.this.toast(msg); }
        public android.view.ViewGroup overlayHost() { return stage; }
    };

    // Construct each secondary screen once, below the shared status and control layers.
    Page ensurePage(int index) {
        if (pages[index] != null) return pages[index];
        Page page;
        switch (index) {
            case PAGE_APPS: page = createAppsPage(); break;
            case PAGE_WALLPAPER: page = createWallpaperPage(); break;
            case PAGE_SETTINGS: page = createSettingsPage(); break;
            default: throw new IllegalArgumentException("Unknown page " + index);
        }
        pages[index] = page;
        page.setHost(pageHost);
        page.setVisibility(View.GONE);
        Ui.retintText(page, Palette.TX, Palette.pageTxt());
        Ui.retintCards(page, Palette.card(), Palette.CARD_BD);
        stage.addView(page, stage.indexOfChild(statusBar),
                new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT));
        if (index == PAGE_SETTINGS) refreshHomeLockDesc();
        return page;
    }

    private AppsPage createAppsPage() {
        AppsPage ap = new AppsPage(this, appRepo, prefs, home.windowGlass());
        home.attachDrawer(ap);
        ap.setListener(new AppsPage.Listener() {
            public void onDrawerDrag(String pkg) { stage.drawerDrag(pkg); }

            public void onApp(String pkg, String label) {
                launchPkg(pkg, label);
            }

            public void onFavChanged() {
                home.refreshApps();
            }
        });
        return ap;
    }

    private WallpaperPage createWallpaperPage() {
        WallpaperPage wp = new WallpaperPage(this);
        wp.bind(prefs);
        wp.setListener(new WallpaperPage.Listener() {
            public void onCoverPicked(String path) {
                home.setCover(path);
                showPage(-1);
            }
            public void onWallpaperChanged() {
                applyWallpaper();
            }

            public void onModeChanged(int mode) {
                manualNight = null;
                applyWallpaper();
            }

            public void toast(String msg) {
                HomeActivity.this.toast(msg);
            }
        });
        return wp;
    }

    private SettingsPage createSettingsPage() {
        SettingsPage stp = new SettingsPage(this);
        stp.bind(prefs);
        stp.setListener(new SettingsPage.Listener() {
            public void onColorsChanged() {
                applyColors();
            }

            public void onNavDimChanged() {
                applyNavDim();
            }

            /** v1.0.2 第 6 项：主页锁定开关变化即刻生效。 */
            public void onHomeLockChanged() {
                refreshHomeLockDesc();
            }

            public void onOpenPage(int which) {
                switch (which) {
                    case 4:
                        showPage(-1);
                        home.coverWallpaperMenu();
                        break;
                    case 3:
                        showPage(-1);
                        home.modes();
                        break;
                    case 2:
                        showPage(PAGE_WALLPAPER);
                        break;
                    default:
                        toast("NiSA桌面 · " + LauncherApp.versionName(HomeActivity.this));
                        break;
                }
            }

            public void onWeatherCity(int adcode, String name) {
                if (hub.weather() == null) return;
                hub.weather().setManualCity(adcode, name);
                toast(adcode == 0 ? "天气城市：按 IP 估算" : "天气城市：" + name);
            }

            public void onWeatherRefresh() {
                refreshWeather(true);
            }

            public void toast(String msg) {
                HomeActivity.this.toast(msg);
            }
        });
        return stp;
    }

    private void openDesktop() {
        leftForApp = false;
        home.closePlayer();
        showPage(-1);
    }

    void showPage(int index) {
        if (home != null && index >= 0) home.dismissMenu();
        if (index >= 0) ensurePage(index);
        Page previous = current < 0 ? null : pages[current];
        current = index;
        /* 快捷面板只属于首页：进内页/回首页都收起，scrim 不残留挡触摸 */
        if (quickPanel != null && quickPanel.isShowing()) quickPanel.dismiss();
        for (int i = 0; i < pages.length; i++) {
            if (pages[i] != null) pages[i].setVisibility(i == index ? View.VISIBLE : View.GONE);
        }
        home.setVisibility(index < 0 ? View.VISIBLE : View.GONE);
        home.running(index < 0 && wallpaperResumed && !screenBlank && !hub.carBusy());
        updateWallpaperPlayback();
        /* v2.2.0：顶栏页面高亮 + 极简页浅底适配。 */
        updateTopbarTheme();
        if (previous != null && (index < 0 || previous != pages[index])) previous.dismissOverlays();
        if (index >= 0 && toast != null) toast.bringToFront();
        refresh();
    }

    /** Sample the top tenth only, once on the decoding thread. */
    private static double topBandV(Bitmap bmp) {
        if (bmp == null || bmp.getWidth() <= 0 || bmp.getHeight() <= 0) return 0;
        int w = bmp.getWidth(), h = bmp.getHeight();
        int bandH = Math.max(1, (int) (h * 72f / 720f));
        int stepX = Math.max(1, w / 64), stepY = Math.max(1, bandH / 8);
        double[] vals = new double[800];
        int n = 0;
        for (int y = 0; y < bandH && n < vals.length; y += stepY) {
            for (int x = 0; x < w && n < vals.length; x += stepX) {
                int c = bmp.getPixel(x, y);
                /* 直接用 sRGB 加权亮度：Android 的 alpha 混合就是在 sRGB 空间做的，
                 * 用这里算出的值去推"压暗后还剩多少"和实际合成结果一致。 */
                vals[n++] = 0.2126 * ((c >> 16) & 0xFF)
                        + 0.7152 * ((c >> 8) & 0xFF)
                        + 0.0722 * (c & 0xFF);
            }
        }
        if (n == 0) return 0;
        java.util.Arrays.sort(vals, 0, n);
        int idx = (int) (n * 0.95);
        if (idx >= n) idx = n - 1;
        return vals[idx];
    }

    private void applyNavDim() {
        if (navDimLayer == null) return;
        boolean want = hub != null && hub.navigating() && prefs != null && prefs.getNavDim();
        if (want == navDimShown) return;
        navDimShown = want;
        navDimLayer.animate().cancel();
        if (want) {
            navDimLayer.setVisibility(View.VISIBLE);
            navDimLayer.setAlpha(0f);
            navDimLayer.animate().alpha(1f).setDuration(280).start();
        } else {
            navDimLayer.animate().alpha(0f).setDuration(280)
                    .withEndAction(new Runnable() {
                        public void run() {
                            if (!navDimShown) navDimLayer.setVisibility(View.GONE);
                        }
                    }).start();
        }
    }

    void updateTopbarTheme() {
        if (statusBar == null) return;
        statusBar.setActive(current);
        // 首页由 HomeScreen 绘制顶栏，封面保持全屏。
        statusBar.setVisibility(current < 0 ? View.GONE : View.VISIBLE);
        statusBar.setNight(effectiveNight());
    }

    /* ================= 数据刷新 ================= */

    @Override public void onDataChanged(int fields) {
        if (screenBlank || !wallpaperResumed) return;
        if ((fields & UiUpdates.ROAD) != 0 && hub.lights() != lastLightsForManual) {
            lastLightsForManual = hub.lights();
            manualNight = null;
            applyWallpaper();
        }
        refresh(fields);
    }

    /** Never interrupt an app the user has just opened. */
    private void bringToFront() {
        if (wallpaperResumed || (lastUserJumpMs > 0 && SystemClock.elapsedRealtime() - lastUserJumpMs < 90000)) return;
        try {
            android.app.ActivityManager am = (android.app.ActivityManager)
                    getSystemService(ACTIVITY_SERVICE);
            if (am != null) {
                am.moveTaskToFront(getTaskId(), 0);
                return;
            }
        } catch (Throwable ignored) {
        }
        try {
            Intent i = new Intent(this, HomeActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(i);
        } catch (Throwable ignored) {
        }
    }

    void refresh() { refresh(UiUpdates.ALL); }

    private void refresh(int fields) {
        if (screenBlank || home == null) return;
        boolean measure = flightLog.isLogEnabled();
        long t0 = measure ? SystemClock.elapsedRealtime() : 0;
        home.refresh(fields);
        if ((fields & UiUpdates.ROAD) != 0) {
            applyNavDim();
            if(current==PAGE_SETTINGS&&pages[PAGE_SETTINGS]!=null)
                ((SettingsPage)pages[PAGE_SETTINGS]).refreshBrake(hub);
        }

        if ((fields & UiUpdates.WEATHER) != 0 && current == PAGE_SETTINGS && pages[PAGE_SETTINGS] != null) {
            ((SettingsPage) pages[PAGE_SETTINGS]).setWeatherState(weatherStateText());
        }

        if (!measure) {
            if (perfCount != 0) perfLastLog = perfCount = perfSum = perfMax = 0;
            return;
        }
        long now = SystemClock.elapsedRealtime();
        long dt = now - t0;
        perfCount++;
        perfSum += dt;
        if (dt > perfMax) perfMax = dt;
        if (perfLastLog == 0) perfLastLog = now;
        if (now - perfLastLog >= 60000) {
            hub.logPublic("PERF", "refresh " + perfCount + " 次 · 平均 "
                    + (perfCount > 0 ? perfSum / perfCount : 0) + "ms · 最大 " + perfMax + "ms");
            perfLastLog = now;
            perfCount = 0;
            perfSum = 0;
            perfMax = 0;
        }
    }

    /** 设置页天气行的副标题：城市 + 数据状态。 */
    private String weatherStateText() {
        DataHub.Weather w = hub.weather;
        String city = w.usable() ? w.city : "";
        String head = prefs.getWeatherManualAdcode() > 0
                ? "手动 · " + prefs.getWeatherManualName()
                : (city.length() > 0 ? "IP 估算 · " + city : "按 IP 估算");
        if (w.usable()) {
            if (!w.ageLabel().isEmpty()) return head + " · " + w.temp + "° " + w.text + " · " + w.ageLabel();
            String t = w.reportTime != null && w.reportTime.length() >= 16
                    ? w.reportTime.substring(11, 16) : "";
            return head + " · " + w.temp + "° " + w.text + (t.length() > 0 ? " · " + t + " 更新" : "");
        }
        if (w.loading) return head + " · 获取中…";
        return head + " · 暂无数据（点开可手动选城市）";
    }

    /** 手动刷天气（出行卡点提示 / 设置页按钮）。 */
    private void refreshWeather(boolean toastResult) {
        if (hub.weather() == null) return;
        hub.weather().refreshNow(toastResult ? new io.github.ybshayu.ns.data.WeatherProvider.Done() {
            public void onDone(boolean ok, String msg) {
                refresh();
                toast(msg);
            }
        } : null);
    }

    private void updateClock() {
        Calendar c = Calendar.getInstance();
        clockMinute = c.getTimeInMillis() / 60000L;
        String hhmm = pad(c.get(Calendar.HOUR_OF_DAY)) + ":" + pad(c.get(Calendar.MINUTE));
        home.updateClock(hhmm, dateOnlyOf(c), weekOf(c));
    }

    /** 只取"10月14日"——信息页式主页的日期行不带星期（星期已在前一行）。 */
    private static String dateOnlyOf(Calendar c) {
        return (c.get(Calendar.MONTH) + 1) + "月" + c.get(Calendar.DAY_OF_MONTH) + "日";
    }

    /** 只取"周三"。 */
    private static String weekOf(Calendar c) {
        String[] W = {"日", "一", "二", "三", "四", "五", "六"};
        return "周" + W[c.get(Calendar.DAY_OF_WEEK) - 1];
    }

    private static String pad(int n) {
        return n < 10 ? "0" + n : String.valueOf(n);
    }

    /* ================= 壁纸与昼夜 ================= */

    private void toggleDayNight() {
        boolean night = !effectiveNight();
        manualNight = night;
        if (prefs.getWallpaperMode() != Prefs.WP_AUTO) {
            prefs.setWallpaperMode(Prefs.WP_AUTO);
            if (pages[PAGE_WALLPAPER] != null) ((WallpaperPage) pages[PAGE_WALLPAPER]).refreshMode();
        }
        applyWallpaper();
        statusBar.pulseDayNight();
        toast(night ? "已切换：夜间模式" : "已切换：日间模式");
    }

    // Manual selection, confirmed lights, then local time.
    private boolean effectiveNight() {
        int mode = prefs.getWallpaperMode();
        if (mode == Prefs.WP_DAY) return false;
        if (mode == Prefs.WP_NIGHT) return true;
        if (manualNight != null) return manualNight;
        if (hub.lights() >= 0) return hub.lights() != 0;
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return hour >= 18 || hour < 6;
    }

    // One active slot, with at most one outstanding request. Keep the previous frame
    // on screen until its replacement is decoded. Switching back cancels stale work.
    private void applyWallpaper() {
        final boolean night = effectiveNight();
        wallpaperNight = night;
        if (Palette.setNight(night)) applyColors();
        updateTopbarTheme();
        final String video = prefs.getWallpaperVideo(night);
        final boolean dynamic = video.length() != 0;
        final String path = dynamic ? DynamicWallpaperStore.coverPath(video) : prefs.getWallpaperImage(night);
        final BuiltinWallpaper fallback = prefs.getBuiltin(night);
        final String key = (dynamic ? "video:" : "image:") + path + "|" + fallback.file;
        if (key.equals(requestedWallpaper)) return;
        if (wallpaperTask != null) wallpaperTask.cancel(false);
        requestedWallpaper = key;
        dynamicWallpaper.setVideo(video);
        if (key.equals(shownWallpaper)) {
            home.loadingWallpaper(null);
            wallpaperTask = null;
            return;
        }
        home.loadingWallpaper(path.isEmpty() ? fallback.file : path);
        final android.content.Context app = getApplicationContext();
        wallpaperTask = new AsyncTask<Void, Void, Bitmap>() {
            private float scrim;
            private String decodedName;
            @Override protected Bitmap doInBackground(Void... unused) {
                if (isCancelled()) return null;
                Bitmap picture = BuiltinWallpaper.fromFile(app, path);
                if (isCancelled()) return null;
                decodedName = picture == null ? fallback.file : path;
                if (picture == null) picture = fallback.screen(app);
                if (picture != null && !isCancelled()) {
                    double luminance = dynamic ? 0 : topBandV(picture) * CUSTOM_SCRIM;
                    if (dynamic) scrim = .58f;
                    else if (luminance > SCRIM_TARGET_V) {
                        scrim = (float)Math.min(SCRIM_MAX, 1.0 - SCRIM_TARGET_V / luminance);
                    }
                }
                return picture;
            }
            @Override protected void onPostExecute(Bitmap picture) {
                if (wallpaperTask != this) return;
                wallpaperTask = null;
                if (picture == null) { requestedWallpaper = null; home.loadingWallpaper(null); return; }
                shownWallpaper = key;
                wallpaper.setCustom(picture);
                wallpaper.setTopScrim(scrim);
                home.wallpaper(picture, wallpaper, decodedName);
                home.loadingWallpaper(null);
            }
        };
        wallpaperTask.execute();
    }

    private void updateWallpaperPlayback() {
        if (dynamicWallpaper != null) dynamicWallpaper.setPlaybackAllowed(!screenBlank && wallpaperResumed && !hub.carBusy()
                && current < 0 && home != null && home.pageIndex() != 2);
    }

    /* ================= 用户配色 ================= */

    private int lastHomeTxt = Palette.TX;
    private int lastPageTxt = Palette.TX;

    /**
     * 把用户自定义色刷到现有 View 上。
     *
     * v5 的文字色是构造期写死的，没有主题对象；这里按"原本是默认色"做替换，
     * 语义色（强调蓝 / 红 / 绿 / 琥珀）不动。
     */
    private void applyColors() {
        if (home == null) return;
        int newHome = Palette.homeTxt();
        int newPage = Palette.pageTxt();
        Ui.retintText(home, lastHomeTxt, newHome);
        lastHomeTxt = newHome;
        for (Page p : pages) {
            if (p != null) Ui.retintText(p, lastPageTxt, newPage);
        }
        lastPageTxt = newPage;

        Ui.retintCards(home, Palette.card(), Palette.CARD_BD);
        for (Page p : pages) {
            if (p != null) Ui.retintCards(p, Palette.card(), Palette.CARD_BD);
        }
    }

    /**
     * 状态栏开关：切换 Wi-Fi / 蓝牙，并把这次用户操作写进飞行日志
     * （和 ConnectivityProvider 的状态变化行配对）。
     */
    private boolean onConnToggle(int which, boolean on, final Runnable rejected) {
        if (hub == null || hub.connectivity() == null) return false;
        if (which != StatusBar.TOGGLE_WIFI && which != StatusBar.TOGGLE_BLUETOOTH) return false;
        boolean wifi = which == StatusBar.TOGGLE_WIFI;
        final String name = wifi ? "Wi-Fi" : "蓝牙";
        boolean ok = hub.connectivity().request(wifi, on, new Runnable() {
            public void run() {
                if (destroyed) return;
                rejected.run();
                if (wallpaperResumed && !screenBlank) toast("请在系统设置中切换" + name);
            }
        });
        hub.logPublic("CONN",name + (on?" 开启":" 关闭") + (ok?" 已请求":" 不可用"));
        if (!ok) toast("请在系统设置中切换" + name);
        return ok;
    }

    /* ================= 应用启动 ================= */

    /** 按包名启动；空包名 = 未安装，本应用 = 跳到设置页。 */
    private void launchPkg(String pkg, String label) {
        if (pkg == null || pkg.length() == 0) {
            toast(label + " 未安装");
            return;
        }
        if (pkg.equals(getPackageName())) {
            showPage(PAGE_SETTINGS);
            return;
        }
        if (AppRepo.launch(this, pkg)) {
            // Some head units omit onUserLeaveHint for explicit app launches.
            userLeftDesktop();
        } else {
            toast("打开 " + label + " 失败");
        }
    }

    // Only claim a matching pair after dispatching an Android media press.
    private int heldMediaKey;
    @Override
    public boolean dispatchKeyEvent(KeyEvent ev) {
        if(RkPlatform.supported() && ev.getKeyCode()!=0){
            if(heldMediaKey==ev.getKeyCode()){
                if(ev.getAction()==KeyEvent.ACTION_UP){heldMediaKey=0;return true;}
                if(ev.getRepeatCount()>0)return true;
                heldMediaKey=0;
            }
            if(ev.getAction()==KeyEvent.ACTION_DOWN && ev.getRepeatCount()==0
                    && wallpaperResumed && !screenBlank && hasWindowFocus()
                    && hub.androidMediaKey(ev.getKeyCode())){
                heldMediaKey=ev.getKeyCode();return true;
            }
        }
        if (screenBlank && (ev.getKeyCode() == KeyEvent.KEYCODE_BACK || ev.getKeyCode() == KeyEvent.KEYCODE_MENU
                || ev.getKeyCode() == KeyEvent.KEYCODE_ENTER || ev.getKeyCode() == KeyEvent.KEYCODE_DPAD_CENTER)) {
            if (ev.getAction() == KeyEvent.ACTION_UP) setScreenBlank(false);
            return true;
        }
        if (ev.getAction() == KeyEvent.ACTION_DOWN) {
            switch (ev.getKeyCode()) {
                case KeyEvent.KEYCODE_BACK:
                    if (current < 0 && stage != null && stage.clearTransfer()) return true;
                    if (home != null && home.dismissMenu()) return true;
                    if (current < 0 && home != null && home.closePlayer()) return true;
                    if (quickPanel!=null && quickPanel.isShowing()){quickPanel.dismiss();return true;}
                    if (current >= 0 && pages[current].closeTop()) return true;
                    if (current >= 0) showPage(-1);
                    return true;   // HOME 应用不吃返回键
                case KeyEvent.KEYCODE_MENU:
                    showPage(PAGE_SETTINGS);
                    return true;
                default:
                    break;
            }
        }
        return super.dispatchKeyEvent(ev);
    }

    /* ================= 手势 =================
     * 边缘手势（规范 §11）：左边缘右滑 → 应用抽屉；右边缘左滑 → 设置。只在首页生效。
     * 翻页手势：内页之间左右滑切换。首页不启用——首页的应用卡本身就是横向滑动的，
     * 再叠翻页会打架。 */

    /** v1.0.2 第 6 项：锁定当前主页开启时，首页左右滑动不再切换主页。 */
    private boolean homeLocked() {
        return prefs != null && prefs.getHomeLock();
    }

    /** v1.0.2 第 6 项：设置页锁定行的"当前：xx"副文字。 */
    private void refreshHomeLockDesc() {
        if (pages[PAGE_SETTINGS] instanceof SettingsPage && home != null) {
            ((SettingsPage) pages[PAGE_SETTINGS]).refreshHomeLock(home.pageIndex());
        }
    }

    private final PageSwipe swipe = new PageSwipe();
    private boolean swipeConsumed;

    // End the original press before navigating, even if the destination hides it.
    // Otherwise a pending long-press callback can open the old page's menu.
    private void cancelChildPress(android.view.MotionEvent ev) {
        android.view.MotionEvent cancel = android.view.MotionEvent.obtain(ev);
        cancel.setAction(android.view.MotionEvent.ACTION_CANCEL);
        try { super.dispatchTouchEvent(cancel); } finally { cancel.recycle(); }
    }

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
        int action = ev.getActionMasked();
        if (screenBlank) {
            // Eat the entire first touch, including any swipe, before restoring the launcher.
            if (action == android.view.MotionEvent.ACTION_UP) setScreenBlank(false);
            return true;
        }
        // Some old drivers do not preserve downTime. Only accept a gesture begun
        // in this foreground window, and consume its tail after cancelling the child.
        if (action == android.view.MotionEvent.ACTION_DOWN) {
            swipe.cancel();
            swipeConsumed = false;
        } else if (swipeConsumed) {
            if (action == android.view.MotionEvent.ACTION_CANCEL || action == android.view.MotionEvent.ACTION_UP)
                swipeConsumed = false;
            return true;
        }
        if (action == android.view.MotionEvent.ACTION_CANCEL || action == android.view.MotionEvent.ACTION_UP
                || action == android.view.MotionEvent.ACTION_POINTER_DOWN) swipe.cancel();

        if (!wallpaperResumed || stage == null || stage.transferring() || home == null
                || home.hasMenu() || home.draggingApps() || (current < 0 && home.ownsPlayerGesture())
                || (quickPanel != null && quickPanel.isShowing())
                || (current >= 0 && pages[current].hasOverlay())) {
            swipe.cancel();
            return super.dispatchTouchEvent(ev);
        }
        if (action == android.view.MotionEvent.ACTION_DOWN) {
            View decor = getWindow().getDecorView();
            swipe.begin(ev.getX(), ev.getY(), decor.getWidth(), decor.getHeight(),
                    current < 0 ? home.pageIndex() : -1, StatusBar.HEIGHT, homeLocked());
        } else if (action == android.view.MotionEvent.ACTION_MOVE) {
            boolean music = current < 0 && home.touchingPlayer();
            int gesture = swipe.move(ev.getX(), ev.getY(), music, music && home.seeking());
            if (gesture != PageSwipe.NONE) {
                swipe.cancel();
                swipeConsumed = true;
                cancelChildPress(ev);
                switch (gesture) {
                    case PageSwipe.APPS: showPage(PAGE_APPS); break;
                    case PageSwipe.SETTINGS: showPage(PAGE_SETTINGS); break;
                    case PageSwipe.CONTROLS: home.controls(); break;
                    case PageSwipe.QUICK_LEFT: quickPanel.show(1); break;
                    case PageSwipe.QUICK_RIGHT: quickPanel.show(2); break;
                    case PageSwipe.NEXT:
                    case PageSwipe.PREVIOUS:
                        int step = gesture == PageSwipe.NEXT ? 1 : -1;
                        if (current < 0) home.setPage((home.pageIndex() + step + 3) % 3, true);
                        else if (current + step >= 0 && current + step < PAGE_COUNT) showPage(current + step);
                        break;
                }
                return true;
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    /* ================= 杂项 ================= */


    private Runnable toastHide;

    public void toast(String msg) {
        if (toast == null || msg == null) return;
        toast.setText(msg);
        toast.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 17);
        toast.setPadding(24, 11, 24, 11);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) toast.getLayoutParams();
        if (lp != null) {
            lp.gravity = Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM;
            lp.bottomMargin = 200;
            toast.setLayoutParams(lp);
        }
        toast.setVisibility(View.VISIBLE);
        toast.animate().cancel();
        toast.animate().alpha(1f).setDuration(160).start();
        if (toastHide != null) main.removeCallbacks(toastHide);
        toastHide = new Runnable() {
            public void run() {
                if (toast == null) return;
                toast.animate().alpha(0f).setDuration(240).withEndAction(new Runnable() {
                    public void run() {
                        if (toast != null) toast.setVisibility(View.GONE);
                    }
                }).start();
            }
        };
        main.postDelayed(toastHide, 1500);
    }
}
