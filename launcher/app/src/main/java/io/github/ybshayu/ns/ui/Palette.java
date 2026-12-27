package io.github.ybshayu.ns.ui;

/**
 * 设计语言 v5 色彩令牌（UI设计规范-AI-handoff-v1.0 §3/§4）。
 *
 * 桌面整体是"壁纸上的深色玻璃"，昼夜切换换的是壁纸与强调色，
 * 玻璃本身两种模式下都保持深色——这是原型已拍板的视觉。
 */
public final class Palette {

    private Palette() {
    }

    /* ---------- 主文字 ---------- */
    public static final int TX = 0xFFF2F5F9;   // 主文字
    public static final int TX2 = 0xFF9EA8B8;  // 次要文字

    /* ---------- 功能色 ---------- */
    public static final int ACC = 0xFF4DA3FF;   // 强调蓝（可交互）
    public static final int GRN = 0xFF34C77B;   // 正常/通过
    public static final int RED = 0xFFFF5D5D;   // 警告/电子眼/红灯
    public static final int AMB = 0xFFFFB13D;   // 琥珀（提醒）

    /* ---------- 质感 ---------- */
    /** 卡片：圆角 22dp，填充 #850D1018，1dp 描边 #21FFFFFF */
    public static final int CARD_BG = 0x850D1018;
    public static final int CARD_BD = 0x21FFFFFF;
    public static final float CARD_R = 22f;

    /** 小芯片：圆角 13dp，填充 #17FFFFFF，1dp 描边 #1AFFFFFF */
    public static final int CHIP_BG = 0x17FFFFFF;
    public static final int CHIP_BD = 0x1AFFFFFF;
    public static final float CHIP_R = 13f;

    /**
     * 壁纸之上的文字投影。
     *
     * <p><b>v2.4.8：半径 8 → 2.5，不透明度 55% → 78%。</b>
     * 原来 8px 的大模糊半径会在字周围铺一圈灰雾，浅色壁纸上看着就是"字发虚、发糊"
     * （用户 2026-11-08 反馈）。业界对图片上文字的做法是「小而密的暗边」而不是大范围模糊：
     * 2~3px 的紧凑投影在视觉上接近描边，笔画边缘保持锐利，同时把字的局部对比度抬起来。
     */
    public static final int SHADOW_COLOR = 0xC7000000;
    public static final float SHADOW_DX = 0f;
    public static final float SHADOW_DY = 1.2f;
    public static final float SHADOW_R = 2.5f;

    // First six slots are used. Retain the old preference width across upgrades.
    public static final int SLOT_PAGE_DAY = 0;
    public static final int SLOT_PAGE_NIGHT = 1;
    public static final int SLOT_HOME_DAY = 2;
    public static final int SLOT_HOME_NIGHT = 3;
    public static final int SLOT_CARD_DAY = 4;
    public static final int SLOT_CARD_NIGHT = 5;
    public static final int SLOTS = 10;

    private static final int[] USER = new int[SLOTS];

    /** 从 Prefs 一次性灌入（启动时调）。 */
    public static void loadUserColors(int[] colors) {
        for (int i = 0; i < SLOTS; i++) {
            USER[i] = colors != null && i < colors.length ? colors[i] : 0;
        }
    }

    private static boolean night;
    public static boolean setNight(boolean value) {
        if (night == value) return false;
        night = value;
        return true;
    }

    /** 首页文字色（壁纸之上）。 */
    public static int homeTxt() {
        int c = USER[night ? SLOT_HOME_NIGHT : SLOT_HOME_DAY];
        return c == 0 ? TX : c;
    }

    /** 内页文字色。 */
    public static int pageTxt() {
        int c = USER[night ? SLOT_PAGE_NIGHT : SLOT_PAGE_DAY];
        return c == 0 ? TX : c;
    }

    /** 卡片玻璃底色：只替换 RGB，保留 v5 原本的 alpha。 */
    public static int card() {
        int c = USER[night ? SLOT_CARD_NIGHT : SLOT_CARD_DAY];
        if (c == 0) return CARD_BG;
        return (c & 0x00FFFFFF) | (CARD_BG & 0xFF000000);
    }
}
