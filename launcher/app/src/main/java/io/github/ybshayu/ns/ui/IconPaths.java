package io.github.ybshayu.ns.ui;

/**
 * 图标系统（UI设计规范 §6：24×24 网格线条图标）。
 *
 * 圆与圆角矩形用 {@link #circle}/{@link #rrect} 现场生成 SVG path data，
 * 避免手写圆弧参数出错；PathParser 支持 M/L/H/V/C/A/Z。
 */
public final class IconPaths {

    private IconPaths() {
    }

    public static final float VB = 24f;      // 图标设计网格
    public static final float STROKE = 1.7f; // 默认线宽

    /* ---------- 生成器 ---------- */

    /** 整圆（两段半圆弧）。 */
    public static String circle(float cx, float cy, float r) {
        return "M" + (cx - r) + " " + cy
                + "a" + r + " " + r + " 0 1 0 " + (2 * r) + " 0"
                + "a" + r + " " + r + " 0 1 0 " + (-2 * r) + " 0Z";
    }

    /** 圆角矩形。 */
    public static String rrect(float x, float y, float w, float h, float r) {
        float x1 = x + w, y1 = y + h;
        return "M" + (x + r) + " " + y
                + "h" + (w - 2 * r)
                + "a" + r + " " + r + " 0 0 1 " + r + " " + r
                + "v" + (h - 2 * r)
                + "a" + r + " " + r + " 0 0 1 " + (-r) + " " + r
                + "h" + (-(w - 2 * r))
                + "a" + r + " " + r + " 0 0 1 " + (-r) + " " + (-r)
                + "v" + (-(h - 2 * r))
                + "a" + r + " " + r + " 0 0 1 " + r + " " + (-r) + "Z";
    }

    public static final String BT = "M7 8l10 8-5 4V4l5 4L7 16";
    public static final String SHIELD = "M12 3l7 2.8v5.4c0 4.8-3.4 7.9-7 9.3-3.6-1.4-7-4.5-7-9.3V5.8Z"
            + "M9.5 11.5l2 2 3.5-4";
    public static final String GEAR = circle(12f, 12f, 3.2f)
            + "M12 2.8v2.6M12 18.6v2.6M2.8 12h2.6M18.6 12h2.6M5.5 5.5l1.8 1.8M16.7 16.7l1.8 1.8M18.5 5.5l-1.8 1.8M7.3 16.7l-1.8 1.8";
    public static final String PULSE = "M3 12h4l2.5-6 4 12 2.5-6H21";
    public static final String FOLDER = "M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2Z";
    public static final String SLIDERS = "M5 4v6M5 14v6M12 4v2M12 10v10M19 4v10M19 18v2"
            + circle(5f, 12f, 2f) + circle(12f, 8f, 2f) + circle(19f, 16f, 2f);
    public static final String HOUSE = "M4.5 11 12 4l7.5 7M6.5 9.8V20h11V9.8";
    public static final String SEARCH = circle(11f, 11f, 6.5f) + "M16 16l4.5 4.5";
    public static final String WIFI = "M4.5 11a11 11 0 0 1 15 0M7.5 14.5a6.5 6.5 0 0 1 9 0" + circle(12f, 18f, 1.3f);
    public static final String GRID = rrect(4f, 4f, 7f, 7f, 1.8f) + rrect(13f, 4f, 7f, 7f, 1.8f)
            + rrect(4f, 13f, 7f, 7f, 1.8f) + rrect(13f, 13f, 7f, 7f, 1.8f);
    public static final String MOON = "M20 13.2A8 8 0 1 1 10.8 4 6.6 6.6 0 0 0 20 13.2Z";
    public static final String UP = "M12 19V5M5 12l7-7 7 7";
    public static final String IMG = rrect(3f, 5f, 18f, 14f, 2f) + circle(9f, 10f, 1.6f)
            + "M3 17l5-4 4 3 4-4 5 5";
    public static final String CLOSE = "M6 6l12 12M18 6L6 18";
    public static final String HOUSE_FILL =
            "M10 20 L10 14 L14 14 L14 20 L19 20 L19 12 L22 12 L12 3 L2 12 L5 12 L5 20 Z";
    public static final String GRID_FILL =
            rrect(3.2f, 3.2f, 7.6f, 7.6f, 1.5f)
            + rrect(13.2f, 3.2f, 7.6f, 7.6f, 1.5f)
            + rrect(3.2f, 13.2f, 7.6f, 7.6f, 1.5f)
            + rrect(13.2f, 13.2f, 7.6f, 7.6f, 1.5f);
    public static final String GEAR_FILL =
            "M10.5 2.5L13.5 2.5 14.8 5.3 17.6 4.2 19.8 6.4 18.7 9.2 21.5 10.5"
            + " 21.5 13.5 18.7 14.8 19.8 17.6 17.6 19.8 14.8 18.7 13.5 21.5"
            + " 10.5 21.5 9.2 18.7 6.4 19.8 4.2 17.6 5.3 14.8 2.5 13.5"
            + " 2.5 10.5 5.3 9.2 4.2 6.4 6.4 4.2 9.2 5.3Z"
            + circle(12f, 12f, 3.0f);
    public static final String CROSS = "M6 6l12 12M18 6L6 18";
    public static final String TRASH = "M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 11v6M14 11v6";
    public static final String PIN = "M9 3h6l-1 6 3 3v2H7v-2l3-3-1-6ZM12 14v7";
    public static final String CHECK = "M4.5 12.5l5 5 10-11";
}
