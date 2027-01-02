package io.github.ybshayu.ns.ui.page;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import io.github.ybshayu.ns.data.DataHub;
import io.github.ybshayu.ns.data.SpeedTrend;
import io.github.ybshayu.ns.data.RkPlatform;
import io.github.ybshayu.ns.data.Prefs;
import io.github.ybshayu.ns.data.WeatherCities;
import io.github.ybshayu.ns.diag.FlightLog;
import io.github.ybshayu.ns.ui.Palette;
import io.github.ybshayu.ns.ui.IconPaths;
import io.github.ybshayu.ns.ui.Ui;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/** 常用设置放在首屏，其余分区各自保留滚动位置。 */
public class SettingsPage extends Page {

    public interface Listener {
        void onOpenPage(int which);

        void onNavDimChanged();
        void onHomeLockChanged();
        void onColorsChanged();
        void onWeatherCity(int adcode, String name);
        void onWeatherRefresh();
        void toast(String msg);
    }

    private static final int DIM = 0, LOCK = 1, WHEEL = 2;
    private final View[] switches = new View[3];
    private TextView lockDesc;

    /* ---------- 色板（index 0 = 默认，用 v5 原色） ---------- */
    private static final int[] SWATCHES = {
            0x00000000,
            0xFFFFFFFF, 0xFFF2F6FC, 0xFFD5DBE3, 0xFF9AA5B1, 0xFF5D6B7C, 0xFF17202C,
            0xFFFF5257, 0xFFC62828, 0xFFFF9F43, 0xFFFFB020, 0xFFFFD54D,
            0xFF2ECF74, 0xFF1FA05C, 0xFF4DD0C4, 0xFFA7F3D0,
            0xFF4FC3F7, 0xFF9FD8FF, 0xFF2E6BF0, 0xFF5B7CFF, 0xFFB39DDB, 0xFFD9C8FF, 0xFF7A3FF0,
            0xFFF48FB1, 0xFFFF6B9D, 0xFFB47700, 0xFFF5E6C8,
    };
    private static final String[] SWATCH_NAMES = {
            "默认",
            "白", "浅白", "银灰", "灰", "深灰", "墨黑",
            "红", "深红", "橙", "琥珀", "黄",
            "绿", "深绿", "青", "薄荷",
            "天蓝", "淡蓝", "蓝", "靛蓝", "紫", "淡紫", "深紫",
            "粉", "玫红", "棕", "米",
    };

    // Continue using the original day/night indices in existing preferences.
    private static final int[] CARD_SLOTS = {Palette.SLOT_CARD_DAY, Palette.SLOT_CARD_NIGHT};
    private static final int SW_SIZE = 40, SW_COLS = 7;
    private final View[][] swatches = new View[CARD_SLOTS.length][];
    private final TextView[] curLabel = new TextView[CARD_SLOTS.length];

    private Prefs prefs;
    private Listener listener;
    private View changelogOverlay;
    private PackageInfo version;

    private TextView healthVehicle, healthSpeed, healthPlayer, healthAmap, healthWeather, healthNet, healthGps, healthLog;
    private TextView healthSource,healthWheel,healthPower,healthSound,healthBt,healthTemp,healthSteer,healthBrake;
    private TextView[] brakeChoices;
    private boolean amapInstalled;
    private final Runnable healthRefresh = new Runnable() {
        public void run() {
            if (activeSection != 3 || !isShown() || getWindowVisibility() != VISIBLE) return;
            refreshHealth();
            postDelayed(this, 2000);
        }
    };

    private final View[] tabs = new View[6];
    private final View[] sections = new View[6];
    private int activeSection = -1;
    private final FrameLayout main;

    private void select(int index) {
        if (activeSection == index) return;
        if (sections[index] == null) createSection(index);
        activeSection = index;
        for (int i=0; i<tabs.length; i++) {
            boolean current = i == index;
            tabs[i].setSelected(current);
            tabs[i].setBackground(Ui.glass(16f, current ? 0xff286ad0 : 0, 0));
            if (sections[i] != null) sections[i].setVisibility(current ? VISIBLE : GONE);
        }
        scheduleHealth();
    }

    private void scheduleHealth() {
        if (healthRefresh == null || getWindowToken() == null) return;
        removeCallbacks(healthRefresh);
        if (activeSection == 3 && isShown() && getWindowVisibility() == VISIBLE) {
            // Package presence is stable during a visit. Avoid repeating the IPC every two seconds.
            amapInstalled = pkgInstalled(getContext(), "com.autonavi.amapauto");
            refreshGps(getContext());
            post(healthRefresh);
        }
    }

    @Override protected void onWindowVisibilityChanged(int state) {
        super.onWindowVisibilityChanged(state);
        scheduleHealth();
    }

    @Override protected void onVisibilityChanged(View view, int state) {
        super.onVisibilityChanged(view, state);
        scheduleHealth();
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(healthRefresh);
        super.onDetachedFromWindow();
    }

    private LinearLayout section(Context c, FrameLayout parent, int index) {
        ScrollView scroller = new ScrollView(c);
        scroller.setOverScrollMode(OVER_SCROLL_NEVER);
        scroller.setVerticalScrollBarEnabled(false);
        LinearLayout col = Ui.col(c);
        scroller.addView(col, new ScrollView.LayoutParams(-1, -2));
        sections[index] = scroller;
        parent.addView(scroller,new FrameLayout.LayoutParams(-1,-1));
        return col;
    }

    public SettingsPage(Context c) {
        super(c);
        LinearLayout wrap = Ui.row(c);
        body.addView(wrap, Ui.lp(-1, 0, 1f));
        FrameLayout sidebar = panel(c);
        wrap.addView(sidebar, Ui.lpm(294, -1, 0, 0, 0, 16, 0));
        LinearLayout nav = Ui.col(c);
        sidebar.addView(nav, new FrameLayout.LayoutParams(-1,-1));
        TextView title = Ui.text(c, "设置", 30, Palette.TX, true);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(18,0,0,0);
        nav.addView(title, Ui.lpm(-1,66,0,0,0,0,10));
        String[] labels = {"桌面", "系统", "配色", "系统自检", "运行日志", "关于"};
        String[] icons = {IconPaths.HOUSE, IconPaths.GEAR, IconPaths.SLIDERS,
                IconPaths.PULSE, IconPaths.FOLDER, IconPaths.SHIELD};
        for (int i=0; i<labels.length; i++) {
            final int index=i;
            LinearLayout tab=Ui.row(c);
            tab.setGravity(Gravity.CENTER_VERTICAL);
            tab.addView(Ui.icon(c,icons[i],28,Palette.TX), Ui.lpm(28,28,0,18,0,18,0));
            tab.addView(Ui.text(c,labels[i],22,Palette.TX,true));
            tab.setOnClickListener(new OnClickListener(){
                public void onClick(View v){select(index);}
            });
            tabs[i]=tab;
            nav.addView(tab, Ui.lpm(-1,70,0,0,0,0,6));
        }
        main = panel(c);
        main.setPadding(28,20,28,20);
        wrap.addView(main,Ui.lp(0,-1,1f));
        select(0);
    }

    private void createSection(int index) {
        Context c = getContext();
        switch (index) {
            case 0: desktopSettings(c); break;
            case 1: systemSettings(c); break;
            case 2: colorSettings(c); break;
            case 3: healthSettings(c); break;
            case 4: logSettings(c); break;
            case 5: aboutSettings(c); break;
        }
        if (index == 2) refreshSwatches();
        Ui.retintText(sections[index], Palette.TX, Palette.pageTxt());
    }

    private void desktopSettings(Context c) {
        LinearLayout c1 = section(c, main, 0);
        c1.addView(panelTitle(c, "桌面设置"), Ui.lpm(-1,48,0,8,0,0,4));
        c1.addView(link(c, "屏幕模式", "日常桌面、全景座舱、极简封面", 3));
        c1.addView(link(c, "壁纸", "更换昼夜壁纸或从 U 盘导入", 2));
        c1.addView(link(c, "封面壁纸", "为极简封面选择图片或从 U 盘导入", 4));
        c1.addView(weatherRow(c));
        c1.addView(rowToggle(c, LOCK, "锁定当前主页", ""));
        c1.addView(rowToggle(c, DIM, "导航时压暗壁纸", "导航运行时降低背景亮度"));
    }

    private void systemSettings(Context c) {
        LinearLayout c3 = section(c, main, 1);
        c3.addView(panelTitle(c, "系统设置"), Ui.lpm(-1,48,0,8,0,0,4));
        if(RkPlatform.supported()){
            c3.addView(rowToggle(c,WHEEL,"方向盘控制 Poweramp","本机音源下，桌面响应切歌和播放键"));
            setToggleState(switches[WHEEL],DataHub.get(c).wheelEnabled());
            c3.addView(settingRow(c,"默认桌面",Ui.text(c,"在系统中选择 NiSA 作为主页",16,Palette.TX,false),null,
                    new OnClickListener(){public void onClick(View v){
                if(!RkPlatform.open(getContext(),new Intent("android.settings.HOME_SETTINGS"))){
                    if(listener!=null)listener.toast("请按主页键，在桌面选择器中选 NiSA");
                }
            }}));
            c3.addView(sys(c,"原车音效","打开原厂均衡器","android.car.settings.AUDIO_SETTINGS"));
        }
        c3.addView(sys(c, "Wi-Fi", "查看可用网络", Settings.ACTION_WIFI_SETTINGS));
        c3.addView(sys(c, "蓝牙", "管理已配对设备", Settings.ACTION_BLUETOOTH_SETTINGS));
        c3.addView(sys(c, "显示", "调整亮度和背光", Settings.ACTION_DISPLAY_SETTINGS));
        c3.addView(sys(c, "声音", "调整系统音量", Settings.ACTION_SOUND_SETTINGS));
        c3.addView(sys(c, "时间", "调整日期和时间", Settings.ACTION_DATE_SETTINGS));
    }

    private void colorSettings(Context c) {
        LinearLayout right = section(c, main, 2);
        LinearLayout titleRow = Ui.row(c);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.addView(Ui.text(c, "颜色自定义", 22, Palette.TX, true));
        titleRow.addView(Ui.spacer(c));
        TextView resetAll = Ui.text(c, "恢复默认", 17, Palette.TX, false);
        resetAll.setBackground(Ui.glass(11f, 0x1AFFFFFF, 0x33FFFFFF));
        resetAll.setPadding(14, 7, 14, 7);
        resetAll.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                resetAllColors();
            }
        });
        titleRow.addView(resetAll);
        right.addView(titleRow, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 0, 0, 4));
        right.addView(colorSection(c), Ui.lp(-1, -2));
    }

    private void healthSettings(Context c) {
        LinearLayout cH = section(c, main, 3);
        cH.addView(panelTitle(c, "系统自检"));
        healthVehicle = healthRow(c, cH, "原车接口");
        healthSpeed = healthRow(c, cH, "车速来源");
        healthPlayer = healthRow(c, cH, "Poweramp");
        if(RkPlatform.supported()){
            healthSource=healthRow(c,cH,"当前音源");
            healthWheel=healthRow(c,cH,"方向盘按键");
            healthBt=healthRow(c,cH,"原车蓝牙");
            healthSound=healthRow(c,cH,"原车音量");
            healthTemp=healthRow(c,cH,"车外温度");
            healthSteer=healthRow(c,cH,"转向信号 · 原始值 / 满舵");
            healthPower=healthRow(c,cH,"车机供电");
            healthBrake=healthRow(c,cH,"刹车信号");
            brakeSettings(c,cH);
        }
        healthAmap = healthRow(c, cH, "高德导航");
        healthWeather = healthRow(c, cH, "天气");
        healthNet = healthRow(c, cH, "网络");
        healthGps = healthRow(c, cH, "系统 GPS");
        healthLog = healthRow(c, cH, "运行日志");
    }

    private void brakeSettings(Context c,LinearLayout parent){
        final DataHub hub=DataHub.get(c);
        parent.addView(Ui.text(c,"停车确认信号跟随踏板变化后，选择踩下时的值。无法确认请保留「按车速」。",
                19,Palette.TX,false),Ui.lpm(-1,-2,0,0,0,0,10));
        LinearLayout row=Ui.row(c);
        String[] labels={"按车速","踩下为 0","踩下为 1"};
        brakeChoices=new TextView[labels.length];
        for(int i=0;i<labels.length;i++){
            final int value=i-1;
            TextView choice=Ui.text(c,labels[i],21,Palette.TX,true);
            choice.setGravity(Gravity.CENTER);
            choice.setOnClickListener(new OnClickListener(){
                public void onClick(View v){
                    if(hub.brakeMode()==value)return;
                    hub.setBrakeMode(value);
                    showBrakeMode(value);
                    if(value>=0&&hub.brakeLevel()<0&&listener!=null)
                        listener.toast("等待刹车信号变化，暂按车速显示");
                }
            });
            brakeChoices[i]=choice;
            row.addView(choice,Ui.lpm(0,54,1,i==0?0:12,0,0,0));
        }
        showBrakeMode(hub.brakeMode());
        parent.addView(row,Ui.lpm(-1,-2,0,0,0,0,18));
    }
    private void showBrakeMode(int value){
        for(int i=0;i<brakeChoices.length;i++){
            boolean on=i-1==value;
            TextView key=brakeChoices[i];
            key.setSelected(on);
            key.setTextColor(on?0xffffffff:Palette.pageTxt());
            key.setBackground(Ui.glass(13,on?0xff286ad0:Palette.CHIP_BG,on?0:Palette.CHIP_BD));
        }
    }
    public void refreshBrake(DataHub hub){
        if(activeSection==3&&healthBrake!=null)Ui.setText(healthBrake,hub.brakeStatus());
    }

    private void logSettings(Context c) {
        LinearLayout c2 = section(c, main, 4);
        c2.addView(panelTitle(c, "运行日志"));
        final FlightLog fl = FlightLog.get(c.getApplicationContext());
        final TextView logBtn = Ui.text(c, "", 20, Palette.TX, true);
        logBtn.setBackground(Ui.chip());
        logBtn.setPadding(18, 11, 18, 11);
        logBtn.setGravity(Gravity.CENTER);
        logBtn.setText(logLabel(fl));
        logBtn.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                boolean en = !fl.isLogEnabled();
                fl.setLogEnabled(en);
                logBtn.setText(logLabel(fl));
                if (listener != null) {
                    listener.toast(en ? "日志已开启" : "日志已关闭");
                }
            }
        });
        c2.addView(logBtn, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 10, 0, 0));

        LinearLayout logRow = Ui.row(c);
        logRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView clean = Ui.text(c, "清理本机日志", 18, Palette.TX, false);
        clean.setBackground(Ui.glass(12f, 0x0FFFFFFF, 0x28FFFFFF));
        clean.setPadding(14, 8, 14, 8);
        clean.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                fl.cleanNow();
                if (listener != null) listener.toast("已提交本机日志清理");
            }
        });
        logRow.addView(clean);
        TextView logHint = Ui.text(c, "默认关闭，排查问题时再打开", 16, Palette.TX, false);
        logHint.setAlpha(0.75f);
        logRow.addView(logHint, Ui.lpm(0, LayoutParams.WRAP_CONTENT, 1f, 14, 0, 0, 0));
        c2.addView(logRow, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 10, 0, 0));

        TextView logPath = Ui.text(c, "运行日志保存在 nisalog 文件夹内",
                16, Palette.TX, false);
        logPath.setAlpha(0.75f);
        logPath.setLineSpacing(0, 1.5f);
        c2.addView(logPath, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 8, 0, 0));
    }

    private void aboutSettings(Context c) {
        LinearLayout c4 = section(c, main, 5);
        c4.addView(panelTitle(c, "关于"));
        c4.addView(Ui.text(c, "NiSA Launcher   v" + appVersion(false), 26, Palette.TX, true),
                Ui.lpm(-1, -2, 0, 0, 36, 0, 24));
        TextView history = Ui.text(c, "查看更新记录", 20, Palette.TX, true);
        history.setBackground(Ui.chip());
        history.setPadding(18, 11, 18, 11);
        history.setGravity(Gravity.CENTER);
        history.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                showChangelog();
            }
        });
        c4.addView(history, Ui.lpm(-1, -2, 0, 0, 10, 0, 0));
        LinearLayout credits = Ui.row(c);
        credits.setGravity(Gravity.CENTER_VERTICAL);
        credits.addView(credit(c, "天气数据由 Open-Meteo 提供", "https://open-meteo.com/"));
        credits.addView(Ui.text(c, " · ", 18, Palette.TX2, false));
        credits.addView(credit(c, "城市数据来自 GeoNames", "https://www.geonames.org/"));
        c4.addView(credits, Ui.lpm(-1, -2, 0, 0, 24, 0, 0));
    }

    private View credit(Context c, String text, final String url) {
        TextView link = Ui.text(c, text, 18, Palette.ACC, false);
        link.setPadding(0, 14, 0, 14);
        link.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                try {
                    getContext().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (RuntimeException unavailable) {
                    if (listener != null) listener.toast(url);
                }
            }
        });
        return link;
    }

    private static String logLabel(FlightLog fl) {
        return fl.isLogEnabled() ? "关闭日志记录" : "开启日志记录";
    }

    /* ---------- 颜色分组 ---------- */

    private View colorSection(Context c) {
        FrameLayout box = panel(c);
        LinearLayout col = Ui.col(c);
        box.addView(col, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        col.addView(Ui.text(c, "快捷面板底色", 20, Palette.TX, true), Ui.lpm(-1, -2, 0, 0, 0, 0, 12));

        LinearLayout pair = Ui.row(c);
        for (int night = 0; night < CARD_SLOTS.length; night++) {
            final int which = CARD_SLOTS[night];
            LinearLayout column = Ui.col(c);

            LinearLayout lab = Ui.row(c);
            lab.setGravity(Gravity.CENTER_VERTICAL);
            lab.addView(Ui.text(c, night == 0 ? "昼间" : "夜间", 18, Palette.TX, true));
            curLabel[night] = Ui.text(c, "默认", 16, Palette.TX, false);
            curLabel[night].setAlpha(0.75f);
            lab.addView(curLabel[night], Ui.lpm(LayoutParams.WRAP_CONTENT,
                    LayoutParams.WRAP_CONTENT, 0, 8, 0, 0, 0));
            column.addView(lab, Ui.lp(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

            LinearLayout grid = Ui.col(c);
            swatches[night] = new View[SWATCHES.length];
            for (int i = 0; i < SWATCHES.length; i += SW_COLS) {
                LinearLayout row = Ui.row(c);
                for (int j = 0; j < SW_COLS; j++) {
                    int idx = i + j;
                    View dot = idx >= SWATCHES.length ? Ui.spacer(c) : swatch(c, which, idx);
                    if (idx < SWATCHES.length) swatches[night][idx] = dot;
                    row.addView(dot, Ui.lpm(0, SW_SIZE, 1f, j == 0 ? 0 : 6, 0, 0, 0));
                }
                grid.addView(row, Ui.lpm(LayoutParams.MATCH_PARENT, SW_SIZE,
                        0, 0, i == 0 ? 0 : 6, 0, 0));
            }
            column.addView(grid, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 8, 0, 0));

            pair.addView(column, Ui.lpm(0, LayoutParams.WRAP_CONTENT, 1f, night == 0 ? 0 : 16, 0, 0, 0));
        }
        col.addView(pair, Ui.lp(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        return box;
    }

    // Reset the old, now hidden custom text and lane colors as well.
    public void resetAllColors() {
        if (prefs == null) return;
        int[] zero = new int[Palette.SLOTS];
        prefs.setUserColors(zero);
        Palette.loadUserColors(zero);
        refreshSwatches();
        if (listener != null) {
            listener.onColorsChanged();
            listener.toast("已恢复默认配色");
        }
    }

    // Keep the grid and its click targets intact. A selection only changes borders.
    private void refreshSwatches() {
        if (prefs == null || sections[2] == null) return;
        int[] colors = prefs.getUserColors();
        for (int night = 0; night < CARD_SLOTS.length; night++) {
            int cur = colors[CARD_SLOTS[night]];
            for (int i = 0; i < SWATCHES.length; i++) {
                View dot = swatches[night][i];
                boolean selected = SWATCHES[i] == cur;
                if (selected != dot.isSelected()) setBorder(dot, i, selected);
            }
            curLabel[night].setText(cur == 0 ? "默认" : String.format("#%06X", cur & 0xFFFFFF));
        }
    }

    private static void setBorder(View dot, int idx, boolean selected) {
        dot.setSelected(selected);
        android.graphics.drawable.GradientDrawable d =
                (android.graphics.drawable.GradientDrawable) dot.getBackground();
        if (idx == 0) d.setStroke(selected ? 4 : 2, 0xFF888888);
        else d.setStroke(selected ? 4 : 1, selected ? 0xFFFF9F43 : 0x66000000);
    }

    private View swatch(Context c, final int which, final int idx) {
        View dot = new View(c);
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setCornerRadius(11f);
        d.setColor(idx == 0 ? 0x33888888 : SWATCHES[idx]);
        dot.setBackground(d);
        dot.setContentDescription(SWATCH_NAMES[idx]);
        setBorder(dot, idx, false);
        dot.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (prefs == null || v.isSelected()) return;
                int[] colors = prefs.getUserColors();
                colors[which] = SWATCHES[idx];
                prefs.setUserColors(colors);
                Palette.loadUserColors(colors);
                refreshSwatches();
                if (listener != null) {
                    listener.onColorsChanged();
                    listener.toast((which == Palette.SLOT_CARD_DAY ? "昼间" : "夜间") + "底色 · " + SWATCH_NAMES[idx]);
                }
            }
        });
        return dot;
    }

    /** 导航、天气、系统设置与开关共用同一行和点击区域。 */
    private View settingRow(Context c, String key, TextView subtitle, View trailing, OnClickListener click) {
        LinearLayout row = Ui.row(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(10, 9, 10, 9);
        row.setMinimumHeight(84);
        row.setOnClickListener(click);
        android.graphics.drawable.StateListDrawable press = new android.graphics.drawable.StateListDrawable();
        press.addState(new int[]{android.R.attr.state_pressed}, Ui.glass(14f, 0x24ffffff, 0));
        press.addState(new int[0], Ui.glass(14f, 0, 0));
        row.setBackground(press);

        LinearLayout texts = Ui.col(c);
        texts.addView(Ui.text(c, key, 21, Palette.TX, true));
        subtitle.setSingleLine(true);
        subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        subtitle.setAlpha(0.75f);
        texts.addView(subtitle, Ui.lpm(-1, -2, 0, 0, 2, 0, 0));
        row.addView(texts, Ui.lp(0, -2, 1f));
        if (trailing == null) {
            TextView arrow = Ui.text(c, "›", 32, Palette.TX, true);
            arrow.setAlpha(0.7f);
            row.addView(arrow);
        } else {
            row.addView(trailing, Ui.lp(46, 26));
        }

        FrameLayout box = Ui.frame(c);
        box.addView(row, new FrameLayout.LayoutParams(-1, -2));
        View line = new View(c);
        line.setBackgroundColor(0x12FFFFFF);
        box.addView(line, Ui.flpm(-1, 1, Gravity.BOTTOM, 0, 0, 0, 0));
        return box;
    }

    private View rowToggle(Context c, final int which, String key, String desc) {
        switches[which] = toggle(c, false, new OnClickListener() {
            public void onClick(View v) {
                boolean on = !toggleOn(v);
                setToggleState(v, on);
                apply(which, on);
            }
        });
        TextView subtitle = Ui.text(c, desc, 16, Palette.TX, false);
        if (which == LOCK) lockDesc = subtitle;
        return settingRow(c, key, subtitle, switches[which], new OnClickListener() {
            public void onClick(View v) { switches[which].performClick(); }
        });
    }

    /** 由 Activity 在 bind 与主页切换时喂当前主页名。 */
    public void refreshHomeLock(int homePageIndex) {
        if (prefs != null) setToggleState(switches[LOCK], prefs.getHomeLock());
        if (lockDesc != null) {
            lockDesc.setText("当前：" + (homePageIndex == 0 ? "日常桌面"
                    : homePageIndex == 1 ? "全景座舱" : "极简封面"));
        }
    }

    private void apply(int which, boolean on) {
        if (prefs == null) return;
        if (which == DIM) {
            prefs.setNavDim(on);
            if (listener != null) listener.onNavDimChanged();
        } else if(which==WHEEL){
            DataHub.get(getContext()).setWheelEnabled(on);
        } else {
            prefs.setHomeLock(on);
            if (listener != null) listener.onHomeLockChanged();
        }
        if (listener != null) listener.toast("已保存");
    }

    /* ---------- 天气 ---------- */

    private TextView weaDesc;
    private FrameLayout cityOverlay;
    private TextView[] cityButtons;

    private View weatherRow(Context c) {
        weaDesc = Ui.text(c, "按公网 IP 估算", 16, Palette.TX, false);
        return settingRow(c, "天气城市", weaDesc, null, new OnClickListener() {
            public void onClick(View v) { showCityPicker(); }
        });
    }

    /** 天气行副标题（由 Activity 的 refresh 喂）。 */
    public void setWeatherState(String s) {
        if (weaDesc != null && s != null && !s.contentEquals(weaDesc.getText())) weaDesc.setText(s);
    }

    /** 城市选择浮层（内嵌 View，车机上 PopupWindow / Dialog 会渲染成黑块）。 */
    private void showCityPicker() {
        if (cityOverlay != null) {
            refreshCityChips();
            cityOverlay.setVisibility(VISIBLE);
            return;
        }
        final Context c = getContext();
        FrameLayout scrim = Ui.frame(c);
        scrim.setBackgroundColor(0xE6080B12);
        scrim.setPadding(30, 76, 30, 30);
        scrim.setClickable(true);

        LinearLayout col = Ui.col(c);
        scrim.addView(col, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        LinearLayout head = Ui.row(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(c, "天气城市", 20, Palette.TX, true));
        TextView hint = Ui.text(c, "自动按公网 IP 估算，也可手选城市",
                16, Palette.TX, false);
        hint.setAlpha(0.75f);
        head.addView(hint, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                0, 12, 0, 0, 0));
        head.addView(Ui.spacer(c));

        TextView refresh = Ui.text(c, "立即刷新", 20, Palette.TX, true);
        refresh.setBackground(Ui.glass(13f, 0x3D4DA3FF, Palette.ACC));
        refresh.setPadding(20, 10, 20, 10);
        refresh.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (listener != null) listener.onWeatherRefresh();
            }
        });
        head.addView(refresh);

        TextView diag = Ui.text(c, "网络诊断", 21, Palette.TX, true);
        diag.setBackground(Ui.glass(12f, 0x0FFFFFFF, 0x28FFFFFF));
        diag.setPadding(18, 10, 18, 10);
        diag.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                showNetDiag();
            }
        });
        head.addView(diag, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                0, 12, 0, 0, 0));

        TextView close = Ui.text(c, "关闭", 21, Palette.TX, true);
        close.setBackground(Ui.glass(12f, 0x0FFFFFFF, 0x28FFFFFF));
        close.setPadding(18, 10, 18, 10);
        close.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                cityOverlay.setVisibility(GONE);
            }
        });
        head.addView(close, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                0, 12, 0, 0, 0));
        col.addView(head, Ui.lp(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout grid = Ui.col(c);
        sv.addView(grid, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        col.addView(sv, Ui.lpm(LayoutParams.MATCH_PARENT, 0, 1f, 0, 14, 0, 0));

        final int cols = 6;
        cityButtons = new TextView[WeatherCities.LIST.length + 1];
        for (int i = 0; i < cityButtons.length; i += cols) {
            LinearLayout row = Ui.row(c);
            for (int j = 0; j < cols; j++) {
                int idx = i + j;
                View item;
                if (idx < cityButtons.length) {
                    String[] city = idx == 0 ? null : WeatherCities.LIST[idx - 1];
                    int adcode = city == null ? 0 : Integer.parseInt(city[1]);
                    cityButtons[idx] = cityChip(c, city == null ? "自动估算" : city[0], adcode);
                    item = cityButtons[idx];
                } else {
                    item = Ui.spacer(c);
                }
                row.addView(item, Ui.lpm(0, 40, 1f, j == 0 ? 0 : 8, 0, 0, 0));
            }
            grid.addView(row, Ui.lpm(-1, 40, 0, 0, i == 0 ? 0 : 8, 0, 0));
        }

        addView(scrim, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        cityOverlay = scrim;
        refreshCityChips();
    }

    private String appVersion(boolean includeCode) {
        if (version == null) {
            Context c = getContext();
            try {
                version = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            } catch (Exception unavailable) {
                return "?";
            }
        }
        String name = version.versionName == null ? "?" : version.versionName;
        return includeCode ? name + " (" + version.versionCode + ")" : name;
    }

    private void showChangelog() {
        dismissChangelog();
        Context c = getContext();
        FrameLayout scrim = Ui.frame(c);
        scrim.setBackgroundColor(0xFA05070A);
        scrim.setClickable(true);

        LinearLayout col = Ui.col(c);
        col.setPadding(36, 30, 36, 30);
        scrim.addView(col, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        LinearLayout head = Ui.row(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(c, "更新记录", 20, Palette.TX, true));
        TextView ver = Ui.text(c, "v" + appVersion(true),
                17, Palette.TX, false);
        ver.setAlpha(0.75f);
        head.addView(ver, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                0, 12, 0, 0, 0));
        head.addView(Ui.spacer(c));

        TextView close = Ui.text(c, "关闭", 21, Palette.TX, true);
        close.setBackground(Ui.glass(12f, 0x0FFFFFFF, 0x28FFFFFF));
        close.setPadding(18, 10, 18, 10);
        close.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                dismissChangelog();
            }
        });
        head.addView(close);
        col.addView(head, Ui.lp(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        TextView text = Ui.text(c, readChangelog(), 18, Palette.TX, false);
        text.setLineSpacing(0, 1.45f);
        sv.addView(text, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        col.addView(sv, Ui.lpm(LayoutParams.MATCH_PARENT, 0, 1f, 0, 14, 0, 0));

        ViewGroup root = (host != null && host.overlayHost() != null)
                ? host.overlayHost() : this;
        root.addView(scrim, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        scrim.bringToFront();       // 压在顶栏 / Dock 之上
        changelogOverlay = scrim;
    }

    private void dismissChangelog() {
        if (changelogOverlay == null) return;
        ViewParent pr = changelogOverlay.getParent();
        if (pr instanceof ViewGroup) ((ViewGroup) pr).removeView(changelogOverlay);
        changelogOverlay = null;
    }

    public void showChangelogForDebug() {
        post(new Runnable() {
            public void run() {
                showChangelog();
            }
        });
    }

    /** 读取构建时打进 assets 的 changelog.txt；去掉 Markdown 标记便于车机阅读。 */
    private String readChangelog() {
        try {
            InputStream in = getContext().getAssets().open("changelog.txt");
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            try {
                byte[] buf = new byte[4096];
                int n;
                while (bo.size() < 192000 && (n = in.read(buf)) > 0) bo.write(buf, 0, n);
            } finally {
                in.close();
            }
            String s = bo.toString("UTF-8");
            s = s.replace("**", "").replace("`", "").replace("\r", "");
            s = s.replaceAll("(?m)^#{1,6}\\s*", "");
            s = s.replaceAll("(?m)^>\\s?", "");
            // Flatten Markdown tables for the in-car reader.
            s = s.replaceAll("(?m)^\\|?[\\s:|-]{6,}\\|?$", "");
            StringBuilder sb = new StringBuilder();
            for (String line : s.split("\n")) {
                String t = line.trim();
                if (t.startsWith("|") && t.endsWith("|") && t.length() > 2) {
                    String[] cells = t.substring(1, t.length() - 1).split("\\|");
                    StringBuilder row = new StringBuilder();
                    for (String cell : cells) {
                        String v = cell.trim();
                        if (v.length() == 0) continue;
                        if (row.length() > 0) row.append(" · ");
                        row.append(v);
                    }
                    if (row.length() > 0) {
                        sb.append("· ").append(row).append('\n');
                        continue;
                    }
                }
                if (t.matches("^-{3,}$")) continue;          // 水平线
                sb.append(line).append('\n');
            }
            s = sb.toString().replaceAll("\n{3,}", "\n\n");
            if (s.length() > 60000) {
                s = s.substring(0, 60000) + "\n\n…（更早记录见仓库 CHANGELOG.md）";
            }
            s = s.trim();
            return s.isEmpty() ? "暂无更新记录" : s;
        } catch (Exception unavailable) {
            return "暂时无法读取更新记录";
        }
    }

    /* ---------- 网络诊断 ---------- */

    private NetDiagOverlay diagOverlay;

    private void showNetDiag() {
        if (diagOverlay != null) return;
        diagOverlay = new NetDiagOverlay(getContext(), new NetDiagOverlay.Listener() {
            public void onClose() { dismissNetDiag(); }
            public void onToast(String msg) {
                if (listener != null) listener.toast(msg);
            }
        });
        addView(diagOverlay, new FrameLayout.LayoutParams(-1, -1));
    }

    private void dismissNetDiag() {
        if (diagOverlay == null) return;
        removeView(diagOverlay);
        diagOverlay = null;
    }

    private TextView cityChip(Context c, final String name, final int adcode) {
        TextView chip = Ui.text(c, name, 21, Palette.TX, true);
        chip.setGravity(Gravity.CENTER);
        chip.setTag(adcode);
        chip.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (listener != null) listener.onWeatherCity(adcode, adcode == 0 ? "" : name);
                refreshCityChips();
            }
        });
        return chip;
    }

    private void refreshCityChips() {
        if (cityButtons == null || prefs == null) return;
        int cur = prefs.getWeatherManualAdcode();
        for (TextView chip : cityButtons) {
            boolean selected = (Integer) chip.getTag() == cur;
            if (chip.getBackground() != null && chip.isSelected() == selected) continue;
            chip.setSelected(selected);
            chip.setTextColor(selected ? Palette.ACC : Palette.TX);
            chip.setBackground(Ui.glass(13f, selected ? 0x3D4DA3FF : Palette.CHIP_BG,
                    selected ? Palette.ACC : Palette.CHIP_BD));
        }
    }

    private View link(Context c, String key, String desc, final int which) {
        return settingRow(c, key, Ui.text(c, desc, 16, Palette.TX, false), null, new OnClickListener() {
            public void onClick(View v) {
                if (listener != null) listener.onOpenPage(which);
            }
        });
    }

    /** 一行「名称 …… 状态」，返回右侧状态 TextView 供刷新。 */
    private TextView healthRow(Context c, LinearLayout parent, String key) {
        LinearLayout row = Ui.row(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView k = Ui.text(c, key, 18, Palette.TX, false);
        k.setAlpha(0.85f);
        TextView v = Ui.text(c, "--", 17, Palette.TX2, true);
        row.addView(k, Ui.lpm(0, LayoutParams.WRAP_CONTENT, 1f, 0, 0, 12, 0));
        row.addView(v);
        parent.addView(row, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT,
                0, 0, 9, 0, 0));
        return v;
    }

    private static void setHealth(TextView v, String text, int color) {
        if (v == null) return;
        if (!text.contentEquals(v.getText())) v.setText(text);
        if (v.getCurrentTextColor() != color) v.setTextColor(color);
    }

    private static boolean pkgInstalled(Context c, String pkg) {
        try {
            c.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    // This describes the system speed source, not the weather location.
    private void refreshGps(Context c) {
        try {
            if (c.checkCallingOrSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)
                    != PackageManager.PERMISSION_GRANTED) {
                setHealth(healthGps, "未授权", Palette.TX2);
                return;
            }
            LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
            if (lm == null || lm.getProvider(LocationManager.GPS_PROVIDER) == null) {
                setHealth(healthGps, "无 GPS 提供方", Palette.TX2);
                return;
            }
            boolean enabled = lm.isProviderEnabled(LocationManager.GPS_PROVIDER);
            setHealth(healthGps, enabled ? "已开启" : "已关闭", enabled ? Palette.GRN : Palette.TX2);
        } catch (RuntimeException unavailable) {
            setHealth(healthGps, "暂时不可用", Palette.TX2);
        }
    }

    private void refreshHealth() {
        Context c = getContext();
        DataHub hub = DataHub.get(c);
        boolean connected = hub.vehicleConnected();
        setHealth(healthVehicle, connected ? "RKPX3 · 已连接" : RkPlatform.supported()?"RKPX3 · 未连接":"通用模式",
                connected ? Palette.GRN : Palette.TX2);
        setHealth(healthPlayer,hub.powerampStatus(),Palette.TX);
        if(healthSource!=null){
            setHealth(healthSource,hub.carSource(),Palette.TX);
            setHealth(healthWheel,hub.wheelStatus(),Palette.TX);
            setHealth(healthBt,connected?hub.bluetoothStatus():"—",Palette.TX);
            setHealth(healthSound,hub.soundStatus(),Palette.TX);
            setHealth(healthTemp,hub.outsideTemperature().isEmpty()?"—":hub.outsideTemperature(),Palette.TX);
            setHealth(healthSteer,hub.steeringStatus(),Palette.TX);
            setHealth(healthBrake,hub.brakeStatus(),Palette.TX);
            setHealth(healthPower,hub.powerStatus(),Palette.TX);
        }

        String speedSource;
        switch (hub.motion.sourceAt(SystemClock.elapsedRealtime())) {
            case SpeedTrend.VEHICLE: speedSource="原车接口"; break;
            case SpeedTrend.GPS: speedSource="系统 GPS"; break;
            case SpeedTrend.GUIDE: speedSource="高德导航"; break;
            default: speedSource=null;
        }
        setHealth(healthSpeed,speedSource==null?"暂无有效车速":speedSource,
                speedSource==null?Palette.TX2:Palette.GRN);

        /* 高德：装没装 + 最近一帧导航数据多久以前 */
        if (!amapInstalled) {
            setHealth(healthAmap, "未安装", Palette.RED);
        } else {
            long age = hub.guide.updatedMs == 0 ? -1
                    : (SystemClock.elapsedRealtime() - hub.guide.updatedMs) / 1000;
            if (age < 0) {
                setHealth(healthAmap, "已安装 · 暂无数据", Palette.TX2);
            } else if (age < 60) {
                setHealth(healthAmap, "已安装 · " + age + " 秒前", Palette.GRN);
            } else {
                setHealth(healthAmap, "已安装 · " + (age / 60) + " 分钟前", Palette.AMB);
            }
        }

        /* 天气：城市 + 温度 + 数据年龄 */
        DataHub.Weather w = hub.weather;
        if (w.usable()) {
            long min = w.fetchedAtMs > 0
                    ? (System.currentTimeMillis() - w.fetchedAtMs) / 60000 : -1;
            String s = (w.city == null || w.city.length() == 0 ? "" : w.city + " ")
                    + w.temp + "°";
            if (min >= 0) s += " · " + min + " 分钟前";
            setHealth(healthWeather, s, min > 30 ? Palette.AMB : Palette.GRN);
        } else {
            setHealth(healthWeather, "不可用", Palette.AMB);
        }

        /* 网络 / 定位 / 日志 */
        DataHub.Conn conn = hub.conn;
        String net = conn.wifi ? "Wi-Fi 开启" : "Wi-Fi 关闭";
        if (conn.bluetooth) net += " · 蓝牙开启";
        setHealth(healthNet, net, conn.wifi ? Palette.GRN : Palette.TX2);

        boolean logOn = FlightLog.get(c.getApplicationContext()).isLogEnabled();
        setHealth(healthLog, logOn ? "已开启" : "已关闭",
                logOn ? Palette.GRN : Palette.TX2);
    }

    private View sys(Context c, String key, String desc, final String action) {
        return settingRow(c, key, Ui.text(c, desc, 16, Palette.TX, false), null, new OnClickListener() {
            public void onClick(View v) {
                if(Settings.ACTION_BLUETOOTH_SETTINGS.equals(action)){
                    if(!RkPlatform.openBluetooth(getContext())&&listener!=null)listener.toast("本机没有蓝牙入口");
                    return;
                }
                try {
                    getContext().startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (RuntimeException unavailable) {
                    if (listener != null) listener.toast("本机没有这个设置页");
                }
            }
        });
    }

    /** 离开页面时收起浮层（城市选择 / 网络诊断）。 */
    public boolean hasOverlay() {
        return changelogOverlay!=null || diagOverlay!=null || cityOverlay!=null && cityOverlay.getVisibility()==VISIBLE;
    }

    public boolean closeTop() {
        if (!hasOverlay()) return false;
        if (changelogOverlay!=null) dismissChangelog();
        else if (diagOverlay!=null) dismissNetDiag();
        else cityOverlay.setVisibility(GONE);
        return true;
    }

    public void dismissOverlays() {
        dismissChangelog();
        dismissNetDiag();
        if (cityOverlay != null) cityOverlay.setVisibility(GONE);
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public void bind(Prefs p) {
        prefs = p;
        setToggleState(switches[DIM], p.getNavDim());
        setToggleState(switches[LOCK], p.getHomeLock());
        refreshCityChips();
    }
}
